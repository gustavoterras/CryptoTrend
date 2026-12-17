@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.terras.app.dsm.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.cryptotrend.core.dsm.R
import br.com.terras.app.dsm.ui.theme.AppBottomSpacing
import java.net.URI
import java.util.Locale

object WebViewShareFormatter {

    fun extractHost(rawUrl: String): String {
        val safeUrl = WebViewUrlValidator.sanitizeExternalHttpUrl(rawUrl) ?: return ""
        val host = runCatching { URI(safeUrl).host }.getOrNull().orEmpty().trim()
        return host.removePrefix("www.").lowercase(Locale.US)
    }

    fun formatTitleAndLink(title: String, rawUrl: String): String {
        val safeUrl = WebViewUrlValidator.sanitizeExternalHttpUrl(rawUrl).orEmpty()
        val cleanTitle = cleanPageTitle(title, safeUrl)
        return listOf(cleanTitle, safeUrl)
            .filter { it.isNotBlank() }
            .joinToString(separator = "\n")
    }

    fun formatPlainText(
        title: String,
        rawUrl: String,
        viaFooter: String
    ): String {
        val safeUrl = WebViewUrlValidator.sanitizeExternalHttpUrl(rawUrl).orEmpty()
        val cleanTitle = cleanPageTitle(title, safeUrl)
        val host = extractHost(safeUrl)

        return buildString {
            if (cleanTitle.isNotBlank()) {
                append(cleanTitle)
            }
            if (safeUrl.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(safeUrl)
            }
            val footer = if (host.isNotBlank()) "$viaFooter • $host" else viaFooter
            if (footer.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(footer)
            }
        }
    }

    private fun cleanPageTitle(rawTitle: String, safeUrl: String): String {
        val trimmed = rawTitle.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.equals(safeUrl, ignoreCase = true) || trimmed.equals("about:blank", ignoreCase = true)) {
            return ""
        }
        return trimmed
    }
}

object WebViewShareDispatcher {

    fun shareAsText(
        context: Context,
        title: String,
        rawUrl: String,
        chooserTitle: String,
        viaFooter: String
    ): Boolean {
        val text = WebViewShareFormatter.formatPlainText(
            title = title,
            rawUrl = rawUrl,
            viaFooter = viaFooter
        )
        if (text.isBlank()) return false
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, title.trim())
            }
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return runCatching {
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
    }

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String
    ): Boolean {
        if (text.isBlank()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        return true
    }

    fun openInExternalBrowser(
        context: Context,
        rawUrl: String
    ): Boolean {
        val safeUrl = WebViewUrlValidator.sanitizeExternalHttpUrl(rawUrl) ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}

@Composable
internal fun WebViewShareBottomSheet(
    title: String,
    url: String,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    val chooserTitle = stringResource(R.string.news_share_chooser_title)
    val viaFooter = stringResource(R.string.news_share_via_footer)
    val copiedLinkFeedback = stringResource(R.string.news_share_copied_link_feedback)
    val copiedArticleFeedback = stringResource(R.string.news_share_copied_article_feedback)
    val shareErrorFeedback = stringResource(R.string.news_share_error_feedback)
    val browserErrorFeedback = stringResource(R.string.news_share_browser_error_feedback)

    val safeUrl = remember(url) { WebViewUrlValidator.sanitizeExternalHttpUrl(url) }
    val host = remember(url) { WebViewShareFormatter.extractHost(url) }
    val displayTitle = remember(title, host) {
        title.trim().takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
            ?: host
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.surface,
        scrimColor = Color.Black.copy(alpha = 0.60f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = AppBottomSpacing.BottomActionPadding)
                    .testTag("webview_share_sheet"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.news_share_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (displayTitle.isNotBlank()) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (host.isNotBlank() && !host.equals(displayTitle, ignoreCase = true)) {
                            Text(
                                text = host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WebViewSharePrimaryTile(
                        title = stringResource(R.string.news_share_option_text_title),
                        subtitle = stringResource(R.string.news_share_option_text_subtitle),
                        accentColor = MaterialTheme.colorScheme.scrim,
                        imageVector = Icons.Filled.Share,
                        enabled = safeUrl != null,
                        testTag = "webview_share_option_text",
                        onClick = {
                            val launched = WebViewShareDispatcher.shareAsText(
                                context = context,
                                title = title,
                                rawUrl = url,
                                chooserTitle = chooserTitle,
                                viaFooter = viaFooter
                            )
                            onDismiss()
                            if (!launched) onFeedback(shareErrorFeedback)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    WebViewSharePrimaryTile(
                        title = stringResource(R.string.news_share_option_copy_link),
                        subtitle = stringResource(R.string.news_share_option_copy_link_subtitle),
                        accentColor = MaterialTheme.colorScheme.surfaceTint,
                        painter = painterResource(id = R.drawable.ic_link_24dp),
                        enabled = safeUrl != null,
                        testTag = "webview_share_option_copy_link",
                        onClick = {
                            val urlToCopy = safeUrl ?: return@WebViewSharePrimaryTile
                            val copied = WebViewShareDispatcher.copyToClipboard(
                                context = context,
                                label = displayTitle.ifBlank { chooserTitle },
                                text = urlToCopy
                            )
                            onDismiss()
                            onFeedback(if (copied) copiedLinkFeedback else shareErrorFeedback)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        WebViewShareActionRow(
                            label = stringResource(R.string.news_share_option_copy_title_link),
                            iconPainter = painterResource(id = R.drawable.ic_content_copy_24dp),
                            enabled = safeUrl != null,
                            testTag = "webview_share_option_copy_title_link",
                            onClick = {
                                val formatted = WebViewShareFormatter.formatTitleAndLink(
                                    title = title,
                                    rawUrl = url
                                )
                                val copied = WebViewShareDispatcher.copyToClipboard(
                                    context = context,
                                    label = displayTitle.ifBlank { chooserTitle },
                                    text = formatted
                                )
                                onDismiss()
                                onFeedback(if (copied) copiedArticleFeedback else shareErrorFeedback)
                            }
                        )

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        WebViewShareActionRow(
                            label = stringResource(R.string.news_share_option_open_browser),
                            iconPainter = painterResource(id = R.drawable.ic_open_in_new_24dp),
                            enabled = safeUrl != null,
                            testTag = "webview_share_option_open_browser",
                            onClick = {
                                val opened = WebViewShareDispatcher.openInExternalBrowser(
                                    context = context,
                                    rawUrl = url
                                )
                                onDismiss()
                                if (!opened) onFeedback(browserErrorFeedback)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebViewSharePrimaryTile(
    title: String,
    subtitle: String,
    accentColor: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageVector: ImageVector? = null,
    painter: Painter? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics { role = Role.Button }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (imageVector != null) {
                        Icon(
                            imageVector = imageVector,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    } else if (painter != null) {
                        Icon(
                            painter = painter,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.surface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WebViewShareActionRow(
    label: String,
    iconPainter: Painter,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics { role = Role.Button }
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = iconPainter,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.surface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
