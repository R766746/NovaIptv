package com.nova.iptv.data.network.mobilesetup

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

enum class MobileSourceType {
    M3U,
    XTREAM,
    ONE_STREAM,
    STALKER,
    SINGLE_STREAM,
}

/** Pairing authorization must fail closed when the server has no active code. */
internal object MobileSetupPairingPolicy {
    fun isAuthorized(expectedCode: String?, submittedCode: String?): Boolean =
        !expectedCode.isNullOrBlank() && submittedCode == expectedCode
}

data class MobileSetupPayload(
    val type: MobileSourceType,
    val name: String,
    val url: String = "",
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val epgUrl: String = "",
    val userAgent: String = "",
    val macAddress: String = "",
    val title: String = "",
    val code: String = "",
) {
    companion object {
        private val moshi: Moshi by lazy {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        }
        private val mapAdapter by lazy {
            val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            moshi.adapter<Map<String, Any?>>(type)
        }

        fun fromJson(jsonStr: String): MobileSetupPayload? {
            if (jsonStr.isBlank()) return null
            return try {
                val map = mapAdapter.fromJson(jsonStr) ?: return null
                val typeRaw = (map["type"] as? String)?.trim()?.uppercase() ?: return null
                val type = when (typeRaw) {
                    "M3U" -> MobileSourceType.M3U
                    "XTREAM" -> MobileSourceType.XTREAM
                    "ONE_STREAM", "1STREAM" -> MobileSourceType.ONE_STREAM
                    "STALKER" -> MobileSourceType.STALKER
                    "SINGLE_STREAM", "STREAM" -> MobileSourceType.SINGLE_STREAM
                    else -> return null
                }

                fun getString(vararg keys: String): String {
                    for (k in keys) {
                        val v = map[k]?.toString()?.trim()
                        if (!v.isNullOrBlank()) return v
                    }
                    return ""
                }

                MobileSetupPayload(
                    type = type,
                    name = getString("name"),
                    url = getString("url"),
                    server = getString("server", "portal"),
                    username = getString("username", "user"),
                    password = getString("password", "pass"),
                    epgUrl = getString("epgUrl", "epg"),
                    userAgent = getString("userAgent", "ua"),
                    macAddress = getString("macAddress", "mac"),
                    title = getString("title"),
                    code = getString("code", "pairingCode", "pairing_code"),
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
