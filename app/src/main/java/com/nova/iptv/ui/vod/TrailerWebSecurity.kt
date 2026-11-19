package com.nova.iptv.ui.vod

import java.net.URI

/**
 * Enforces URL scheme and domain allowlists for in-app trailer WebViews (TV and mobile).
 *
 * Only secure HTTPS connections to YouTube and Google Video CDN domains are permitted.
 * Insecure HTTP, local file://, content://, and arbitrary third-party web origins are blocked.
 */
object TrailerWebSecurity {
    private val ALLOWED_HOST_SUFFIXES = listOf(
        "youtube.com",
        "youtube-nocookie.com",
        "googlevideo.com",
    )

    fun isAllowedUrl(urlString: String?): Boolean {
        if (urlString.isNullOrBlank()) return false
        val uri = runCatching { URI(urlString) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return ALLOWED_HOST_SUFFIXES.any { suffix ->
            host == suffix || host.endsWith(".$suffix")
        }
    }

    /**
     * For use in [android.webkit.WebViewClient.shouldOverrideUrlLoading]:
     * Returns `false` to allow the WebView to proceed with loading allowed embed resources.
     * Returns `true` to block unallowed navigation (e.g. file://, content://, http://, external domains).
     */
    fun shouldOverrideUrl(urlString: String?): Boolean = !isAllowedUrl(urlString)
}
