package br.com.terras.app.common.ads

/**
 * Decoupled contract for showing rewarded ads before unlocking AI analysis features.
 * Keeps feature modules independent from the Google Mobile Ads SDK.
 */
interface RewardedAdController {
    /**
     * Shows a rewarded video ad before executing [onRewardGranted].
     *
     * Implementations should:
     * - Invoke [onRewardGranted] after the user earns the reward and closes the ad.
     * - Invoke [onDismissWithoutReward] if the user dismisses the ad early without earning the reward.
     * - Fail open (invoke [onRewardGranted]) if no ad inventory is available so users are never stuck.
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
    override fun showForAiAnalysis(
        onRewardGranted: () -> Unit,
        onDismissWithoutReward: () -> Unit
    ) {
        onRewardGranted()
    }
}
