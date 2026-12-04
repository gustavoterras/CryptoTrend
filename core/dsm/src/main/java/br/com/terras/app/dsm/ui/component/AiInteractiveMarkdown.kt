package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.terras.app.cryptotrend.core.dsm.R
import java.util.Locale

data class MarkdownActionToken(
    val label: String,
    val url: String
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String, val actions: List<MarkdownActionToken>) : MarkdownBlock
    data class BulletItem(val text: String, val actions: List<MarkdownActionToken>) : MarkdownBlock
    data class OrderedItem(val number: String, val text: String, val actions: List<MarkdownActionToken>) : MarkdownBlock
    data class ChecklistItem(val key: String, val defaultChecked: Boolean, val text: String) : MarkdownBlock
    data class QuoteCard(val lines: List<String>, val actions: List<MarkdownActionToken>) : MarkdownBlock
    data class FormulaBlock(val formula: String) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String) : MarkdownBlock
    data class ActionRow(val actions: List<MarkdownActionToken>) : MarkdownBlock
    data class ImageBanner(val alt: String, val uri: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

private val mdLinkRegex = Regex("""\[([^\]]+)]\((app://[^)\s]+)\)""")
private val mdImageRegex = Regex("""^!\[([^\]]*)]\(([^)\s]+)\)$""")
private val mdInlineCoinImageRegex = Regex("""!\[([^\]]*)]\(coin://([^)\s]+)\)""", RegexOption.IGNORE_CASE)
private val mdOrderedRegex = Regex("""^(\d+)[.)]\s+(.+)$""")
private val mdChecklistRegex = Regex("""^[-*]\s+\[([ xX])]\s+(.+)$""")
private val mdBulletRegex = Regex("""^[-*•]\s+(.+)$""")
private val mdTableSeparatorRegex = Regex("""^\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?$""")

/**
 * Rich, streaming-friendly Interactive Markdown renderer for AI analyses.
 *
 * Supported Markdown extensions:
 * - `[Label](app://chart/BTC)` -> native outlined button with coin badge
 * - `[Label](app://trade/ETH)` -> native filled/accent action button
 * - `[Label](app://simulate/BTC/55)` -> interactive toggle chip/button synced with Simulator
 * - `- [ ] Action step` -> tappable interactive checklist item
 * - `![Caption](asset://wealth_evolution)` / `asset://portfolio_hero` -> bespoke bundled artwork
 * - `![Bitcoin](coin://BTC)` -> native coin avatar banner via [coinAvatarSlot]
 * - Tables, blockquotes, headings, bold/italic/strikethrough, inline `code` price/ticker pills.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiInteractiveMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false,
    cursorAlpha: Float = 1f,
    checkedItemKeys: Set<String> = emptySet(),
    onToggleChecklistItem: (String) -> Unit = {},
    activeActionUrls: Set<String> = emptySet(),
    onActionClick: (label: String, url: String) -> Unit = { _, _ -> },
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val coinInlineContent = rememberCoinInlineContent(
        markdown = markdown,
        coinAvatarSlot = coinAvatarSlot
    )
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val codeBg = singleColor.copy(alpha = 0.11f)
    val lastTextBlockIndex = remember(blocks) {
        blocks.indexOfLast {
            it is MarkdownBlock.Paragraph ||
                it is MarkdownBlock.Heading ||
                it is MarkdownBlock.BulletItem ||
                it is MarkdownBlock.OrderedItem ||
                it is MarkdownBlock.ChecklistItem ||
                it is MarkdownBlock.QuoteCard ||
                it is MarkdownBlock.FormulaBlock ||
                it is MarkdownBlock.CodeBlock
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_interactive_markdown"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.Start
    ) {
        blocks.forEachIndexed { index, block ->
            val showCursorHere = isStreaming && index == lastTextBlockIndex
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> AiSheetTextStyles.titleBold.copy(fontSize = 18.sp, lineHeight = 25.sp)
                        2 -> AiSheetTextStyles.titleBold.copy(fontSize = 16.sp, lineHeight = 22.sp)
                        else -> AiSheetTextStyles.normalBold.copy(fontSize = 14.5.sp, lineHeight = 20.sp)
                    }
                    val topSpace = if (index > 0) 4.dp else 0.dp
                    val styled = remember(block.text, codeBg, singleColor) {
                        parseRichInlineMarkdown(block.text, codeBg, singleColor)
                    }
                    Text(
                        text = buildTypewriterAnnotatedString(
                            text = styled,
                            showCursor = showCursorHere,
                            cursorColor = singleColor,
                            cursorAlpha = cursorAlpha
                        ),
                        inlineContent = coinInlineContent,
                        style = headingStyle,
                        color = singleColor,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topSpace)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val styled = remember(block.text, codeBg, singleColor) {
                        parseRichInlineMarkdown(block.text, codeBg, singleColor)
                    }
                    if (styled.isNotEmpty()) {
                        Text(
                            text = buildTypewriterAnnotatedString(
                                text = styled,
                                showCursor = showCursorHere,
                                cursorColor = singleColor,
                                cursorAlpha = cursorAlpha
                            ),
                            inlineContent = coinInlineContent,
                            style = AiSheetTextStyles.normal,
                            color = singleColor.copy(alpha = 0.88f),
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (block.actions.isNotEmpty()) {
                        MarkdownActionButtonsRow(
                            actions = block.actions,
                            activeActionUrls = activeActionUrls,
                            onActionClick = onActionClick,
                            coinAvatarSlot = coinAvatarSlot
                        )
                    }
                }

                is MarkdownBlock.BulletItem -> {
                    val styled = remember(block.text, codeBg, singleColor) {
                        parseRichInlineMarkdown(block.text, codeBg, singleColor)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accentContainer)
                            )
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = styled,
                                    showCursor = showCursorHere,
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                inlineContent = coinInlineContent,
                                style = AiSheetTextStyles.normal,
                                color = singleColor.copy(alpha = 0.88f),
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (block.actions.isNotEmpty()) {
                            MarkdownActionButtonsRow(
                                actions = block.actions,
                                activeActionUrls = activeActionUrls,
                                onActionClick = onActionClick,
                                coinAvatarSlot = coinAvatarSlot,
                                modifier = Modifier.padding(start = 16.dp)
                            )
                        }
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    val styled = remember(block.text, codeBg, singleColor) {
                        parseRichInlineMarkdown(block.text, codeBg, singleColor)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accentContainer.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = block.number,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = singleColor
                                    )
                                }
                            }
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = styled,
                                    showCursor = showCursorHere,
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                inlineContent = coinInlineContent,
                                style = AiSheetTextStyles.normal,
                                color = singleColor.copy(alpha = 0.88f),
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (block.actions.isNotEmpty()) {
                            MarkdownActionButtonsRow(
                                actions = block.actions,
                                activeActionUrls = activeActionUrls,
                                onActionClick = onActionClick,
                                coinAvatarSlot = coinAvatarSlot,
                                modifier = Modifier.padding(start = 32.dp)
                            )
                        }
                    }
                }

                is MarkdownBlock.ChecklistItem -> {
                    val isChecked = if (block.defaultChecked) {
                        block.key !in checkedItemKeys
                    } else {
                        block.key in checkedItemKeys
                    }
                    val styled = remember(block.text, codeBg, singleColor) {
                        parseRichInlineMarkdown(block.text, codeBg, singleColor)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isChecked) {
                            accentContainer.copy(alpha = 0.16f)
                        } else {
                            singleColor.copy(alpha = 0.05f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isChecked) accentContainer.copy(alpha = 0.55f) else singleColor.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleChecklistItem(block.key) }
                            .semantics { role = Role.Checkbox }
                            .testTag("ai_md_check_${block.key}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isChecked) accentContainer else Color.Transparent,
                                border = BorderStroke(
                                    1.5.dp,
                                    if (isChecked) accentContainer else singleColor.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.size(22.dp)
                            ) {
                                if (isChecked) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = onAccentContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = buildTypewriterAnnotatedString(
                                    text = styled,
                                    showCursor = showCursorHere,
                                    cursorColor = singleColor,
                                    cursorAlpha = cursorAlpha
                                ),
                                inlineContent = coinInlineContent,
                                style = AiSheetTextStyles.normal.copy(
                                    textDecoration = if (isChecked) {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    }
                                ),
                                color = singleColor.copy(alpha = if (isChecked) 0.52f else 0.9f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MarkdownBlock.QuoteCard -> {
                    val joined = block.lines.joinToString("\n")
                    val styled = remember(joined, codeBg, singleColor) {
                        parseRichInlineMarkdown(joined, codeBg, singleColor)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentContainer.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentContainer.copy(alpha = 0.34f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accentContainer)
                                        .padding(vertical = 2.dp)
                                        .heightIn(min = 20.dp)
                                )
                                Text(
                                    text = buildTypewriterAnnotatedString(
                                        text = styled,
                                        showCursor = showCursorHere,
                                        cursorColor = singleColor,
                                        cursorAlpha = cursorAlpha
                                    ),
                                    inlineContent = coinInlineContent,
                                    style = AiSheetTextStyles.normal,
                                    color = singleColor.copy(alpha = 0.9f),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (block.actions.isNotEmpty()) {
                                MarkdownActionButtonsRow(
                                    actions = block.actions,
                                    activeActionUrls = activeActionUrls,
                                    onActionClick = onActionClick,
                                    coinAvatarSlot = coinAvatarSlot
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.FormulaBlock -> {
                    MarkdownFormulaBlock(
                        formula = block.formula,
                        showCursor = showCursorHere,
                        cursorAlpha = cursorAlpha
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeBlock(
                        language = block.language,
                        code = block.code,
                        showCursor = showCursorHere,
                        cursorAlpha = cursorAlpha
                    )
                }

                is MarkdownBlock.ActionRow -> {
                    MarkdownActionButtonsRow(
                        actions = block.actions,
                        activeActionUrls = activeActionUrls,
                        onActionClick = onActionClick,
                        coinAvatarSlot = coinAvatarSlot
                    )
                }

                is MarkdownBlock.ImageBanner -> {
                    MarkdownMediaBlock(
                        alt = block.alt,
                        uri = block.uri,
                        coinAvatarSlot = coinAvatarSlot
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTableBlock(
                        headers = block.headers,
                        rows = block.rows,
                        codeBg = codeBg,
                        inlineContent = coinInlineContent
                    )
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = singleColor.copy(alpha = 0.12f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownFormulaBlock(
    formula: String,
    showCursor: Boolean,
    cursorAlpha: Float
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val styledFormula = remember(formula, singleColor) {
        parseFormulaAnnotatedString(
            formula = formula,
            boldColor = singleColor
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = singleColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accentContainer.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_md_formula_block")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentContainer.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentContainer)
                )
                Text(
                    text = stringResource(R.string.ai_markdown_formula_label),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = singleColor.copy(alpha = 0.85f)
                )
            }
            Text(
                text = buildTypewriterAnnotatedString(
                    text = styledFormula,
                    showCursor = showCursor,
                    cursorColor = singleColor,
                    cursorAlpha = cursorAlpha
                ),
                style = AiSheetTextStyles.normal.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                ),
                color = singleColor.copy(alpha = 0.92f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun MarkdownCodeBlock(
    language: String?,
    code: String,
    showCursor: Boolean,
    cursorAlpha: Float
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val headerLabel = language
        ?.takeIf { it.isNotBlank() }
        ?.uppercase(Locale.US)
        ?: stringResource(R.string.ai_markdown_code_label)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = singleColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, singleColor.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_md_code_block")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(singleColor.copy(alpha = 0.07f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentContainer.copy(alpha = 0.85f))
                )
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = singleColor.copy(alpha = 0.78f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = buildTypewriterAnnotatedString(
                        text = AnnotatedString(code),
                        showCursor = showCursor,
                        cursorColor = singleColor,
                        cursorAlpha = cursorAlpha
                    ),
                    style = AiSheetTextStyles.normal.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    ),
                    color = singleColor.copy(alpha = 0.90f)
                )
            }
        }
    }
}

private fun parseFormulaAnnotatedString(
    formula: String,
    boldColor: Color
): AnnotatedString = buildAnnotatedString {
    appendFormulaInline(formula, boldColor)
}

private fun AnnotatedString.Builder.appendFormulaInline(
    raw: String,
    boldColor: Color
) {
    var i = 0
    val n = raw.length
    while (i < n) {
        if (raw.startsWith("**", i)) {
            val close = raw.indexOf("**", i + 2)
            if (close > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor)) {
                    append(raw.substring(i + 2, close))
                }
                i = close + 2
                continue
            }
        }
        append(raw[i])
        i++
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkdownActionButtonsRow(
    actions: List<MarkdownActionToken>,
    activeActionUrls: Set<String>,
    onActionClick: (label: String, url: String) -> Unit,
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    val onAccentContainer = MaterialTheme.colorScheme.onSecondaryContainer

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        actions.forEachIndexed { idx, token ->
            val lowerUrl = token.url.lowercase(Locale.US)
            val isSimulate = lowerUrl.startsWith("app://simulate/") ||
                lowerUrl.startsWith("app://rebalance/") ||
                lowerUrl.startsWith("app://simular/")
            val isTrade = lowerUrl.startsWith("app://trade/") ||
                lowerUrl.startsWith("app://trade") ||
                lowerUrl.startsWith("app://operacao")
            val isChart = lowerUrl.startsWith("app://chart/") ||
                lowerUrl.startsWith("app://coin/") ||
                lowerUrl.startsWith("app://grafico/")
            val isAsk = lowerUrl.startsWith("app://ask") ||
                lowerUrl.startsWith("app://followup") ||
                lowerUrl.startsWith("app://question") ||
                lowerUrl.startsWith("app://perguntar")
            val symbol = if (isAsk) null else extractSymbolFromAppUrl(token.url)
            val isActive = token.url in activeActionUrls

            val containerColor = when {
                isActive -> accentContainer
                isTrade -> singleColor
                isSimulate -> accentContainer.copy(alpha = 0.24f)
                isAsk -> accentContainer.copy(alpha = 0.14f)
                else -> singleColor.copy(alpha = 0.08f)
            }
            val contentColor = when {
                isActive -> onAccentContainer
                isTrade -> MaterialTheme.colorScheme.background
                else -> singleColor
            }
            val borderColor = when {
                isActive -> accentContainer
                isTrade -> singleColor
                isSimulate -> accentContainer.copy(alpha = 0.6f)
                isAsk -> accentContainer.copy(alpha = 0.42f)
                else -> singleColor.copy(alpha = 0.22f)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onActionClick(token.label, token.url) }
                    .semantics { role = Role.Button }
                    .testTag("ai_md_action_${idx}_${symbol ?: if (isAsk) "ask" else "general"}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (symbol != null && !isTrade) {
                        if (coinAvatarSlot != null) {
                            coinAvatarSlot(symbol)
                        } else {
                            DefaultCoinTickerBadge(symbol = symbol, sizeDp = 18)
                        }
                    } else if (isTrade) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (isSimulate || isAsk) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ai_sparkle_24dp),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Text(
                        text = token.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = if (isAsk) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (isAsk) Modifier.weight(1f, fill = false) else Modifier
                    )

                    if (isChart || isAsk) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownMediaBlock(
    alt: String,
    uri: String,
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)?
) {
    val cleanUri = uri.trim()
    val singleColor = MaterialTheme.colorScheme.surface
    val bgColor = MaterialTheme.colorScheme.background

    when {
        cleanUri.equals("asset://wealth_evolution", ignoreCase = true) ||
            cleanUri.equals("asset://portfolio_hero", ignoreCase = true) -> {
            val drawableRes = if (cleanUri.contains("wealth_evolution", ignoreCase = true)) {
                R.drawable.img_ai_wealth_evolution
            } else {
                R.drawable.img_ai_portfolio_hero
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bgColor,
                border = BorderStroke(1.dp, singleColor.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .testTag("ai_md_banner_${cleanUri.substringAfterLast('/')}")
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = drawableRes),
                        contentDescription = alt.ifBlank { null },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = 0.82f }
                    )
                    if (alt.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            bgColor.copy(alpha = 0.84f)
                                        )
                                    )
                                )
                        )
                        Text(
                            text = alt,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = singleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        cleanUri.startsWith("coin://", ignoreCase = true) -> {
            val symbol = cleanUri.substring(7).trim().uppercase(Locale.US)
            if (symbol.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = singleColor.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, singleColor.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (coinAvatarSlot != null) {
                            coinAvatarSlot(symbol)
                        } else {
                            DefaultCoinTickerBadge(symbol = symbol, sizeDp = 22)
                        }
                        Text(
                            text = alt.ifBlank { symbol },
                            style = AiSheetTextStyles.normalBold,
                            color = singleColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun rememberCoinInlineContent(
    markdown: String,
    coinAvatarSlot: (@Composable (symbol: String) -> Unit)?
): Map<String, InlineTextContent> {
    val symbols = remember(markdown) {
        mdInlineCoinImageRegex.findAll(markdown)
            .mapNotNull { match ->
                match.groupValues[2].trim().uppercase(Locale.US).takeIf { it.isNotEmpty() }
            }
            .distinct()
            .toList()
    }
    if (symbols.isEmpty()) return emptyMap()
    return symbols.associate { symbol ->
        "coin_$symbol" to InlineTextContent(
            placeholder = Placeholder(
                width = 24.sp,
                height = 22.sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center
            )
        ) {
            Box(
                modifier = Modifier.padding(end = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (coinAvatarSlot != null) {
                    coinAvatarSlot(symbol)
                } else {
                    DefaultCoinTickerBadge(symbol = symbol, sizeDp = 18)
                }
            }
        }
    }
}

@Composable
private fun DefaultCoinTickerBadge(
    symbol: String,
    sizeDp: Int = 20
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol.take(3).ifBlank { "?" },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (sizeDp * 0.42f).sp,
                lineHeight = (sizeDp * 0.5f).sp
            ),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1
        )
    }
}

@Composable
private fun MarkdownTableBlock(
    headers: List<String>,
    rows: List<List<String>>,
    codeBg: Color,
    inlineContent: Map<String, InlineTextContent> = emptyMap()
) {
    val singleColor = MaterialTheme.colorScheme.surface
    val accentContainer = MaterialTheme.colorScheme.secondaryContainer
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = singleColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, singleColor.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_md_table")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .background(accentContainer.copy(alpha = 0.18f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                headers.forEach { header ->
                    Text(
                        text = parseRichInlineMarkdown(header, codeBg, singleColor),
                        inlineContent = inlineContent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = singleColor,
                        modifier = Modifier.widthIn(min = 84.dp, max = 180.dp)
                    )
                }
            }
            rows.forEachIndexed { rowIndex, row ->
                HorizontalDivider(
                    thickness = 1.dp,
                    color = singleColor.copy(alpha = 0.08f)
                )
                Row(
                    modifier = Modifier
                        .background(
                            if (rowIndex % 2 == 1) singleColor.copy(alpha = 0.03f) else Color.Transparent
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    headers.indices.forEach { colIdx ->
                        val cell = row.getOrNull(colIdx).orEmpty()
                        Text(
                            text = parseRichInlineMarkdown(cell, codeBg, singleColor),
                            inlineContent = inlineContent,
                            style = AiSheetTextStyles.normal.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = singleColor.copy(alpha = 0.88f),
                            modifier = Modifier.widthIn(min = 84.dp, max = 180.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun extractSymbolFromAppUrl(url: String): String? {
    val clean = url.trim()
    if (!clean.startsWith("app://", ignoreCase = true)) return null
    val segments = clean.substring(6).trim('/').split('/').filter { it.isNotBlank() }
    val candidate = segments.getOrNull(1)?.uppercase(Locale.US) ?: return null
    return candidate.takeIf { it != "NEW" && it != "ANY" && it.length in 2..10 }
}

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    var checklistCounter = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code or math block (```lang ... ```)
        if (trimmed.startsWith("```")) {
            val language = trimmed.removePrefix("```").trim().takeIf { it.isNotEmpty() }
            i++
            val codeLines = mutableListOf<String>()
            while (i < lines.size) {
                val candidateTrim = lines[i].trim()
                if (candidateTrim.startsWith("```")) {
                    i++
                    break
                }
                codeLines.add(lines[i])
                i++
            }
            val rawCode = codeLines.joinToString("\n").trimEnd()
            if (rawCode.isNotBlank()) {
                val isMathFence = language.equals("math", ignoreCase = true) ||
                    language.equals("latex", ignoreCase = true) ||
                    language.equals("tex", ignoreCase = true)
                if (isMathFence) {
                    val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(rawCode)
                    if (formatted.isNotEmpty()) {
                        blocks.add(MarkdownBlock.FormulaBlock(formatted))
                    }
                } else {
                    blocks.add(MarkdownBlock.CodeBlock(language = language, code = rawCode))
                }
            }
            continue
        }

        // Display LaTeX formula block ($$...$$)
        if (trimmed.startsWith("$$")) {
            val closeIdx = trimmed.indexOf("$$", startIndex = 2)
            if (closeIdx >= 2) {
                val rawFormula = trimmed.substring(2, closeIdx).trim()
                val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(rawFormula)
                if (formatted.isNotEmpty()) {
                    blocks.add(MarkdownBlock.FormulaBlock(formatted))
                }
                val trailing = trimmed.substring(closeIdx + 2).trim()
                if (trailing.isNotEmpty()) {
                    val (cleanTrailing, trailingActions) = extractActionsFromLine(trailing)
                    if (cleanTrailing.isNotEmpty() || trailingActions.isNotEmpty()) {
                        blocks.add(MarkdownBlock.Paragraph(cleanTrailing, trailingActions))
                    }
                }
                i++
                continue
            } else {
                val formulaLines = mutableListOf<String>()
                val firstPart = trimmed.removePrefix("$$").trim()
                if (firstPart.isNotEmpty()) formulaLines.add(firstPart)
                i++
                while (i < lines.size) {
                    val lineTrim = lines[i].trim()
                    val endPos = lineTrim.indexOf("$$")
                    if (endPos >= 0) {
                        val beforeClose = lineTrim.substring(0, endPos).trim()
                        if (beforeClose.isNotEmpty()) formulaLines.add(beforeClose)
                        i++
                        break
                    }
                    if (lineTrim.isNotEmpty()) formulaLines.add(lineTrim)
                    i++
                }
                val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(formulaLines.joinToString("\n"))
                if (formatted.isNotEmpty()) {
                    blocks.add(MarkdownBlock.FormulaBlock(formatted))
                }
                continue
            }
        }

        // Bracketed display LaTeX formula block (\[...\])
        if (trimmed.startsWith("\\[")) {
            val closeIdx = trimmed.indexOf("\\]", startIndex = 2)
            if (closeIdx >= 2) {
                val rawFormula = trimmed.substring(2, closeIdx).trim()
                val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(rawFormula)
                if (formatted.isNotEmpty()) {
                    blocks.add(MarkdownBlock.FormulaBlock(formatted))
                }
                i++
                continue
            } else {
                val formulaLines = mutableListOf<String>()
                val firstPart = trimmed.removePrefix("\\[").trim()
                if (firstPart.isNotEmpty()) formulaLines.add(firstPart)
                i++
                while (i < lines.size) {
                    val lineTrim = lines[i].trim()
                    val endPos = lineTrim.indexOf("\\]")
                    if (endPos >= 0) {
                        val beforeClose = lineTrim.substring(0, endPos).trim()
                        if (beforeClose.isNotEmpty()) formulaLines.add(beforeClose)
                        i++
                        break
                    }
                    if (lineTrim.isNotEmpty()) formulaLines.add(lineTrim)
                    i++
                }
                val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(formulaLines.joinToString("\n"))
                if (formatted.isNotEmpty()) {
                    blocks.add(MarkdownBlock.FormulaBlock(formatted))
                }
                continue
            }
        }

        // Horizontal rule
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // Standalone image banner
        val imageMatch = mdImageRegex.matchEntire(trimmed)
        if (imageMatch != null) {
            blocks.add(
                MarkdownBlock.ImageBanner(
                    alt = imageMatch.groupValues[1].trim(),
                    uri = imageMatch.groupValues[2].trim()
                )
            )
            i++
            continue
        }

        // Heading (# through ######, stripped cleanly and clamped to visual levels 1..3)
        if (trimmed.startsWith("#")) {
            val rawHashes = trimmed.takeWhile { it == '#' }.length
            val level = rawHashes.coerceIn(1, 3)
            val headingText = trimmed.drop(rawHashes).trim()
            if (headingText.isNotEmpty()) {
                blocks.add(MarkdownBlock.Heading(level = level, text = headingText))
            }
            i++
            continue
        }

        // Markdown Table (header + separator + data rows)
        if (trimmed.contains('|') && i + 1 < lines.size && mdTableSeparatorRegex.matches(lines[i + 1].trim())) {
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowTrim = lines[i].trim()
                if (rowTrim.isEmpty() || !rowTrim.contains('|')) break
                rows.add(splitTableRow(rowTrim))
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
            }
            continue
        }

        // Blockquote (> ...)
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            val quoteActions = mutableListOf<MarkdownActionToken>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                val content = lines[i].trim().removePrefix(">").trim()
                val (cleanText, foundActions) = extractActionsFromLine(content)
                if (cleanText.isNotEmpty()) quoteLines.add(cleanText)
                quoteActions.addAll(foundActions)
                i++
            }
            if (quoteLines.isNotEmpty() || quoteActions.isNotEmpty()) {
                blocks.add(MarkdownBlock.QuoteCard(lines = quoteLines, actions = quoteActions))
            }
            continue
        }

        // Checklist item (- [ ] / - [x])
        val checklistMatch = mdChecklistRegex.matchEntire(trimmed)
        if (checklistMatch != null) {
            val checked = checklistMatch.groupValues[1].equals("x", ignoreCase = true)
            val text = checklistMatch.groupValues[2].trim()
            val key = "chk_${checklistCounter++}"
            blocks.add(MarkdownBlock.ChecklistItem(key = key, defaultChecked = checked, text = text))
            i++
            continue
        }

        // Bullet list item (- / *)
        val bulletMatch = mdBulletRegex.matchEntire(trimmed)
        if (bulletMatch != null) {
            val (cleanText, actions) = extractActionsFromLine(bulletMatch.groupValues[1].trim())
            if (cleanText.isEmpty() && actions.isNotEmpty()) {
                blocks.add(MarkdownBlock.ActionRow(actions))
            } else {
                blocks.add(MarkdownBlock.BulletItem(text = cleanText, actions = actions))
            }
            i++
            continue
        }

        // Ordered list item (1. ...)
        val orderedMatch = mdOrderedRegex.matchEntire(trimmed)
        if (orderedMatch != null) {
            val number = orderedMatch.groupValues[1]
            val (cleanText, actions) = extractActionsFromLine(orderedMatch.groupValues[2].trim())
            blocks.add(MarkdownBlock.OrderedItem(number = number, text = cleanText, actions = actions))
            i++
            continue
        }

        // Action-only line (e.g., "[Ver gráfico BTC](app://chart/BTC) [Registrar](app://trade/BTC)")
        val (cleanSingle, singleActions) = extractActionsFromLine(trimmed)
        if (singleActions.isNotEmpty() && cleanSingle.replace("|", "").replace("•", "").isBlank()) {
            blocks.add(MarkdownBlock.ActionRow(singleActions))
            i++
            continue
        }

        // Paragraph (accumulate consecutive plain lines)
        val paragraphLines = mutableListOf<String>()
        val paragraphActions = mutableListOf<MarkdownActionToken>()
        while (i < lines.size) {
            val candidate = lines[i].trim()
            if (candidate.isEmpty() ||
                candidate.startsWith("#") ||
                candidate.startsWith(">") ||
                candidate.startsWith("```") ||
                candidate.startsWith("$$") ||
                candidate.startsWith("\\[") ||
                candidate == "---" ||
                mdImageRegex.matches(candidate) ||
                mdChecklistRegex.matches(candidate) ||
                mdBulletRegex.matches(candidate) ||
                mdOrderedRegex.matches(candidate) ||
                (candidate.contains('|') && i + 1 < lines.size && mdTableSeparatorRegex.matches(lines[i + 1].trim()))
            ) {
                break
            }
            val (cleanLine, lineActions) = extractActionsFromLine(candidate)
            if (lineActions.isNotEmpty() && cleanLine.replace("|", "").replace("•", "").isBlank()) {
                break
            }
            if (cleanLine.isNotEmpty()) paragraphLines.add(cleanLine)
            paragraphActions.addAll(lineActions)
            i++
        }
        if (paragraphLines.isNotEmpty() || paragraphActions.isNotEmpty()) {
            blocks.add(
                MarkdownBlock.Paragraph(
                    text = paragraphLines.joinToString(" "),
                    actions = paragraphActions
                )
            )
        }
    }

    return blocks
}

private fun extractActionsFromLine(line: String): Pair<String, List<MarkdownActionToken>> {
    val actions = mutableListOf<MarkdownActionToken>()
    val cleaned = mdLinkRegex.replace(line) { match ->
        val label = match.groupValues[1].trim()
        val url = match.groupValues[2].trim()
        if (label.isNotEmpty() && url.isNotEmpty()) {
            actions.add(MarkdownActionToken(label = label, url = url))
        }
        ""
    }.replace(Regex("""\s{2,}"""), " ").trim()
    return cleaned to actions
}

private fun splitTableRow(line: String): List<String> {
    val trimmed = line.trim().removePrefix("|").removeSuffix("|")
    return trimmed.split('|').map { it.trim() }
}

fun parseRichInlineMarkdown(
    raw: String,
    codeBackground: Color,
    codeTextColor: Color
): AnnotatedString = buildAnnotatedString {
    appendRichInline(raw, codeBackground, codeTextColor)
}

private fun AnnotatedString.Builder.appendRichInline(
    raw: String,
    codeBackground: Color,
    codeTextColor: Color
) {
    var i = 0
    val n = raw.length
    while (i < n) {
        val inlineCoinMatch = if (raw[i] == '!') mdInlineCoinImageRegex.matchAt(raw, i) else null
        when {
            inlineCoinMatch != null -> {
                val altText = inlineCoinMatch.groupValues[1].trim()
                val sym = inlineCoinMatch.groupValues[2].trim().uppercase(Locale.US)
                if (sym.isNotEmpty()) {
                    appendInlineContent("coin_$sym", altText.ifBlank { sym })
                    val nextIdx = inlineCoinMatch.range.last + 1
                    val remaining = if (nextIdx < n) raw.substring(nextIdx) else ""
                    val remainingClean = remaining.trimStart('*', '`', ' ', '\t')
                    val duplicatesAlt = altText.isNotBlank() &&
                        remainingClean.startsWith(altText, ignoreCase = true)
                    if (altText.isNotBlank() && !duplicatesAlt) {
                        append(" ")
                        append(altText)
                    }
                    i = nextIdx
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw[i] == '`' -> {
                val close = raw.indexOf('`', i + 1)
                if (close > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            background = codeBackground,
                            color = codeTextColor
                        )
                    ) {
                        append(" ")
                        append(raw.substring(i + 1, close))
                        append(" ")
                    }
                    i = close + 1
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw.startsWith("$$", i) -> {
                val close = raw.indexOf("$$", i + 2)
                if (close > i + 2) {
                    val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw.substring(i + 2, close))
                    if (formatted.isNotEmpty()) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBackground,
                                color = codeTextColor
                            )
                        ) {
                            append(" ")
                            appendFormulaInline(formatted, codeTextColor)
                            append(" ")
                        }
                    }
                    i = close + 2
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw.startsWith("\\(", i) -> {
                val close = AiMathMarkdownFormatter.findParenInlineLatexEnd(raw, i)
                if (close != null && close > i + 2) {
                    val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw.substring(i + 2, close))
                    if (formatted.isNotEmpty()) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBackground,
                                color = codeTextColor
                            )
                        ) {
                            append(" ")
                            appendFormulaInline(formatted, codeTextColor)
                            append(" ")
                        }
                    }
                    i = close + 2
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw[i] == '$' -> {
                val close = AiMathMarkdownFormatter.findInlineLatexEnd(raw, i)
                if (close != null && close > i + 1) {
                    val formatted = AiMathMarkdownFormatter.formatLatexToReadableMath(raw.substring(i + 1, close))
                    if (formatted.isNotEmpty()) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBackground,
                                color = codeTextColor
                            )
                        ) {
                            append(" ")
                            appendFormulaInline(formatted, codeTextColor)
                            append(" ")
                        }
                    }
                    i = close + 1
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw.startsWith("\\$", i) -> {
                append('$')
                i += 2
            }
            raw.startsWith("**", i) -> {
                val close = raw.indexOf("**", i + 2)
                if (close > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        appendRichInline(raw.substring(i + 2, close), codeBackground, codeTextColor)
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
                        appendRichInline(raw.substring(i + 2, close), codeBackground, codeTextColor)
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
                        appendRichInline(raw.substring(i + 1, close), codeBackground, codeTextColor)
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
                        appendRichInline(raw.substring(i + 1, close), codeBackground, codeTextColor)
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
