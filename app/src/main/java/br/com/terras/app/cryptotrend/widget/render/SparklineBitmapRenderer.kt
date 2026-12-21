package br.com.terras.app.cryptotrend.widget.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * Generates compact, anti-aliased sparkline bitmaps off the main thread for Glance widgets.
 * Keeping dimensions bounded ensures we stay well below RemoteViews bitmap memory caps.
 */
object SparklineBitmapRenderer {

    fun render(
        points: List<Double>,
        widthPx: Int,
        heightPx: Int,
        lineColor: Int,
        fillArea: Boolean = true,
        strokeWidthPx: Float = 3.5f
    ): Bitmap? {
        val clean = points.filter { it.isFinite() }
        if (clean.size < 2 || widthPx <= 4 || heightPx <= 4) return null

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val minVal = clean.minOrNull() ?: return null
        val maxVal = clean.maxOrNull() ?: return null
        val range = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0

        val padX = strokeWidthPx
        val padTop = strokeWidthPx + 2f
        val padBottom = strokeWidthPx + 2f
        val usableW = (widthPx - padX * 2f).coerceAtLeast(1f)
        val usableH = (heightPx - padTop - padBottom).coerceAtLeast(1f)

        val linePath = Path()
        val areaPath = Path()
        val lastIdx = clean.lastIndex.toFloat()

        clean.forEachIndexed { index, value ->
            val x = padX + (index / lastIdx) * usableW
            val norm = ((value - minVal) / range).toFloat()
            val y = if (maxVal == minVal) {
                heightPx / 2f
            } else {
                padTop + (1f - norm) * usableH
            }
            if (index == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, heightPx.toFloat())
                areaPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
        }

        if (fillArea) {
            areaPath.lineTo(padX + usableW, heightPx.toFloat())
            areaPath.close()
            val alphaTop = ((0x48 shl 24) or (lineColor and 0x00FFFFFF))
            val alphaBottom = (lineColor and 0x00FFFFFF)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f,
                    padTop,
                    0f,
                    heightPx.toFloat(),
                    alphaTop,
                    alphaBottom,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(areaPath, fillPaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, strokePaint)
        return bitmap
    }

    /**
     * Neutral dashed horizontal line rendered when portfolio privacy mode is active.
     */
    fun renderPrivacyLine(
        widthPx: Int,
        heightPx: Int,
        color: Int
    ): Bitmap? {
        if (widthPx <= 4 || heightPx <= 4) return null
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val y = heightPx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
        }
        canvas.drawLine(6f, y, (widthPx - 6).toFloat(), y, paint)
        return bitmap
    }

    /**
     * Renders a clean horizontal segmented allocation bar for the top 3 portfolio holdings.
     */
    fun renderAllocationBar(
        sharesPercent: List<Double>,
        colors: List<Int>,
        trackColor: Int,
        widthPx: Int,
        heightPx: Int
    ): Bitmap? {
        if (widthPx <= 8 || heightPx <= 2) return null
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = heightPx / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        canvas.drawRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radius, radius, bgPaint)

        val clipPath = Path().apply {
            addRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radius, radius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val gapPx = 3f
        var cursorX = 0f
        sharesPercent.forEachIndexed { idx, pct ->
            val fraction = (pct / 100.0).coerceIn(0.0, 1.0).toFloat()
            val segW = (widthPx * fraction) - if (idx < sharesPercent.lastIndex) gapPx else 0f
            if (segW > 1f) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.getOrElse(idx) { trackColor }
                }
                canvas.drawRect(cursorX, 0f, cursorX + segW, heightPx.toFloat(), paint)
            }
            cursorX += (widthPx * fraction)
        }
        canvas.restore()
        return bitmap
    }
}
