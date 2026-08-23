package com.nova.iptv.ui.vod

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * In-app trailer: official YouTube IFrame inside a WebView.
 * Created only while the overlay is open, then destroyed so live/VOD
 * ExoPlayer is never sharing a decoder with YouTube.
 */
@Composable
fun TrailerOverlay(
    videoId: String,
    onClose: () -> Unit,
    onFailed: () -> Unit,
) {
    val safeId = remember(videoId) { TrailerEmbed.sanitizeVideoId(videoId) }
    LaunchedEffect(safeId) {
        if (safeId == null) onFailed()
    }
    if (safeId == null) return

    val colors = LocalNovaPalette.current
    val focus = remember { FocusRequester() }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }

    BackHandler(enabled = true) { onClose() }
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { focus.requestFocus() }
    }
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        repeat(30) {
            delay(500)
            val result = runCatching {
                suspendCancellableCoroutine<String> { cont ->
                    view.evaluateJavascript("typeof hasPlayer==='function'&&hasPlayer()") { raw ->
                        if (cont.isActive) cont.resume(raw.orEmpty())
                    }
                }
            }.getOrDefault("")
            if (result.contains("true")) {
                ready = true
                return@LaunchedEffect
            }
        }
        // Hide the spinner even if JS never reported ready — a slow TV WebView
        // may still be showing the iframe. User can Back out.
        ready = true
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BACK -> {
                            onClose()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        -> {
                            webView?.evaluateJavascript("togglePlay()", null)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
                        -> {
                            webView?.evaluateJavascript("seekBy(10)", null)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_MEDIA_REWIND,
                        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
                        -> {
                            webView?.evaluateJavascript("seekBy(-10)", null)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    runCatching {
                        createTrailerWebView(ctx, safeId) { created -> webView = created }
                    }.getOrElse {
                        View(ctx).also { placeholder -> placeholder.post { onFailed() } }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view ->
                    if (view is WebView) releaseTrailerWebView(view)
                    if (webView === view) webView = null
                },
            )
            if (!ready) {
                CenteredProgressIndicator(Modifier.align(Alignment.Center))
                Text(
                    stringResource(R.string.trailer_loading),
                    color = colors.muted,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center).padding(top = 72.dp),
                )
            }
            Text(
                stringResource(R.string.trailer_close_hint),
                color = colors.onBackground.copy(alpha = 0.82f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp),
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { releaseTrailerWebView(it) }
            webView = null
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createTrailerWebView(
    context: android.content.Context,
    videoId: String,
    onCreated: (WebView) -> Unit,
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setBackgroundColor(Color.BLACK)
        isFocusable = false
        isFocusableInTouchMode = false
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        webChromeClient = WebChromeClient()
        webViewClient = WebViewClient()
        loadDataWithBaseURL(
            "https://www.youtube.com",
            TrailerEmbed.html(videoId),
            "text/html",
            "utf-8",
            null,
        )
        onCreated(this)
    }
}

private fun releaseTrailerWebView(view: WebView) {
    runCatching {
        view.onPause()
        view.stopLoading()
        view.loadUrl("about:blank")
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}
