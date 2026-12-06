package br.com.terras.app.portfolio.presentation.onchain

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.ClipboardManager as ComposeClipboardManager

/**
 * Reliable Android clipboard reader for public wallet addresses.
 *
 * Unlike Compose's `LocalClipboardManager.getText()` (which returns null for HTML,
 * spanned, or URI clips copied from browsers, explorers, or chat apps), this reads
 * directly from Android's system [ClipboardManager] using `coerceToText(context)`
 * and falls back to Compose's clipboard manager.
 */
internal object ClipboardAddressReader {

    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200D\\uFEFF\\u2060\\u00AD]")
    private val MULTI_LINE_REGEX = Regex("[\\r\\n]+")

    fun readText(
        context: Context,
        composeClipboard: ComposeClipboardManager? = null
    ): String? {
        val systemText = readFromSystemClipboard(context)
        val raw = if (!systemText.isNullOrBlank()) {
            systemText
        } else {
            composeClipboard?.getText()?.text
        }
        return raw?.let(::sanitizePastedText)?.takeIf { it.isNotEmpty() }
    }

    /**
     * Cleans invisible Unicode formatting chars and line breaks while preserving spaces
     * between multiple words so seed phrases are still detected and blocked.
     */
    fun sanitizeInput(raw: String): String {
        val cleaned = raw
            .replace(INVISIBLE_CHARS_REGEX, "")
            .replace('\u00A0', ' ')
        if (!cleaned.contains('\n') && !cleaned.contains('\r')) {
            return cleaned
        }
        val lines = cleaned.split(MULTI_LINE_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            lines.isEmpty() -> ""
            lines.size == 1 -> lines.first()
            else -> lines.joinToString(" ")
        }
    }

    private fun sanitizePastedText(raw: String): String = sanitizeInput(raw).trim()

    private fun readFromSystemClipboard(context: Context): String? {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val clip = try {
            manager.primaryClip
        } catch (_: SecurityException) {
            null
        } ?: return null

        for (index in 0 until clip.itemCount) {
            val item = clip.getItemAt(index) ?: continue
            val directText = item.text?.toString()
            if (!directText.isNullOrBlank()) return directText

            val coercedText = try {
                item.coerceToText(context)?.toString()
            } catch (_: Throwable) {
                null
            }
            if (!coercedText.isNullOrBlank()) return coercedText

            val uriText = item.uri?.toString()
            if (!uriText.isNullOrBlank()) return uriText
        }
        return null
    }
}
