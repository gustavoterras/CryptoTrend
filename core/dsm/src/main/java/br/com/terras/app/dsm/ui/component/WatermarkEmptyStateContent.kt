package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val EmptyStateWatermarkSize = 180.dp
const val EMPTY_STATE_WATERMARK_ALPHA = 0.28f

/**
 * Shared layout for full-screen watermark empty states (Personal Portfolio, SimBot, Binance).
 * Anchors the Lottie illustration, title, and subtitle at identical vertical offsets computed
 * purely from the container height so switching tabs in the top carousel never shifts the
 * illustration or text vertically, regardless of subtitle line count or CTA row height.
 */
@Composable
fun WatermarkEmptyStateContent(
    title: String,
    subtitle: String,
    illustration: @Composable () -> Unit,
    bottomActions: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 460.dp)
    ) {
        val reservedBottomHeight = 68.dp
        val referenceHeroHeight = EmptyStateWatermarkSize + 16.dp + 26.dp + 10.dp + 60.dp
        val illustrationTopOffset =
            ((maxHeight - reservedBottomHeight - referenceHeroHeight) / 2f).coerceAtLeast(16.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(illustrationTopOffset))

                Box(
                    modifier = Modifier.size(EmptyStateWatermarkSize),
                    contentAlignment = Alignment.Center
                ) {
                    illustration()
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.surface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                bottomActions()
            }
        }
    }
}
