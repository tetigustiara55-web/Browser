package com.example.ui.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.BrowserSettings
import com.example.network.AdBlockEngine
import com.example.network.VeloceNetworkClient
import com.example.ui.BrowserTab
import com.example.ui.HOME_URL
import okhttp3.Request

class WebViewPool {
    private val views = mutableMapOf<String, WebView>()

    fun getOrCreate(
        tabId: String,
        context: Context,
        initializer: (WebView) -> Unit
    ): WebView {
        return views.getOrPut(tabId) {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                initializer(this)
            }
        }
    }

    fun pruneClosedTabs(activeIds: Set<String>) {
        val toRemove = views.keys.filter { it !in activeIds }
        toRemove.forEach { id ->
            views.remove(id)?.apply {
                stopLoading()
                destroy()
            }
        }
    }

    fun destroyAll() {
        views.values.forEach {
            it.stopLoading()
            it.destroy()
        }
        views.clear()
    }
}

private class VeloceWebState(
    var tabId: String,
    var settings: BrowserSettings,
    var onPageStarted: (String, String) -> Unit,
    var onPageProgress: (String, Int, Boolean, Boolean) -> Unit,
    var onPageFinished: (String, String, String, Boolean, Boolean) -> Unit,
    var onAdBlocked: (String) -> Unit,
    var onStreamDetected: (String, String) -> Unit,
    var onDownloadRequested: (String, String?, String?) -> Unit
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VeloceWebViewContainer(
    tab: BrowserTab,
    settings: BrowserSettings,
    pool: WebViewPool,
    networkClient: VeloceNetworkClient,
    onPageStarted: (String, String) -> Unit,
    onPageProgress: (String, Int, Boolean, Boolean) -> Unit,
    onPageFinished: (String, String, String, Boolean, Boolean) -> Unit,
    onAdBlocked: (String) -> Unit,
    onStreamDetected: (String, String) -> Unit,
    onDownloadRequested: (String, String?, String?) -> Unit,
    onConsumePendingLoad: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val holderRef = remember(tab.id) {
        VeloceWebState(
            tabId = tab.id,
            settings = settings,
            onPageStarted = onPageStarted,
            onPageProgress = onPageProgress,
            onPageFinished = onPageFinished,
            onAdBlocked = onAdBlocked,
            onStreamDetected = onStreamDetected,
            onDownloadRequested = onDownloadRequested
        )
    }

    holderRef.settings = settings
    holderRef.onPageStarted = onPageStarted
    holderRef.onPageProgress = onPageProgress
    holderRef.onPageFinished = onPageFinished
    holderRef.onAdBlocked = onAdBlocked
    holderRef.onStreamDetected = onStreamDetected
    holderRef.onDownloadRequested = onDownloadRequested

    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    LaunchedEffect(tab.pendingLoadUrl) {
        val pending = tab.pendingLoadUrl
        if (!pending.isNullOrBlank() && pending != HOME_URL) {
            webViewRef[0]?.let { wv ->
                val headers = if (settings.dataSaverEnabled) {
                    mapOf("Save-Data" to "on")
                } else {
                    emptyMap()
                }
                wv.loadUrl(pending, headers)
                onConsumePendingLoad(tab.id)
            }
        }
    }

    LaunchedEffect(tab.reloadSignal) {
        if (tab.reloadSignal > 0) webViewRef[0]?.reload()
    }
    LaunchedEffect(tab.stopSignal) {
        if (tab.stopSignal > 0) webViewRef[0]?.stopLoading()
    }
    LaunchedEffect(tab.backSignal) {
        if (tab.backSignal > 0) {
            webViewRef[0]?.let { if (it.canGoBack()) it.goBack() }
        }
    }
    LaunchedEffect(tab.forwardSignal) {
        if (tab.forwardSignal > 0) {
            webViewRef[0]?.let { if (it.canGoForward()) it.goForward() }
        }
    }

    DisposableEffect(tab.id) {
        onDispose {
            webViewRef[0]?.keepScreenOn = false
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            pool.getOrCreate(tab.id, ctx) { wv ->
                configureWebView(wv, holderRef, networkClient)
                if (tab.url.startsWith("http")) {
                    wv.loadUrl(tab.url)
                }
            }.also { webViewRef[0] = it }
        },
        update = { wv ->
            webViewRef[0] = wv
            applyDynamicSettings(wv, settings, tab.isIncognito)
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureWebView(
    wv: WebView,
    state: VeloceWebState,
    networkClient: VeloceNetworkClient
) {
    wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
    wv.isScrollbarFadingEnabled = true
    wv.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        useWideViewPort = true
        loadWithOverviewMode = true
        builtInZoomControls = true
        displayZoomControls = false
        setSupportZoom(true)
        mediaPlaybackRequiresUserGesture = false
        allowFileAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        cacheMode = WebSettings.LOAD_DEFAULT
    }

    wv.setDownloadListener { url, _, contentDisposition, mimetype, _ ->
        state.onDownloadRequested(url, contentDisposition, mimetype)
    }

    wv.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            val w = view ?: return
            state.onPageProgress(state.tabId, newProgress, w.canGoBack(), w.canGoForward())
        }
    }

    wv.webViewClient = object : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val safeUrl = url ?: return
            state.onPageStarted(state.tabId, safeUrl)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val w = view ?: return
            val safeUrl = url ?: w.url.orEmpty()
            val title = w.title.orEmpty()
            state.onPageFinished(state.tabId, safeUrl, title, w.canGoBack(), w.canGoForward())

            if (state.settings.adBlockEnabled) {
                w.evaluateJavascript(AdBlockEngine.COSMETIC_AD_HIDE_JS, null)
            }
            if (state.settings.liveStreamBoostEnabled) {
                w.evaluateJavascript(STREAM_SNIFFER_JS) { raw ->
                    val cleaned = raw?.trim('"', ' ')
                    if (!cleaned.isNullOrBlank() && cleaned != "null" && cleaned.startsWith("http")) {
                        state.onStreamDetected(state.tabId, cleaned)
                    }
                }
            }
        }

        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val req = request ?: return null
            val reqUrl = req.url?.toString() ?: return null
            if (!reqUrl.startsWith("http")) return null

            val s = state.settings
            if (AdBlockEngine.shouldBlock(reqUrl, s.adBlockEnabled, s.strictTrackerBlock)) {
                state.onAdBlocked(state.tabId)
                return AdBlockEngine.emptyBlockedResponse()
            }

            if (s.liveStreamBoostEnabled && isLikelyStreamUrl(reqUrl)) {
                state.onStreamDetected(state.tabId, reqUrl)
            }

            val shouldTunnel = (s.dohWebTunnelEnabled || (s.proxyEnabled && s.proxyHost.isNotBlank())) &&
                req.method.equals("GET", ignoreCase = true) &&
                !req.requestHeaders.containsKey("Range") &&
                !isLikelyStreamUrl(reqUrl)

            if (shouldTunnel) {
                return tunnelThroughVeloceClient(req, reqUrl, networkClient)
            }

            return null
        }
    }
}

