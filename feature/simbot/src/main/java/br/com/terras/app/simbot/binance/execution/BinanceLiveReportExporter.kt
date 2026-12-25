package br.com.terras.app.simbot.binance.execution

import br.com.terras.app.simbot.binance.vault.BinanceHealthStatus
import br.com.terras.app.simbot.binance.vault.BinanceVaultState
import br.com.terras.app.simbot.domain.SimCalibrationReport
import br.com.terras.app.simbot.domain.SimCalibrationReportBuilder
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import java.time.Instant
import java.util.Locale

/**
 * Pure, secret-free telemetry and calibration exporter for Binance Spot Live integration.
 * NEVER includes raw API keys, secrets, private keys, or listen keys.
 */
object BinanceLiveReportExporter {

    fun exportCsv(
        trades: List<SimulatedTrade>,
        terminalEventByTradeId: Map<Long, SimulatedTradeEvent> = emptyMap()
    ): String =
        SimCalibrationReportBuilder.exportCsv(trades, terminalEventByTradeId)

    fun exportJson(
        report: SimCalibrationReport,
        vaultState: BinanceVaultState,
        healthStatus: BinanceHealthStatus,
        snapshot: BinanceLiveAccountSnapshot?,
        allLiveTrades: List<SimulatedTrade>,
        exportedAtMillis: Long = System.currentTimeMillis(),
        terminalEventByTradeId: Map<Long, SimulatedTradeEvent> = emptyMap()
    ): String {
        val baseJson = SimCalibrationReportBuilder.exportJson(report, terminalEventByTradeId).trim()
        val relevantSymbols = BinanceAssetFilter.filterRelevantSymbols(vaultState.trackedCoins, allLiveTrades)
        val filteredOrders = BinanceAssetFilter.filterOrdersBySymbols(
            snapshot?.openOrders.orEmpty(),
            relevantSymbols
        )
        val filteredOcos = BinanceAssetFilter.filterOcoListsBySymbols(
            snapshot?.openOrderLists.orEmpty(),
            relevantSymbols
        )
        val activeTradesCount = allLiveTrades.count { it.status.isActive }
        val openPositionsCount = allLiveTrades.count { it.status.isPositionOpen }

        val healthTag = healthStatusCode(healthStatus)
        val healthDetail = healthStatusDetail(healthStatus)
        val trackedSymbolsJson = vaultState.trackedCoins
            .map { it.symbol.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(prefix = "[", postfix = "]") { "\"${escapeJson(it)}\"" }

        val openOrdersJson = filteredOrders.joinToString(prefix = "[", postfix = "]") { o ->
            "{\"symbol\":\"${escapeJson(o.symbol)}\",\"orderId\":${o.orderId}," +
                "\"clientOrderId\":\"${escapeJson(o.clientOrderId)}\"," +
                "\"side\":\"${escapeJson(o.side)}\",\"type\":\"${escapeJson(o.type)}\"," +
                "\"status\":\"${escapeJson(o.status)}\",\"price\":\"${escapeJson(o.price)}\"," +
                "\"origQty\":\"${escapeJson(o.origQty)}\",\"executedQty\":\"${escapeJson(o.executedQty)}\"}"
        }

        val integrationBlock = buildString {
            append("  \"integration\": {\n")
            append("    \"mode\": \"BINANCE_SPOT_LIVE\",\n")
            append("    \"exportedAt\": \"${formatIso(exportedAtMillis)}\",\n")
            append("    \"isConfigured\": ${vaultState.isConfigured},\n")
            append("    \"isLiveBotActive\": ${vaultState.isLiveBotActive},\n")
            append("    \"signatureType\": \"${vaultState.signatureType.name}\",\n")
            append("    \"keyFingerprintLast4\": \"${escapeJson(vaultState.keyFingerprint.takeLast(4))}\",\n")
            append("    \"withdrawalsDisabledConfirmed\": ${vaultState.withdrawalsDisabledConfirmed},\n")
            append("    \"profile\": \"${vaultState.profile.storageKey}\",\n")
            append("    \"quoteAsset\": \"${escapeJson(vaultState.quoteAsset)}\",\n")
            append("    \"maxAllocatedCapitalUsd\": ${fmt(vaultState.maxAllocatedCapitalUsd)},\n")
            append("    \"permissionsVerifiedAt\": ${nullableIso(vaultState.permissionsVerifiedAtMillis)},\n")
            append("    \"lastReconciledAt\": ${nullableIso(snapshot?.syncedAtMillis?.takeIf { it > 0L } ?: vaultState.lastReconciledAtMillis)},\n")
            append("    \"lastPauseReason\": ${nullableString(vaultState.lastPauseReason)},\n")
            append("    \"healthStatus\": \"$healthTag\",\n")
            append("    \"healthDetail\": ${nullableString(healthDetail)},\n")
            append("    \"freeUsdt\": ${fmt(snapshot?.freeUsdt ?: 0.0)},\n")
            append("    \"lockedUsdt\": ${fmt(snapshot?.lockedUsdt ?: 0.0)},\n")
            append("    \"freeQuote\": ${fmt(snapshot?.activeFreeQuote ?: 0.0)},\n")
            append("    \"lockedQuote\": ${fmt(snapshot?.activeLockedQuote ?: 0.0)},\n")
            append("    \"trackedCoins\": $trackedSymbolsJson,\n")
            append("    \"activeTradesCount\": $activeTradesCount,\n")
            append("    \"openPositionsCount\": $openPositionsCount,\n")
            append("    \"openExchangeOrdersCount\": ${filteredOrders.size},\n")
            append("    \"openOcoListsCount\": ${filteredOcos.size},\n")
            append("    \"openExchangeOrders\": $openOrdersJson\n")
            append("  },\n")
        }

        // Inject "integration" at the top of the existing SimCalibrationReport JSON object
        return if (baseJson.startsWith("{\n")) {
            "{\n$integrationBlock${baseJson.removePrefix("{\n")}\n"
        } else {
            "{\n$integrationBlock  \"report\": $baseJson\n}\n"
        }
    }

    fun healthStatusCode(status: BinanceHealthStatus): String = when (status) {
        BinanceHealthStatus.Disconnected -> "DISCONNECTED"
        is BinanceHealthStatus.Online -> "ONLINE"
        is BinanceHealthStatus.Reconnecting -> "RECONNECTING"
        is BinanceHealthStatus.RateLimited -> "RATE_LIMITED"
        is BinanceHealthStatus.Desynced -> "DESYNCED"
        is BinanceHealthStatus.KeyInvalid -> "KEY_INVALID"
        is BinanceHealthStatus.EmergencyCloseTriggered -> "EMERGENCY_CLOSE"
    }

    private fun healthStatusDetail(status: BinanceHealthStatus): String? = when (status) {
        BinanceHealthStatus.Disconnected -> null
        is BinanceHealthStatus.Online -> "usedWeight1m=${status.usedWeight1m}"
        is BinanceHealthStatus.Reconnecting -> "attempt=${status.attempt}"
        is BinanceHealthStatus.RateLimited -> "retryAfterSeconds=${status.retryAfterSeconds}"
        is BinanceHealthStatus.Desynced -> status.message
        is BinanceHealthStatus.KeyInvalid -> status.message
        is BinanceHealthStatus.EmergencyCloseTriggered -> "${status.symbol}: ${status.reason}"
    }

    private fun formatIso(millis: Long): String =
        if (millis > 0L) Instant.ofEpochMilli(millis).toString() else ""

    private fun nullableIso(millis: Long?): String =
        if (millis != null && millis > 0L) "\"${Instant.ofEpochMilli(millis)}\"" else "null"

    private fun nullableString(value: String?): String =
        if (value.isNullOrBlank()) "null" else "\"${escapeJson(value)}\""

    private fun escapeJson(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
    }

    private fun fmt(value: Double): String =
        String.format(Locale.US, "%.2f", value)
}
