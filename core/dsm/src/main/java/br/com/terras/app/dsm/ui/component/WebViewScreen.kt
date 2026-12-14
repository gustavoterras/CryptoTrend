@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.terras.app.dsm.ui.component

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.com.terras.app.cryptotrend.core.dsm.R
import kotlinx.coroutines.launch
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
        webChromeClient = null
        (parent as? ViewGroup)?.removeView(this)
        loadUrl("about:blank")
        onPause()
        removeAllViews()
        destroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    url: String,
    onBackPress: (() -> Unit)? = null
) {
    val safeUrl = remember(url) { WebViewUrlValidator.sanitizeHttpsWebUrl(url) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var renderProcessCrashed by remember(safeUrl) { mutableStateOf(false) }
    var reloadAttempt by remember(safeUrl) { mutableIntStateOf(0) }
    var currentUrl by remember(safeUrl) { mutableStateOf(safeUrl.orEmpty()) }
    var currentTitle by remember(safeUrl) { mutableStateOf("") }
    var loadProgress by remember(safeUrl) { mutableIntStateOf(0) }
    var canGoBack by remember(safeUrl) { mutableStateOf(false) }
    var webViewRef by remember(safeUrl) { mutableStateOf<WebView?>(null) }
    var showShareSheet by remember { mutableStateOf(false) }

    val activeShareUrl = remember(currentUrl, safeUrl) {
        WebViewUrlValidator.sanitizeExternalHttpUrl(currentUrl) ?: safeUrl
    }
    val currentHost = remember(activeShareUrl) {
        WebViewShareFormatter.extractHost(activeShareUrl.orEmpty())
    }
    val headerTitle = remember(currentTitle, currentHost) {
        currentTitle.trim()
            .takeIf { it.isNotBlank() && !it.equals("about:blank", ignoreCase = true) }
            ?: currentHost
    }

    BackHandler(enabled = canGoBack) {
        val view = webViewRef
        if (view != null && view.canGoBack()) {
            view.goBack()
        } else {
            canGoBack = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.surface,
                        navigationIconContentColor = MaterialTheme.colorScheme.surface,
                        actionIconContentColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        if (onBackPress != null) {
                            IconButton(
                                onClick = onBackPress,
                                modifier = Modifier.testTag("webview_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.webview_back_cd),
                                    tint = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    },
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            if (headerTitle.isNotBlank()) {
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.surface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (currentHost.isNotBlank() && !currentHost.equals(headerTitle, ignoreCase = true)) {
                                Text(
                                    text = currentHost,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        if (activeShareUrl != null) {
                            IconButton(
                                onClick = { showShareSheet = true },
                                modifier = Modifier.testTag("webview_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.news_share_button_cd),
                                    tint = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )
                if (loadProgress in 1..99 && !renderProcessCrashed && safeUrl != null) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        color = MaterialTheme.colorScheme.scrim,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .testTag("webview_progress_indicator")
                    )
                } else {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .navigationBarsPadding(),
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

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress.coerceIn(0, 100)
                                        }

                                        override fun onReceivedTitle(view: WebView?, title: String?) {
                                            val clean = title?.trim().orEmpty()
                                            if (clean.isNotBlank() && !clean.equals("about:blank", ignoreCase = true)) {
                                                currentTitle = clean
                                            }
                                        }
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val nextUrl = request?.url?.toString()
                                            return WebViewUrlValidator.sanitizeHttpsWebUrl(nextUrl) == null
                                        }

                                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                            val validUrl = WebViewUrlValidator.sanitizeHttpsWebUrl(finishedUrl)
                                            if (validUrl != null) {
                                                currentUrl = validUrl
                                            }
                                            canGoBack = view?.canGoBack() == true
                                        }

                                        override fun doUpdateVisitedHistory(
                                            view: WebView?,
                                            visitedUrl: String?,
                                            isReload: Boolean
                                        ) {
                                            val validUrl = WebViewUrlValidator.sanitizeHttpsWebUrl(visitedUrl)
                                            if (validUrl != null) {
                                                currentUrl = validUrl
                                            }
                                            canGoBack = view?.canGoBack() == true
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            view?.destroySafely()
                                            webViewRef = null
                                            canGoBack = false
                                            renderProcessCrashed = true
                                            return true
                                        }
                                    }
                                    webViewRef = this
                                }
                            },
                            update = { webView ->
                                webViewRef = webView
                                val expectedTag = "$safeUrl#$reloadAttempt"
                                if (webView.tag != expectedTag) {
                                    webView.tag = expectedTag
                                    webView.loadUrl(safeUrl)
                                }
                            },
                            onRelease = { webView ->
                                if (webViewRef === webView) {
                                    webViewRef = null
                                }
                                webView.destroySafely()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showShareSheet && activeShareUrl != null) {
        WebViewShareBottomSheet(
            title = currentTitle,
            url = activeShareUrl,
            onDismiss = { showShareSheet = false },
            onFeedback = { message ->
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }
}