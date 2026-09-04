package com.nova.iptv.ui.home

/**
 * XMLTV IDs and display names are not globally unique because multiple EPG
 * sources may publish the same entry. The row position makes the Compose key
 * collision-free even before repository de-duplication has completed.
 */
internal fun epgSearchResultKey(index: Int, hit: Pair<String, String>): String =
    "${hit.first}\u0000${hit.second}\u0000$index"
