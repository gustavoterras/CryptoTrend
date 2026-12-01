package br.com.terras.app.portfolio.domain

import br.com.terras.app.common.ai.AiMarkdownAction
import br.com.terras.app.common.ai.AiMarkdownParser
import br.com.terras.app.common.ai.AiPortfolioAnalysisReport
import br.com.terras.app.common.ai.AiPortfolioHealth
import br.com.terras.app.portfolio.domain.model.PortfolioHoldingVO
import java.util.Locale
import kotlin.math.roundToInt

data class PortfolioDisplayScores(
    val healthScore: Int,
    val diversificationScore: Int,
    val riskScore: Int
)

data class SimulatedAssetAllocation(
    val coinId: String?,
    val symbol: String,
    val name: String,
    val imageUrl: String,
    val currentPercent: Double,
    val projectedPercent: Double
) {
    val deltaPercent: Double
        get() = projectedPercent - currentPercent
}

data class RebalanceSimulationResult(
    val currentDiversificationScore: Int,
    val projectedDiversificationScore: Int,
    val assets: List<SimulatedAssetAllocation>
) {
    val scoreDelta: Int
        get() = projectedDiversificationScore - currentDiversificationScore
}

/**
 * Pure-Kotlin quantitative metrics and What-If rebalance simulator for Portfolio AI analyses.
 * - Computes exact HHI diversification & top-holding concentration sent to Gemini.
 * - Resolves display scores (using AI-reported Markdown frontmatter scores or HHI fallbacks).
 * - Extracts interactive `app://simulate/{SYMBOL}/{PCT}` targets directly from Markdown.
 */
object PortfolioAiInsightsEnricher {

    fun topHoldingConcentrationPercent(holdings: List<PortfolioHoldingVO>): Double =
        holdings.maxOfOrNull { it.allocationPercentage } ?: 0.0

    fun computeDiversificationIndex(allocationsPercent: List<Double>): Int {
        val positive = allocationsPercent.filter { it > 0.0 }
        if (positive.isEmpty()) return 0
        val total = positive.sum()
        if (total <= 0.0) return 0
        val hhi = positive.sumOf { p ->
            val share = p / total
            share * share
        }
        val raw = (1.0 - hhi) * 100.0
        val adjusted = when {
            positive.size <= 1 -> 15.0
            positive.size == 2 -> raw + 6.0
            else -> raw + 10.0
        }
        return adjusted.roundToInt().coerceIn(10, 98)
    }

    fun computeDiversificationIndexFromHoldings(holdings: List<PortfolioHoldingVO>): Int =
        computeDiversificationIndex(holdings.map { it.allocationPercentage })

    fun resolveDisplayScores(
        report: AiPortfolioAnalysisReport,
        holdings: List<PortfolioHoldingVO>
    ): PortfolioDisplayScores {
        val computedDiv = computeDiversificationIndexFromHoldings(holdings)
        val topConcentration = topHoldingConcentrationPercent(holdings)
        val diversification = report.diversificationScore ?: computedDiv
        val risk = report.riskScore ?: computeFallbackRiskScore(
            healthRating = report.healthRating,
            topConcentration = topConcentration,
            assetCount = holdings.size
        )
        val health = report.healthScore ?: computeFallbackHealthScore(
            healthRating = report.healthRating,
            diversificationScore = diversification,
            riskScore = risk
        )
        return PortfolioDisplayScores(
            healthScore = health,
            diversificationScore = diversification,
            riskScore = risk
        )
    }

    /**
     * Collects simulation actions directly from the AI Markdown (`app://simulate/BTC/55`).
     * When the Markdown does not include any simulation link yet and concentration is >= 60%,
     * provides a single quantitative rebalance target so the Simulator tab stays immediately useful.
     */
    fun extractSimulationTargets(
        markdown: String,
        holdings: List<PortfolioHoldingVO>,
        isPortuguese: Boolean
    ): List<AiMarkdownAction.SimulateRebalance> {
        val fromMarkdown = AiMarkdownParser.extractSimulationActions(markdown)
        if (fromMarkdown.isNotEmpty()) return fromMarkdown

        val topHolding = holdings.maxByOrNull { it.allocationPercentage } ?: return emptyList()
        if (topHolding.allocationPercentage < 60.0) return emptyList()
        val suggestedPct = if (topHolding.allocationPercentage >= 85.0) 60.0 else 50.0
        val label = if (isPortuguese) {
            "Reduzir ${topHolding.symbol.uppercase(Locale.US)} para ${suggestedPct.toInt()}%"
        } else {
            "Cap ${topHolding.symbol.uppercase(Locale.US)} at ${suggestedPct.toInt()}%"
        }
        return listOf(
            AiMarkdownAction.SimulateRebalance(
                symbol = topHolding.symbol.uppercase(Locale.US),
                targetPercent = suggestedPct,
                label = label
            )
        )
    }

