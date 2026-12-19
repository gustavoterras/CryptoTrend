package br.com.terras.app.cryptotrend.ads

import android.app.Activity
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdMobRewardedAdControllerTest {

    private class FakeScheduler : RewardedAdScheduler {
        private data class ScheduledTask(val delayMs: Long, val runnable: Runnable)

        private val tasks = mutableListOf<ScheduledTask>()

        override fun runOnMain(block: () -> Unit) {
            block()
        }

        override fun postDelayed(delayMs: Long, runnable: Runnable) {
            tasks.add(ScheduledTask(delayMs, runnable))
        }

        override fun removeCallbacks(runnable: Runnable) {
            tasks.removeAll { it.runnable === runnable }
        }

        fun runDelayedWith(delayMs: Long): Boolean {
            val match = tasks.firstOrNull { it.delayMs == delayMs } ?: return false
            tasks.remove(match)
            match.runnable.run()
            return true
        }

        fun hasPendingTask(delayMs: Long): Boolean = tasks.any { it.delayMs == delayMs }
    }

    private class FakeSdkAdapter : RewardedAdSdkAdapter {
        var initAutoSuccess: Boolean = true
        var loadCallCount: Int = 0
        var showCallCount: Int = 0
        var toastCount: Int = 0

        private var pendingInitCallback: ((Boolean) -> Unit)? = null
        private var pendingOnLoaded: ((LoadedRewardedAd) -> Unit)? = null
        private var pendingOnFailed: ((Int, String, String) -> Unit)? = null

        private var activeOnRewardEarned: (() -> Unit)? = null
        private var activeOnDismissed: (() -> Unit)? = null
        private var activeOnFailedToShow: ((Int, String) -> Unit)? = null

        override fun initialize(context: Context, onComplete: (Boolean) -> Unit) {
            if (initAutoSuccess) {
                onComplete(true)
            } else {
                pendingInitCallback = onComplete
            }
        }

        override fun loadAd(
            context: Context,
            adUnitId: String,
            onLoaded: (LoadedRewardedAd) -> Unit,
            onFailed: (code: Int, domain: String, message: String) -> Unit
        ) {
            loadCallCount += 1
            pendingOnLoaded = onLoaded
            pendingOnFailed = onFailed
        }

        override fun showAd(
            ad: LoadedRewardedAd,
            activity: Activity,
            onRewardEarned: () -> Unit,
            onDismissed: () -> Unit,
            onFailedToShow: (code: Int, message: String) -> Unit
        ) {
            showCallCount += 1
            activeOnRewardEarned = onRewardEarned
            activeOnDismissed = onDismissed
            activeOnFailedToShow = onFailedToShow
        }

        override fun showIncompleteToast(context: Context) {
            toastCount += 1
        }

        fun completeInit(success: Boolean) {
            val cb = pendingInitCallback
            pendingInitCallback = null
            cb?.invoke(success)
        }

        fun deliverLoadedAd(ad: LoadedRewardedAd = object : LoadedRewardedAd {}) {
            val cb = pendingOnLoaded
            pendingOnLoaded = null
            pendingOnFailed = null
            cb?.invoke(ad)
        }

        fun deliverLoadFailure(code: Int = 3, message: String = "No fill") {
            val cb = pendingOnFailed
            pendingOnLoaded = null
            pendingOnFailed = null
            cb?.invoke(code, "com.google.android.gms.ads", message)
        }

        fun finishAdWithReward() {
            activeOnRewardEarned?.invoke()
            val dismiss = activeOnDismissed
            activeOnRewardEarned = null
            activeOnDismissed = null
            activeOnFailedToShow = null
            dismiss?.invoke()
        }

        fun dismissAdEarly() {
            val dismiss = activeOnDismissed
            activeOnRewardEarned = null
            activeOnDismissed = null
            activeOnFailedToShow = null
            dismiss?.invoke()
        }
    }

    private fun createController(
        sdk: FakeSdkAdapter,
        scheduler: FakeScheduler,
        adUnitId: String = "ca-app-pub-3940256099942544/5224354917"
    ): Pair<AdMobRewardedAdController, Activity> {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        val activity = mockk<Activity>(relaxed = true)
        every { activity.isFinishing } returns false
        every { activity.isDestroyed } returns false

        val controller = AdMobRewardedAdController(
            context = context,
            adUnitIdProvider = { adUnitId },
            sdkAdapter = sdk,
            scheduler = scheduler,
            hostActivityPredicate = { true }
        )
        controller.attachActivity(activity)
        return controller to activity
    }

    @Test
    fun `when ad is not cached yet, showForAiAnalysis loads on demand and shows ad before granting reward`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        var unlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { unlocked += 1 })

        assertTrue(controller.isLoadingAd.value)
        assertEquals(1, sdk.loadCallCount)
        assertEquals(0, sdk.showCallCount)
        assertEquals(0, unlocked)

        // Duplicate tap while loading must be ignored
        controller.showForAiAnalysis(onRewardGranted = { unlocked += 1 })
        assertEquals(1, sdk.loadCallCount)

        // Ad finishes loading -> overlay hides and ad opens immediately
        sdk.deliverLoadedAd()
        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, sdk.showCallCount)
        assertEquals(0, unlocked)

        // User watches full ad and closes -> AI analysis unlocks and next ad preloads
        sdk.finishAdWithReward()
        assertEquals(1, unlocked)
        assertEquals(2, sdk.loadCallCount)
    }

    @Test
    fun `when ad is already preloading in background, tap attaches to in-flight load and shows ad when ready`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        controller.preload()
        assertEquals(1, sdk.loadCallCount)
        assertFalse(controller.isLoadingAd.value)

        var unlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { unlocked += 1 })

        assertTrue(controller.isLoadingAd.value)
        assertEquals(1, sdk.loadCallCount) // Reuses in-flight load instead of duplicating

        sdk.deliverLoadedAd()
        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, sdk.showCallCount)
        assertEquals(0, unlocked)

        sdk.finishAdWithReward()
        assertEquals(1, unlocked)
    }

    @Test
    fun `when user closes ad early without reward, shows toast and does not unlock AI`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        controller.preload()
        sdk.deliverLoadedAd()

        var unlocked = 0
        var dismissedWithoutReward = 0
        controller.showForAiAnalysis(
            onRewardGranted = { unlocked += 1 },
            onDismissWithoutReward = { dismissedWithoutReward += 1 }
        )

        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, sdk.showCallCount)

        sdk.dismissAdEarly()
        assertEquals(0, unlocked)
        assertEquals(1, dismissedWithoutReward)
        assertEquals(1, sdk.toastCount)
    }

    @Test
    fun `when on-demand load fails once, retries fast once and shows ad if retry succeeds`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        var unlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { unlocked += 1 })
        assertEquals(1, sdk.loadCallCount)

        // First attempt fails -> schedules fast retry
        sdk.deliverLoadFailure()
        assertTrue(controller.isLoadingAd.value)
        assertEquals(0, unlocked)
        assertTrue(scheduler.hasPendingTask(AdMobRewardedAdController.ON_DEMAND_RETRY_DELAY_MS))

        assertTrue(scheduler.runDelayedWith(AdMobRewardedAdController.ON_DEMAND_RETRY_DELAY_MS))
        assertEquals(2, sdk.loadCallCount)

        // Retry succeeds -> ad shows immediately
        sdk.deliverLoadedAd()
        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, sdk.showCallCount)
        sdk.finishAdWithReward()
        assertEquals(1, unlocked)
    }

    @Test
    fun `when on-demand load fails after retry, fails open so user is never stuck`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        var unlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { unlocked += 1 })

        sdk.deliverLoadFailure()
        assertTrue(scheduler.runDelayedWith(AdMobRewardedAdController.ON_DEMAND_RETRY_DELAY_MS))
        sdk.deliverLoadFailure()

        assertFalse(controller.isLoadingAd.value)
        assertEquals(0, sdk.showCallCount)
        assertEquals(1, unlocked)
        assertTrue(scheduler.hasPendingTask(AdMobRewardedAdController.BACKGROUND_RETRY_DELAYS_MS[0]))
    }

    @Test
    fun `when on-demand load times out, fails open and caches late-arriving ad for next click`() {
        val sdk = FakeSdkAdapter()
        val scheduler = FakeScheduler()
        val (controller, _) = createController(sdk, scheduler)

        var firstUnlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { firstUnlocked += 1 })
        assertTrue(controller.isLoadingAd.value)

        // Timeout fires
        assertTrue(scheduler.runDelayedWith(AdMobRewardedAdController.ON_DEMAND_LOAD_TIMEOUT_MS))
        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, firstUnlocked)

        // Late-arriving ad gets cached instead of showing unexpectedly
        sdk.deliverLoadedAd()
        assertEquals(0, sdk.showCallCount)

        // Next tap shows the cached ad instantly with zero loading overlay
        var secondUnlocked = 0
        controller.showForAiAnalysis(onRewardGranted = { secondUnlocked += 1 })
        assertFalse(controller.isLoadingAd.value)
        assertEquals(1, sdk.showCallCount)
        sdk.finishAdWithReward()
        assertEquals(1, secondUnlocked)
    }
}
