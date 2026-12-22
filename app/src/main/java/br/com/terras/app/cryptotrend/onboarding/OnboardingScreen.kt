package br.com.terras.app.cryptotrend.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.RippleButton
import br.com.terras.app.dsm.ui.component.RippleButtonSize
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import br.com.terras.app.dsm.ui.theme.DSMTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val ONBOARDING_PAGE_COUNT = 5
private const val PAGE_BRAND = 0
private const val PAGE_MARKET = 1
private const val PAGE_AI = 2
private const val PAGE_SIMBOT = 3
private val OnboardingPageScrollSpec = tween<Float>(
    durationMillis = 1500,
    easing = CubicBezierEasing(0.35f, 0.0f, 0.15f, 1.0f)
)

@Composable
fun OnboardingScreen(
    onFinished: (notificationsGranted: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })

    val requiresRuntimeNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    fun checkNotifGranted(): Boolean =
        !requiresRuntimeNotifPermission || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    var notificationsGranted by remember { mutableStateOf(checkNotifGranted()) }
    var awaitingFinishAfterGrant by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
        if (granted) {
            awaitingFinishAfterGrant = true
        } else {
            onFinished(false)
        }
    }

    LaunchedEffect(awaitingFinishAfterGrant) {
        if (awaitingFinishAfterGrant) {
            delay(520L)
            onFinished(true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsGranted = checkNotifGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch {
            pagerState.animateScrollToPage(
                page = (pagerState.targetPage - 1).coerceAtLeast(0),
                animationSpec = OnboardingPageScrollSpec
            )
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isLastPage = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1

    // Continuous 0f..4f position read strictly inside Canvas/graphicsLayer blocks
    val pagerPositionProvider = remember(pagerState) {
        {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (ONBOARDING_PAGE_COUNT - 1).toFloat())
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("onboarding_screen")
    ) {
        // Shared full-bleed 6-layer theme-native parallax world spanning all 5 screens
        ParallaxAmbientBackdrop(pagerPositionProvider = pagerPositionProvider)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(top = statusBarTop)
                .navigationBarsPadding()
        ) {
            // Top bar: live swipe-scrubbing 5-step capsule indicator + skip action (48.dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OnboardingParallaxIndicator(
                    pageCount = ONBOARDING_PAGE_COUNT,
                    currentPage = pagerState.currentPage,
                    pagerPositionProvider = pagerPositionProvider
                )

                AnimatedVisibility(
                    visible = !isLastPage,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180))
                ) {
                    TextButton(
                        onClick = { onFinished(notificationsGranted) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Shared stage + pager box so the continuous neon thread never clips or breaks across pages
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                ContinuousNeonStoryStage(
                    pagerPositionProvider = pagerPositionProvider,
                    notificationsGranted = notificationsGranted,
                    modifier = Modifier.fillMaxSize()
                )

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .testTag("onboarding_pager")
                ) { page ->
                    val pageOffsetProvider = remember(pagerState, page) {
                        { (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction }
                    }
                    when (page) {
                        PAGE_BRAND -> OnboardingBrandPage(pageOffsetProvider = pageOffsetProvider)
                        PAGE_MARKET -> OnboardingMarketPage(pageOffsetProvider = pageOffsetProvider)
                        PAGE_AI -> OnboardingAiPage(pageOffsetProvider = pageOffsetProvider)
                        PAGE_SIMBOT -> OnboardingSimBotPage(pageOffsetProvider = pageOffsetProvider)
                        else -> OnboardingNotificationsPage(
                            notificationsGranted = notificationsGranted,
                            pageOffsetProvider = pageOffsetProvider
                        )
                    }
                }
            }

            // Bottom action area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 4.dp, bottom = AppBottomSpacing.BottomActionPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedContent(
                    targetState = Triple(isLastPage, notificationsGranted, awaitingFinishAfterGrant),
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220))) togetherWith
                            fadeOut(tween(150))
                    },
                    label = "OnboardingPrimaryCta"
                ) { (lastPage, granted, finishing) ->
                    when {
                        !lastPage -> {
                            RippleButton(
                                text = stringResource(R.string.onboarding_next),
                                size = RippleButtonSize.FILL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_next_button"),
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            page = (pagerState.targetPage + 1).coerceAtMost(ONBOARDING_PAGE_COUNT - 1),
                                            animationSpec = OnboardingPageScrollSpec
                                        )
                                    }
                                }
                            )
                        }

                        granted || finishing -> {
                            RippleButton(
                                text = stringResource(R.string.onboarding_get_started),
                                size = RippleButtonSize.FILL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_get_started_button"),
                                onClick = { onFinished(true) }
                            )
                        }

                        else -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                RippleButton(
                                    text = stringResource(R.string.onboarding_enable_notifications),
                                    size = RippleButtonSize.FILL,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_enable_notifications_button"),
                                    onClick = {
                                        if (requiresRuntimeNotifPermission) {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            onFinished(true)
                                        }
                                    }
                                )
                                TextButton(
                                    onClick = { onFinished(false) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("onboarding_not_now_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.onboarding_not_now),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Real-time morphing 5-step capsule indicator driven strictly in Canvas draw phase.
 */
@Composable
private fun OnboardingParallaxIndicator(
    pageCount: Int,
    currentPage: Int,
    pagerPositionProvider: () -> Float
) {
    val cd = stringResource(R.string.onboarding_page_indicator_cd, currentPage + 1, pageCount)
    val lime = MaterialTheme.colorScheme.scrim
    val gold = MaterialTheme.colorScheme.inversePrimary
    val inactive = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .width(82.dp)
            .height(10.dp)
            .semantics { contentDescription = cd }
            .testTag("onboarding_step_indicator")
    ) {
        val pos = pagerPositionProvider().coerceIn(0f, (pageCount - 1).toFloat())
        val goldBlend = (1f - abs(pos - 2.3f) / 1.8f).coerceIn(0f, 1f)
        val activeAccent = lerp(lime, gold, goldBlend)

        val dotSize = 6.dp.toPx()
        val activeWidth = 28.dp.toPx()
        val gap = 7.dp.toPx()
        val yTop = (size.height - dotSize) / 2f
        val corner = CornerRadius(dotSize / 2f, dotSize / 2f)

        var x = 0f
        for (i in 0 until pageCount) {
            val weight = (1f - abs(pos - i)).coerceIn(0f, 1f)
            val width = dotSize + (activeWidth - dotSize) * weight
            val color = lerp(inactive, activeAccent, weight)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, yTop),
                size = Size(width, dotSize),
                cornerRadius = corner
            )
            x += width + gap
        }
    }
}

@ThemePreviews
@Composable
private fun OnboardingScreenPreview() {
    DSMTheme {
        OnboardingScreen(onFinished = {})
    }
}