    fun simulateRebalance(
        holdings: List<PortfolioHoldingVO>,
        activeTargets: List<AiMarkdownAction.SimulateRebalance>,
        newAssetReserveLabel: String
    ): RebalanceSimulationResult {
        val currentMap = linkedMapOf<String, SimulatedAssetAllocation>()
        holdings.sortedByDescending { it.allocationPercentage }.forEach { h ->
            val key = h.symbol.trim().uppercase(Locale.US)
            currentMap[key] = SimulatedAssetAllocation(
                coinId = h.coinId,
                symbol = key,
                name = h.name,
                imageUrl = h.imageUrl,
                currentPercent = h.allocationPercentage.coerceAtLeast(0.0),
                projectedPercent = h.allocationPercentage.coerceAtLeast(0.0)
            )
        }

        val currentScore = computeDiversificationIndex(currentMap.values.map { it.currentPercent })
        if (currentMap.isEmpty() || activeTargets.isEmpty()) {
            return RebalanceSimulationResult(
                currentDiversificationScore = currentScore,
                projectedDiversificationScore = currentScore,
                assets = currentMap.values.toList()
            )
        }

        val projected = currentMap.mapValues { it.value.currentPercent }.toMutableMap()
        val lockedKeys = mutableSetOf<String>()

        activeTargets.forEach { target ->
            val cleanTarget = target.targetPercent.coerceIn(0.0, 100.0)
            val sym = target.symbol.trim().uppercase(Locale.US)
            if (sym == "NEW" || sym == "RESERVE" || sym == "RESERVA") {
                currentMap["NEW"] = SimulatedAssetAllocation(
                    coinId = null,
                    symbol = "NEW",
                    name = newAssetReserveLabel,
                    imageUrl = "",
                    currentPercent = 0.0,
                    projectedPercent = cleanTarget
                )
                projected["NEW"] = cleanTarget
                lockedKeys.add("NEW")
            } else if (sym.isNotEmpty()) {
                if (!projected.containsKey(sym)) {
                    currentMap[sym] = SimulatedAssetAllocation(
                        coinId = null,
                        symbol = sym,
                        name = sym,
                        imageUrl = "",
                        currentPercent = 0.0,
                        projectedPercent = cleanTarget
                    )
                }
                projected[sym] = cleanTarget
                lockedKeys.add(sym)
            }
        }

        val lockedSum = lockedKeys.sumOf { projected[it] ?: 0.0 }
        val unlockedKeys = projected.keys.filterNot { it in lockedKeys }

        if (lockedKeys.isNotEmpty()) {
            when {
                lockedSum >= 100.0 -> {
                    val scale = 100.0 / lockedSum
                    lockedKeys.forEach { k -> projected[k] = (projected[k] ?: 0.0) * scale }
                    unlockedKeys.forEach { k -> projected[k] = 0.0 }
                }
                unlockedKeys.isNotEmpty() -> {
                    val remaining = (100.0 - lockedSum).coerceAtLeast(0.0)
                    val currentUnlockedSum = unlockedKeys.sumOf { projected[it] ?: 0.0 }
                    if (currentUnlockedSum > 0.0) {
                        unlockedKeys.forEach { k ->
                            projected[k] = ((projected[k] ?: 0.0) / currentUnlockedSum) * remaining
                        }
                    } else {
                        val equalShare = remaining / unlockedKeys.size
                        unlockedKeys.forEach { k -> projected[k] = equalShare }
                    }
                }
                else -> {
                    val remainder = (100.0 - lockedSum).coerceAtLeast(0.0)
                    if (remainder >= 1.0) {
                        currentMap["NEW"] = SimulatedAssetAllocation(
                            coinId = null,
                            symbol = "NEW",
                            name = newAssetReserveLabel,
                            imageUrl = "",
                            currentPercent = 0.0,
                            projectedPercent = remainder
                        )
                        projected["NEW"] = remainder
                    }
                }
            }
        }

        val finalAssets = currentMap.entries.map { (key, item) ->
            item.copy(projectedPercent = (projected[key] ?: 0.0).coerceIn(0.0, 100.0))
        }.sortedByDescending { maxOf(it.currentPercent, it.projectedPercent) }

        val projectedScore = computeDiversificationIndex(finalAssets.map { it.projectedPercent })
        return RebalanceSimulationResult(
            currentDiversificationScore = currentScore,
            projectedDiversificationScore = projectedScore,
            assets = finalAssets
        )
    }

    private fun computeFallbackRiskScore(
        healthRating: AiPortfolioHealth,
        topConcentration: Double,
        assetCount: Int
    ): Int {
        val base = when (healthRating) {
            AiPortfolioHealth.STRONG -> 84
            AiPortfolioHealth.BALANCED -> 70
            AiPortfolioHealth.CONCENTRATED -> 46
            AiPortfolioHealth.HIGH_RISK -> 28
        }
        val concentrationPenalty = when {
            topConcentration >= 80.0 -> -12
            topConcentration >= 60.0 -> -6
            topConcentration <= 40.0 && assetCount >= 3 -> +6
            else -> 0
        }
        return (base + concentrationPenalty).coerceIn(15, 95)
    }

    private fun computeFallbackHealthScore(
        healthRating: AiPortfolioHealth,
        diversificationScore: Int,
        riskScore: Int
    ): Int {
        val ratingAnchor = when (healthRating) {
            AiPortfolioHealth.STRONG -> 88
            AiPortfolioHealth.BALANCED -> 74
            AiPortfolioHealth.CONCENTRATED -> 52
            AiPortfolioHealth.HIGH_RISK -> 34
        }
        return ((ratingAnchor * 0.5) + (diversificationScore * 0.25) + (riskScore * 0.25))
            .roundToInt()
            .coerceIn(15, 98)
    }
}
