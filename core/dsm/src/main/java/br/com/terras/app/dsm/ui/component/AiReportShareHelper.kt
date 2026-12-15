package br.com.terras.app.dsm.ui.component

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object AiReportPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 40f
    private const val MARGIN_TOP = 40f
    private const val CONTENT_BOTTOM = 788f
    private const val FOOTER_Y = 814f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN_H * 2).toInt()
    private const val SHARED_REPORTS_DIR = "shared_reports"
    private const val MAX_CACHED_PDF_AGE_MS = 24 * 60 * 60 * 1000L

    suspend fun exportToUri(
        context: Context,
        data: ShareableAiReportData,
        labels: ShareReportLabels
    ): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, SHARED_REPORTS_DIR).apply { mkdirs() }
        pruneOldFiles(dir)
        val outFile = File(dir, AiReportShareFormatter.buildPdfFileName(data))
        val document = buildPdfDocument(data, labels)
        try {
            FileOutputStream(outFile).use { stream ->
                document.writeTo(stream)
            }
        } finally {
            document.close()
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private fun pruneOldFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - MAX_CACHED_PDF_AGE_MS
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    private fun buildPdfDocument(
        data: ShareableAiReportData,
        labels: ShareReportLabels
    ): PdfDocument {
        val doc = PdfDocument()
        val palette = PdfPalette()
        val cursor = PdfCursor(doc = doc, palette = palette, labels = labels)

        cursor.drawHeader(data)

        val cleanHeadline = AiReportShareFormatter.cleanInlineMarkdownForShare(data.headline).trim()
        if (cleanHeadline.isNotEmpty()) {
            cursor.drawLayoutText(
                text = cleanHeadline,
                paint = palette.headlinePaint,
                spacingBottom = 10f
            )
        }

        if (data.markdown.isNotBlank()) {
            cursor.drawMarkdownBlocks(
                markdown = data.markdown,
                checkedItemKeys = data.checkedItemKeys,
                keyPrefix = ""
            )
        }

        val completedTurns = data.followUpTurns.filter {
            !it.isStreaming && it.errorMessage == null && it.answerMarkdown.isNotBlank()
        }
        if (completedTurns.isNotEmpty()) {
            cursor.addSpace(10f)
            cursor.drawDivider()
            cursor.addSpace(6f)
            cursor.drawLayoutText(
                text = labels.followUpSectionTitle,
                paint = palette.sectionHeadingPaint,
                spacingBottom = 8f
            )
            completedTurns.forEach { turn ->
                cursor.drawQuestionCallout("${labels.youLabel}: ${turn.question.trim()}")
                AiReportShareFormatter.verdictLabel(turn.dayTradeVerdict, labels)?.let { verdict ->
                    cursor.drawPill(verdict, palette.accentBgPaint, palette.accentTextPaint)
                    cursor.addSpace(6f)
                }
                cursor.drawMarkdownBlocks(
                    markdown = turn.answerMarkdown,
                    checkedItemKeys = data.checkedItemKeys,
                    keyPrefix = "${turn.id}_"
                )
                if (turn.groundingSources.isNotEmpty()) {
                    val sourcesLine = turn.groundingSources.take(5).joinToString(" • ") { src ->
                        val label = src.domain?.takeIf { it.isNotBlank() } ?: src.title
                        "$label (${src.uri})"
                    }
                    cursor.drawLayoutText(
                        text = "${labels.sourcesLabel}: $sourcesLine",
                        paint = palette.metaPaint,
                        spacingBottom = 8f
                    )
                }
                cursor.addSpace(6f)
            }
        }

        cursor.finishCurrentPage()
        return doc
    }

    private class PdfPalette {
        val pageBgPaint = Paint().apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0284C7.toInt()
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF475569.toInt()
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 10.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF475569.toInt()
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 9.2f
            typeface = Typeface.MONOSPACE
        }
        val accentTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0369A1.toInt()
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val accentBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE0F2FE.toInt()
            style = Paint.Style.FILL
        }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            style = Paint.Style.FILL
        }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val quoteAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0284C7.toInt()
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint().apply {
            color = 0xFFE2E8F0.toInt()
            strokeWidth = 0.9f
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            textSize = 8.5f
        }
    }

    private class PdfCursor(
        private val doc: PdfDocument,
        private val palette: PdfPalette,
        private val labels: ShareReportLabels
    ) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var y = MARGIN_TOP

        private val canvas: Canvas
            get() {
                if (currentPage == null) startNewPage()
                return currentPage!!.canvas
            }

        private fun startNewPage() {
            finishCurrentPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = doc.startPage(info)
            page.canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), palette.pageBgPaint)
            currentPage = page
            y = MARGIN_TOP
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            page.canvas.drawLine(MARGIN_H, FOOTER_Y - 14f, PAGE_WIDTH - MARGIN_H, FOOTER_Y - 14f, palette.dividerPaint)
            val footerText = String.format(br.com.terras.app.common.defaultContentLocale(), labels.pageFooterPattern, pageNumber)
            page.canvas.drawText(footerText, MARGIN_H, FOOTER_Y, palette.footerPaint)
            doc.finishPage(page)
            currentPage = null
        }

        private fun ensureSpace(height: Float) {
            if (currentPage == null) {
                startNewPage()
                return
            }
            if (y + height > CONTENT_BOTTOM) {
                startNewPage()
            }
        }

        fun addSpace(height: Float) {
            if (currentPage != null) {
                y = (y + height).coerceAtMost(CONTENT_BOTTOM)
            }
        }

        fun drawHeader(data: ShareableAiReportData) {
            ensureSpace(88f)
            canvas.drawText("CRYPTOTREND AI", MARGIN_H, y + 10f, palette.brandPaint)
            y += 18f

            if (data.sheetTitle.isNotBlank()) {
                drawLayoutText(data.sheetTitle.trim(), palette.titlePaint, spacingBottom = 3f)
            }
            if (data.contextSubtitle.isNotBlank()) {
                drawLayoutText(data.contextSubtitle.trim(), palette.subtitlePaint, spacingBottom = 8f)
            }
            val metaItems = buildList {
                if (data.statusLabel.isNotBlank()) add(data.statusLabel.trim())
                data.metaLabels.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
            }
            if (metaItems.isNotEmpty()) {
                drawPill(metaItems.joinToString("  •  "), palette.accentBgPaint, palette.accentTextPaint)
                addSpace(8f)
            }
            drawDivider()
            addSpace(8f)
        }

        fun drawDivider() {
            ensureSpace(8f)
            canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, palette.dividerPaint)
            y += 6f
        }

        fun drawPill(text: String, bgPaint: Paint, textPaint: TextPaint) {
            val layout = buildStaticLayout(text, textPaint, CONTENT_WIDTH - 20)
            val boxH = layout.height + 10f
            val boxW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) }
                ?.plus(20f)
                ?.coerceAtMost(CONTENT_WIDTH.toFloat())
                ?: 120f
            ensureSpace(boxH + 4f)
            val rect = RectF(MARGIN_H, y, MARGIN_H + boxW, y + boxH)
            canvas.drawRoundRect(rect, 8f, 8f, bgPaint)
            canvas.save()
            canvas.translate(MARGIN_H + 10f, y + 5f)
            layout.draw(canvas)
            canvas.restore()
            y += boxH
        }

        fun drawQuestionCallout(question: String) {
            val innerWidth = CONTENT_WIDTH - 24
            val layout = buildStaticLayout(question, palette.subHeadingPaint, innerWidth)
            val boxH = layout.height + 16f
            ensureSpace(boxH + 8f)
            val rect = RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + boxH)
            canvas.drawRoundRect(rect, 8f, 8f, palette.accentBgPaint)
            canvas.save()
            canvas.translate(MARGIN_H + 12f, y + 8f)
            layout.draw(canvas)
            canvas.restore()
            y += boxH + 8f
        }

        fun drawMarkdownBlocks(
            markdown: String,
            checkedItemKeys: Set<String>,
            keyPrefix: String
        ) {
            val blocks = parseMarkdownBlocks(markdown)
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val text = AiReportShareFormatter.cleanInlineMarkdownForShare(block.text).trim()
                        if (text.isNotEmpty()) {
                            val paint = if (block.level <= 2) palette.sectionHeadingPaint else palette.subHeadingPaint
                            addSpace(4f)
                            drawLayoutText(text, paint, spacingBottom = 5f)
                        }
                    }
                    is MarkdownBlock.Paragraph -> {
                        val text = AiReportShareFormatter.cleanInlineMarkdownForShare(block.text).trim()
                        if (text.isNotEmpty()) {
                            drawLayoutText(text, palette.bodyPaint, spacingBottom = 7f)
                        }
                    }
                    is MarkdownBlock.BulletItem -> {
                        val text = AiReportShareFormatter.cleanInlineMarkdownForShare(block.text).trim()
                        if (text.isNotEmpty()) {
                            drawIndentedText("•", text, palette.bodyPaint, spacingBottom = 5f)
                        }
                    }
                    is MarkdownBlock.OrderedItem -> {
                        val text = AiReportShareFormatter.cleanInlineMarkdownForShare(block.text).trim()
                        if (text.isNotEmpty()) {
                            drawIndentedText("${block.number}.", text, palette.bodyPaint, spacingBottom = 5f)
                        }
                    }
                    is MarkdownBlock.ChecklistItem -> {
                        val fullKey = "$keyPrefix${block.key}"
                        val isChecked = if (block.defaultChecked) {
                            fullKey !in checkedItemKeys
                        } else {
                            fullKey in checkedItemKeys
                        }
                        val mark = if (isChecked) "[✓]" else "[ ]"
                        val text = AiReportShareFormatter.cleanInlineMarkdownForShare(block.text).trim()
                        if (text.isNotEmpty()) {
                            drawIndentedText(mark, text, palette.bodyPaint, spacingBottom = 5f)
                        }
                    }
                    is MarkdownBlock.QuoteCard -> {
                        val joined = block.lines
                            .map { AiReportShareFormatter.cleanInlineMarkdownForShare(it).trim() }
                            .filter { it.isNotEmpty() }
                            .joinToString("\n")
                        if (joined.isNotEmpty()) {
                            drawQuoteBox(joined)
                        }
                    }
                    is MarkdownBlock.FormulaBlock -> {
                        val clean = AiReportShareFormatter.cleanFormulaMarkers(block.formula)
                        if (clean.isNotEmpty()) {
                            drawBoxedMono("${labels.formulaLabel}: $clean")
                        }
                    }
                    is MarkdownBlock.CodeBlock -> {
                        if (block.code.isNotBlank()) {
                            val prefix = block.language?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
                                ?: labels.codeLabel
                            drawBoxedMono("[$prefix]\n${block.code.trimEnd()}")
                        }
                    }
                    is MarkdownBlock.Table -> {
                        drawTable(block.headers, block.rows)
                    }
                    is MarkdownBlock.ImageBanner -> {
                        if (block.uri.startsWith("coin://", ignoreCase = true)) {
                            val label = block.alt.trim().ifBlank { block.uri.substring(7).trim().uppercase(Locale.US) }
                            if (label.isNotEmpty()) {
                                drawLayoutText(label, palette.subHeadingPaint, spacingBottom = 5f)
                            }
                        }
                    }
                    MarkdownBlock.Divider -> drawDivider()
                    is MarkdownBlock.ActionRow -> Unit
                }
            }
        }

        fun drawLayoutText(
            text: String,
            paint: TextPaint,
            spacingBottom: Float = 6f
        ) {
            val layout = buildStaticLayout(text, paint, CONTENT_WIDTH)
            ensureSpace(layout.height + spacingBottom)
            canvas.save()
            canvas.translate(MARGIN_H, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + spacingBottom
        }

        private fun drawIndentedText(
            prefix: String,
            text: String,
            paint: TextPaint,
            spacingBottom: Float = 5f
        ) {
            val prefixWidth = 22f
            val layout = buildStaticLayout(text, paint, (CONTENT_WIDTH - prefixWidth).toInt())
            ensureSpace(layout.height + spacingBottom)
            canvas.drawText(prefix, MARGIN_H + 2f, y + paint.textSize, palette.subHeadingPaint)
            canvas.save()
            canvas.translate(MARGIN_H + prefixWidth, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + spacingBottom
        }

        private fun drawQuoteBox(text: String) {
            val layout = buildStaticLayout(text, palette.bodyPaint, CONTENT_WIDTH - 28)
            val boxH = layout.height + 16f
            ensureSpace(boxH + 8f)
            val rect = RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + boxH)
            canvas.drawRoundRect(rect, 8f, 8f, palette.cardBgPaint)
            canvas.drawRoundRect(rect, 8f, 8f, palette.cardBorderPaint)
            val bar = RectF(MARGIN_H + 8f, y + 8f, MARGIN_H + 11f, y + boxH - 8f)
            canvas.drawRoundRect(bar, 2f, 2f, palette.quoteAccentPaint)
            canvas.save()
            canvas.translate(MARGIN_H + 18f, y + 8f)
            layout.draw(canvas)
            canvas.restore()
            y += boxH + 8f
        }

        private fun drawBoxedMono(text: String) {
            val layout = buildStaticLayout(text, palette.monoPaint, CONTENT_WIDTH - 20)
            val boxH = layout.height + 14f
            ensureSpace(boxH + 8f)
            val rect = RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + boxH)
            canvas.drawRoundRect(rect, 8f, 8f, palette.cardBgPaint)
            canvas.drawRoundRect(rect, 8f, 8f, palette.cardBorderPaint)
            canvas.save()
            canvas.translate(MARGIN_H + 10f, y + 7f)
            layout.draw(canvas)
            canvas.restore()
            y += boxH + 8f
        }

        private fun drawTable(headers: List<String>, rows: List<List<String>>) {
            if (headers.isEmpty()) return
            val colCount = headers.size
            val colWidth = (CONTENT_WIDTH / colCount).coerceAtLeast(54)

            fun drawRow(cells: List<String>, isHeader: Boolean) {
                val paint = if (isHeader) palette.subHeadingPaint else palette.bodyPaint
                val layouts = (0 until colCount).map { idx ->
                    val cellText = AiReportShareFormatter.cleanInlineMarkdownForShare(cells.getOrNull(idx).orEmpty())
                    buildStaticLayout(cellText.ifBlank { "—" }, paint, colWidth - 10)
                }
                val rowH = (layouts.maxOfOrNull { it.height } ?: 14) + 12f
                ensureSpace(rowH + 2f)
                val rect = RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + rowH)
                if (isHeader) {
                    canvas.drawRect(rect, palette.accentBgPaint)
                } else {
                    canvas.drawRect(rect, palette.cardBgPaint)
                }
                canvas.drawRect(rect, palette.cardBorderPaint)
                layouts.forEachIndexed { idx, layout ->
                    canvas.save()
                    canvas.translate(MARGIN_H + idx * colWidth + 5f, y + 6f)
                    layout.draw(canvas)
                    canvas.restore()
                }
                y += rowH
            }

            drawRow(headers, isHeader = true)
            rows.forEach { row -> drawRow(row, isHeader = false) }
            addSpace(8f)
        }

        private fun buildStaticLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
            val safeWidth = widthPx.coerceAtLeast(40)
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.12f)
                .setIncludePad(false)
                .build()
        }
    }
}

object AiReportShareDispatcher {

    fun shareAsText(
        context: Context,
        data: ShareableAiReportData,
        labels: ShareReportLabels,
        chooserTitle: String
    ): Boolean {
        val text = AiReportShareFormatter.formatPlainText(data, labels)
        if (text.isBlank()) return false
        val subject = data.headline.ifBlank { data.sheetTitle }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return launchChooser(context, sendIntent, chooserTitle)
    }

    suspend fun shareAsPdf(
        context: Context,
        data: ShareableAiReportData,
        labels: ShareReportLabels,
        chooserTitle: String
    ): Boolean {
        val uri = runCatching {
            AiReportPdfExporter.exportToUri(context, data, labels)
        }.getOrNull() ?: return false
        val subject = data.headline.ifBlank { data.sheetTitle }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(data.sheetTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return launchChooser(context, sendIntent, chooserTitle)
    }

    private fun launchChooser(
        context: Context,
        target: Intent,
        chooserTitle: String
    ): Boolean = runCatching {
        val chooser = Intent.createChooser(target, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.isSuccess
}
