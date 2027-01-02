package com.rk3326.carlauncher.core.audio

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isDemoPlayback: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Wraps Media3 ExoPlayer + MediaSession with AUDIOFOCUS_GAIN handling, steering-wheel/hardware
 * media key forwarding, and a lightweight timer-backed demo mode for karaoke preview without login.
 */
@OptIn(UnstableApi::class)
class AudioPlayerController(
    context: Context,
    private val scope: CoroutineScope,
    private val onNextRequested: () -> Unit,
    private val onPreviousRequested: () -> Unit,
    private val onTrackEnded: () -> Unit,
    private val dataSourceFactory: DataSource.Factory? = null,
) {
    private val appContext = context.applicationContext

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext)
        .apply {
            dataSourceFactory?.let { setMediaSourceFactory(DefaultMediaSourceFactory(it)) }
        }
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private var demoModeActive: Boolean = false
    private var demoPlaying: Boolean = false
    private var demoPositionMs: Long = 0L
    private var demoDurationMs: Long = 0L
    private var tickerJob: Job? = null

    private val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                )
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                -> true
                else -> super.isCommandAvailable(command)
            }
        }

        override fun play() {
            this@AudioPlayerController.play()
        }

        override fun pause() {
            this@AudioPlayerController.pause()
        }

        override fun seekToNext() {
            onNextRequested()
        }

        override fun seekToNextMediaItem() {
            onNextRequested()
        }

        override fun seekToPrevious() {
            onPreviousRequested()
        }

        override fun seekToPreviousMediaItem() {
            onPreviousRequested()
        }
    }

    private val mediaSession: MediaSession = MediaSession.Builder(appContext, sessionPlayer)
        .setId("car_launcher_media_session")
        .build()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (demoModeActive) return
            _playbackState.update {
                it.copy(isPlaying = isPlaying, isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING)
            }
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (demoModeActive) return
            when (playbackState) {
                Player.STATE_BUFFERING -> _playbackState.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> _playbackState.update {
                    it.copy(
                        isBuffering = false,
                        durationMs = exoPlayer.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                        errorMessage = null,
                    )
                }
                Player.STATE_ENDED -> {
                    stopTicker()
                    onTrackEnded()
                }
                Player.STATE_IDLE -> {
                    stopTicker()
                    _playbackState.update { it.copy(isBuffering = false, isPlaying = false) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (demoModeActive) return
            stopTicker()
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Ошибка воспроизведения",
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    fun playStream(
        url: String,
        cacheKey: String? = null,
        title: String,
        artist: String,
        durationMs: Long,
        autoPlay: Boolean = true,
    ) {
        demoModeActive = false
        demoPlaying = false
        stopTicker()

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .apply { if (cacheKey != null) setCustomCacheKey(cacheKey) }
            .setMediaMetadata(metadata)
            .build()

        _playbackState.value = PlaybackState(
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = durationMs.coerceAtLeast(0L),
            isDemoPlayback = false,
            errorMessage = null,
        )

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
    }

    fun startDemoTrack(durationMs: Long, autoPlay: Boolean = true) {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        stopTicker()

        demoModeActive = true
        demoPositionMs = 0L
        demoDurationMs = durationMs.coerceAtLeast(1_000L)
        demoPlaying = autoPlay

        _playbackState.value = PlaybackState(
            isPlaying = autoPlay,
            isBuffering = false,
            positionMs = 0L,
            durationMs = demoDurationMs,
            isDemoPlayback = true,
            errorMessage = null,
        )

        if (autoPlay) startTicker()
    }

    fun togglePlayPause() {
        if (_playbackState.value.isPlaying) pause() else play()
    }

    fun play() {
        if (demoModeActive) {
            if (!demoPlaying) {
                demoPlaying = true
                _playbackState.update { it.copy(isPlaying = true) }
                startTicker()
            }
        } else {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        }
    }

    fun pause() {
        if (demoModeActive) {
            demoPlaying = false
            stopTicker()
            _playbackState.update { it.copy(isPlaying = false) }
        } else {
            exoPlayer.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _playbackState.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        if (demoModeActive) {
            demoPositionMs = clamped
            _playbackState.update { it.copy(positionMs = clamped) }
        } else {
            exoPlayer.seekTo(clamped)
            _playbackState.update { it.copy(positionMs = clamped) }
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch(Dispatchers.Main.immediate) {
            var lastStampMs = System.currentTimeMillis()
            while (isActive) {
                delay(250L)
                val now = System.currentTimeMillis()
                val delta = (now - lastStampMs).coerceIn(0L, 500L)
                lastStampMs = now

                if (demoModeActive) {
                    if (!demoPlaying) break
                    demoPositionMs += delta
                    if (demoPositionMs >= demoDurationMs) {
                        demoPositionMs = demoDurationMs
                        _playbackState.update { it.copy(positionMs = demoDurationMs) }
                        onTrackEnded()
                        break
                    }
                    _playbackState.update {
                        it.copy(
                            positionMs = demoPositionMs,
                            durationMs = demoDurationMs,
                            isPlaying = true,
                        )
                    }
                } else {
                    if (!exoPlayer.isPlaying) break
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: _playbackState.value.durationMs
                    _playbackState.update {
                        it.copy(positionMs = pos, durationMs = dur, isPlaying = true)
                    }
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun release() {
        stopTicker()
        exoPlayer.removeListener(playerListener)
        mediaSession.release()
        exoPlayer.release()
    }
}
