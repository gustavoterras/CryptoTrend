package br.com.terras.app.cryptotrend.ads

import android.content.Context
import android.os.Looper
import android.util.Log
import br.com.terras.app.cryptotrend.BuildConfig
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import java.util.concurrent.Executors

object AdMobInitializer {

    private enum class InitState {
        IDLE,
        INITIALIZING,
        INITIALIZED
    }

    private const val TAG = "AdMobInitializer"
    private val lock = Any()
    private val initExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "admob-init").apply { isDaemon = true }
    }

    private var state: InitState = InitState.IDLE
    private val pendingCallbacks = mutableListOf<(Boolean) -> Unit>()

    /**
     * Initializes the Google Mobile Ads SDK once on a background thread
     * per the official Android quick-start guidance.
     *
     * Queues concurrent callers until initialization actually completes so
     * ad requests never race ahead of SDK readiness.
     */
    fun initialize(context: Context, onComplete: (Boolean) -> Unit = {}) {
        val shouldStart = synchronized(lock) {
            when (state) {
                InitState.INITIALIZED -> {
                    false
                }
                InitState.INITIALIZING -> {
                    pendingCallbacks.add(onComplete)
                    return
                }
                InitState.IDLE -> {
                    state = InitState.INITIALIZING
                    pendingCallbacks.add(onComplete)
                    true
                }
            }
        }

        if (!shouldStart) {
            onComplete(true)
            return
        }

        val appContext = context.applicationContext
        val startInit = {
            runCatching {
                if (BuildConfig.DEBUG) {
                    val config = RequestConfiguration.Builder()
                        .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                        .build()
                    MobileAds.setRequestConfiguration(config)
                }
                MobileAds.initialize(appContext) { initializationStatus ->
                    Log.d(
                        TAG,
                        "MobileAds initialized with ${initializationStatus.adapterStatusMap.size} adapter(s)"
                    )
                    dispatchComplete(success = true)
                }
            }.onFailure { error ->
                Log.w(TAG, "Failed to initialize MobileAds", error)
                dispatchComplete(success = false)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            initExecutor.execute { startInit() }
        } else {
            startInit()
        }
    }

    private fun dispatchComplete(success: Boolean) {
        val callbacks = synchronized(lock) {
            state = if (success) InitState.INITIALIZED else InitState.IDLE
            val copy = pendingCallbacks.toList()
            pendingCallbacks.clear()
            copy
        }
        callbacks.forEach { callback ->
            runCatching { callback(success) }
        }
    }
}
