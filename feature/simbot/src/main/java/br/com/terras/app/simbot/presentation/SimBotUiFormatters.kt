package br.com.terras.app.simbot.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatMoney
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimLedgerEntryType
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeStatus
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

internal fun formatUsd(amount: Double): String {
    if (!amount.isFinite()) return "$0.00"
    return amount.formatMoney(Locale.US)
}

internal fun formatSignedUsd(amount: Double): String {
    if (!amount.isFinite() || abs(amount) < 0.005) return "$0.00"
    val prefix = if (amount > 0.0) "+" else "-"
    return "$prefix${abs(amount).formatMoney(Locale.US)}"
}

internal fun formatSimPrice(price: Double): String {
    if (!price.isFinite() || price <= 0.0) return "$0.00"
    return price.formatLivePrice(Locale.US)
}

internal fun formatSimQty(qty: Double): String {
    if (!qty.isFinite() || qty <= 0.0) return "0"
    return qty.formatCryptoQuantity(Locale.US)
}

internal fun formatPct(pct: Double, signed: Boolean = false): String {
    if (!pct.isFinite()) return "0.00%"
    val formatted = String.format(Locale.US, "%.2f%%", abs(pct))
    return when {
        !signed -> String.format(Locale.US, "%.2f%%", pct)
        pct > 0.004 -> "+$formatted"
        pct < -0.004 -> "-$formatted"
        else -> "0.00%"
    }
}

internal fun parseEquityInput(raw: String): Double? {
    val cleaned = raw
        .replace("$", "")
        .replace(" ", "")
        .replace("US", "", ignoreCase = true)
        .trim()
    if (cleaned.isEmpty()) return null
    val normalized = when {
        cleaned.contains(",") && cleaned.contains(".") -> {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        }
        cleaned.contains(",") -> cleaned.replace(",", ".")
        else -> cleaned
    }
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
}

internal fun formatEquityForInput(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        isGroupingUsed = false
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }
    return nf.format(amount)
}

@Composable
internal fun SimBotRiskProfile.displayLabel(): String = when (this) {
    SimBotRiskProfile.CONSERVATIVE -> stringResource(R.string.simbot_profile_conservative)
    SimBotRiskProfile.MODERATE -> stringResource(R.string.simbot_profile_moderate)
    SimBotRiskProfile.ADVANCED -> stringResource(R.string.simbot_profile_advanced)
}

@Composable
internal fun SimBotRiskProfile.subtitleLabel(): String = when (this) {
    SimBotRiskProfile.CONSERVATIVE -> stringResource(R.string.simbot_profile_conservative_sub)
    SimBotRiskProfile.MODERATE -> stringResource(R.string.simbot_profile_moderate_sub)
    SimBotRiskProfile.ADVANCED -> stringResource(R.string.simbot_profile_advanced_sub)
}

@Composable
internal fun SimTradeStatus.displayBadge(): String = when (this) {
    SimTradeStatus.ARMED -> stringResource(R.string.simbot_trade_status_armed)
    SimTradeStatus.OPEN,
    SimTradeStatus.PARTIAL_TP1 -> stringResource(R.string.simbot_trade_status_open)
    SimTradeStatus.CLOSED,
    SimTradeStatus.CANCELLED,
    SimTradeStatus.EXPIRED -> stringResource(R.string.simbot_trade_status_closed)
}

internal fun SimLedgerEntryType.shortLabel(): String = when (this) {
    SimLedgerEntryType.OPEN_LONG -> "EXECUTED LONG"
    SimLedgerEntryType.PARTIAL_CLOSE_TP1_LONG -> "TP1 LONG"
    SimLedgerEntryType.CLOSE_LONG -> "CLOSE LONG"
    SimLedgerEntryType.OPEN_SHORT -> "EXECUTED SHORT"
    SimLedgerEntryType.PARTIAL_CLOSE_TP1_SHORT -> "TP1 SHORT"
    SimLedgerEntryType.CLOSE_SHORT -> "CLOSE SHORT"
    SimLedgerEntryType.RESET_ACCOUNT -> "RESET"
}

internal fun SimTradeCloseReason.shortLabel(): String = when (this) {
    SimTradeCloseReason.TP2 -> "TP2"
    SimTradeCloseReason.TP1_TRAILING -> "TP1 + TRAIL"
    SimTradeCloseReason.TP1_BE -> "TP1 + BE"
    SimTradeCloseReason.DEFENSIVE_BE -> "DEF BE"
    SimTradeCloseReason.TP1_SL -> "TP1 + SL"
    SimTradeCloseReason.SL_FULL -> "SL"
    SimTradeCloseReason.MANUAL -> "MANUAL"
    SimTradeCloseReason.EMERGENCY_CLOSE -> "EMERG"
    SimTradeCloseReason.EXPIRED -> "EXPIRED"
    SimTradeCloseReason.SIGNAL_INVALIDATED -> "INVALID"
    SimTradeCloseReason.REPLACED -> "RENEWED"
    SimTradeCloseReason.NONE -> "-"
}
