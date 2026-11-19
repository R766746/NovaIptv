package com.nova.iptv.ui.vod

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.data.player.TrailerIds
import com.nova.iptv.data.player.TrailerSource
import com.nova.iptv.ui.components.CenteredProgressIndicator
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * In-app trailer overlay. YouTube uses the official IFrame API.
 * Store previews use a one-off ExoPlayer so a blocked embed (152-4)
 * can still play without leaving Nova or touching the live decoder.
 */
@Composable
fun TrailerOverlay(
    source: TrailerSource,
    onClose: () -> Unit,
    onFailed: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val focus = remember { FocusRequester() }
    var webView by remember(source.value) { mutableStateOf<WebView?>(null) }
    var exo by remember(source.value) { mutableStateOf<ExoPlayer?>(null) }
    var ready by remember(source.value) { mutableStateOf(false) }

    BackHandler(enabled = true) { onClose() }
    LaunchedEffect(source.value) {
        delay(40)
        runCatching { focus.requestFocus() }
    }
    if (source.kind == TrailerSource.Kind.YOUTUBE) {
        LaunchedEffect(webView, source.value) {
            val view = webView ?: return@LaunchedEffect
            repeat(24) {
                delay(500)
                val err = evalJs(view, "typeof hadError==='function'&&hadError()")
                if (err.contains("true")) {
                    onFailed()
                    return@LaunchedEffect
                }
                val ok = evalJs(view, "typeof playbackOk==='function'&&playbackOk()")
                if (ok.contains("true")) {
                    ready = true
                    return@LaunchedEffect
                }
            }
            onFailed()
        }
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
                            exo?.let { it.playWhenReady = !it.playWhenReady }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
                        -> {
                            webView?.evaluateJavascript("seekBy(10)", null)
                            exo?.let { it.seekTo((it.currentPosition + 10_000L).coerceAtLeast(0L)) }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_MEDIA_REWIND,
                        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
                        -> {
                            webView?.evaluateJavascript("seekBy(-10)", null)
                            exo?.let { it.seekTo((it.currentPosition - 10_000L).coerceAtLeast(0L)) }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            when (source.kind) {
                TrailerSource.Kind.YOUTUBE -> AndroidView(
                    factory = { ctx ->
                        runCatching {
                            createTrailerWebView(ctx, source.value) { created -> webView = created }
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
                TrailerSource.Kind.DIRECT -> AndroidView(
                    factory = { ctx ->
                        runCatching {
                            createDirectPlayer(ctx, source.value, onReady = { ready = true }, onError = onFailed) { player ->
                                exo = player
                            }
                        }.getOrElse {
                            View(ctx).also { placeholder -> placeholder.post { onFailed() } }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { view ->
                        (view.tag as? ExoPlayer)?.let { releaseDirectPlayer(it) }
                        if (exo === view.tag) exo = null
                    },
                )
            }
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
                source.label,
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopStart).padding(24.dp),
            )
            Text(
                stringResource(R.string.trailer_close_hint),
                color = colors.onBackground.copy(alpha = 0.82f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
            )
        }
    }

    DisposableEffect(source.value) {
        onDispose {
            // AndroidView.onRelease owns destroy/release. Only drop refs here so
            // WebView.destroy / ExoPlayer.release cannot run twice on Back.
            webView = null
            exo = null
        }
    }
}

private suspend fun evalJs(view: WebView, script: String): String = runCatching {
    suspendCancellableCoroutine<String> { cont ->
        view.evaluateJavascript(script) { raw ->
            if (cont.isActive) cont.resume(raw.orEmpty())
        }
    }
}.getOrDefault("")

@SuppressLint("SetJavaScriptEnabled")
private fun createTrailerWebView(
    context: android.content.Context,
    videoId: String,
    onCreated: (WebView) -> Unit,
): WebView {
    val id = TrailerIds.sanitizeVideoId(videoId) ?: error("bad video id")
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setBackgroundColor(Color.BLACK)
        isFocusable = false
        isFocusableInTouchMode = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.userAgentString =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                TrailerWebSecurity.shouldOverrideUrl(request.url?.toString())

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                TrailerWebSecurity.shouldOverrideUrl(url)
        }
        loadDataWithBaseURL(
            "https://www.youtube-nocookie.com",
            TrailerEmbed.html(id),
            "text/html",
            "utf-8",
            null,
        )
        onCreated(this)
    }
}

private fun createDirectPlayer(
    context: android.content.Context,
    url: String,
    onReady: () -> Unit,
    onError: () -> Unit,
    onCreated: (ExoPlayer) -> Unit,
): PlayerView {
    val safe = TrailerIds.sanitizeDirectUrl(url) ?: error("bad preview url")
    val player = ExoPlayer.Builder(context).build().apply {
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) onReady()
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) onReady()
            }
            override fun onPlayerError(error: PlaybackException) {
                onError()
            }
        })
        setMediaItem(MediaItem.fromUri(safe))
        prepare()
        playWhenReady = true
    }
    onCreated(player)
    return PlayerView(context).apply {
        useController = false
        setBackgroundColor(Color.BLACK)
        this.player = player
        tag = player
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
    }
}

private const val RELEASED = "released"

private fun releaseTrailerWebView(view: WebView) {
    if (view.tag == RELEASED) return
    view.tag = RELEASED
    runCatching {
        view.onPause()
        view.stopLoading()
        view.loadUrl("about:blank")
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}

private fun releaseDirectPlayer(player: ExoPlayer) {
    runCatching {
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        player.release()
    }
}
