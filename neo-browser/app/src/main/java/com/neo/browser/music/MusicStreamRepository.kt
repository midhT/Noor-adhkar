package com.neo.browser.music

import com.neo.browser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Audius-backed catalogue and stream resolver. No hard-coded tracks or pretend trending data. */
class MusicStreamRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val apiKey = BuildConfig.AUDIUS_API_KEY
    private val apiHosts = listOf(
        "https://api.audius.co/v1",
        "https://discoveryprovider.audius.co/v1"
    )

    private fun request(url: String): Request = Request.Builder()
        .url(url)
        .header("User-Agent", "NeoBrowser/1.0 (Android)")
        .apply { if (apiKey.isNotBlank()) header("x-api-key", apiKey) }
        .build()

    suspend fun search(query: String, source: MusicSource): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) return@withContext emptyList()
            val url = "https://api.audius.co/v1/tracks/search".toHttpUrl()
                .newBuilder().addQueryParameter("query", clean)
                .addQueryParameter("limit", "30")
                .addQueryParameter("sort_method", "relevant")
                .build().toString()
            fetchTrackList(url)
        }

    suspend fun getTrending(source: MusicSource): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            val url = "https://api.audius.co/v1/tracks/trending".toHttpUrl()
                .newBuilder().addQueryParameter("limit", "30")
                .addQueryParameter("time", "week")
                .build().toString()
            fetchTrackList(url)
        }

    suspend fun resolvePlayableUrl(track: MusicTrack): String? =
        withContext(Dispatchers.IO) {
            track.streamUrl?.takeIf { it.startsWith("https://") }?.let { return@withContext it }
            for (base in orderedHosts()) {
                try {
                    val url = "$base/tracks/${track.id}/stream"
                    client.newCall(request(url)).execute().use { response ->
                        if (response.isSuccessful) {
                            val finalUrl = response.request.url.toString()
                            if (finalUrl.startsWith("https://")) return@withContext finalUrl
                        }
                    }
                } catch (_: Exception) {
                    // Try the next Audius API host.
                }
            }
            null
        }

    private fun fetchTrackList(url: String): List<MusicTrack> {
        for (base in orderedHosts()) {
            val endpoint = url.replace("https://api.audius.co/v1", base)
            try {
                client.newCall(request(endpoint)).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string() ?: return@use
                    val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    val tracks = parseTracks(data)
                    if (tracks.isNotEmpty()) return tracks
                }
            } catch (_: Exception) {
                // A failed node must not prevent trying the next one.
            }
        }
        return emptyList()
    }

    private fun orderedHosts(): List<String> = if (apiKey.isNotBlank()) apiHosts else apiHosts.reversed()

    private fun parseTracks(data: JSONArray): List<MusicTrack> = buildList {
        for (index in 0 until data.length()) {
            val item = data.optJSONObject(index) ?: continue
            val id = item.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: continue
            val user = item.optJSONObject("user")
            val artwork = item.optJSONObject("artwork")
            val artworkUrl = artwork?.optString("480x480")?.takeIf { it.startsWith("https://") }
                ?: artwork?.optString("150x150")?.takeIf { it.startsWith("https://") }
            add(
                MusicTrack(
                    id = id,
                    title = item.optString("title").takeIf { it.isNotBlank() } ?: "Untitled",
                    artist = user?.optString("name")?.takeIf { it.isNotBlank() } ?: "Unknown artist",
                    artworkUrl = artworkUrl,
                    durationSec = item.optLong("duration", 0L).coerceAtLeast(0L),
                    source = MusicSource.AUDIUS
                )
            )
        }
    }
}
