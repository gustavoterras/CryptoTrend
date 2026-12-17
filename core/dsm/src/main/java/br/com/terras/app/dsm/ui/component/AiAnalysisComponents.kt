package br.com.terras.app.dsm.ui.component

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.avenirNextFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

object AiSheetTextStyles {
    val title = TextStyle(
        fontFamily = avenirNextFontFamily,
        fontWeight = FontWeight.Light,
        fontStyle = FontStyle.Normal,
        textDecoration = TextDecoration.None,
        fontSize = 17.sp,
        lineHeight = 24.sp
    )
    val titleBold = title.copy(fontWeight = FontWeight.Medium)
    val titleItalic = title.copy(fontStyle = FontStyle.Italic)
    val titleStrikethrough = title.copy(textDecoration = TextDecoration.LineThrough)

    val normal = TextStyle(
        fontFamily = avenirNextFontFamily,
        fontWeight = FontWeight.Light,
        fontStyle = FontStyle.Normal,
        textDecoration = TextDecoration.None,
        fontSize = 14.sp,
        lineHeight = 21.sp
    )
    val normalBold = normal.copy(fontWeight = FontWeight.Medium)
    val normalItalic = normal.copy(fontStyle = FontStyle.Italic)
    val normalStrikethrough = normal.copy(textDecoration = TextDecoration.LineThrough)
}

