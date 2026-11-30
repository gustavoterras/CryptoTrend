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
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal enum class AppCheckProviderMode {
    DEBUG,
    RECAPTCHA,
    NONE
}

internal fun resolveAppCheckProviderMode(
    isDebugBuild: Boolean,
    intentDebugToken: String?,
    hasPreviouslyInjectedDebugToken: Boolean,
    hasStoredDebugSecret: Boolean,
    recaptchaSiteKey: String?
): AppCheckProviderMode {
    val hasValidRecaptchaKey = !recaptchaSiteKey.isNullOrBlank()
    val hasInjectedDebugToken = !intentDebugToken.isNullOrBlank() ||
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

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugStorePrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val statePrefs = context.getSharedPreferences(
            APP_CHECK_STATE_PREFS,
            Context.MODE_PRIVATE
        )

        val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.takeIf { it.isNotBlank() }
        if (BuildConfig.DEBUG && intentDebugToken != null) {
            // Synchronous commit() ensures the debug secret is persisted before
            // DebugAppCheckProviderFactory reads it.
            debugStorePrefs.edit()
                .putString(DEBUG_SECRET_KEY, intentDebugToken)
                .commit()
            statePrefs.edit()
                .putBoolean(HAS_INJECTED_DEBUG_TOKEN_KEY, true)
                .commit()
            Log.d(TAG, "App Check debug secret configured from Intent extra.")
        }

        val hasPreviouslyInjected = statePrefs.getBoolean(HAS_INJECTED_DEBUG_TOKEN_KEY, false)
        val hasStoredSecret = !debugStorePrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
        val recaptchaSiteKey = resolveRecaptchaSiteKey(context)

        val providerMode = resolveAppCheckProviderMode(
            isDebugBuild = BuildConfig.DEBUG,
            intentDebugToken = intentDebugToken,
            hasPreviouslyInjectedDebugToken = hasPreviouslyInjected,
            hasStoredDebugSecret = hasStoredSecret,
            recaptchaSiteKey = recaptchaSiteKey
        )

        when (providerMode) {
            AppCheckProviderMode.DEBUG -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }

            AppCheckProviderMode.RECAPTCHA -> {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            }

            AppCheckProviderMode.NONE -> {
                Log.e(TAG, "recaptcha_site_key string resource is missing or blank; App Check provider not installed.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return context.getString(resId).takeIf { it.isNotBlank() }
}
