package br.com.terras.app.cryptotrend.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import br.com.terras.app.common.ads.RewardedAdController
import br.com.terras.app.cryptotrend.BuildConfig
import br.com.terras.app.cryptotrend.core.dsm.R as DsmR
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdMobRewardedAdController @Inject constructor(
    @ApplicationContext private val context: Context
) : RewardedAdController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val isLoading = AtomicBoolean(false)
    private val isShowing = AtomicBoolean(false)
    private val callbacksRegistered = AtomicBoolean(false)

    @Volatile
    private var rewardedAd: RewardedAd? = null

    @Volatile
    private var currentActivityRef: WeakReference<Activity>? = null

    private val activityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) {
            if (isHostActivity(activity)) {
                currentActivityRef = WeakReference(activity)
            }
        }

        override fun onActivityResumed(activity: Activity) {
            if (isHostActivity(activity)) {
                currentActivityRef = WeakReference(activity)
            }
        }

        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (currentActivityRef?.get() === activity) {
                currentActivityRef = null
            }
        }
    }

    init {
        registerLifecycleCallbacks()
    }

    fun registerLifecycleCallbacks() {
        val app = context.applicationContext as? Application ?: return
        if (callbacksRegistered.compareAndSet(false, true)) {
            app.registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
        }
    }

    fun preload() {
        val adUnitId = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.trim()
        if (adUnitId.isEmpty()) return
        runOnMain {
            if (rewardedAd != null || !isLoading.compareAndSet(false, true)) return@runOnMain
            runCatching {
                val request = AdRequest.Builder().build()
                RewardedAd.load(
                    context,
                    adUnitId,
                    request,
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            rewardedAd = ad
                            isLoading.set(false)
                            Log.d(TAG, "Rewarded ad loaded")
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            rewardedAd = null
                            isLoading.set(false)
                            Log.w(TAG, "Failed to load rewarded ad: ${loadAdError.message}")
                        }
                    }
                )
            }.onFailure { error ->
                rewardedAd = null
                isLoading.set(false)
                Log.w(TAG, "Unexpected error loading rewarded ad", error)
            }
        }
    }

    override fun showForAiAnalysis(
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit
    ) {
        runOnMain {
            if (isShowing.get()) {
                return@runOnMain
            }

            val activity = currentActivityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            val ad = rewardedAd
            if (activity == null || ad == null) {
                Log.d(TAG, "Rewarded ad unavailable (hasActivity=${activity != null}, hasAd=${ad != null}); unlocking AI analysis")
                if (ad == null) preload()
                onRewardGranted()
                return@runOnMain
            }

            if (!isShowing.compareAndSet(false, true)) {
                return@runOnMain
            }
            rewardedAd = null
            var rewardEarned = false

            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    ad.fullScreenContentCallback = null
                    isShowing.set(false)
                    preload()
                    runOnMain {
                        if (rewardEarned) {
                            onRewardGranted()
                        } else {
                            val toastContext = currentActivityRef?.get()
                                ?.takeUnless { it.isFinishing || it.isDestroyed }
                                ?: activity.takeUnless { it.isFinishing || it.isDestroyed }
                                ?: context
                            Toast.makeText(
                                toastContext,
                                toastContext.getString(DsmR.string.admob_rewarded_incomplete_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismissWithoutReward()
                        }
                    }
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    ad.fullScreenContentCallback = null
                    isShowing.set(false)
                    Log.w(TAG, "Failed to show rewarded ad: ${adError.message}")
                    preload()
                    runOnMain { onRewardGranted() }
                }
            }

            runCatching {
                ad.show(activity) { rewardItem ->
                    rewardEarned = true
                    Log.d(TAG, "User earned reward: ${rewardItem.amount} ${rewardItem.type}")
                }
            }.onFailure { error ->
                ad.fullScreenContentCallback = null
                isShowing.set(false)
                Log.w(TAG, "Unexpected error showing rewarded ad", error)
                preload()
                onRewardGranted()
            }
        }
    }

    private fun isHostActivity(activity: Activity): Boolean =
        activity.javaClass.name.startsWith("br.com.terras.app.")

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private companion object {
        private const val TAG = "AdMobRewardedAd"
    }
}
