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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

internal interface RewardedAdScheduler {
    fun runOnMain(block: () -> Unit)
    fun postDelayed(delayMs: Long, runnable: Runnable)
    fun removeCallbacks(runnable: Runnable)
}

internal interface LoadedRewardedAd

internal interface RewardedAdSdkAdapter {
    fun initialize(context: Context, onComplete: (Boolean) -> Unit)
    fun loadAd(
        context: Context,
        adUnitId: String,
        onLoaded: (LoadedRewardedAd) -> Unit,
        onFailed: (code: Int, domain: String, message: String) -> Unit
    )
    fun showAd(
        ad: LoadedRewardedAd,
        activity: Activity,
        onRewardEarned: () -> Unit,
        onDismissed: () -> Unit,
        onFailedToShow: (code: Int, message: String) -> Unit
    )
    fun showIncompleteToast(context: Context)
}

private class MainLooperRewardedAdScheduler : RewardedAdScheduler {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    override fun postDelayed(delayMs: Long, runnable: Runnable) {
        mainHandler.postDelayed(runnable, delayMs)
    }

    override fun removeCallbacks(runnable: Runnable) {
        mainHandler.removeCallbacks(runnable)
    }
}

private class AdMobLoadedRewardedAd(val raw: RewardedAd) : LoadedRewardedAd

private object DefaultAdMobRewardedAdSdkAdapter : RewardedAdSdkAdapter {
    private const val TAG = "AdMobRewardedAd"

    override fun initialize(context: Context, onComplete: (Boolean) -> Unit) {
        AdMobInitializer.initialize(context, onComplete)
    }

