package br.com.terras.app.cryptotrend.widget.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import br.com.terras.app.network.di.DefaultHttpClient
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Caches small circular coin icons (64x64 PNG) on internal app storage so Glance widgets
 * can decode them rapidly into memory bitmaps without URI permission issues.
 */
@Singleton
class WidgetCoinIconCache @Inject constructor(
    @ApplicationContext private val context: Context,
    @DefaultHttpClient private val httpClient: HttpClient
) {
    private val cacheDir: File
        get() = File(context.filesDir, ICON_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private fun iconFile(coinId: String): File {
        val safeName = coinId.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .take(64)
            .ifEmpty { "coin" }
        return File(cacheDir, "$safeName.png")
    }

    suspend fun prefetchIcons(urlsByCoinId: Map<String, String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        urlsByCoinId.forEach { (coinId, url) ->
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
                !cleanUrl.startsWith("http://", ignoreCase = true)
            ) {
                return@forEach
            }
            val file = iconFile(coinId)
            if (file.exists() && file.length() > 0L && (now - file.lastModified()) < ICON_TTL_MS) {
                return@forEach
            }
            try {
                val bytes = httpClient.get(cleanUrl).readRawBytes()
                if (bytes.isEmpty()) return@forEach
                val decoded = decodeSampled(bytes, ICON_SIZE_PX) ?: return@forEach
                val circular = cropCircle(decoded, ICON_SIZE_PX)
                if (decoded !== circular) decoded.recycle()
                FileOutputStream(file).use { out ->
                    circular.compress(Bitmap.CompressFormat.PNG, 92, out)
                }
                circular.recycle()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep any previous cached file or fall back to letter badge
            }
        }
    }

    fun loadIconOrBadge(
        coinId: String,
        symbol: String,
        badgeBgColor: Int,
        badgeTextColor: Int
    ): Bitmap {
        val file = iconFile(coinId)
        if (file.exists() && file.length() > 0L) {
            val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            if (bitmap != null) return bitmap
        }
        return createLetterBadge(symbol, badgeBgColor, badgeTextColor)
    }

    private fun decodeSampled(bytes: ByteArray, targetSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > targetSize * 2 && bounds.outHeight / sample > targetSize * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun cropCircle(source: Bitmap, sizePx: Int): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        if (scaled !== source && scaled !== output) scaled.recycle()
        return output
    }

    companion object {
        private const val ICON_DIR_NAME = "widget_icons"
        private const val ICON_SIZE_PX = 64
        private const val ICON_TTL_MS = 7L * 24L * 60L * 60L * 1000L

        fun createLetterBadge(
            symbol: String,
            bgColor: Int = Color.parseColor("#232A32"),
            textColor: Int = Color.parseColor("#F8FAFC")
        ): Bitmap {
            val size = ICON_SIZE_PX
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val r = size / 2f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
            canvas.drawCircle(r, r, r, bgPaint)

            val label = symbol.trim().uppercase(Locale.US).take(1).ifEmpty { "?" }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = size * 0.44f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val y = r - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, r, y, textPaint)
            return bitmap
        }
    }
}
