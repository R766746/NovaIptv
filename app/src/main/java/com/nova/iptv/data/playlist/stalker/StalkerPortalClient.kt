package com.nova.iptv.data.playlist.stalker

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URI
import java.net.URLEncoder
import java.util.Random
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@JsonClass(generateAdapter = true)
data class StalkerHandshakeJs(
    @Json(name = "token") val token: String? = null,
    @Json(name = "random") val random: String? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerHandshakeResponse(
    @Json(name = "js") val js: StalkerHandshakeJs? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerProfileJs(
    @Json(name = "id") val id: String? = null,
    @Json(name = "login") val login: String? = null,
    @Json(name = "status") val status: Any? = null,
    @Json(name = "phone") val phone: String? = null,
    @Json(name = "fname") val fname: String? = null,
    @Json(name = "expire_billing_date") val expireBillingDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerProfileResponse(
    @Json(name = "js") val js: StalkerProfileJs? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerGenre(
    @Json(name = "id") val id: String,
    @Json(name = "title") val title: String,
    @Json(name = "alias") val alias: String? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerChannelItem(
    @Json(name = "id") val id: String,
    @Json(name = "name") val name: String,
    @Json(name = "number") val number: String? = null,
    @Json(name = "cmd") val cmd: String? = null,
    @Json(name = "tv_genre_id") val tvGenreId: String? = null,
    @Json(name = "logo") val logo: String? = null,
    @Json(name = "archive") val archive: Int? = null,
    @Json(name = "cur_playing") val curPlaying: String? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerLinkJs(
    @Json(name = "cmd") val cmd: String? = null,
)

@JsonClass(generateAdapter = true)
data class StalkerLinkResponse(
    @Json(name = "js") val js: StalkerLinkJs? = null,
)

data class StalkerAuthSession(
    val portalEndpoint: String,
    val mac: String,
    val token: String,
    val profile: StalkerProfileJs? = null,
)

@Singleton
open class StalkerPortalClient @Inject constructor(
    private val client: OkHttpClient,
) {
    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    companion object {
        const val STALKER_USER_AGENT = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
        const val STALKER_MODEL = "MAG250"

        fun normalizeMac(raw: String): String {
            val clean = raw.trim().replace("-", ":").replace(".", ":").uppercase()
            if (clean.matches(Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$"))) {
                return clean
            }
            val digits = clean.filter { it.isLetterOrDigit() }
            if (digits.length == 12) {
                return digits.chunked(2).joinToString(":")
            }
            return clean
        }

        fun generateMagMac(): String {
            val random = Random()
            val b4 = "%02X".format(random.nextInt(256))
            val b5 = "%02X".format(random.nextInt(256))
            val b6 = "%02X".format(random.nextInt(256))
            return "00:1A:79:$b4:$b5:$b6"
        }

        fun resolvePortalEndpoint(inputUrl: String): String {
            var url = inputUrl.trim().trimEnd('/')
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                url = "http://$url"
            }
            if (url.endsWith("/c", ignoreCase = true)) {
                url = url.substring(0, url.length - 2)
            }
            if (url.endsWith("/c/index.html", ignoreCase = true)) {
                url = url.substring(0, url.length - 13)
            }
            if (url.endsWith("/server/load.php", ignoreCase = true)) {
                return url
            }
            return "$url/server/load.php"
        }

        fun extractStreamUrlFromCmd(cmd: String): String {
            var s = cmd.trim()
            val prefixes = listOf("ffmpeg ", "auto ", "ffrt3 ", "ffrt2 ", "ffrt ", "ffmpeg:", "auto:")
            for (p in prefixes) {
                if (s.startsWith(p, ignoreCase = true)) {
                    s = s.substring(p.length).trim()
                }
            }
            return s
        }

        fun isValidResolvedStreamUrl(raw: String): Boolean = runCatching {
            val uri = URI(raw.trim())
            val host = uri.host.orEmpty()
            (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                host.isNotBlank() &&
                !host.equals("localhost", true) &&
                host != "127.0.0.1" &&
                host != "::1"
        }.getOrDefault(false)
    }

    private fun newRequestBuilder(endpoint: String, mac: String, token: String? = null): Request.Builder {
        val cookieHeader = buildString {
            append("mac=").append(mac)
            append("; stb_lang=en; timezone=").append(TimeZone.getDefault().id.replace("/", "%2F")).append(";")
            if (!token.isNullOrBlank()) {
                append(" token=").append(token).append(";")
            }
        }
        val builder = Request.Builder()
            .header("User-Agent", STALKER_USER_AGENT)
            .header("X-User-Agent", "Model: $STALKER_MODEL; Link: Ethernet")
            .header("Cookie", cookieHeader)
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    open suspend fun authenticate(portalUrl: String, macAddress: String): Result<StalkerAuthSession> =
        withContext(Dispatchers.IO) {
            val endpoint = resolvePortalEndpoint(portalUrl)
            val mac = normalizeMac(macAddress)
            try {
                val handshakeUrl = "$endpoint?type=stb&action=handshake&token=&JsHttpRequest=1-xml"
                val req = newRequestBuilder(endpoint, mac).url(handshakeUrl).build()
                val resp = client.newCall(req).execute()
                val session = resp.use {
                    if (!it.isSuccessful) {
                        throw IllegalStateException("Handshake HTTP ${it.code}")
                    }
                    val body = it.body?.string().orEmpty()
                    if (body.isBlank()) {
                        throw IllegalStateException("Stalker handshake empty response (401/403 or invalid MAC?)")
                    }
                    val adapter = moshi.adapter(StalkerHandshakeResponse::class.java)
                    val handshake = adapter.fromJson(body)
                    val token = handshake?.js?.token
                    if (token.isNullOrBlank()) {
                        throw IllegalStateException("Stalker handshake: no token (invalid MAC or portal rejected request)")
                    }

                    // Fetch profile
                    val profileUrl = "$endpoint?type=stb&action=get_profile&JsHttpRequest=1-xml"
                    val profileReq = newRequestBuilder(endpoint, mac, token).url(profileUrl).build()
                    val profileResp = client.newCall(profileReq).execute()
                    profileResp.use { pr ->
                        val profileBody = pr.body?.string().orEmpty()
                        if (!pr.isSuccessful) {
                            throw IllegalStateException("Profile HTTP ${pr.code} (MAC may be rejected or expired)")
                        }
                        val profileAdapter = moshi.adapter(StalkerProfileResponse::class.java)
                        val profile = profileAdapter.fromJson(profileBody)?.js
                            ?: throw IllegalStateException("Stalker profile was rejected or unavailable")
                        StalkerAuthSession(
                            portalEndpoint = endpoint,
                            mac = mac,
                            token = token,
                            profile = profile,
                        )
                    }
                }
                Result.success(session)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Result.failure(e)
            }
        }

    suspend fun getGenres(session: StalkerAuthSession): List<StalkerGenre> =
        withContext(Dispatchers.IO) {
            val url = "${session.portalEndpoint}?type=itv&action=get_genres&JsHttpRequest=1-xml"
            val req = newRequestBuilder(session.portalEndpoint, session.mac, session.token).url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                try {
                    val json = org.json.JSONObject(body)
                    val jsArray = json.optJSONArray("js") ?: return@withContext emptyList()
                    val list = mutableListOf<StalkerGenre>()
                    for (i in 0 until jsArray.length()) {
                        val item = jsArray.optJSONObject(i) ?: continue
                        val id = item.optString("id", "")
                        val title = item.optString("title", "")
                        if (id.isNotBlank() && title.isNotBlank()) {
                            val alias = if (item.has("alias") && !item.isNull("alias")) item.optString("alias").ifBlank { null } else null
                            list.add(StalkerGenre(id = id, title = title, alias = alias))
                        }
                    }
                    list
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Timber.w(e, "Failed to parse Stalker genres")
                    emptyList()
                }
            }
        }

    suspend fun getAllChannels(session: StalkerAuthSession): List<StalkerChannelItem> =
        withContext(Dispatchers.IO) {
            val url = "${session.portalEndpoint}?type=itv&action=get_all_channels&JsHttpRequest=1-xml"
            val req = newRequestBuilder(session.portalEndpoint, session.mac, session.token).url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                try {
                    val json = org.json.JSONObject(body)
                    val jsObj = json.opt("js")
                    val channelsArray = when (jsObj) {
                        is org.json.JSONObject -> jsObj.optJSONArray("data")
                        is org.json.JSONArray -> jsObj
                        else -> null
                    } ?: return@withContext emptyList()

                    val list = mutableListOf<StalkerChannelItem>()
                    for (i in 0 until channelsArray.length()) {
                        val obj = channelsArray.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "")
                        val name = obj.optString("name", "")
                        if (id.isNotBlank() && name.isNotBlank()) {
                            list.add(
                                StalkerChannelItem(
                                    id = id,
                                    name = name,
                                    number = obj.optString("number", "").takeIf { it.isNotBlank() },
                                    cmd = obj.optString("cmd", "").takeIf { it.isNotBlank() },
                                    tvGenreId = obj.optString("tv_genre_id", "").takeIf { it.isNotBlank() },
                                    logo = obj.optString("logo", "").takeIf { it.isNotBlank() },
                                    archive = obj.optInt("archive", 0),
                                    curPlaying = obj.optString("cur_playing", "").takeIf { it.isNotBlank() },
                                )
                            )
                        }
                    }
                    list
                } catch (e: Exception) {
                    Timber.w(e, "Failed to parse Stalker channels")
                    emptyList()
                }
            }
        }

    open suspend fun resolveStreamUrl(session: StalkerAuthSession, cmd: String): String =
        withContext(Dispatchers.IO) {
            val cleaned = extractStreamUrlFromCmd(cmd)
            val encodedCmd = URLEncoder.encode(cleaned, "UTF-8")
            val url = "${session.portalEndpoint}?type=itv&action=create_link&cmd=$encodedCmd&forced_storage=0&disable_ad=0&JsHttpRequest=1-xml"
            val req = newRequestBuilder(session.portalEndpoint, session.mac, session.token).url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Stalker create_link HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val resolvedCmd = moshi.adapter(StalkerLinkResponse::class.java).fromJson(body)?.js?.cmd
                    ?: throw IllegalStateException("Stalker create_link returned no stream link")
                val resolved = extractStreamUrlFromCmd(resolvedCmd)
                if (!isValidResolvedStreamUrl(resolved)) {
                    throw IllegalStateException("Stalker create_link returned an invalid stream link")
                }
                resolved
            }
        }
}
