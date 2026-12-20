package br.com.terras.app.common

import br.com.terras.app.common.settings.AppLanguage
import br.com.terras.app.common.settings.AppSettingsRuntime
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private data class PatternCacheKey(
    val pattern: String,
    val locale: Locale
)

private data class CurrencyFormatKey(
    val locale: Locale,
    val minFractionDigits: Int,
    val maxFractionDigits: Int
)

private val dateTimeFormatterCache = ConcurrentHashMap<PatternCacheKey, DateTimeFormatter>()
private val localizedMediumDateCache = ConcurrentHashMap<Locale, DateTimeFormatter>()

private val threadLocalCurrencyDefault = ThreadLocal.withInitial { HashMap<Locale, NumberFormat>() }
private val threadLocalCurrencyCustom = ThreadLocal.withInitial { HashMap<CurrencyFormatKey, NumberFormat>() }
private val threadLocalPatternFormat = ThreadLocal.withInitial { HashMap<PatternCacheKey, DecimalFormat>() }
private val threadLocalIntegerFormat = ThreadLocal.withInitial { HashMap<Locale, NumberFormat>() }

fun defaultMoneyLocale(): Locale =
    AppSettingsRuntime.activeCurrency?.toMoneyLocale() ?: Locale.getDefault()

fun defaultContentLocale(): Locale =
    AppSettingsRuntime.activeLanguage?.toLocale() ?: Locale.getDefault()

private fun cachedDateTimeFormatter(pattern: String, locale: Locale): DateTimeFormatter =
    dateTimeFormatterCache.computeIfAbsent(PatternCacheKey(pattern, locale)) {
        DateTimeFormatter.ofPattern(it.pattern, it.locale)
    }

private fun cachedMediumDateFormatter(locale: Locale): DateTimeFormatter =
    localizedMediumDateCache.computeIfAbsent(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(it)
    }

private fun cachedCurrencyFormatter(locale: Locale): NumberFormat =
    threadLocalCurrencyDefault.get()!!.getOrPut(locale) {
        DecimalFormat.getCurrencyInstance(locale)
    }

private fun cachedCurrencyFormatter(
    locale: Locale,
    minFractionDigits: Int,
    maxFractionDigits: Int
): NumberFormat = threadLocalCurrencyCustom.get()!!.getOrPut(
    CurrencyFormatKey(locale, minFractionDigits, maxFractionDigits)
) {
    DecimalFormat.getCurrencyInstance(locale).apply {
        this.minimumFractionDigits = minFractionDigits
        this.maximumFractionDigits = maxFractionDigits
    }
}

private fun cachedPatternFormatter(pattern: String, locale: Locale): DecimalFormat =
    threadLocalPatternFormat.get()!!.getOrPut(PatternCacheKey(pattern, locale)) {
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale))
    }

private fun cachedIntegerFormatter(locale: Locale): NumberFormat =
    threadLocalIntegerFormat.get()!!.getOrPut(locale) {
        NumberFormat.getIntegerInstance(locale)
    }

fun Double.formatMoney(locale: Locale = defaultMoneyLocale()): String =
    cachedCurrencyFormatter(locale).format(this)

fun Double.formatLivePrice(locale: Locale = defaultMoneyLocale()): String {
    val safeValue = if (this.isFinite() && this >= 0.0) this else 0.0
    val absValue = abs(safeValue)
    val (minFrac, maxFrac) = when {
        absValue >= 1.0 -> 2 to 2
        absValue >= 0.01 -> 2 to 4
        absValue >= 0.0001 -> 4 to 6
        absValue > 0.0 -> 4 to 8
        else -> 2 to 2
    }
    return cachedCurrencyFormatter(locale, minFrac, maxFrac).format(safeValue)
}

fun Double.formatAxisMoney(locale: Locale = defaultMoneyLocale()): String {
    val absValue = abs(this)
    val (minFrac, maxFrac) = when {
        absValue >= 1000.0 -> 0 to 0
        absValue >= 1.0 -> 2 to 2
        absValue >= 0.01 -> 2 to 4
        else -> 2 to 6
    }
    return cachedCurrencyFormatter(locale, minFrac, maxFrac).format(this)
}

