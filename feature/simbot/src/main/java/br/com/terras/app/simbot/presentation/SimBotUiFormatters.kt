package br.com.terras.app.simbot.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import br.com.terras.app.common.formatCryptoQuantity
import br.com.terras.app.common.formatLivePrice
import br.com.terras.app.common.formatMoney
import br.com.terras.app.common.localeForVsCurrency
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.simbot.domain.SimBotRiskProfile
import br.com.terras.app.simbot.domain.SimLedgerEntryType
import br.com.terras.app.simbot.domain.SimTradeCloseReason
import br.com.terras.app.simbot.domain.SimTradeStatus
import br.com.terras.app.simbot.domain.SimulatedTrade
import br.com.terras.app.simbot.domain.SimulatedTradeEvent
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Display-only currency conversion context for SimBot UI screens.
 * Internal accounting, Room storage, engine math, and CSV/JSON exports ALWAYS remain in USD.
 * If a non-USD currency is selected without a valid FX rate yet, safely falls back to USD
 * so a raw USD amount is never mislabeled with another currency symbol.
 */
data class SimDisplayCurrency(
    val vsCurrency: String = "usd",
    val usdToBrlRate: Double? = null
) {
    private val cleanTarget: String
        get() = vsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }

    val effectiveRate: Double
        get() {
            val validRate = usdToBrlRate?.takeIf { it.isFinite() && it > 0.0 }
            return if (cleanTarget == "brl" && validRate != null) validRate else 1.0
        }

    val effectiveVsCurrency: String
        get() = if (cleanTarget == "brl" && usdToBrlRate?.let { it.isFinite() && it > 0.0 } == true) {
            "brl"
        } else {
            "usd"
        }

    val effectiveLocale: Locale
        get() = localeForVsCurrency(effectiveVsCurrency)

    val symbol: String
        get() = if (effectiveVsCurrency == "brl") "R$" else "$"

    val code: String
        get() = effectiveVsCurrency.uppercase(Locale.US)

    fun convertFromUsd(amountUsd: Double): Double =
        if (!amountUsd.isFinite()) 0.0 else amountUsd * effectiveRate

    fun convertToUsd(amountInDisplayCurrency: Double): Double =
        if (!amountInDisplayCurrency.isFinite() || effectiveRate <= 0.0) 0.0 else amountInDisplayCurrency / effectiveRate

    companion object {
        val USD = SimDisplayCurrency(vsCurrency = "usd", usdToBrlRate = 1.0)
    }
}

internal fun formatUsd(
    amount: Double,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
): String {
    val locale = displayCurrency.effectiveLocale
    if (!amount.isFinite()) return 0.0.formatMoney(locale)
    return displayCurrency.convertFromUsd(amount).formatMoney(locale)
}

internal fun formatSignedUsd(
    amount: Double,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
): String {
    val converted = displayCurrency.convertFromUsd(amount)
    val locale = displayCurrency.effectiveLocale
    if (!converted.isFinite() || abs(converted) < 0.005) return 0.0.formatMoney(locale)
    val prefix = if (converted > 0.0) "+" else "-"
    return "$prefix${abs(converted).formatMoney(locale)}"
}

internal fun formatSimPrice(
    price: Double,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
): String {
    val locale = displayCurrency.effectiveLocale
    if (!price.isFinite() || price <= 0.0) return 0.0.formatMoney(locale)
    return displayCurrency.convertFromUsd(price).formatLivePrice(locale)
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
        .replace("R$", "", ignoreCase = true)
        .replace("$", "")
        .replace(" ", "")
        .replace("US", "", ignoreCase = true)
        .replace("BRL", "", ignoreCase = true)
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

internal fun formatEquityForInput(
    amount: Double,
    displayCurrency: SimDisplayCurrency = SimDisplayCurrency.USD
): String {
    val converted = displayCurrency.convertFromUsd(amount)
    val nf = NumberFormat.getNumberInstance(displayCurrency.effectiveLocale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }
    return nf.format(converted)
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
    SimTradeCloseReason.PRE_TP1_PROFIT_LOCK -> "PROFIT LOCK"
    SimTradeCloseReason.TP1_SL -> "TP1 + SL"
    SimTradeCloseReason.SL_FULL -> "SL"
    SimTradeCloseReason.TIME_STOP -> "TIME STOP"
    SimTradeCloseReason.MANUAL -> "MANUAL"
    SimTradeCloseReason.EMERGENCY_CLOSE -> "EMERG"
    SimTradeCloseReason.EXPIRED -> "EXPIRED"
    SimTradeCloseReason.SIGNAL_INVALIDATED -> "INVALID"
    SimTradeCloseReason.REPLACED -> "RENEWED"
    SimTradeCloseReason.PREEMPTED -> "PREEMPTED"
    SimTradeCloseReason.NONE -> "-"
}

@Composable
internal fun formatTerminalEventPriceSummary(
    trade: SimulatedTrade,
    terminalEvent: SimulatedTradeEvent?,
    displayCurrency: SimDisplayCurrency
): String? {
    val isNonFilledTerminal = trade.status == SimTradeStatus.CANCELLED || trade.status == SimTradeStatus.EXPIRED
    if (!isNonFilledTerminal) return null
    val eventMomentPrice = (trade.closePrice ?: terminalEvent?.price)?.takeIf { it.isFinite() && it > 0.0 }
        ?: return null
    val diffSuffix = if (trade.avgEntryPrice.isFinite() && trade.avgEntryPrice > 0.0) {
        val diffPct = ((eventMomentPrice - trade.avgEntryPrice) / trade.avgEntryPrice) * 100.0
        val sign = if (diffPct >= 0.0) "+" else ""
        " ($sign${String.format(Locale.US, "%.2f", diffPct)}%)"
    } else {
        ""
    }
    val formatted = "${formatSimPrice(eventMomentPrice, displayCurrency)}$diffSuffix"
    return when {
        trade.status == SimTradeStatus.EXPIRED || trade.closeReason == SimTradeCloseReason.EXPIRED ->
            stringResource(R.string.simbot_order_price_at_expiry, formatted)
        trade.closeReason == SimTradeCloseReason.REPLACED ->
            stringResource(R.string.simbot_order_price_at_renewal, formatted)
        trade.closeReason == SimTradeCloseReason.PREEMPTED ->
            stringResource(R.string.simbot_order_price_at_preemption, formatted)
        trade.closeReason == SimTradeCloseReason.SIGNAL_INVALIDATED ->
            stringResource(R.string.simbot_order_price_at_invalidation, formatted)
        else ->
            stringResource(R.string.simbot_order_price_at_cancel, formatted)
    }
}
