package br.com.terras.app.common.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decoupled contract for showing rewarded ads before unlocking AI analysis features.
 * Keeps feature modules independent from the Google Mobile Ads SDK.
 */
interface RewardedAdController {
    /**
     * Emits `true` while an ad is actively being loaded on demand after a user tap
     * so the UI can show a brief loading indicator and prevent duplicate taps.
     */
    val isLoadingAd: StateFlow<Boolean>

    /**
     * Warms up a rewarded ad in the background if one is not already cached or loading.
     */
    fun preload() = Unit

    /**
     * Shows a rewarded video ad before executing [onRewardGranted].
     *
     * Implementations should:
     * - Present a cached ad immediately when available, or wait briefly for an on-demand load.
     * - Invoke [onRewardGranted] after the user earns the reward and closes the ad.
     * - Invoke [onDismissWithoutReward] if the user dismisses the ad early without earning the reward.
     * - Fail open (invoke [onRewardGranted]) if no ad inventory is available after trying so users are never stuck.
     */
    fun showForAiAnalysis(
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit = {}
    )
}

/**
 * Default no-op controller used in previews, unit tests, and non-ad contexts.
 */
object NoOpRewardedAdController : RewardedAdController {
    private val _isLoadingAd = MutableStateFlow(false)
    override val isLoadingAd: StateFlow<Boolean> = _isLoadingAd.asStateFlow()

    override fun showForAiAnalysis(
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit
    ) {
        onRewardGranted()
    }
}
