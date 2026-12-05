package br.com.terras.app.dsm.ui.component

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

private fun WebView.destroySafely() {
    runCatching {
        stopLoading()
        webViewClient = WebViewClient()
        (parent as? ViewGroup)?.removeView(this)
        loadUrl("about:blank")
        onPause()
        removeAllViews()
        destroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(url: String) {
    val safeUrl = remember(url) { WebViewUrlValidator.sanitizeHttpsWebUrl(url) }
    val context = LocalContext.current
    var renderProcessCrashed by remember(safeUrl) { mutableStateOf(false) }
    var reloadAttempt by remember(safeUrl) { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        when {
            safeUrl == null -> {
                Text(
                    text = stringResource(R.string.webview_unsafe_url_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .testTag("webview_blocked_notice")
                )
            }

            renderProcessCrashed -> {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .testTag("webview_crash_recovery"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.webview_renderer_crashed_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            renderProcessCrashed = false
                            reloadAttempt += 1
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("webview_retry_button")
                    ) {
                        Text(text = stringResource(R.string.action_retry))
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("webview_open_browser_button")
                    ) {
                        Text(text = stringResource(R.string.webview_open_external_browser))
                    }
                }
            }

            else -> {
                key(safeUrl, reloadAttempt) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("webview_content"),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = true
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
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    setRendererPriorityPolicy(
                                        WebView.RENDERER_PRIORITY_BOUND,
                                        true
                                    )
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val nextUrl = request?.url?.toString()
                                        return WebViewUrlValidator.sanitizeHttpsWebUrl(nextUrl) == null
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        view?.destroySafely()
                                        renderProcessCrashed = true
                                        return true
                                    }
                                }
                            }
                        },
                        update = { webView ->
                            val expectedTag = "$safeUrl#$reloadAttempt"
                            if (webView.tag != expectedTag) {
                                webView.tag = expectedTag
                                webView.loadUrl(safeUrl)
                            }
                        },
                        onRelease = { webView ->
                            webView.destroySafely()
                        }
                    )
                }
            }
        }
    }
}