fun Double.formatPercentage(locale: Locale = defaultContentLocale()): String =
    cachedPatternFormatter("+#,##0.0;-#,##0.0", locale).format(this) + "%"

fun Double.formatDominancePercentage(locale: Locale = defaultContentLocale()): String =
    cachedPatternFormatter("#,##0.0", locale).format(this) + "%"

fun Int.formatCompactCount(locale: Locale = defaultContentLocale()): String =
    cachedIntegerFormatter(locale).format(this)

fun Double.formatCompactMoney(locale: Locale = defaultMoneyLocale()): String {
    val absValue = abs(this)
    if (absValue < 1_000_000.0) return formatAxisMoney(locale)

    val currencySymbol = currentCurrencySymbol(locale)
    val isPortuguese = AppSettingsRuntime.activeLanguage?.let { it == AppLanguage.PT }
        ?: (locale.language == "pt")

    val (divisor, suffix) = when {
        absValue >= 1_000_000_000_000.0 -> 1_000_000_000_000.0 to if (isPortuguese) " tri" else "T"
        absValue >= 1_000_000_000.0 -> 1_000_000_000.0 to if (isPortuguese) " bi" else "B"
        else -> 1_000_000.0 to if (isPortuguese) " mi" else "M"
    }

    val scaled = this / divisor
    val numberFormatter = cachedPatternFormatter("#,##0.00", locale)
    return "$currencySymbol ${numberFormatter.format(scaled)}$suffix"
}

fun Double.formatShortMoney(locale: Locale = defaultMoneyLocale()): String {
    if (!this.isFinite()) return 0.0.formatAxisMoney(locale)
    val absValue = abs(this)
    if (absValue < 1_000_000.0) return formatAxisMoney(locale)

    val currencySymbol = currentCurrencySymbol(locale)

    val (divisor, suffix) = when {
        absValue >= 1_000_000_000_000.0 -> 1_000_000_000_000.0 to "T"
        absValue >= 1_000_000_000.0 -> 1_000_000_000.0 to "B"
        else -> 1_000_000.0 to "M"
    }

    val scaled = absValue / divisor
    val numberFormatter = cachedPatternFormatter("#,##0.##", locale)
    val prefix = if (currencySymbol == "R$") "R$ " else currencySymbol
    val sign = if (this < 0.0) "-" else ""
    return "$sign$prefix${numberFormatter.format(scaled)}$suffix"
}

fun Double.formatShortNumber(locale: Locale = defaultContentLocale()): String {
    if (!this.isFinite()) return "0"
    val absValue = abs(this)
    val numberFormatter = cachedPatternFormatter("#,##0.##", locale)
    if (absValue < 1_000_000.0) {
        return numberFormatter.format(this)
    }

    val (divisor, suffix) = when {
        absValue >= 1_000_000_000_000.0 -> 1_000_000_000_000.0 to "T"
        absValue >= 1_000_000_000.0 -> 1_000_000_000.0 to "B"
        else -> 1_000_000.0 to "M"
    }

    val scaled = this / divisor
    return "${numberFormatter.format(scaled)}$suffix"
}

fun Double.formatCryptoQuantity(locale: Locale = defaultContentLocale()): String {
    val pattern = when {
        abs(this) >= 100.0 -> "#,##0.####"
        abs(this) >= 1.0 -> "#,##0.######"
        else -> "#,##0.########"
    }
    return cachedPatternFormatter(pattern, locale).format(this)
}