@Composable
fun AiAnalysisTriggerBanner(
    title: String,
    subtitle: String,
    badgeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "ai_analysis_trigger"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp)
            .semantics { role = Role.Button }
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAnalysisBottomSheet(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    sheetTestTag: String,
    isWaveActive: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    shareReportData: ShareableAiReportData? = null,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.(isHeaderComplete: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val availableHeightDp = remember(view.height, configuration.screenHeightDp, density) {
        val measured = with(density) { view.height.toDp() }
        if (measured > 0.dp) measured else configuration.screenHeightDp.dp
    }
    val minSheetHeight = availableHeightDp * 0.50f
    val maxSheetHeight = (availableHeightDp * 0.90f)
        .coerceAtMost((availableHeightDp - statusBarTopPadding).coerceAtLeast(minSheetHeight))
    val headerSegments = remember(title, subtitle) { listOf(title, subtitle) }
    val headerTypewriter = rememberSequentialTypewriter(
        key = headerSegments,
        segments = headerSegments,
        charsPerTick = 8,
        tickDelayMs = 4L
    )
    val cursorAlpha = rememberAiCursorAlpha()
    val singleColor = MaterialTheme.colorScheme.surface
    var showShareMenu by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var shareFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shareFeedback) {
        if (shareFeedback != null) {
            delay(2200L)
            shareFeedback = null
        }
    }

    val shareLabels = ShareReportLabels(
        followUpSectionTitle = stringResource(R.string.ai_share_followup_section),
        youLabel = stringResource(R.string.ai_followup_you_label),
        sourcesLabel = stringResource(R.string.ai_share_sources_label),
        formulaLabel = stringResource(R.string.ai_markdown_formula_label),
        codeLabel = stringResource(R.string.ai_markdown_code_label),
        verdictPassLabel = stringResource(R.string.ai_daytrade_verdict_pass),
        verdictWaitLabel = stringResource(R.string.ai_daytrade_verdict_wait),
        verdictBlockLabel = stringResource(R.string.ai_daytrade_verdict_block),
        generatedByFooter = stringResource(R.string.ai_share_generated_by),
        pageFooterPattern = stringResource(R.string.ai_share_page_footer)
    )
    val shareChooserTitle = stringResource(R.string.ai_share_chooser_title)
    val copiedFeedbackText = stringResource(R.string.ai_share_copied_feedback)
    val shareErrorText = stringResource(R.string.ai_share_error_message)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = singleColor,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .heightIn(min = minSheetHeight, max = maxSheetHeight)
            .testTag(sheetTestTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minSheetHeight, max = maxSheetHeight)
        ) {
            Layout(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minSheetHeight, max = maxSheetHeight)
                    .navigationBarsPadding()
                    .imePadding(),
                content = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AiVoiceWavesVisualizer(
                            isActive = isWaveActive || !headerTypewriter.isComplete,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 20.dp,
                                    end = if (shareReportData != null) 15.dp else 20.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = buildTypewriterAnnotatedString(
                                        text = headerTypewriter.visibleStyledText(0),
                                        showCursor = headerTypewriter.isActivelyTyping(0),
                                        cursorColor = singleColor,
                                        cursorAlpha = cursorAlpha
                                    ),
                                    style = AiSheetTextStyles.titleBold,
                                    color = singleColor,
                                    textAlign = TextAlign.Start,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (headerTypewriter.isStarted(1)) {
                                    Text(
                                        text = buildTypewriterAnnotatedString(
                                            text = headerTypewriter.visibleStyledText(1),
                                            showCursor = headerTypewriter.isActivelyTyping(1),
                                            cursorColor = singleColor,
                                            cursorAlpha = cursorAlpha
                                        ),
                                        style = AiSheetTextStyles.normalItalic,
                                        color = singleColor.copy(alpha = 0.72f),
                                        textAlign = TextAlign.Start,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            if (shareReportData != null) {
                                AiReportShareActionMenu(
                                    expanded = showShareMenu,
                                    isExportingPdf = isExportingPdf,
                                    sheetTestTag = sheetTestTag,
                                    onToggleMenu = { if (!isExportingPdf) showShareMenu = !showShareMenu },
                                    onDismissMenu = { showShareMenu = false },
                                    onShareText = {
                                        showShareMenu = false
                                        val launched = AiReportShareDispatcher.shareAsText(
                                            context = context,
                                            data = shareReportData,
                                            labels = shareLabels,
                                            chooserTitle = shareChooserTitle
                                        )
                                        if (!launched) shareFeedback = shareErrorText
                                    },
                                    onSharePdf = {
                                        showShareMenu = false
                                        if (!isExportingPdf) {
                                            coroutineScope.launch {
                                                isExportingPdf = true
                                                val launched = try {
                                                    AiReportShareDispatcher.shareAsPdf(
                                                        context = context,
                                                        data = shareReportData,
                                                        labels = shareLabels,
                                                        chooserTitle = shareChooserTitle
                                                    )
                                                } finally {
                                                    isExportingPdf = false
                                                }
                                                if (!launched) shareFeedback = shareErrorText
                                            }
                                        }
                                    },
                                    onCopyText = {
                                        showShareMenu = false
                                        val formatted = AiReportShareFormatter.formatPlainText(
                                            data = shareReportData,
                                            labels = shareLabels
                                        )
                                        clipboardManager.setText(AnnotatedString(formatted))
                                        shareFeedback = copiedFeedbackText
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            thickness = 1.dp,
                            color = singleColor.copy(alpha = 0.12f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        content(headerTypewriter.isComplete)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = AppBottomSpacing.BottomActionPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        bottomBar()
                    }
                }
            ) { measurables, constraints ->
                val maxTotalHeight = constraints.maxHeight
                val minTotalHeight = constraints.minHeight.coerceAtMost(maxTotalHeight)
                val topPlaceable = measurables[0].measure(
                    constraints.copy(minHeight = 0, maxHeight = maxTotalHeight)
                )
                val remainingAfterTop = (maxTotalHeight - topPlaceable.height).coerceAtLeast(0)
                val bottomPlaceable = measurables[2].measure(
                    constraints.copy(minHeight = 0, maxHeight = remainingAfterTop)
                )
                val maxMiddleHeight = (remainingAfterTop - bottomPlaceable.height).coerceAtLeast(0)
                val middlePlaceable = measurables[1].measure(
                    constraints.copy(minHeight = 0, maxHeight = maxMiddleHeight)
                )
                val totalHeight = (topPlaceable.height + middlePlaceable.height + bottomPlaceable.height)
                    .coerceIn(minTotalHeight, maxTotalHeight)

                layout(constraints.maxWidth, totalHeight) {
                    topPlaceable.placeRelative(0, 0)
                    middlePlaceable.placeRelative(0, topPlaceable.height)
                    bottomPlaceable.placeRelative(0, totalHeight - bottomPlaceable.height)
                }
            }

            AiShareFeedbackToast(
                message = shareFeedback,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 78.dp)
            )
        }
    }
}

@Composable
private fun AiShareFeedbackToast(
    message: String?,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, singleColor.copy(alpha = 0.16f)),
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message.orEmpty(),
                    style = AiSheetTextStyles.normalBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun AiReportShareActionMenu(
    expanded: Boolean,
    isExportingPdf: Boolean,
    sheetTestTag: String,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onShareText: () -> Unit,
    onSharePdf: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val shareCd = stringResource(R.string.ai_share_report_cd)

    Box(modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = !isExportingPdf, onClick = onToggleMenu)
                .semantics {
                    role = Role.Button
                    contentDescription = shareCd
                }
                .testTag("${sheetTestTag}_share_button")
        ) {
            Surface(
                shape = CircleShape,
                color = singleColor.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, singleColor.copy(alpha = 0.18f)),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isExportingPdf) {
                        CircularProgressIndicator(
                            color = singleColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            tint = singleColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissMenu,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .testTag("${sheetTestTag}_share_menu")
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.ai_share_menu_text),
                        style = AiSheetTextStyles.normal,
                        color = singleColor
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        tint = singleColor,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = onShareText,
                modifier = Modifier.testTag("${sheetTestTag}_share_text")
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.ai_share_menu_pdf),
                        style = AiSheetTextStyles.normal,
                        color = singleColor
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_picture_as_pdf_24dp),
                        contentDescription = null,
                        tint = singleColor,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = onSharePdf,
                modifier = Modifier.testTag("${sheetTestTag}_share_pdf")
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.ai_share_menu_copy),
                        style = AiSheetTextStyles.normal,
                        color = singleColor
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_content_copy_24dp),
                        contentDescription = null,
                        tint = singleColor,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = onCopyText,
                modifier = Modifier.testTag("${sheetTestTag}_share_copy")
            )
        }
    }
}

