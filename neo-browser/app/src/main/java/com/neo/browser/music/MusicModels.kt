package com.neo.browser.music

enum class MusicSource(val label: String) {
    PIPED("Piped"),
    AUDIUS("Audius")
}

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationSec: Long,
    val source: MusicSource,
    val streamUrl: String? = null
)