private fun applyDynamicSettings(wv: WebView, settings: BrowserSettings, isIncognito: Boolean) {
    wv.keepScreenOn = settings.liveStreamBoostEnabled
    wv.settings.apply {
        loadsImagesAutomatically = !settings.dataSaverEnabled
        blockNetworkImage = settings.dataSaverEnabled
        mediaPlaybackRequiresUserGesture = !settings.liveStreamBoostEnabled
        cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        userAgentString = if (settings.desktopMode) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        } else {
            null
        }
    }
    CookieManager.getInstance().setAcceptCookie(!isIncognito)
}

private fun tunnelThroughVeloceClient(
    req: WebResourceRequest,
    url: String,
    networkClient: VeloceNetworkClient
): WebResourceResponse? {
    return try {
        val builder = Request.Builder().url(url).get()
        req.requestHeaders.forEach { (k, v) ->
            if (!k.equals("Host", ignoreCase = true) && !k.equals("Accept-Encoding", ignoreCase = true)) {
                builder.header(k, v)
            }
        }
        val cookie = CookieManager.getInstance().getCookie(url)
        if (!cookie.isNullOrBlank()) {
            builder.header("Cookie", cookie)
        }
        val response = networkClient.client().newCall(builder.build()).execute()
        val body = response.body ?: return null
        val contentType = response.header("Content-Type") ?: "text/html"
        val mime = contentType.substringBefore(";").trim().ifBlank { "text/html" }
        val charset = contentType.substringAfter("charset=", "utf-8").substringBefore(";").trim()
        val headersMap = mutableMapOf<String, String>()
        response.headers.forEach { pair ->
            if (pair.first.equals("Set-Cookie", ignoreCase = true)) {
                CookieManager.getInstance().setCookie(url, pair.second)
            } else {
                headersMap[pair.first] = pair.second
            }
        }
        WebResourceResponse(
            mime,
            charset,
            response.code,
            response.message.ifBlank { "OK" },
            headersMap,
            body.byteStream()
        )
    } catch (_: Exception) {
        null
    }
}

private fun isLikelyStreamUrl(url: String): Boolean {
    val lower = url.lowercase().substringBefore("?")
    return lower.endsWith(".m3u8") ||
        lower.endsWith(".mpd") ||
        lower.endsWith(".mp4") ||
        lower.endsWith(".webm")
}

private const val STREAM_SNIFFER_JS = """
    (function() {
        var v = document.querySelector('video');
        if (!v) return null;
        if (v.currentSrc) return v.currentSrc;
        if (v.src) return v.src;
        var s = v.querySelector('source');
        return s ? s.src : null;
    })();
"""
