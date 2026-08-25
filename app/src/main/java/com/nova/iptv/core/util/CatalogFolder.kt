package com.nova.iptv.core.util

/**
 * Movie/series folder membership. Category names from the provider are stored
 * as the full [genresCsv] value, so a folder must match that string exactly.
 *
 * A LIKE '%Tamil 2026%' filter also pulled "Tamil 2026 Cam" into the parent
 * folder and made the folder count disagree with the poster grid.
 */
object CatalogFolder {
    fun matches(itemFolder: String, selectedFolder: String): Boolean {
        if (selectedFolder.isBlank()) return true
        return itemFolder.trim() == selectedFolder.trim()
    }
}