@Composable
fun AiAnalysisLoadingContent(
    phrases: List<String>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        AiTypewriterStatusText(
            phrases = phrases,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AiVoiceWavesVisualizer(
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activityScale by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.25f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "ai_voice_wave_activity"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "ai_voice_waves")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ai_voice_wave_progress"
    )

    val skyCyanColors = remember {
        listOf(
            Color(0xFF59CDF7),
            Color(0xFF70D0EF),
            Color(0xFF38BDF8),
            Color(0xFF70D0EF)
        )
    }
    val royalBlueToGoldColors = remember {
        listOf(
            Color(0xFF0019EC),
            Color(0xFF3B82F6),
            Color(0xFF70D0EF),
            Color(0xFFFFEA35)
        )
    }
    val goldAccentColors = remember {
        listOf(
            Color(0xFFFFFC00),
            Color(0xFFFF9800),
            Color(0xFF70D0EF),
            Color(0xFF0026FF)
        )
    }

    Box(
        modifier = modifier.testTag("ai_voice_waves"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val centerY = h / 2f
            val twoPi = (2.0 * PI).toFloat()
            val tauProgress = progress * twoPi

            // Subtle ambient cyan glow behind the voice waves
            val glowFactor = 0.45f + 0.55f * activityScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF59CDF7).copy(alpha = 0.13f * glowFactor),
                        Color(0xFF0026FF).copy(alpha = 0.05f * glowFactor),
                        Color.Transparent
                    ),
                    center = Offset(w / 2f, centerY),
                    radius = w * 0.36f
                ),
                radius = w * 0.36f,
                center = Offset(w / 2f, centerY)
            )

            // Smooth, natural voice cadence
            val speechMod = 0.65f + 0.35f * abs(
                sin(tauProgress * 3f) * 0.65f + cos(tauProgress * 2f) * 0.35f
            )

            data class WaveLayer(
                val freqCycles: Float,
                val speedMultiplier: Int,
                val phaseOffset: Float,
                val amplitudeFraction: Float,
                val colors: List<Color>,
                val strokeDp: Float,
                val strokeAlpha: Float,
                val fillAlpha: Float
            )

            val layers = listOf(
                WaveLayer(
                    freqCycles = 2.2f,
                    speedMultiplier = 3,
                    phaseOffset = 0.0f,
                    amplitudeFraction = 0.25f * speechMod,
                    colors = skyCyanColors,
                    strokeDp = 2.0f,
                    strokeAlpha = 0.88f,
                    fillAlpha = 0.10f
                ),
                WaveLayer(
                    freqCycles = 3.0f,
                    speedMultiplier = -2,
                    phaseOffset = 1.4f,
                    amplitudeFraction = 0.20f * (1.2f - speechMod * 0.35f),
                    colors = royalBlueToGoldColors,
                    strokeDp = 1.6f,
                    strokeAlpha = 0.72f,
                    fillAlpha = 0.07f
                ),
                WaveLayer(
                    freqCycles = 3.8f,
                    speedMultiplier = 4,
                    phaseOffset = 2.7f,
                    amplitudeFraction = 0.14f * speechMod,
                    colors = goldAccentColors,
                    strokeDp = 1.3f,
                    strokeAlpha = 0.52f,
                    fillAlpha = 0.04f
                )
            )

            val steps = 100
            layers.forEach { layer ->
                val strokePath = Path()
                val fillPath = Path()
                val maxAmp = h * layer.amplitudeFraction * activityScale

                for (i in 0..steps) {
                    val xNorm = i.toFloat() / steps.toFloat()
                    val x = xNorm * w
                    val envelope = sin(PI * xNorm).toFloat().pow(1.75f)
                    val carrier = sin(
                        xNorm * twoPi * layer.freqCycles +
                            tauProgress * layer.speedMultiplier +
                            layer.phaseOffset
                    )
                    val harmonic = cos(
                        xNorm * twoPi * (layer.freqCycles * 1.4f) -
                            tauProgress * (layer.speedMultiplier / 2f).toInt()
                    ) * 0.2f
                    val y = centerY + (carrier + harmonic) * maxAmp * envelope

                    if (i == 0) {
                        strokePath.moveTo(x, y)
                        fillPath.moveTo(x, centerY)
                        fillPath.lineTo(x, y)
                    } else {
                        strokePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, centerY)
                fillPath.close()

                if (layer.fillAlpha > 0f) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.horizontalGradient(
                            colors = layer.colors.map { it.copy(alpha = layer.fillAlpha) }
                        )
                    )
                }

                drawPath(
                    path = strokePath,
                    brush = Brush.horizontalGradient(
                        colors = layer.colors.map { it.copy(alpha = layer.strokeAlpha) }
                    ),
                    style = Stroke(
                        width = layer.strokeDp.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
private fun AiTypewriterStatusText(
    phrases: List<String>,
    modifier: Modifier = Modifier
) {
    val safePhrases = remember(phrases) {
        phrases.filter { it.isNotBlank() }.ifEmpty { listOf("...") }
    }
    var phraseIndex by remember(safePhrases) { mutableIntStateOf(0) }
    var visibleChars by remember(safePhrases) { mutableIntStateOf(0) }
    val textAlpha = remember { Animatable(1f) }
    val textTranslateY = remember { Animatable(0f) }

    val cursorTransition = rememberInfiniteTransition(label = "ai_typewriter_cursor")
    val cursorAlpha by cursorTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_typewriter_cursor_alpha"
    )

    LaunchedEffect(safePhrases) {
        phraseIndex = 0
        while (true) {
            val targetPhrase = safePhrases[phraseIndex]
            visibleChars = 0
            textAlpha.snapTo(1f)
            textTranslateY.snapTo(0f)

            for (i in 3..targetPhrase.length step 3) {
                visibleChars = i
                delay(6L)
            }
            visibleChars = targetPhrase.length

            delay(450L)

            coroutineScope {
                launch {
                    textAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    textTranslateY.animateTo(
                        targetValue = -8f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                }
            }

            delay(30L)
            phraseIndex = (phraseIndex + 1) % safePhrases.size
        }
    }

    val currentPhrase = safePhrases.getOrElse(phraseIndex) { "" }
    val typedPortion = currentPhrase.take(visibleChars.coerceIn(0, currentPhrase.length))
    val isTypingOrHolding = textAlpha.value > 0.95f
    val singleColor = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer {
                alpha = textAlpha.value
                translationY = textTranslateY.value
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = buildAnnotatedString {
                append(typedPortion)
                if (isTypingOrHolding) {
                    withStyle(
                        SpanStyle(
                            color = singleColor.copy(alpha = cursorAlpha),
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append("|")
                    }
                }
            },
            style = AiSheetTextStyles.normal,
            color = singleColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_typewriter_text")
        )
    }
}

@Composable
fun AiAnalysisErrorContent(
    message: String,
    onRetry: () -> Unit,
    retryTestTag: String,
    modifier: Modifier = Modifier,
    startDelayEnabled: Boolean = true,
    startDelayMs: Long = 0L,
    showRetryButton: Boolean = true
) {
    val errorTitle = stringResource(R.string.ai_error_title)
    val segments = remember(errorTitle, message) { listOf(errorTitle, message) }
    val typewriter = rememberSequentialTypewriter(
        key = segments,
        segments = segments,
        charsPerTick = 8,
        tickDelayMs = 6L,
        startDelayMs = startDelayMs,
        enabled = startDelayEnabled
    )
    val cursorAlpha = rememberAiCursorAlpha()
    val singleColor = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 108.dp)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (typewriter.isStarted(0)) {
            Text(
                text = buildTypewriterAnnotatedString(
                    text = typewriter.visibleStyledText(0),
                    showCursor = typewriter.isActivelyTyping(0),
                    cursorColor = singleColor,
                    cursorAlpha = cursorAlpha
                ),
                style = AiSheetTextStyles.normalBold,
                color = singleColor,
                textAlign = TextAlign.Start
            )
        }
        if (typewriter.isStarted(1)) {
            Text(
                text = buildTypewriterAnnotatedString(
                    text = typewriter.visibleStyledText(1),
                    showCursor = typewriter.isActivelyTyping(1),
                    cursorColor = singleColor,
                    cursorAlpha = cursorAlpha
                ),
                style = AiSheetTextStyles.normal,
                color = singleColor.copy(alpha = 0.84f),
                textAlign = TextAlign.Start
            )
        }
        if (showRetryButton) {
            AiRetryButton(
                onClick = onRetry,
                testTag = retryTestTag
            )
        }
    }
}

