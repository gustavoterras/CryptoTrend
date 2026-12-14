package br.com.terras.app.coins.detail.domain

import br.com.terras.app.coins.detail.domain.model.CoinDetailVO
import br.com.terras.app.coins.detail.domain.model.OrderBookSnapshotVO
import br.com.terras.app.common.ai.AiChartAnalysisReport
import br.com.terras.app.common.onchain.OrderBookWhaleWalls
import br.com.terras.app.common.onchain.WhaleAnalysisSnapshot
import br.com.terras.app.common.onchain.WhaleFlowCalculator
import br.com.terras.app.onchain.model.KnownWhaleRegistry
import java.util.Locale

enum class ChartMacroEnrichmentPhase {
    IDLE,
    FETCHING_DATA,
    GENERATING
}

data class ChartMacroEnrichmentUiState(
    val phase: ChartMacroEnrichmentPhase = ChartMacroEnrichmentPhase.IDLE,
    val isPromptDismissed: Boolean = false,
    val errorMessage: String? = null
) {
    val isBusy: Boolean
        get() = phase != ChartMacroEnrichmentPhase.IDLE
}

internal object ChartMacroContextBuilder {

    private const val MAX_PREVIOUS_MARKDOWN_CHARS = 1_500
    private const val MAX_WHALE_MOVES = 5
    private const val MAX_WATCHLIST_WALLETS = 5
    private const val MAX_NEWS_HEADLINES = 5

    fun buildEnrichedOrderBookSummary(
        snapshot: OrderBookSnapshotVO?,
        walls: OrderBookWhaleWalls?
    ): String? {
        if (snapshot == null && walls == null) return null
        return buildString {
            snapshot?.let { ob ->
                val bestBid = ob.bids.firstOrNull()?.priceFormatted ?: "-"
                val bestAsk = ob.asks.firstOrNull()?.priceFormatted ?: "-"
                append("pair=${ob.pairSymbol}, spread=${ob.spreadAbsoluteFormatted} (${ob.spreadPercentageFormatted}), bestBid=$bestBid, bestAsk=$bestAsk")
            }
            walls?.let { w ->
                if (isNotEmpty()) append(" | ")
                append("bidDominance=${w.bidDominancePercent}%, askDominance=${w.askDominancePercent}%, ")
                append("totalBidDepth=${WhaleFlowCalculator.formatCompactCurrency(w.totalBidDepthUsd, vsCurrency = w.vsCurrency)}, ")
                append("totalAskDepth=${WhaleFlowCalculator.formatCompactCurrency(w.totalAskDepthUsd, vsCurrency = w.vsCurrency)}")
            }
        }.ifBlank { null }
    }

