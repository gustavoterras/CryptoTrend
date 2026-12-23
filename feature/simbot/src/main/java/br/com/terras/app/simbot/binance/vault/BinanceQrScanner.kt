package br.com.terras.app.simbot.binance.vault

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

data class BinanceQrPayload(
    val apiKey: String,
    val secretKey: String? = null
) {
    override fun toString(): String =
        "BinanceQrPayload(apiKeyLen=${apiKey.length}, hasSecret=${!secretKey.isNullOrBlank()})"
}

object BinanceQrParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(rawValue: String): BinanceQrPayload? {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val obj = runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            if (obj != null) {
                val apiKey = firstNonBlank(obj, "apiKey", "api_key", "key")
                val secret = firstNonBlank(obj, "secretKey", "apiSecret", "api_secret", "secret")
                if (!apiKey.isNullOrBlank()) {
                    return BinanceQrPayload(apiKey = apiKey, secretKey = secret)
                }
            }
        }

        // Plain API key string: strip internal whitespace/newlines from wrapped QR text
        val compact = trimmed.replace("\\s+".toRegex(), "")
        return if (compact.isNotEmpty()) BinanceQrPayload(apiKey = compact) else null
    }

    private fun firstNonBlank(obj: JsonObject, vararg keys: String): String? {
        for (key in keys) {
            val value = runCatching { obj[key]?.jsonPrimitive?.content }.getOrNull()?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }
}

/**
 * Zero-permission QR Code scanner powered by Google Play Services Code Scanner.
 * Does NOT require android.permission.CAMERA in AndroidManifest.xml.
 */
object BinanceQrScanner {

    fun scan(
        context: Context,
        onResult: (BinanceQrPayload) -> Unit,
        onError: (String?) -> Unit
    ) {
        try {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(context, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue.orEmpty()
                    val parsed = BinanceQrParser.parse(raw)
                    if (parsed != null) {
                        onResult(parsed)
                    }
                }
                .addOnCanceledListener {
                    // User dismissed scanner; no error feedback needed.
                }
                .addOnFailureListener { error ->
                    onError(error.localizedMessage)
                }
        } catch (t: Throwable) {
            onError(t.localizedMessage)
        }
    }
}
