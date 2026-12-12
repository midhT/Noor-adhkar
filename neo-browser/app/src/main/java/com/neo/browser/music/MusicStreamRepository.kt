package com.neo.browser.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MusicStreamRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://api.piped.private.coffee",
        "https://pipedapi.ducks.party"
    )

    private val audiusHost = "https://discoveryprovider.audius.co/v1"

    suspend fun search(query: String, source: MusicSource): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            when (source) {
                MusicSource.PIPED -> searchPiped(query)
                MusicSource.AUDIUS -> searchAudius(query)
            }
        }

    suspend fun getTrending(source: MusicSource): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            when (source) {
                MusicSource.PIPED -> searchPiped("lofi chill beats instrumental")
                MusicSource.AUDIUS -> fetchAudiusTrending()
            }
        }

    suspend fun resolvePlayableUrl(track: MusicTrack): String? =
        withContext(Dispatchers.IO) {
            if (!track.streamUrl.isNullOrBlank()) return@withContext track.streamUrl
            when (track.source) {
                MusicSource.PIPED -> resolvePipedAudioStream(track.id)
                MusicSource.AUDIUS -> "$audiusHost/tracks/${track.id}/stream?app_name=NeoBrowser"
            }
        }

    private fun searchPiped(query: String): List<MusicTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        for (instance in pipedInstances) {
            try {
                val req = Request.Builder()
                    .url("$instance/search?q=$encoded&filter=music_songs")
                    .header("User-Agent", "NeoBrowser/1.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val body = res.body?.string() ?: return@use
                    val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                    val results = mutableListOf<MusicTrack>()
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val rawUrl = obj.optString("url")
                        val videoId = rawUrl.substringAfter("v=", "").substringBefore("&")
                        if (videoId.isBlank()) continue
                        results.add(
                            MusicTrack(
                                id = videoId,
                                title = obj.optString("title", "Unknown Track"),
                                artist = obj.optString("uploaderName", "Unknown Artist"),
                                artworkUrl = obj.optString("thumbnail"),
                                durationSec = obj.optLong("duration", 0L),
                                source = MusicSource.PIPED
                            )
                        )
                    }
                    if (results.isNotEmpty()) return results
                }
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    private fun resolvePipedAudioStream(videoId: String): String? {
        for (instance in pipedInstances) {
            try {
                val req = Request.Builder()
                    .url("$instance/streams/$videoId")
                    .header("User-Agent", "NeoBrowser/1.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val body = res.body?.string() ?: return@use
                    val audioStreams = JSONObject(body).optJSONArray("audioStreams") ?: return@use
                    var bestUrl: String? = null
                    var bestBitrate = -1
                    for (i in 0 until audioStreams.length()) {
                        val stream = audioStreams.optJSONObject(i) ?: continue
                        val url = stream.optString("url")
                        val bitrate = stream.optInt("bitrate", 0)
                        if (url.isNotBlank() && bitrate > bestBitrate) {
                            bestBitrate = bitrate
                            bestUrl = url
                        }
                    }
                    if (bestUrl != null) return bestUrl
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun searchAudius(query: String): List<MusicTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parseAudiusTrackList("$audiusHost/tracks/search?query=$encoded&app_name=NeoBrowser")
    }

    private fun fetchAudiusTrending(): List<MusicTrack> {
        return parseAudiusTrackList("$audiusHost/tracks/trending?limit=25&app_name=NeoBrowser")
    }

    private fun parseAudiusTrackList(endpoint: String): List<MusicTrack> {
        return try {
            val req = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "NeoBrowser/1.0")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string() ?: return emptyList()
                val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
                val results = mutableListOf<MusicTrack>()
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isBlank()) continue
                    val user = obj.optJSONObject("user")
                    val artwork = obj.optJSONObject("artwork")
                    val artUrl = artwork?.optString("480x480")?.takeIf { it.isNotBlank() }
                        ?: artwork?.optString("150x150")
                    results.add(
                        MusicTrack(
                            id = id,
                            title = obj.optString("title", "Untitled"),
                            artist = user?.optString("name", "Audius Artist") ?: "Audius Artist",
                            artworkUrl = artUrl,
                            durationSec = obj.optLong("duration", 0L),
                            source = MusicSource.AUDIUS,
                            streamUrl = "$audiusHost/tracks/$id/stream?app_name=NeoBrowser"
                        )
                    )
                }
                results
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
