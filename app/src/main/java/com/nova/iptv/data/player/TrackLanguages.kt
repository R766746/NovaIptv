package com.nova.iptv.data.player

import java.util.Locale

/**
 * Languages offered for the preferred audio and built-in subtitle tracks. Codes are ISO 639-1;
 * Media3 also matches the 3-letter forms streams often carry ("hin", "tam", "eng").
 */
object TrackLanguages {
    val codes: List<String> = listOf(
        "en", "hi", "ta", "te", "ml", "kn", "bn", "mr", "pa", "gu", "ur",
        "ar", "es", "fr", "de", "it", "pt", "tr", "ru", "nl", "pl",
    )

    /** "" first: the stream's default (audio) or off (subtitles). */
    val choices: List<String> = listOf("") + codes

    /** Language name in the device language, e.g. "Hindi"; "" stays "" for the caller to label. */
    fun label(code: String, display: Locale = Locale.getDefault()): String {
        if (code.isBlank()) return ""
        val name = Locale.forLanguageTag(code).getDisplayLanguage(display)
        return if (name.isBlank() || name.equals(code, ignoreCase = true)) code.uppercase(Locale.ROOT)
        else name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(display) else it.toString() }
    }
}