@Composable
fun AiRetryButton(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = singleColor,
            contentColor = MaterialTheme.colorScheme.background
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.action_retry),
            style = AiSheetTextStyles.normalBold
        )
    }
}

@Composable
fun AiStatusBadge(
    label: AnnotatedString,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    showCursor: Boolean = false,
    cursorAlpha: Float = 1f
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = buildTypewriterAnnotatedString(
                text = label,
                showCursor = showCursor,
                cursorColor = contentColor,
                cursorAlpha = cursorAlpha
            ),
            style = AiSheetTextStyles.normalBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Stable
class SequentialTypewriterState(
    private val parsedSegments: List<AnnotatedString>,
    private val revealedTotalChars: Int
) {
    private val startOffsets: IntArray = IntArray(parsedSegments.size).also { offsets ->
        var running = 0
        for (i in parsedSegments.indices) {
            offsets[i] = running
            running += parsedSegments[i].length
        }
    }
    private val totalChars: Int = parsedSegments.sumOf { it.length }

    val isComplete: Boolean
        get() = revealedTotalChars >= totalChars

    fun isStarted(index: Int): Boolean {
        if (index !in parsedSegments.indices) return false
        if (revealedTotalChars <= 0) return false
        return revealedTotalChars >= startOffsets[index]
    }

    fun isActivelyTyping(index: Int): Boolean {
        if (index !in parsedSegments.indices) return false
        val start = startOffsets[index]
        val end = start + parsedSegments[index].length
        return revealedTotalChars in start until end
    }

    fun visibleText(index: Int): String {
        if (index !in parsedSegments.indices) return ""
        val text = parsedSegments[index].text
        val count = (revealedTotalChars - startOffsets[index]).coerceIn(0, text.length)
        return text.take(count)
    }

    fun visibleStyledText(index: Int): AnnotatedString {
        if (index !in parsedSegments.indices) return AnnotatedString("")
        val styled = parsedSegments[index]
        val count = (revealedTotalChars - startOffsets[index]).coerceIn(0, styled.length)
        return styled.subSequence(0, count)
    }
}

fun parseAiInlineStyles(raw: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = raw.length
    while (i < n) {
        when {
            raw.startsWith("**", i) -> {
                val close = raw.indexOf("**", i + 2)
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) {
                        append(raw.substring(i + 2, close))
                    }
                    i = close + 2
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw.startsWith("~~", i) -> {
                val close = raw.indexOf("~~", i + 2)
                if (close > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(raw.substring(i + 2, close))
                    }
                    i = close + 2
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw[i] == '*' && (i + 1 < n && !raw[i + 1].isWhitespace()) -> {
                val close = raw.indexOf('*', i + 1)
                if (close > i + 1 && !raw[close - 1].isWhitespace()) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(raw.substring(i + 1, close))
                    }
                    i = close + 1
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw[i] == '_' &&
                (i == 0 || !raw[i - 1].isLetterOrDigit()) &&
                (i + 1 < n && !raw[i + 1].isWhitespace()) -> {
                val close = raw.indexOf('_', i + 1)
                val validBoundary = close > i + 1 &&
                    !raw[close - 1].isWhitespace() &&
                    (close + 1 == n || !raw[close + 1].isLetterOrDigit())
                if (validBoundary) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(raw.substring(i + 1, close))
                    }
                    i = close + 1
                } else {
                    append(raw[i])
                    i++
                }
            }
            else -> {
                append(raw[i])
                i++
            }
        }
    }
}