    fun buildMacroContextSummary(
        previousReport: AiChartAnalysisReport,
        coin: CoinDetailVO,
        whaleSnapshot: WhaleAnalysisSnapshot?,
        orderBookWalls: OrderBookWhaleWalls?,
        recentNewsHeadlines: List<String>,
        isPortuguese: Boolean
    ): String = buildString {
        appendLine(
            if (isPortuguese) "=== ANÁLISE GRÁFICA ANTERIOR (BASE A UNIFICAR) ==="
            else "=== PRIOR TECHNICAL CHART ANALYSIS (BASE TO UNIFY) ==="
        )
        appendLine("Headline: ${previousReport.headline}")
        appendLine("Bias: ${previousReport.trendBias.name}")
        appendLine(previousReport.markdown.take(MAX_PREVIOUS_MARKDOWN_CHARS))

        appendLine()
        appendLine(
            if (isPortuguese) "=== FLUXO ON-CHAIN E BALEIAS ==="
            else "=== ON-CHAIN WHALE & EXCHANGE FLOW ==="
        )
        if (whaleSnapshot != null && whaleSnapshot.supportedNetworks.isNotEmpty()) {
            val flow = WhaleFlowCalculator.computeSummary(whaleSnapshot.allTransactions)
            val fxRate = whaleSnapshot.usdToLocalRate
            val vsCurrency = whaleSnapshot.vsCurrency
            val networks = whaleSnapshot.supportedNetworks.joinToString(", ") { it.displayName }
            appendLine("Networks: $networks | Transfers=${whaleSnapshot.allTransactions.size}")
            appendLine(
                "Exchange Outflow=${WhaleFlowCalculator.formatCompactCurrency(flow.outflowUsd, fxRate, vsCurrency)} (${flow.outflowCount} txs) | " +
                    "Exchange Inflow=${WhaleFlowCalculator.formatCompactCurrency(flow.inflowUsd, fxRate, vsCurrency)} (${flow.inflowCount} txs) | " +
                    "Net Flow=${WhaleFlowCalculator.formatCompactCurrency(flow.netFlowUsd, fxRate, vsCurrency)} (${flow.sentiment.name}) | " +
                    "Whale-to-Whale=${WhaleFlowCalculator.formatCompactCurrency(flow.whaleToWhaleUsd, fxRate, vsCurrency)} (${flow.whaleToWhaleCount} txs)"
            )
            if (whaleSnapshot.allTransactions.isNotEmpty()) {
                appendLine(if (isPortuguese) "Principais movimentações:" else "Top transfers:")
                whaleSnapshot.allTransactions.take(MAX_WHALE_MOVES).forEach { tx ->
                    val from = KnownWhaleRegistry.displayAddressOrLabel(tx.fromAddress, tx.fromLabel)
                    val to = KnownWhaleRegistry.displayAddressOrLabel(tx.toAddress, tx.toLabel)
                    appendLine(
                        "- [${tx.network.displayName}] ${tx.direction.name}: " +
                            "${WhaleFlowCalculator.formatCompactCurrency(tx.amountUsd, fxRate, vsCurrency)} " +
                            "(${String.format(Locale.US, "%.2f", tx.quantity)} ${tx.coinSymbol}) $from -> $to"
                    )
                }
            }
            if (whaleSnapshot.watchlistItems.isNotEmpty()) {
                appendLine(if (isPortuguese) "Carteiras monitoradas:" else "Tracked wallets:")
                whaleSnapshot.watchlistItems.take(MAX_WATCHLIST_WALLETS).forEach { w ->
                    val bal = w.assetBalanceUsd?.let {
                        WhaleFlowCalculator.formatCompactCurrency(it, fxRate, vsCurrency)
                    } ?: "N/A"
                    appendLine("- ${w.label} (${w.category.name}, ${w.network.displayName}): balance=$bal")
                }
            }
        } else {
            appendLine(
                if (isPortuguese) "Rastreamento público on-chain indisponível para esta rede."
                else "Public on-chain whale tracking unavailable for this network."
            )
        }

        appendLine()
        appendLine(
            if (isPortuguese) "=== LIVRO DE ORDENS E PAREDES DE LIQUIDEZ ==="
            else "=== ORDER BOOK DEPTH & WHALE WALLS ==="
        )
        if (orderBookWalls != null) {
            val wallCurrency = orderBookWalls.vsCurrency
            appendLine(
                "Pair=${orderBookWalls.pairSymbol} | Bid=${orderBookWalls.bidDominancePercent}% " +
                    "(${WhaleFlowCalculator.formatCompactCurrency(orderBookWalls.totalBidDepthUsd, vsCurrency = wallCurrency)}) vs " +
                    "Ask=${orderBookWalls.askDominancePercent}% " +
                    "(${WhaleFlowCalculator.formatCompactCurrency(orderBookWalls.totalAskDepthUsd, vsCurrency = wallCurrency)})"
            )
            if (orderBookWalls.bidWalls.isNotEmpty()) {
                val bidsStr = orderBookWalls.bidWalls.take(3).joinToString("; ") { w ->
                    "${w.priceFormatted} (${WhaleFlowCalculator.formatCompactCurrency(w.notionalUsd, vsCurrency = wallCurrency)}, ${String.format(Locale.US, "%.2f", w.distancePercentFromSpot)}%, ${String.format(Locale.US, "%.1f", w.medianMultiple)}x)"
                }
                appendLine("Bid Walls (Supports): $bidsStr")
            }
            if (orderBookWalls.askWalls.isNotEmpty()) {
                val asksStr = orderBookWalls.askWalls.take(3).joinToString("; ") { w ->
                    "${w.priceFormatted} (${WhaleFlowCalculator.formatCompactCurrency(w.notionalUsd, vsCurrency = wallCurrency)}, +${String.format(Locale.US, "%.2f", w.distancePercentFromSpot)}%, ${String.format(Locale.US, "%.1f", w.medianMultiple)}x)"
                }
                appendLine("Ask Walls (Resistances): $asksStr")
            }
        } else {
            appendLine(
                if (isPortuguese) "Livro de ordens Coinbase indisponível para este par."
                else "Coinbase order book unavailable for this pair."
            )
        }

        appendLine()
        appendLine(
            if (isPortuguese) "=== SENTIMENTO, FUNDAMENTOS E NOTÍCIAS ==="
            else "=== SENTIMENT, FUNDAMENTALS & NEWS ==="
        )
        coin.sentiment?.let { s ->
            appendLine(
                "Community Sentiment: Bullish=${String.format(Locale.US, "%.1f", s.upPercentage)}% | " +
                    "Bearish=${String.format(Locale.US, "%.1f", s.downPercentage)}%"
            )
        }
        if (coin.marketCapRank.isNotBlank()) {
            appendLine("Market Cap Rank: #${coin.marketCapRank}")
        }
        val keyFundamentals = coin.marketDataList
            .filter { (key, value) ->
                value.isNotBlank() && key in setOf(
                    "Market Cap",
                    "Fully Diluted Valuation",
                    "Circulating Supply",
                    "All-Time High",
                    "All-Time Low"
                )
            }
        if (keyFundamentals.isNotEmpty()) {
            appendLine(keyFundamentals.joinToString(" | ") { (k, v) -> "$k=$v" })
        }
        if (recentNewsHeadlines.isNotEmpty()) {
            appendLine(if (isPortuguese) "Manchetes recentes:" else "Recent headlines:")
            recentNewsHeadlines.take(MAX_NEWS_HEADLINES).forEach { title ->
                appendLine("- $title")
            }
        }
    }.trim()
}
