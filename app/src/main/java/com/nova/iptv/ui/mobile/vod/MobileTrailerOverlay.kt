@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.nova.iptv.ui.mobile.vod

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nova.iptv.R
import com.nova.iptv.data.player.TrailerIds
import com.nova.iptv.data.player.TrailerSource
import com.nova.iptv.ui.vod.TrailerEmbed
import com.nova.iptv.ui.vod.TrailerWebSecurity
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * In-app trailer player for phones and tablets.
 *
 * Same pipeline as the TV trailer (`TrailerEmbed` + the IFrame API, and a one-off `ExoPlayer` for
 * the store preview), but shaped for touch:
 *
 * - YouTube embeds keep YouTube's own controls (`touch = true`), so play / pause / scrub are taps
 *   on the embed instead of D-pad events. `playsinline` + `mediaPlaybackRequiresUserGesture = false`
 *   keep playback inside the WebView rather than handing off to the YouTube app.
 * - Store previews use a `PlayerView` with Media3's touch controller (Media3's `UnstableApi` is
 *   opted into project-wide, so no per-file opt-in is needed here).
 * - [searchUrl] is used when the resolver found nothing: the YouTube results page loads in the same
 *   WebView, so the user stays in the app and picks a trailer themselves. The "Open in YouTube"
 *   button is the deliberate escape hatch, and a total failure still hands off to the YouTube app
 *   through the view model.
 */
@Composable
fun MobileTrailerOverlay(
    source: TrailerSource?,
    searchUrl: String?,
    onClose: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val key = source?.value ?: searchUrl.orEmpty()
    var ready by remember(key) { mutableStateOf(false) }
    var webView by remember(key) { mutableStateOf<WebView?>(null) }
    var exo by remember(key) { mutableStateOf<ExoPlayer?>(null) }

    BackHandler(enabled = true) { onClose() }

    // The embed reports readiness/errors through JS (same contract as the TV overlay). Only the
    // YouTube branches can be polled — the search page is interactive, so it simply fades in.
    if (source?.kind == TrailerSource.Kind.YOUTUBE) {
        LaunchedEffect(webView, key) {
            val view = webView ?: return@LaunchedEffect
            repeat(24) {
                delay(500)
                if (evalJs(view, "typeof hadError==='function'&&hadError()").contains("true")) {
                    onFailed()
                    return@LaunchedEffect
                }
                if (evalJs(view, "typeof playbackOk==='function'&&playbackOk()").contains("true")) {
                    ready = true
                    return@LaunchedEffect
                }
            }
            onFailed()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            source?.kind == TrailerSource.Kind.YOUTUBE -> AndroidView(
                factory = { ctx ->
                    runCatching {
                        createTrailerWebView(
                            context = ctx,
                            videoId = source.value,
                            touch = true,
                            startUrl = null,
                            onCreated = { created -> webView = created },
                            onPageLoaded = null,
                        )
                    }.getOrElse { View(ctx).also { placeholder -> placeholder.post { onFailed() } } }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view ->
                    if (view is WebView) releaseWebView(view)
                    if (webView === view) webView = null
                },
            )

            source?.kind == TrailerSource.Kind.DIRECT -> AndroidView(
                factory = { ctx ->
                    runCatching {
                        createDirectPlayer(ctx, source.value, onReady = { ready = true }, onError = onFailed) { player ->
                            exo = player
                        }
                    }.getOrElse { View(ctx).also { placeholder -> placeholder.post { onFailed() } } }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view ->
                    (view.tag as? ExoPlayer)?.let { releaseDirectPlayer(it) }
                    if (exo === view.tag) exo = null
                },
            )

            !searchUrl.isNullOrBlank() -> AndroidView(
                factory = { ctx ->
                    runCatching {
                        createTrailerWebView(
                            context = ctx,
                            videoId = null,
                            touch = true,
                            startUrl = searchUrl,
                            onCreated = { created -> webView = created },
                            onPageLoaded = { ready = true },
                        )
                    }.getOrElse { View(ctx).also { placeholder -> placeholder.post { onFailed() } } }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view ->
                    if (view is WebView) releaseWebView(view)
                    if (webView === view) webView = null
                },
            )
        }

        if (!ready) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center),
            )
            Text(
                text = stringResource(R.string.mobile_trailer_loading),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.Center).padding(top = 64.dp),
            )
        }

        Surface(
            color = Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 16.dp),
        ) {
            Text(
                text = source?.label ?: stringResource(R.string.trailer),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Row(modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp)) {
            if (!searchUrl.isNullOrBlank()) {
                IconButton(onClick = { openInBrowser(context, searchUrl) }) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = stringResource(R.string.mobile_trailer_open_youtube),
                        tint = Color.White,
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.mobile_search_back),
                    tint = Color.White,
                )
            }
        }
    }

    DisposableEffect(key) {
        onDispose {
            // AndroidView.onRelease owns destroy/release; only drop refs here so a WebView cannot be
            // destroyed twice when Back and a source change race.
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

private fun openInBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Touch-friendly trailer WebView: either the IFrame embed for [videoId] or, when no in-app source
 * exists, the YouTube results page for [startUrl].
 */
@SuppressLint("SetJavaScriptEnabled")
private fun createTrailerWebView(
    context: Context,
    videoId: String?,
    touch: Boolean,
    startUrl: String?,
    onCreated: (WebView) -> Unit,
    onPageLoaded: (() -> Unit)?,
): WebView {
    val params = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    return WebView(context).apply {
        layoutParams = params
        setBackgroundColor(AndroidColor.BLACK)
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

            override fun onPageFinished(view: WebView, url: String?) {
                onPageLoaded?.invoke()
            }
        }
        val id = videoId?.let { TrailerIds.sanitizeVideoId(it) }
        if (id != null) {
            loadDataWithBaseURL(
                "https://www.youtube-nocookie.com",
                TrailerEmbed.html(id, touch = touch),
                "text/html",
                "utf-8",
                null,
            )
        } else {
            loadUrl(startUrl.orEmpty())
        }
        onCreated(this)
    }
}

private fun createDirectPlayer(
    context: Context,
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
        // Touch controller: play/pause, scrub and the buffering spinner come from Media3 here,
        // which is why the store-preview branch needs no key handling of its own.
        useController = true
        controllerShowTimeoutMs = 4_000
        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        setBackgroundColor(AndroidColor.BLACK)
        this.player = player
        tag = player
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
    }
}

private const val RELEASED = "released"

private fun releaseWebView(view: WebView) {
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
