package com.nova.iptv.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Some Xtream-compatible panels reject browser-looking clients with HTTP 403 even when the
 * credentials are valid. Retry that specific response once with a conventional media-client
 * profile. The retry is limited to credentialed Xtream API and stream paths; a genuine 401 is
 * never retried and no request URL is logged.
 */
class XtreamCompatibilityInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val first = chain.proceed(request)
        if (!XtreamCompatibilityPolicy.shouldRetry(
                responseCode = first.code,
                encodedPath = request.url.encodedPath,
                queryNames = request.url.queryParameterNames,
                userAgent = request.header("User-Agent"),
            )
        ) {
            return first
        }

        first.close()
        return chain.proceed(
            request.newBuilder()
                .header("User-Agent", XtreamCompatibilityPolicy.MEDIA_USER_AGENT)
                .header("Accept", "*/*")
                .build(),
        )
    }
}

internal object XtreamCompatibilityPolicy {
    const val MEDIA_USER_AGENT = "VLC/3.0.21 LibVLC/3.0.21"

    fun shouldRetry(
        responseCode: Int,
        encodedPath: String,
        queryNames: Set<String>,
        userAgent: String?,
    ): Boolean {
        if (responseCode != 403 || userAgent == MEDIA_USER_AGENT) return false
        val path = encodedPath.lowercase()
        val credentialedApi =
            queryNames.contains("username") &&
                queryNames.contains("password") &&
                XTREAM_API_SUFFIXES.any(path::endsWith)
        val credentialedStream = XTREAM_STREAM_SEGMENTS.any { segment ->
            val suffix = path.substringAfter(segment, missingDelimiterValue = "")
            suffix.split('/').count(String::isNotBlank) >= 3
        }
        return credentialedApi || credentialedStream
    }

    private val XTREAM_API_SUFFIXES = listOf("/player_api.php", "/get.php", "/xmltv.php")
    private val XTREAM_STREAM_SEGMENTS = listOf("/live/", "/movie/", "/series/")
}
