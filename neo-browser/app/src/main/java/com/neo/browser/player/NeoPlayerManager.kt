package com.neo.browser.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.neo.browser.music.MusicStreamRepository
import com.neo.browser.music.MusicTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    private var playJob: Job? = null
    private val controllerReady = CompletableDeferred<MediaController>()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    init {
        val token = SessionToken(appContext, ComponentName(appContext, NeoMediaService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                val ready = future.get()
                controller = ready
                attachListener(ready)
                ready.shuffleModeEnabled = _state.value.isShuffleEnabled
                ready.repeatMode = _state.value.repeatMode
                controllerReady.complete(ready)
            } catch (error: Exception) {
                controllerReady.completeExceptionally(error)
                _state.value = _state.value.copy(
                    isLoadingStream = false,
                    errorMessage = "The audio service could not start. Reopen the player and try again."
                )
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun attachListener(player: MediaController) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) startProgressTicker() else progressJob?.cancel()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(
                    isLoadingStream = playbackState == Player.STATE_BUFFERING,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L)
                )
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId ?: return
                val match = _state.value.queue.firstOrNull { it.id == id }
                if (match != null) {
                    _state.value = _state.value.copy(currentTrack = match, errorMessage = null)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isLoadingStream = false,
                    errorMessage = "Playback failed. The source may be unavailable; try another track."
                )
            }
        })
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                controller?.let { player ->
                    _state.value = _state.value.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L)
                    )
                }
                delay(500L)
            }
        }
    }

    fun playTrack(track: MusicTrack, queue: List<MusicTrack> = listOf(track)) {
        playJob?.cancel()
        playJob = scope.launch {
            _state.value = _state.value.copy(
                currentTrack = track,
                queue = queue,
                isLoadingStream = true,
                isPlaying = false,
                errorMessage = null
            )
            try {
                val resolvedUrl = repository.resolvePlayableUrl(track)
                if (resolvedUrl.isNullOrBlank()) {
                    _state.value = _state.value.copy(
                        isLoadingStream = false,
                        errorMessage = "This track is not currently streamable. Try another track."
                    )
                    return@launch
                }

                val player = controller ?: withTimeoutOrNull(12_000L) { controllerReady.await() }
                if (player == null) {
                    _state.value = _state.value.copy(
                        isLoadingStream = false,
                        errorMessage = "Audio service is taking too long to start. Please try again."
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

                player.setMediaItem(mediaItem)
                player.prepare()
                player.play()
            } catch (error: Exception) {
                _state.value = _state.value.copy(
                    isLoadingStream = false,
                    isPlaying = false,
                    errorMessage = "Could not start this track. Check your connection and try again."
                )
            }
        }
    }

    fun togglePlayPause() {
        controller?.let { player ->
            if (player.isPlaying) player.pause() else if (player.currentMediaItem != null) player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val safePosition = positionMs.coerceAtLeast(0L)
        controller?.seekTo(safePosition)
        _state.value = _state.value.copy(positionMs = safePosition)
    }

    fun playNext() {
        val queue = _state.value.queue
        val current = _state.value.currentTrack ?: return
        if (queue.isEmpty()) return
        if (_state.value.isShuffleEnabled) {
            val candidates = queue.filterNot { it.id == current.id }
            (candidates.randomOrNull() ?: current).let { playTrack(it, queue) }
            return
        }
        val index = queue.indexOfFirst { it.id == current.id }
        val nextIndex = when {
            index < 0 -> 0
            index + 1 < queue.size -> index + 1
            _state.value.repeatMode == Player.REPEAT_MODE_ALL -> 0
            else -> -1
        }
        if (nextIndex >= 0) playTrack(queue[nextIndex], queue)
    }

    fun playPrevious() {
        val queue = _state.value.queue
        val current = _state.value.currentTrack ?: return
        val index = queue.indexOfFirst { it.id == current.id }
        if (index > 0) playTrack(queue[index - 1], queue) else seekTo(0L)
    }

    fun toggleShuffle() {
        val enabled = !_state.value.isShuffleEnabled
        controller?.shuffleModeEnabled = enabled
        _state.value = _state.value.copy(isShuffleEnabled = enabled)
    }

    fun toggleRepeat() {
        val mode = when (_state.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller?.repeatMode = mode
        _state.value = _state.value.copy(repeatMode = mode)
    }

    fun release() {
        playJob?.cancel()
        progressJob?.cancel()
        controller?.release()
        controller = null
    }
}

