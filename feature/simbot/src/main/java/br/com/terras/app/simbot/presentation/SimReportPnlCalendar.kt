package br.com.terras.app.simbot.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.component.OptionChipGroup
import br.com.terras.app.dsm.ui.component.OptionChipItem
import br.com.terras.app.dsm.ui.component.OptionChipLayout
import br.com.terras.app.dsm.ui.component.OptionChipSize
import br.com.terras.app.dsm.ui.theme.asMoneyStyle
import br.com.terras.app.simbot.domain.SimCalibrationReportBuilder
import br.com.terras.app.simbot.domain.SimDailyPnlSummary
import br.com.terras.app.simbot.domain.SimReportFilter
import br.com.terras.app.simbot.domain.SimulatedTrade
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

private enum class ReportPeriodPreset { ALL, TODAY, LAST_7D, LAST_30D, THIS_MONTH }

private data class PeriodConsolidatedSummary(
    val netPnlUsd: Double,
    val closedCount: Int,
    val winCount: Int,
    val lossCount: Int,
    val feesUsd: Double,
    val cancelledOrExpiredCount: Int
) {
    val winRatePct: Double
        get() = if (closedCount > 0) (winCount.toDouble() / closedCount) * 100.0 else 0.0
}

@Composable
internal fun SimReportPnlCalendar(
    allTrades: List<SimulatedTrade>,
    filter: SimReportFilter,
    displayCurrency: SimDisplayCurrency,
    onApplyDateRange: (Long?, Long?) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    zoneId: ZoneId = ZoneId.systemDefault()
) {
    val locale = remember { Locale.getDefault() }
    val today = remember(zoneId) { LocalDate.now(zoneId) }

    val selectedStartDate = remember(filter.startTimeMillis, zoneId) {
        filter.startTimeMillis?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
    }
    val selectedEndDate = remember(filter.endTimeMillis, zoneId) {
        filter.endTimeMillis?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
    }

    val dailyMap = remember(allTrades, filter.coinId, filter.profile, filter.direction, filter.closeReason, filter.onlyContinuousSessions, zoneId) {
        SimCalibrationReportBuilder.buildDailyPnlMap(allTrades, filter, zoneId)
    }

    var visibleMonth by remember {
        mutableStateOf(
            selectedEndDate?.let { YearMonth.from(it) }
                ?: dailyMap.keys.maxOrNull()?.let { YearMonth.from(it) }
                ?: YearMonth.from(today)
        )
    }
    var userNavigatedMonth by remember { mutableStateOf(false) }

    LaunchedEffect(dailyMap.keys, selectedEndDate) {
        if (!userNavigatedMonth && selectedEndDate == null) {
            dailyMap.keys.maxOrNull()?.let { latest ->
                visibleMonth = YearMonth.from(latest)
            }
        }
    }

    val activePreset = remember(selectedStartDate, selectedEndDate, today) {
        when {
            selectedStartDate == null && selectedEndDate == null -> ReportPeriodPreset.ALL
            selectedStartDate == today && selectedEndDate == today -> ReportPeriodPreset.TODAY
            selectedStartDate == today.minusDays(6) && selectedEndDate == today -> ReportPeriodPreset.LAST_7D
            selectedStartDate == today.minusDays(29) && selectedEndDate == today -> ReportPeriodPreset.LAST_30D
            selectedStartDate == today.withDayOfMonth(1) && selectedEndDate == today -> ReportPeriodPreset.THIS_MONTH
            else -> null
        }
    }

    val monthSummary = remember(dailyMap, visibleMonth) {
        aggregateDailySummaries(
            dailyMap.values.filter { YearMonth.from(it.date) == visibleMonth }
        )
    }

    val selectedSummary = remember(dailyMap, selectedStartDate, selectedEndDate) {
        if (selectedStartDate == null || selectedEndDate == null) {
            null
        } else {
            val start = if (selectedStartDate <= selectedEndDate) selectedStartDate else selectedEndDate
            val end = if (selectedStartDate <= selectedEndDate) selectedEndDate else selectedStartDate
            aggregateDailySummaries(
                dailyMap.values.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
            )
        }
    }

    val monthTitle = remember(visibleMonth, locale) {
        val raw = visibleMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
        raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    val weekdayLabels = remember(locale) {
        val days = listOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY
        )
        days.map { dow ->
            dow.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').take(3)
        }
    }

    val calendarCells = remember(visibleMonth) {
        val firstDay = visibleMonth.atDay(1)
        val leadingBlanks = firstDay.dayOfWeek.value % 7 // Sunday = 0 .. Saturday = 6
        val daysInMonth = visibleMonth.lengthOfMonth()
        val cells = ArrayList<LocalDate?>(leadingBlanks + daysInMonth + 6)
        repeat(leadingBlanks) { cells.add(null) }
        for (day in 1..daysInMonth) {
            cells.add(visibleMonth.atDay(day))
        }
        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        cells
    }

    val handleDayTap: (LocalDate) -> Unit = { day ->
        when {
            selectedStartDate == null || selectedEndDate == null -> {
                val (startMs, endMs) = SimCalibrationReportBuilder.localDateRangeToBounds(day, day, zoneId)
                onApplyDateRange(startMs, endMs)
            }
            selectedStartDate != selectedEndDate -> {
                val (startMs, endMs) = SimCalibrationReportBuilder.localDateRangeToBounds(day, day, zoneId)
                onApplyDateRange(startMs, endMs)
            }
            day == selectedStartDate -> {
                onApplyDateRange(null, null)
            }
            else -> {
                val (startMs, endMs) = SimCalibrationReportBuilder.localDateRangeToBounds(selectedStartDate, day, zoneId)
                onApplyDateRange(startMs, endMs)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_pnl_calendar"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = stringResource(R.string.simbot_report_calendar_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface
        )

        OptionChipGroup(
            items = listOf(
                OptionChipItem(
                    ReportPeriodPreset.ALL,
                    stringResource(R.string.simbot_report_period_all),
                    testTag = "${testTagPrefix}_period_all"
                ),
                OptionChipItem(
                    ReportPeriodPreset.TODAY,
                    stringResource(R.string.simbot_report_period_today),
                    testTag = "${testTagPrefix}_period_today"
                ),
                OptionChipItem(
                    ReportPeriodPreset.LAST_7D,
                    stringResource(R.string.simbot_report_period_7d),
                    testTag = "${testTagPrefix}_period_7d"
                ),
                OptionChipItem(
                    ReportPeriodPreset.LAST_30D,
                    stringResource(R.string.simbot_report_period_30d),
                    testTag = "${testTagPrefix}_period_30d"
                ),
                OptionChipItem(
                    ReportPeriodPreset.THIS_MONTH,
                    stringResource(R.string.simbot_report_period_month),
                    testTag = "${testTagPrefix}_period_month"
                )
            ),
            selectedValue = activePreset,
            onSelect = { preset ->
                when (preset) {
                    ReportPeriodPreset.ALL -> onApplyDateRange(null, null)
                    ReportPeriodPreset.TODAY -> {
                        val (s, e) = SimCalibrationReportBuilder.localDateRangeToBounds(today, today, zoneId)
                        userNavigatedMonth = true
                        visibleMonth = YearMonth.from(today)
                        onApplyDateRange(s, e)
                    }
                    ReportPeriodPreset.LAST_7D -> {
                        val (s, e) = SimCalibrationReportBuilder.localDateRangeToBounds(today.minusDays(6), today, zoneId)
                        userNavigatedMonth = true
                        visibleMonth = YearMonth.from(today)
                        onApplyDateRange(s, e)
                    }
                    ReportPeriodPreset.LAST_30D -> {
                        val (s, e) = SimCalibrationReportBuilder.localDateRangeToBounds(today.minusDays(29), today, zoneId)
                        userNavigatedMonth = true
                        visibleMonth = YearMonth.from(today)
                        onApplyDateRange(s, e)
                    }
                    ReportPeriodPreset.THIS_MONTH -> {
                        val (s, e) = SimCalibrationReportBuilder.localDateRangeToBounds(today.withDayOfMonth(1), today, zoneId)
                        userNavigatedMonth = true
                        visibleMonth = YearMonth.from(today)
                        onApplyDateRange(s, e)
                    }
                }
            },
            layout = OptionChipLayout.SCROLLABLE,
            size = OptionChipSize.SMALL
        )

        // Month switcher + monthly net P&L
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    userNavigatedMonth = true
                    visibleMonth = visibleMonth.minusMonths(1)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_calendar_prev_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.simbot_report_calendar_prev_month),
                    tint = MaterialTheme.colorScheme.surface
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (monthSummary.closedCount > 0) {
                    val monthPnlColor = when {
                        monthSummary.netPnlUsd > 0.0 -> MaterialTheme.colorScheme.scrim
                        monthSummary.netPnlUsd < 0.0 -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = stringResource(
                            R.string.simbot_report_calendar_month_pnl,
                            formatSignedUsd(monthSummary.netPnlUsd, displayCurrency)
                        ),
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                        color = monthPnlColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    userNavigatedMonth = true
                    visibleMonth = visibleMonth.plusMonths(1)
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_calendar_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.simbot_report_calendar_next_month),
                    tint = MaterialTheme.colorScheme.surface
                )
            }
        }

        // Weekday header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }

        // Calendar grid
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            calendarCells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val summary = dailyMap[day]
                            val isEndpoint = (selectedStartDate != null && day == selectedStartDate) ||
                                (selectedEndDate != null && day == selectedEndDate)
                            val isInRange = selectedStartDate != null &&
                                selectedEndDate != null &&
                                !day.isBefore(selectedStartDate) &&
                                !day.isAfter(selectedEndDate)

                            CalendarDayCell(
                                day = day,
                                summary = summary,
                                displayCurrency = displayCurrency,
                                isToday = day == today,
                                isEndpoint = isEndpoint,
                                isInRange = isInRange,
                                onClick = { handleDayTap(day) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("${testTagPrefix}_calendar_day_$day")
                            )
                        }
                    }
                }
            }
        }

        // Consolidated summary or selection hint
        if (selectedStartDate != null && selectedEndDate != null && selectedSummary != null) {
            ConsolidatedPeriodSummaryPanel(
                startDate = selectedStartDate,
                endDate = selectedEndDate,
                summary = selectedSummary,
                displayCurrency = displayCurrency,
                onClear = { onApplyDateRange(null, null) },
                testTagPrefix = testTagPrefix,
                locale = locale
            )
        } else {
            Text(
                text = stringResource(R.string.simbot_report_calendar_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun CalendarDayCell(
    day: LocalDate,
    summary: SimDailyPnlSummary?,
    displayCurrency: SimDisplayCurrency,
    isToday: Boolean,
    isEndpoint: Boolean,
    isInRange: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profitColor = MaterialTheme.colorScheme.scrim
    val lossColor = MaterialTheme.colorScheme.error
    val selectionColor = MaterialTheme.colorScheme.inversePrimary
    val neutralTint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)

    val hasClosed = summary != null && summary.closedCount > 0
    val hasSkippedOnly = summary != null && summary.closedCount == 0 && summary.cancelledOrExpiredCount > 0

    val backgroundColor = when {
        hasClosed && summary!!.netPnlUsd > 0.0 -> profitColor.copy(alpha = if (isEndpoint) 0.26f else 0.14f)
        hasClosed && summary!!.netPnlUsd < 0.0 -> lossColor.copy(alpha = if (isEndpoint) 0.26f else 0.14f)
        isEndpoint -> selectionColor.copy(alpha = 0.24f)
        isInRange -> selectionColor.copy(alpha = 0.13f)
        hasClosed || hasSkippedOnly -> neutralTint
        else -> Color.Transparent
    }

    val pnlTextColor = when {
        hasClosed && summary!!.netPnlUsd > 0.0 -> profitColor
        hasClosed && summary!!.netPnlUsd < 0.0 -> lossColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val dayTextColor = when {
        isEndpoint -> selectionColor
        isToday -> MaterialTheme.colorScheme.surface
        hasClosed -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val cornerShape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(cornerShape)
            .background(backgroundColor)
            .drawBehind {
                when {
                    isEndpoint -> {
                        val strokePx = 1.5.dp.toPx()
                        val radius = 8.dp.toPx()
                        drawRoundRect(
                            color = selectionColor,
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = strokePx)
                        )
                    }
                    isInRange -> {
                        drawRoundRect(
                            color = selectionColor.copy(alpha = 0.22f),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = day.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isEndpoint || isToday || hasClosed) FontWeight.Bold else FontWeight.Normal,
                color = dayTextColor,
                maxLines = 1
            )
            when {
                hasClosed -> {
                    Text(
                        text = formatCompactDailyPnl(summary!!.netPnlUsd, displayCurrency),
                        style = MaterialTheme.typography.labelSmall.asMoneyStyle().copy(
                            fontSize = 9.sp,
                            lineHeight = 11.sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = pnlTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
                hasSkippedOnly -> {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
                    )
                }
                else -> {
                    Spacer(modifier = Modifier.height(11.dp))
                }
            }
        }
    }
}

@Composable
private fun ConsolidatedPeriodSummaryPanel(
    startDate: LocalDate,
    endDate: LocalDate,
    summary: PeriodConsolidatedSummary,
    displayCurrency: SimDisplayCurrency,
    onClear: () -> Unit,
    testTagPrefix: String,
    locale: Locale
) {
    val safeStart = if (startDate <= endDate) startDate else endDate
    val safeEnd = if (startDate <= endDate) endDate else startDate
    val dayCount = ChronoUnit.DAYS.between(safeStart, safeEnd).toInt() + 1
    val dateFmt = remember(locale) { DateTimeFormatter.ofPattern("dd/MM/yyyy", locale) }
    val periodLabel = if (safeStart == safeEnd) {
        safeStart.format(dateFmt)
    } else {
        val shortFmt = DateTimeFormatter.ofPattern("dd/MM", locale)
        "${safeStart.format(shortFmt)} – ${safeEnd.format(dateFmt)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_calendar_summary"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.simbot_report_calendar_period_selected),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.titleSmall.asMoneyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (dayCount > 1) {
                        Text(
                            text = stringResource(R.string.simbot_report_calendar_days_count, dayCount),
                            style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                            color = MaterialTheme.colorScheme.inversePrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            TextButton(
                onClick = onClear,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("${testTagPrefix}_calendar_clear_button")
            ) {
                Text(
                    text = stringResource(R.string.simbot_report_calendar_clear),
                    color = MaterialTheme.colorScheme.inversePrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (summary.closedCount == 0) {
            Text(
                text = stringResource(R.string.simbot_report_calendar_summary_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.cancelledOrExpiredCount > 0) {
                Text(
                    text = "${stringResource(R.string.simbot_report_calendar_skipped)}: ${summary.cancelledOrExpiredCount}",
                    style = MaterialTheme.typography.labelSmall.asMoneyStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val pnlColor = when {
                summary.netPnlUsd > 0.0 -> MaterialTheme.colorScheme.scrim
                summary.netPnlUsd < 0.0 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.surface
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryMetric(
                    label = stringResource(R.string.simbot_report_calendar_net_pnl),
                    value = formatSignedUsd(summary.netPnlUsd, displayCurrency),
                    valueColor = pnlColor,
                    modifier = Modifier.weight(1.2f)
                )
                SummaryMetric(
                    label = stringResource(R.string.simbot_report_calendar_wl),
                    value = "${summary.winCount} / ${summary.lossCount}",
                    valueColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(0.8f)
                )
                SummaryMetric(
                    label = stringResource(R.string.simbot_report_calendar_win_rate),
                    value = formatPct(summary.winRatePct),
                    valueColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(0.9f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryMetric(
                    label = stringResource(R.string.simbot_report_calendar_fees),
                    value = formatUsd(summary.feesUsd, displayCurrency),
                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                SummaryMetric(
                    label = stringResource(R.string.simbot_report_calendar_skipped),
                    value = summary.cancelledOrExpiredCount.toString(),
                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.asMoneyStyle(),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun aggregateDailySummaries(summaries: Collection<SimDailyPnlSummary>): PeriodConsolidatedSummary =
    PeriodConsolidatedSummary(
        netPnlUsd = summaries.sumOf { it.netPnlUsd },
        closedCount = summaries.sumOf { it.closedCount },
        winCount = summaries.sumOf { it.winCount },
        lossCount = summaries.sumOf { it.lossCount },
        feesUsd = summaries.sumOf { it.feesUsd },
        cancelledOrExpiredCount = summaries.sumOf { it.cancelledOrExpiredCount }
    )

private fun formatCompactDailyPnl(
    amountUsd: Double,
    displayCurrency: SimDisplayCurrency
): String {
    val converted = displayCurrency.convertFromUsd(amountUsd)
    if (!converted.isFinite() || abs(converted) < 0.005) return "0"
    val sign = if (converted > 0.0) "+" else "-"
    val prefix = if (displayCurrency.effectiveVsCurrency == "usd") "$" else ""
    val value = abs(converted)
    val body = when {
        value >= 1_000.0 -> String.format(Locale.US, "%.1fk", value / 1_000.0)
        value >= 100.0 -> String.format(Locale.US, "%.0f", value)
        value >= 10.0 -> String.format(Locale.US, "%.1f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
    return "$sign$prefix$body"
}
