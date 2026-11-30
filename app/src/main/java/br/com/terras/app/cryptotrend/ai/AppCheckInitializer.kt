package br.com.terras.app.cryptotrend.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import br.com.terras.app.cryptotrend.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val APP_CHECK_STATE_PREFS = "cryptotrend_app_check_state"
private const val HAS_INJECTED_DEBUG_TOKEN_KEY = "has_injected_debug_token"

internal enum class AppCheckProviderMode {
    DEBUG,
    RECAPTCHA,
    NONE
}

internal data class AppCheckDiagnostics(
    val providerMode: AppCheckProviderMode = AppCheckProviderMode.NONE,
    val hasRecaptchaSiteKey: Boolean = false,
    val usedInjectedDebugToken: Boolean = false,
    val initError: String? = null,
    val firstTokenError: String? = null
)

@Volatile
internal var lastAppCheckDiagnostics: AppCheckDiagnostics = AppCheckDiagnostics()
    private set

internal fun recordAppCheckTokenError(error: String?) {
    val normalized = error?.trim()?.takeIf { it.isNotBlank() } ?: return
    val isBackoffMask = normalized.contains("Too many attempts", ignoreCase = true)
    val current = lastAppCheckDiagnostics
    if (!isBackoffMask || current.firstTokenError == null) {
        lastAppCheckDiagnostics = current.copy(
            firstTokenError = if (isBackoffMask) current.firstTokenError else normalized
        )
    }
}

internal fun resolveAppCheckProviderMode(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    buildDebugToken: String?,
    hasPreviouslyInjectedDebugToken: Boolean,
    hasStoredDebugSecret: Boolean,
    recaptchaSiteKey: String?
): AppCheckProviderMode {
    val hasValidRecaptchaKey = !recaptchaSiteKey.isNullOrBlank()
    val hasInjectedDebugToken = !intentDebugToken.isNullOrBlank() ||
        !buildDebugToken.isNullOrBlank() ||
        (hasPreviouslyInjectedDebugToken && hasStoredDebugSecret)

    return if (isDebugBuild) {
        when {
            hasInjectedDebugToken -> AppCheckProviderMode.DEBUG
            hasValidRecaptchaKey -> AppCheckProviderMode.RECAPTCHA
            else -> AppCheckProviderMode.DEBUG
        }
    } else {
        if (hasValidRecaptchaKey) AppCheckProviderMode.RECAPTCHA else AppCheckProviderMode.NONE
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val firebaseApp = FirebaseApp.getInstance()
        val persistenceKey = firebaseApp.persistenceKey
        val debugStorePrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val statePrefs = context.getSharedPreferences(
            APP_CHECK_STATE_PREFS,
            Context.MODE_PRIVATE
        )

        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.takeIf { it.isNotBlank() }
        val buildDebugToken = BuildConfig.CI_APP_CHECK_DEBUG_TOKEN.takeIf { it.isNotBlank() }
        val explicitDebugToken = intentDebugToken ?: buildDebugToken

        if (BuildConfig.DEBUG && explicitDebugToken != null) {
            // Synchronous commit() ensures the debug secret is persisted before
            // DebugAppCheckProviderFactory reads it.
            debugStorePrefs.edit()
                .putString(DEBUG_SECRET_KEY, explicitDebugToken)
                .commit()
            statePrefs.edit()
                .putBoolean(HAS_INJECTED_DEBUG_TOKEN_KEY, true)
                .commit()
            Log.d(TAG, "App Check debug secret configured from injected token.")
        }

        val hasPreviouslyInjected = statePrefs.getBoolean(HAS_INJECTED_DEBUG_TOKEN_KEY, false)
        val hasStoredSecret = !debugStorePrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
        // RecaptchaAppCheckProviderFactory reads FirebaseApp.getOptions().getRecaptchaSiteKey()
        val recaptchaSiteKey = firebaseApp.options.recaptchaSiteKey?.takeIf { it.isNotBlank() }

        val providerMode = resolveAppCheckProviderMode(
            isDebugBuild = BuildConfig.DEBUG,
            intentDebugToken = intentDebugToken,
            buildDebugToken = buildDebugToken,
            hasPreviouslyInjectedDebugToken = hasPreviouslyInjected,
            hasStoredDebugSecret = hasStoredSecret,
            recaptchaSiteKey = recaptchaSiteKey
        )

        val usedInjectedDebug = explicitDebugToken != null || (hasPreviouslyInjected && hasStoredSecret)
        when (providerMode) {
            AppCheckProviderMode.DEBUG -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed (injected=$usedInjectedDebug).")
            }

            AppCheckProviderMode.RECAPTCHA -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            }

            AppCheckProviderMode.NONE -> {
                Log.e(TAG, "recaptcha_site_key is missing in FirebaseOptions; App Check provider not installed.")
            }
        }

        lastAppCheckDiagnostics = AppCheckDiagnostics(
            providerMode = providerMode,
            hasRecaptchaSiteKey = recaptchaSiteKey != null,
            usedInjectedDebugToken = usedInjectedDebug,
            initError = null
        )
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        lastAppCheckDiagnostics = AppCheckDiagnostics(
            providerMode = AppCheckProviderMode.NONE,
            hasRecaptchaSiteKey = false,
            usedInjectedDebugToken = false,
            initError = e.localizedMessage ?: e.javaClass.simpleName
        )
    }
}