@Composable
fun rememberAiCursorAlpha(): Float {
    val cursorTransition = rememberInfiniteTransition(label = "ai_shared_cursor")
    val cursorAlpha by cursorTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_shared_cursor_alpha"
    )
    return cursorAlpha
}

fun <S> AnimatedContentTransitionScope<S>.aiSheetContentTransitionSpec(): ContentTransform {
    val exitDuration = 160
    val enterDuration = 220
    val enter = fadeIn(
        animationSpec = tween(
            durationMillis = enterDuration,
            easing = FastOutSlowInEasing
        )
    ) + slideInVertically(
        animationSpec = tween(
            durationMillis = enterDuration,
            easing = FastOutSlowInEasing
        ),
        initialOffsetY = { it / 16 }
    )
    val exit = fadeOut(
        animationSpec = tween(
            durationMillis = exitDuration,
            easing = FastOutSlowInEasing
        )
    ) + slideOutVertically(
        animationSpec = tween(
            durationMillis = exitDuration,
            easing = FastOutSlowInEasing
        ),
        targetOffsetY = { -it / 20 }
    )
    return (enter togetherWith exit).using(
        SizeTransform(clip = false) { _, _ ->
            tween(durationMillis = enterDuration, easing = FastOutSlowInEasing)
        }
    )
}

