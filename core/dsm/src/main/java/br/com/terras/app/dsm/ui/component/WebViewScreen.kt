package br.com.terras.app.dsm.ui.component

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.com.terras.app.cryptotrend.core.dsm.R
import java.net.URI
import java.util.Locale

object WebViewUrlValidator {

    /**
     * Allows strictly HTTPS URLs with a valid host and no embedded credentials.
     * Blocks `javascript:`, `file://`, `content://`, `data:`, `intent://`, and cleartext `http://`.
     */
    fun sanitizeHttpsWebUrl(rawUrl: String?): String? = sanitizeUrl(rawUrl, allowHttp = false)

    /**
     * Allows HTTPS or HTTP web URLs with a valid host and no embedded credentials
     * for delegating to external browsers or image loaders.
     */
    fun sanitizeExternalHttpUrl(rawUrl: String?): String? = sanitizeUrl(rawUrl, allowHttp = true)

    private fun sanitizeUrl(rawUrl: String?, allowHttp: Boolean): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it.isWhitespace() }) {
            return null
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return null
        val schemeAllowed = scheme == "https" || (allowHttp && scheme == "http")
        if (!schemeAllowed) return null

        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty() || !parsed.rawUserInfo.isNullOrEmpty()) {
            return null
        }
        return trimmed
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(url: String) {
    val safeUrl = remember(url) { WebViewUrlValidator.sanitizeHttpsWebUrl(url) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        if (safeUrl == null) {
            Text(
                text = stringResource(R.string.webview_unsafe_url_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .testTag("webview_blocked_notice")
            )
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("webview_content"),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.safeBrowsingEnabled = true
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString()
                                return WebViewUrlValidator.sanitizeHttpsWebUrl(nextUrl) == null
                            }
                        }
                    }
                },
                update = { webView ->
                    if (webView.tag != safeUrl) {
                        webView.tag = safeUrl
                        webView.loadUrl(safeUrl)
                    }
                }
            )
        }
    }
}