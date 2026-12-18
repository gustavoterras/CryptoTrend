package br.com.terras.app.cryptotrend.ads

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import java.util.concurrent.atomic.AtomicBoolean

object AdMobInitializer {

    private const val TAG = "AdMobInitializer"
    private val initialized = AtomicBoolean(false)

    /**
     * Initializes the Google Mobile Ads SDK once on a background thread
     * per the official Android quick-start guidance.
     */
    fun initialize(context: Context, onInitialized: () -> Unit = {}) {
        if (!initialized.compareAndSet(false, true)) {
            onInitialized()
            return
        }
        val appContext = context.applicationContext
        runCatching {
            MobileAds.initialize(appContext) { initializationStatus ->
                Log.d(
                    TAG,
                    "MobileAds initialized with ${initializationStatus.adapterStatusMap.size} adapter(s)"
                )
                onInitialized()
            }
        }.onFailure { error ->
            initialized.set(false)
            Log.w(TAG, "Failed to initialize MobileAds", error)
        }
    }
}
