package br.com.terras.app.portfolio.presentation.onchain

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Zero-permission QR Code scanner powered by Google Play Services Code Scanner.
 * Does NOT require android.permission.CAMERA in AndroidManifest.xml.
 */
object QrWalletScanner {

    fun scanQrAddress(
        context: Context,
        onResult: (String) -> Unit,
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
                    val rawValue = barcode.rawValue?.trim().orEmpty()
                    if (rawValue.isNotEmpty()) {
                        onResult(rawValue)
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
