package com.nova.iptv.data.playlist

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Input-only URL normalization for user-entered playlist, EPG, and portal URLs. */
object PlaylistUrlNormalizer {
    private val explicitScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
    private val supportedHttpScheme = Regex("^https?://", RegexOption.IGNORE_CASE)

    /**
     * Returns a trimmed HTTP(S) URL, adding the app's intentional cleartext HTTP default when the
     * user omitted a scheme. The original path, query, and fragment are retained verbatim.
     */
    fun normalize(raw: String): String? {
        val input = raw.trim()
        if (input.isEmpty()) return null

        if (explicitScheme.containsMatchIn(input) && !supportedHttpScheme.containsMatchIn(input)) {
            return null
        }

        val candidate = if (supportedHttpScheme.containsMatchIn(input)) input else "http://$input"
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null
        return candidate
    }

    /** Normalizes a portal URL and removes Xtream endpoint/query suffixes as before. */
    fun normalizePortal(raw: String): String? = normalize(raw)?.let(XtreamUrls::portalRoot)
}
