package br.com.terras.app.cryptotrend.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Balanced GPU-only swipe parallax motion (165.dp reference travel) for onboarding text layers.
 */
private fun Modifier.swipeParallax(
    pageOffsetProvider: () -> Float,
    leadMultiplier: Float,
    verticalLiftDp: Float = 0f,
    fadeStrength: Float = 0.85f
): Modifier = graphicsLayer {
    val offset = pageOffsetProvider().coerceIn(-1.2f, 1.2f)
    val absOffset = abs(offset).coerceIn(0f, 1f)
    val referenceTravelPx = 165.dp.toPx()
    translationX = -offset * referenceTravelPx * leadMultiplier
    translationY = absOffset * verticalLiftDp.dp.toPx()
    alpha = (1f - absOffset * fadeStrength).coerceIn(0f, 1f)
}

@Composable
internal fun OnboardingBrandPage(
    pageOffsetProvider: () -> Float
) {
    val heroCd = stringResource(R.string.onboarding_brand_hero_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = heroCd }
        )
        ParallaxCopyBlock(
            pageOffsetProvider = pageOffsetProvider,
            eyebrow = stringResource(R.string.onboarding_brand_eyebrow),
            eyebrowColor = MaterialTheme.colorScheme.secondary,
            title = stringResource(R.string.onboarding_brand_title),
            subtitle = stringResource(R.string.onboarding_brand_subtitle),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(modifier = Modifier.height(26.dp))
    }
}

@Composable
internal fun OnboardingMarketPage(
    pageOffsetProvider: () -> Float
) {
    val heroCd = stringResource(R.string.onboarding_market_hero_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = heroCd }
        )
        ParallaxCopyBlock(
            pageOffsetProvider = pageOffsetProvider,
            eyebrow = stringResource(R.string.onboarding_market_eyebrow),
            eyebrowColor = MaterialTheme.colorScheme.scrim,
            title = stringResource(R.string.onboarding_market_title),
            subtitle = stringResource(R.string.onboarding_market_subtitle),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(modifier = Modifier.height(26.dp))
    }
}

@Composable
internal fun OnboardingAiPage(
    pageOffsetProvider: () -> Float
) {
    val heroCd = stringResource(R.string.onboarding_ai_hero_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = heroCd }
        )
        ParallaxCopyBlock(
            pageOffsetProvider = pageOffsetProvider,
            eyebrow = stringResource(R.string.onboarding_ai_eyebrow),
            eyebrowColor = MaterialTheme.colorScheme.inversePrimary,
            title = stringResource(R.string.onboarding_ai_title),
            subtitle = stringResource(R.string.onboarding_ai_subtitle),
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        ) {
            OnboardingBenefitRow(
                iconRes = R.drawable.ic_candlestick_chart_24dp,
                tint = MaterialTheme.colorScheme.scrim,
                title = stringResource(R.string.onboarding_ai_benefit_chart_title),
                description = stringResource(R.string.onboarding_ai_benefit_chart_desc),
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.22f,
                    verticalLiftDp = 12f,
                    fadeStrength = 0.92f
                )
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.36f,
                    fadeStrength = 1.0f
                )
            )
            OnboardingBenefitRow(
                iconRes = R.drawable.ic_portfolio_24dp,
                tint = MaterialTheme.colorScheme.inversePrimary,
                title = stringResource(R.string.onboarding_ai_benefit_portfolio_title),
                description = stringResource(R.string.onboarding_ai_benefit_portfolio_desc),
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.52f,
                    verticalLiftDp = 18f,
                    fadeStrength = 1.0f
                )
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
internal fun OnboardingSimBotPage(
    pageOffsetProvider: () -> Float
) {
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val centerYPx = with(density) { (maxHeight * 0.36f).toPx() }
        val botSizeDp = 246.dp
        val botHalfPx = with(density) { (botSizeDp / 2f).toPx() }

        // Place enlarged SimBot Lottie centered among floating BUY, SELL, $, and neon arrows
        SimBotLottieCenter(
            pageOffsetProvider = pageOffsetProvider,
            robotSize = botSizeDp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, (centerYPx - botHalfPx).roundToInt()) }
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ParallaxCopyBlock(
                pageOffsetProvider = pageOffsetProvider,
                eyebrow = stringResource(R.string.onboarding_simbot_eyebrow),
                eyebrowColor = MaterialTheme.colorScheme.inversePrimary,
                title = stringResource(R.string.onboarding_simbot_title),
                subtitle = stringResource(R.string.onboarding_simbot_subtitle),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(26.dp))
        }
    }
}