@Composable
fun rememberSequentialTypewriter(
    key: Any?,
    segments: List<String>,
    charsPerTick: Int = 8,
    tickDelayMs: Long = 6L,
    startDelayMs: Long = 0L,
    enabled: Boolean = true,
    onCompletedChange: (Boolean) -> Unit = {}
): SequentialTypewriterState {
    val parsedSegments = remember(segments) { segments.map(::parseAiInlineStyles) }
    val totalChars = remember(parsedSegments) { parsedSegments.sumOf { it.length } }
    var revealedTotalChars by remember(key) { mutableIntStateOf(0) }

    LaunchedEffect(key, parsedSegments, enabled) {
        if (!enabled) {
            onCompletedChange(false)
            return@LaunchedEffect
        }
        if (revealedTotalChars >= totalChars) {
            onCompletedChange(true)
            return@LaunchedEffect
        }
        onCompletedChange(false)
        if (revealedTotalChars == 0 && startDelayMs > 0L) {
            delay(startDelayMs)
        }
        while (revealedTotalChars < totalChars) {
            delay(tickDelayMs)
            revealedTotalChars = (revealedTotalChars + charsPerTick).coerceAtMost(totalChars)
        }
        onCompletedChange(true)
    }

    return SequentialTypewriterState(
        parsedSegments = parsedSegments,
        revealedTotalChars = revealedTotalChars
    )
}

