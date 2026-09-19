package com.nova.iptv.domain.model

data class SearchHit(
    val kind: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artwork: String = "",
    val logoColor: Int = 0,
)
