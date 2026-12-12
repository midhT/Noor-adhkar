package com.neo.browser.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.neo.browser.music.MusicStreamRepository
import com.neo.browser.music.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val currentTrack: MusicTrack? = null,
    val queue: List<MusicTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val isLoadingStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val errorMessage: String? = null
)

class NeoPlayerManager(
    context: Context,
    private val repository: MusicStreamRepository,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    init {
        val token = SessionToken(appContext, ComponentName(appContext, NeoMediaService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                controller = future.get().also { attachListener(it) }
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun attachListener(player: MediaController) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) startProgressTicker() else progressJob?.cancel()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId ?: return
                val match = _state.value.queue.find { it.id == id }
                if (match != null) {
                    _state.value = _state.value.copy(currentTrack = match)
                }
            }
        })
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val p = controller
                if (p != null) {
                    _state.value = _state.value.copy(
                        positionMs = p.currentPosition.coerceAtLeast(0L),
                        durationMs = p.duration.coerceAtLeast(0L)
                    )
                }
                delay(500L)
            }
        }
    }

    fun playTrack(track: MusicTrack, queue: List<MusicTrack> = listOf(track)) {
        scope.launch {
            _state.value = _state.value.copy(
                currentTrack = track,
                queue = queue,
                isLoadingStream = true,
                errorMessage = null
            )
            val resolvedUrl = repository.resolvePlayableUrl(track)
            if (resolvedUrl.isNullOrBlank()) {
                _state.value = _state.value.copy(
                    isLoadingStream = false,
                    errorMessage = "Stream unavailable on this node. Try another track or switch source."
                )
                return@launch
            }

            val mediaItem = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(resolvedUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) })
                        .build()
                )
                .build()

            controller?.apply {
                setMediaItem(mediaItem)
                prepare()
                play()
            }
            _state.value = _state.value.copy(isLoadingStream = false)
        }
    }

    fun togglePlayPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _state.value = _state.value.copy(positionMs = positionMs)
    }

    fun playNext() {
        val q = _state.value.queue
        if (q.isEmpty()) return
        if (_state.value.isShuffleEnabled) {
            playTrack(q.random(), q)
            return
        }
        val cur = _state.value.currentTrack ?: return
        val idx = q.indexOfFirst { it.id == cur.id }
        if (idx >= 0 && idx + 1 < q.size) {
            playTrack(q[idx + 1], q)
        }
    }

    fun playPrevious() {
        val q = _state.value.queue
        val cur = _state.value.currentTrack ?: return
        val idx = q.indexOfFirst { it.id == cur.id }
        if (idx > 0) {
            playTrack(q[idx - 1], q)
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val next = !_state.value.isShuffleEnabled
        controller?.shuffleModeEnabled = next
        _state.value = _state.value.copy(isShuffleEnabled = next)
    }

    fun toggleRepeat() {
        val next = when (_state.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller?.repeatMode = next
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun release() {
        progressJob?.cancel()
        controller?.release()
    }
}