@Composable
internal fun OnboardingNotificationsPage(
    notificationsGranted: Boolean,
    pageOffsetProvider: () -> Float
) {
    val heroCd = stringResource(R.string.onboarding_notif_hero_cd)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = heroCd }
        )
        ParallaxCopyBlock(
            pageOffsetProvider = pageOffsetProvider,
            eyebrow = stringResource(R.string.onboarding_notif_eyebrow),
            eyebrowColor = MaterialTheme.colorScheme.scrim,
            title = stringResource(R.string.onboarding_notif_title),
            subtitle = stringResource(R.string.onboarding_notif_subtitle),
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        AnimatedVisibility(
            visible = notificationsGranted,
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.9f, animationSpec = spring()),
            exit = fadeOut(tween(150))
        ) {
            Row(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .testTag("onboarding_notifications_enabled_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.scrim,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.onboarding_notifications_enabled_badge),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.scrim
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        ) {
            OnboardingBenefitRow(
                iconRes = R.drawable.ic_trending_up_24dp,
                tint = MaterialTheme.colorScheme.scrim,
                title = stringResource(R.string.onboarding_notif_benefit_price_title),
                description = stringResource(R.string.onboarding_notif_benefit_price_desc),
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.16f,
                    verticalLiftDp = 10f,
                    fadeStrength = 0.9f
                )
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.24f,
                    fadeStrength = 1.0f
                )
            )
            OnboardingBenefitRow(
                iconRes = R.drawable.ic_candlestick_chart_24dp,
                tint = MaterialTheme.colorScheme.inversePrimary,
                title = stringResource(R.string.onboarding_notif_benefit_confluence_title),
                description = stringResource(R.string.onboarding_notif_benefit_confluence_desc),
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.36f,
                    verticalLiftDp = 16f,
                    fadeStrength = 0.95f
                )
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.44f,
                    fadeStrength = 1.0f
                )
            )
            OnboardingBenefitRow(
                iconRes = R.drawable.ic_sim_bot_24dp,
                tint = MaterialTheme.colorScheme.scrim,
                title = stringResource(R.string.onboarding_notif_benefit_simbot_title),
                description = stringResource(R.string.onboarding_notif_benefit_simbot_desc),
                modifier = Modifier.swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.56f,
                    verticalLiftDp = 22f,
                    fadeStrength = 1.0f
                )
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ParallaxCopyBlock(
    pageOffsetProvider: () -> Float,
    eyebrow: String,
    eyebrowColor: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp,
            color = eyebrowColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.swipeParallax(
                pageOffsetProvider = pageOffsetProvider,
                leadMultiplier = 0.42f,
                verticalLiftDp = 6f,
                fadeStrength = 1.05f
            )
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.surface,
            textAlign = TextAlign.Center,
            lineHeight = 34.sp,
            modifier = Modifier.swipeParallax(
                pageOffsetProvider = pageOffsetProvider,
                leadMultiplier = 0.14f,
                verticalLiftDp = 12f,
                fadeStrength = 0.80f
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .swipeParallax(
                    pageOffsetProvider = pageOffsetProvider,
                    leadMultiplier = 0.56f,
                    verticalLiftDp = 18f,
                    fadeStrength = 1.1f
                )
        )
    }
}

@Composable
private fun OnboardingBenefitRow(
    iconRes: Int,
    tint: Color,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.surface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}