    override fun loadAd(
        context: Context,
        adUnitId: String,
        onLoaded: (LoadedRewardedAd) -> Unit,
        onFailed: (code: Int, domain: String, message: String) -> Unit
    ) {
        val request = AdRequest.Builder().build()
        RewardedAd.load(
            context,
            adUnitId,
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    onLoaded(AdMobLoadedRewardedAd(ad))
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    onFailed(loadAdError.code, loadAdError.domain, loadAdError.message)
                }
            }
        )
    }

    override fun showAd(
        ad: LoadedRewardedAd,
        activity: Activity,
        onRewardEarned: () -> Unit,
        onDismissed: () -> Unit,
        onFailedToShow: (code: Int, message: String) -> Unit
    ) {
        val rawAd = (ad as AdMobLoadedRewardedAd).raw
        rawAd.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rawAd.fullScreenContentCallback = null
                onDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rawAd.fullScreenContentCallback = null
                onFailedToShow(adError.code, adError.message)
            }
        }
        rawAd.show(activity) { rewardItem ->
            Log.d(TAG, "User earned reward: ${rewardItem.amount} ${rewardItem.type}")
            onRewardEarned()
        }
    }

    override fun showIncompleteToast(context: Context) {
        Toast.makeText(
            context,
            context.getString(DsmR.string.admob_rewarded_incomplete_toast),
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Singleton
class AdMobRewardedAdController internal constructor(
    private val context: Context,
    private val adUnitIdProvider: () -> String,
    private val sdkAdapter: RewardedAdSdkAdapter,
    private val scheduler: RewardedAdScheduler,
    private val hostActivityPredicate: (Activity) -> Boolean
) : RewardedAdController {

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(
        context = context,
        adUnitIdProvider = { BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.trim() },
        sdkAdapter = DefaultAdMobRewardedAdSdkAdapter,
        scheduler = MainLooperRewardedAdScheduler(),
        hostActivityPredicate = { activity ->
            activity.javaClass.name.startsWith("br.com.terras.app.")
        }
    )

    private class PendingShowRequest(
        val onRewardGranted: () -> Unit,
        val onDismissWithoutReward: () -> Unit,
        var retryCount: Int = 0,
        var timeoutRunnable: Runnable? = null,
        var retryRunnable: Runnable? = null
    )

    private val isLoading = AtomicBoolean(false)
    private val isShowing = AtomicBoolean(false)
    private val callbacksRegistered = AtomicBoolean(false)

    private val _isLoadingAd = MutableStateFlow(false)
    override val isLoadingAd: StateFlow<Boolean> = _isLoadingAd.asStateFlow()

    @Volatile
    private var rewardedAd: LoadedRewardedAd? = null

    @Volatile
    private var currentActivityRef: WeakReference<Activity>? = null

    private var pendingRequest: PendingShowRequest? = null
    private var backgroundRetryAttempt: Int = 0
    private var backgroundRetryRunnable: Runnable? = null

    private val activityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (hostActivityPredicate(activity)) {
                currentActivityRef = WeakReference(activity)
            }
        }

        override fun onActivityStarted(activity: Activity) {
            if (hostActivityPredicate(activity)) {
                currentActivityRef = WeakReference(activity)
            }
        }

        override fun onActivityResumed(activity: Activity) {
            if (hostActivityPredicate(activity)) {
                currentActivityRef = WeakReference(activity)
                scheduler.runOnMain {
                    backgroundRetryAttempt = 0
                    if (rewardedAd == null && !isLoading.get() && !isShowing.get() && pendingRequest == null) {
                        preload()
                    }
                }
            }
        }

        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (currentActivityRef?.get() === activity) {
                currentActivityRef = null
                if (activity.isFinishing) {
                    scheduler.runOnMain {
                        clearPendingRequest()
                    }
                }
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

    fun attachActivity(activity: Activity) {
        if (hostActivityPredicate(activity)) {
            currentActivityRef = WeakReference(activity)
        }
    }

    override fun preload() {
        val adUnitId = adUnitIdProvider().trim()
        if (adUnitId.isEmpty()) return
        scheduler.runOnMain {
            if (rewardedAd != null || isLoading.get()) return@runOnMain
            cancelBackgroundRetry()
            ensureInitializedAndLoad(adUnitId)
        }
    }

    override fun showForAiAnalysis(
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit
    ) {
        scheduler.runOnMain {
            if (isShowing.get() || pendingRequest != null) {
                return@runOnMain
            }

            val activity = activeHostActivity()
            if (activity == null) {
                safeLogWarn("No active host activity for rewarded ad; unlocking AI analysis")
                onRewardGranted()
                return@runOnMain
            }

            val ad = rewardedAd
            if (ad != null) {
                rewardedAd = null
                presentAd(ad, activity, onRewardGranted, onDismissWithoutReward)
                return@runOnMain
            }

            val adUnitId = adUnitIdProvider().trim()
            if (adUnitId.isEmpty()) {
                safeLogWarn("Rewarded ad unit ID is empty; unlocking AI analysis")
                onRewardGranted()
                return@runOnMain
            }

            safeLogDebug("Rewarded ad not cached yet; loading on demand before AI analysis")
            cancelBackgroundRetry()

            val request = PendingShowRequest(
                onRewardGranted = onRewardGranted,
                onDismissWithoutReward = onDismissWithoutReward
            )
            val timeoutRunnable = Runnable {
                if (pendingRequest === request) {
                    safeLogWarn("Timed out waiting for on-demand rewarded ad; unlocking AI analysis")
                    failOpenPendingRequest()
                }
            }
            request.timeoutRunnable = timeoutRunnable
            pendingRequest = request
            _isLoadingAd.value = true
            scheduler.postDelayed(ON_DEMAND_LOAD_TIMEOUT_MS, timeoutRunnable)

            ensureInitializedAndLoad(adUnitId)
        }
    }

    private fun ensureInitializedAndLoad(adUnitId: String) {
        sdkAdapter.initialize(context) { initialized ->
            scheduler.runOnMain {
                if (!initialized) {
                    if (pendingRequest != null) {
                        safeLogWarn("AdMob failed to initialize; unlocking AI analysis")
                        failOpenPendingRequest()
                    } else {
                        scheduleBackgroundRetry()
                    }
                    return@runOnMain
                }

                val cached = rewardedAd
                if (cached != null) {
                    val pending = clearPendingRequest()
                    if (pending != null) {
                        val activity = activeHostActivity()
                        if (activity != null && !isShowing.get()) {
                            rewardedAd = null
                            presentAd(
                                ad = cached,
                                activity = activity,
                                onRewardGranted = pending.onRewardGranted,
                                onDismissWithoutReward = pending.onDismissWithoutReward
                            )
                        } else {
                            pending.onRewardGranted()
                        }
                    }
                    return@runOnMain
                }

                if (!isLoading.compareAndSet(false, true)) {
                    return@runOnMain
                }

                startRewardedAdLoad(adUnitId)
            }
        }
    }

    private fun startRewardedAdLoad(adUnitId: String) {
        val loadContext: Context = activeHostActivity() ?: context
        runCatching {
            sdkAdapter.loadAd(
                context = loadContext,
                adUnitId = adUnitId,
                onLoaded = { ad ->
                    scheduler.runOnMain {
                        isLoading.set(false)
                        backgroundRetryAttempt = 0
                        cancelBackgroundRetry()
                        safeLogDebug("Rewarded ad loaded")

                        val pending = clearPendingRequest()
                        if (pending != null) {
                            val activity = activeHostActivity()
                            if (activity != null && !isShowing.get()) {
                                presentAd(
                                    ad = ad,
                                    activity = activity,
                                    onRewardGranted = pending.onRewardGranted,
                                    onDismissWithoutReward = pending.onDismissWithoutReward
                                )
                            } else {
                                rewardedAd = ad
                                pending.onRewardGranted()
                            }
                        } else {
                            rewardedAd = ad
                        }
                    }
                },
                onFailed = { code, domain, message ->
                    scheduler.runOnMain {
                        rewardedAd = null
                        isLoading.set(false)
                        safeLogWarn("Failed to load rewarded ad (code=$code, domain=$domain): $message")

                        val pending = pendingRequest
                        if (pending != null) {
                            if (pending.retryCount < MAX_ON_DEMAND_RETRIES) {
                                pending.retryCount += 1
                                val retryRunnable = Runnable {
                                    if (pendingRequest === pending) {
                                        pending.retryRunnable = null
                                        ensureInitializedAndLoad(adUnitId)
                                    }
                                }
                                pending.retryRunnable = retryRunnable
                                scheduler.postDelayed(ON_DEMAND_RETRY_DELAY_MS, retryRunnable)
                            } else {
                                failOpenPendingRequest()
                                scheduleBackgroundRetry()
                            }
                        } else {
                            scheduleBackgroundRetry()
                        }
                    }
                }
            )
        }.onFailure { error ->
            scheduler.runOnMain {
                rewardedAd = null
                isLoading.set(false)
                safeLogWarn("Unexpected error loading rewarded ad", error)
                if (pendingRequest != null) {
                    failOpenPendingRequest()
                }
                scheduleBackgroundRetry()
            }
        }
    }

    private fun presentAd(
        ad: LoadedRewardedAd,
        activity: Activity,
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit
    ) {
        if (!isShowing.compareAndSet(false, true)) {
            rewardedAd = ad
            return
        }

        var rewardEarned = false

        runCatching {
            sdkAdapter.showAd(
                ad = ad,
                activity = activity,
                onRewardEarned = {
                    rewardEarned = true
                },
                onDismissed = {
                    isShowing.set(false)
                    preload()
                    scheduler.runOnMain {
                        if (rewardEarned) {
                            onRewardGranted()
                        } else {
                            val toastContext = activeHostActivity()
                                ?: activity.takeUnless { it.isFinishing || it.isDestroyed }
                                ?: context
                            sdkAdapter.showIncompleteToast(toastContext)
                            onDismissWithoutReward()
                        }
                    }
                },
                onFailedToShow = { code, message ->
                    isShowing.set(false)
                    safeLogWarn("Failed to show rewarded ad (code=$code): $message")
                    preload()
                    scheduler.runOnMain { onRewardGranted() }
                }
            )
        }.onFailure { error ->
            isShowing.set(false)
            safeLogWarn("Unexpected error showing rewarded ad", error)
            preload()
            onRewardGranted()
        }
    }

    private fun failOpenPendingRequest() {
        val pending = clearPendingRequest() ?: return
        pending.onRewardGranted()
    }

    private fun clearPendingRequest(): PendingShowRequest? {
        val current = pendingRequest ?: return null
        pendingRequest = null
        current.timeoutRunnable?.let { scheduler.removeCallbacks(it) }
        current.retryRunnable?.let { scheduler.removeCallbacks(it) }
        current.timeoutRunnable = null
        current.retryRunnable = null
        _isLoadingAd.value = false
        return current
    }

    private fun scheduleBackgroundRetry() {
        if (rewardedAd != null || isLoading.get() || pendingRequest != null) return
        if (backgroundRetryAttempt >= BACKGROUND_RETRY_DELAYS_MS.size) return
        val delayMs = BACKGROUND_RETRY_DELAYS_MS[backgroundRetryAttempt]
        backgroundRetryAttempt += 1
        cancelBackgroundRetry()
        val runnable = Runnable {
            backgroundRetryRunnable = null
            preload()
        }
        backgroundRetryRunnable = runnable
        scheduler.postDelayed(delayMs, runnable)
    }

    private fun cancelBackgroundRetry() {
        backgroundRetryRunnable?.let { scheduler.removeCallbacks(it) }
        backgroundRetryRunnable = null
    }

    private fun activeHostActivity(): Activity? =
        currentActivityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

    private fun safeLogDebug(message: String) {
        runCatching { Log.d(TAG, message) }
    }

    private fun safeLogWarn(message: String, error: Throwable? = null) {
        runCatching {
            if (error != null) Log.w(TAG, message, error) else Log.w(TAG, message)
        }
    }

    internal companion object {
        private const val TAG = "AdMobRewardedAd"
        const val ON_DEMAND_LOAD_TIMEOUT_MS = 6_000L
        const val ON_DEMAND_RETRY_DELAY_MS = 600L
        const val MAX_ON_DEMAND_RETRIES = 1
        val BACKGROUND_RETRY_DELAYS_MS = longArrayOf(5_000L, 15_000L, 30_000L)
    }
}