fun String.toFormatDate(zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.parse(this).atZone(zoneId).toLocalDateTime()
        .format(cachedMediumDateFormatter(defaultContentLocale()))

fun Long.toFormatDate(zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(this).atZone(zoneId).toLocalDateTime()
        .format(cachedMediumDateFormatter(defaultContentLocale()))

fun Long.toFormatDateTime(zoneId: ZoneId = ZoneId.systemDefault()): String {
    val localDateTime = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDateTime()
    val locale = defaultContentLocale()
    val date = localDateTime.format(cachedMediumDateFormatter(locale))
    val hour = localDateTime.format(cachedDateTimeFormatter("HH:mm", locale))
    return "$date, $hour"
}

fun Long.toCompactDateTime(zoneId: ZoneId = ZoneId.systemDefault()): String {
    val localDateTime = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDateTime()
    val locale = defaultContentLocale()
    val sameYear = localDateTime.year == LocalDate.now(zoneId).year
    val pattern = if (sameYear) "dd/MM HH:mm" else "dd/MM/yy HH:mm"
    return localDateTime.format(cachedDateTimeFormatter(pattern, locale))
}

fun Long.toChartAxisTime(spanHours: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val pattern = when {
        spanHours <= 48L -> "HH:mm"
        spanHours <= 24L * 120L -> "dd/MM"
        else -> "MMM/yy"
    }
    return Instant.ofEpochMilli(this)
        .atZone(zoneId)
        .toLocalDateTime()
        .format(cachedDateTimeFormatter(pattern, defaultContentLocale()))
}

fun Long.toChartHour(zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(this)
        .atZone(zoneId)
        .toLocalDateTime()
        .format(cachedDateTimeFormatter("HH:mm", defaultContentLocale()))

fun Long.toChartDay(zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(this)
        .atZone(zoneId)
        .toLocalDateTime()
        .format(cachedDateTimeFormatter("dd/MM/yyyy", defaultContentLocale()))

fun List<Double>.downsampleSparkline(maxPoints: Int = 24): List<Double> {
    if (size <= maxPoints || maxPoints < 2) return this
    val lastIdx = lastIndex
    return List(maxPoints) { i ->
        val mappedIndex = ((i.toFloat() / (maxPoints - 1)) * lastIdx).toInt().coerceIn(0, lastIdx)
        this[mappedIndex]
    }
}

fun currentVsCurrency(): String =
    AppSettingsRuntime.activeCurrency?.vsCurrency ?: currentVsCurrency(Locale.getDefault())

fun currentVsCurrency(locale: Locale): String =
    when (locale.language) {
        "en" -> "usd"
        else -> "brl"
    }

fun localeForVsCurrency(
    vsCurrency: String,
    deviceLocale: Locale = Locale.getDefault()
): Locale = when (vsCurrency.trim().lowercase(Locale.US)) {
    "usd" -> Locale.US
    "brl" -> if (deviceLocale.language == "pt" && deviceLocale.country.equals("BR", ignoreCase = true)) {
        deviceLocale
    } else {
        Locale("pt", "BR")
    }
    else -> deviceLocale
}

fun currentCurrencySymbol(locale: Locale = defaultMoneyLocale()): String =
    (cachedCurrencyFormatter(locale) as DecimalFormat)
        .decimalFormatSymbols
        .currencySymbol

fun currentCurrencyCode(locale: Locale = defaultMoneyLocale()): String =
    (cachedCurrencyFormatter(locale) as DecimalFormat)
        .currency
        ?.currencyCode
        ?: if (locale.language == "pt") "BRL" else "USD"

fun resolveConvertedAmount(
    amount: Double,
    storedVsCurrency: String,
    targetVsCurrency: String,
    usdToBrlRate: Double?
): Pair<Double, String> {
    val stored = storedVsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
    val target = targetVsCurrency.trim().lowercase(Locale.US).ifEmpty { "usd" }
    if (!amount.isFinite() || stored == target) {
        return amount to stored
    }
    val validRate = usdToBrlRate?.takeIf { it.isFinite() && it > 0.0 } ?: return amount to stored
    return when {
        stored == "usd" && target == "brl" -> (amount * validRate) to "brl"
        stored == "brl" && target == "usd" -> (amount / validRate) to "usd"
        else -> amount to stored
    }
}