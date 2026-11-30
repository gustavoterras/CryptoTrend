package br.com.terras.app.cryptotrend.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AppCheckInitializerTest {

    @Test
    fun `debug build with injected intent token selects debug provider`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = true,
            intentDebugToken = "1234-5678-debug-token",
            buildDebugToken = null,
            hasPreviouslyInjectedDebugToken = false,
            hasStoredDebugSecret = false,
            recaptchaSiteKey = "6Ldm7zYuAAAAAAL_KibTrz6_5GtKI_VROu6bcEFL"
        )

        assertEquals(AppCheckProviderMode.DEBUG, mode)
    }

    @Test
    fun `debug build with CI build debug token selects debug provider`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = true,
            intentDebugToken = null,
            buildDebugToken = "ci-registered-debug-token",
            hasPreviouslyInjectedDebugToken = false,
            hasStoredDebugSecret = false,
            recaptchaSiteKey = "6Ldm7zYuAAAAAAL_KibTrz6_5GtKI_VROu6bcEFL"
        )

        assertEquals(AppCheckProviderMode.DEBUG, mode)
    }

    @Test
    fun `debug build with previously injected token selects debug provider across relaunches`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = true,
            intentDebugToken = null,
            buildDebugToken = null,
            hasPreviouslyInjectedDebugToken = true,
            hasStoredDebugSecret = true,
            recaptchaSiteKey = "6Ldm7zYuAAAAAAL_KibTrz6_5GtKI_VROu6bcEFL"
        )

        assertEquals(AppCheckProviderMode.DEBUG, mode)
    }

    @Test
    fun `debug build on physical device without injected token selects recaptcha provider`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = true,
            intentDebugToken = null,
            buildDebugToken = null,
            hasPreviouslyInjectedDebugToken = false,
            hasStoredDebugSecret = true, // ignores stale SDK-generated random debug secret
            recaptchaSiteKey = "6Ldm7zYuAAAAAAL_KibTrz6_5GtKI_VROu6bcEFL"
        )

        assertEquals(AppCheckProviderMode.RECAPTCHA, mode)
    }

    @Test
    fun `debug build without injected token and without recaptcha key falls back to debug provider`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = true,
            intentDebugToken = null,
            buildDebugToken = null,
            hasPreviouslyInjectedDebugToken = false,
            hasStoredDebugSecret = false,
            recaptchaSiteKey = null
        )

        assertEquals(AppCheckProviderMode.DEBUG, mode)
    }

    @Test
    fun `release build always selects recaptcha provider when site key is configured`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = false,
            intentDebugToken = "ignored-in-release",
            buildDebugToken = "ignored-in-release",
            hasPreviouslyInjectedDebugToken = true,
            hasStoredDebugSecret = true,
            recaptchaSiteKey = "6Ldm7zYuAAAAAAL_KibTrz6_5GtKI_VROu6bcEFL"
        )

        assertEquals(AppCheckProviderMode.RECAPTCHA, mode)
    }

    @Test
    fun `release build without site key selects none`() {
        val mode = resolveAppCheckProviderMode(
            isDebugBuild = false,
            intentDebugToken = null,
            buildDebugToken = null,
            hasPreviouslyInjectedDebugToken = false,
            hasStoredDebugSecret = false,
            recaptchaSiteKey = ""
        )

        assertEquals(AppCheckProviderMode.NONE, mode)
    }

    @Test
    fun `recordAppCheckTokenError preserves initial root error when subsequent backoff throws Too many attempts`() {
        recordAppCheckTokenError("Error returned from API. code: 403 body: App Check failed")
        recordAppCheckTokenError("Too many attempts.")

        assertEquals(
            "Error returned from API. code: 403 body: App Check failed",
            lastAppCheckDiagnostics.firstTokenError
        )
    }
}