fun buildTypewriterAnnotatedString(
    text: String,
    showCursor: Boolean,
    cursorColor: Color,
    cursorAlpha: Float
): AnnotatedString = buildTypewriterAnnotatedString(
    text = AnnotatedString(text),
    showCursor = showCursor,
    cursorColor = cursorColor,
    cursorAlpha = cursorAlpha
)

fun buildTypewriterAnnotatedString(
    text: AnnotatedString,
    showCursor: Boolean,
    cursorColor: Color,
    cursorAlpha: Float
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (showCursor) {
        withStyle(
            SpanStyle(
                color = cursorColor.copy(alpha = cursorAlpha),
                fontWeight = FontWeight.Medium
            )
        ) {
            append("|")
        }
    }
}

@Composable
fun AiRefreshButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, singleColor.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            tint = singleColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = label,
            style = AiSheetTextStyles.normalBold,
            color = singleColor
        )
    }
}

data class AiHistoryChipItem(
    val id: Long,
    val primaryLabel: String,
    val secondaryLabel: String
)

@Composable
fun AiHistoryChipsRow(
    title: String,
    items: List<AiHistoryChipItem>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = singleColor.copy(alpha = 0.72f),
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_list")
        ) {
            items(items, key = { it.id }) { item ->
                val isSelected = item.id == selectedId
                val containerColor = if (isSelected) {
                    accentContainer.copy(alpha = 0.92f)
                } else {
                    singleColor.copy(alpha = 0.06f)
                }
                val borderColor = if (isSelected) {
                    accentContainer
                } else {
                    singleColor.copy(alpha = 0.16f)
                }
                val primaryTextColor = if (isSelected) onAccentContainer else singleColor
                val secondaryTextColor = if (isSelected) {
                    onAccentContainer.copy(alpha = 0.82f)
                } else {
                    singleColor.copy(alpha = 0.68f)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(item.id) }
                        .semantics { role = Role.Tab }
                        .testTag("${testTagPrefix}_chip_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.primaryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor,
                            maxLines = 1
                        )
                        if (item.secondaryLabel.isNotBlank()) {
                            Text(
                                text = item.secondaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiMetaPill(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.32f)
    } else {
        singleColor.copy(alpha = 0.06f)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = singleColor.copy(alpha = 0.84f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

