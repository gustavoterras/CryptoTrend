package br.com.terras.app.simbot.domain

/**
 * Pure JVM deterministic candle-by-candle replay harness inspired by Freqtrade's backtesting.py:
 * 1. Conservative intra-bar price order: SL-side extreme is always evaluated BEFORE TP-side extreme.
 * 2. Exits are strictly processed BEFORE new entries on every candle.
 * 3. Same-candle reentry after an exit on the same coin is blocked (prevents double-fill inflation).
 */
data class SimReplayBar(
    val timestampMillis: Long,
    val coinId: String,
    val coinSymbol: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val signal: SimConfluenceSignalInput?
)

data class SimReplayResult(
    val finalAccount: SimBotAccount,
    val closedTrades: List<SimulatedTrade>,
    val activeTrades: List<SimulatedTrade>,
    val blockedSameCandleReentries: Int
)

object SimBotReplayHarness {

    fun replay(
        initialAccount: SimBotAccount,
        bars: List<SimReplayBar>,
        executionConfig: ExchangeExecutionConfig = ExchangeExecutionConfig.REALISTIC_CRYPTO_DEFAULT
    ): SimReplayResult {
        var account = initialAccount
        val activeTrades = mutableListOf<SimulatedTrade>()
        val closedTrades = mutableListOf<SimulatedTrade>()
        var nextId = 1L
        var blockedSameCandleReentries = 0

        val barsByTimestamp = bars.groupBy { it.timestampMillis }.toSortedMap()
        barsByTimestamp.forEach { (ts, tickBars) ->
            val exitedCoinsThisBar = mutableSetOf<String>()

            // Phase 1: Process exits & active order transitions strictly BEFORE any new entry
            tickBars.forEach { bar ->
                val coinTrades = activeTrades.filter { it.coinId == bar.coinId }.toList()
                coinTrades.forEach { initialTrade ->
                    var currentTrade = initialTrade
                    val orderedPrices = if (currentTrade.direction == SimTradeDirection.LONG) {
                        // Conservative SL-first ordering for LONG: low before high before close
                        listOf(bar.low, bar.high, bar.close)
                    } else {
                        // Conservative SL-first ordering for SHORT: high before low before close
                        listOf(bar.high, bar.low, bar.close)
                    }
                    for (price in orderedPrices) {
                        if (!currentTrade.status.isActive) break
                        val transition = SimBotEngine.onPriceTick(
                            account = account,
                            trade = currentTrade,
                            currentPrice = price,
                            nowMillis = ts,
                            signal = bar.signal?.copy(currentPriceUsd = price, timestampMillis = ts),
                            executionConfig = executionConfig
                        ) ?: continue
                        account = transition.updatedAccount
                        currentTrade = transition.updatedTrade
                        if (!currentTrade.status.isActive) {
                            activeTrades.removeAll { it.id == currentTrade.id }
                            if (currentTrade.status == SimTradeStatus.CLOSED) {
                                closedTrades.add(currentTrade)
                                exitedCoinsThisBar.add(bar.coinId)
                            }
                            break
                        } else {
                            val idx = activeTrades.indexOfFirst { it.id == currentTrade.id }
                            if (idx >= 0) activeTrades[idx] = currentTrade
                        }
                    }
                }
            }

            // Phase 2: Evaluate new entries (blocking reentry on any coin that exited on this same candle)
            tickBars.forEach { bar ->
                val sig = bar.signal ?: return@forEach
                if (bar.coinId in exitedCoinsThisBar) {
                    blockedSameCandleReentries += 1
                    return@forEach
                }
                val lastClosed = closedTrades.lastOrNull { it.coinId == bar.coinId }
                val evaluation = SimBotEngine.evaluateSetupWithReason(
                    signal = sig.copy(timestampMillis = ts),
                    profile = account.profile,
                    activeTrades = activeTrades,
                    lastClosedAtMillis = lastClosed?.closedAtMillis,
                    nowMillis = ts,
                    lastClosedWasStopLoss = lastClosed?.closeReason == SimTradeCloseReason.SL_FULL,
                    executionConfig = executionConfig
                )
                val chosen = evaluation.setup ?: return@forEach
                val armed = SimBotEngine.armTrade(
                    account = account,
                    signal = sig.copy(timestampMillis = ts),
                    setup = chosen,
                    nowMillis = ts,
                    executionConfig = executionConfig
                ) ?: return@forEach
                account = armed.updatedAccount
                val trade = armed.updatedTrade.copy(id = nextId++)
                activeTrades.add(trade)
            }
        }

        return SimReplayResult(
            finalAccount = account,
            closedTrades = closedTrades,
            activeTrades = activeTrades,
            blockedSameCandleReentries = blockedSameCandleReentries
        )
    }
}
