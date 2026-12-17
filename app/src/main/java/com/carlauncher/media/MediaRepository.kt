package com.carlauncher.media

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import com.carlauncher.MediaListener
import com.carlauncher.system.AudioController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NowPlaying(
    val title: String? = null,
    val artist: String? = null,
    val art: Bitmap? = null,
    val playing: Boolean = false,
    val packageName: String? = null,
)

/**
 * Tracks the active MediaSession (Spotify, YouTube Music, local players...). Needs notification
 * access; without it the transport buttons fall back to media key events.
 */
class MediaRepository(context: Context, private val audio: AudioController) {

    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, MediaListener::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state
    private val _hasAccess = MutableStateFlow(false)
    val hasAccess: StateFlow<Boolean> = _hasAccess

    private var controller: MediaController? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { onSessions(it) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = refreshSessions()
    }

    /** Safe to call repeatedly; MediaListener calls it again once access is granted. */
    fun start() {
        if (_hasAccess.value) return
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
            _hasAccess.value = true
            onSessions(msm.getActiveSessions(component))
        } catch (e: SecurityException) {
            _hasAccess.value = false
        }
    }

    private fun refreshSessions() {
        if (!_hasAccess.value) return
        try {
            onSessions(msm.getActiveSessions(component))
        } catch (ignored: SecurityException) {
        }
    }

    private fun onSessions(sessions: List<MediaController>?) {
        controller?.unregisterCallback(callback)
        controller = sessions?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions?.firstOrNull()
        controller?.registerCallback(callback, handler)
        publish()
    }

    private fun publish() {
        val c = controller
        val md = c?.metadata
        _state.value = NowPlaying(
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING,
            packageName = c?.packageName,
        )
    }

    fun previous() {
        val c = controller
        if (c != null) c.transportControls.skipToPrevious() else audio.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun next() {
        val c = controller
        if (c != null) c.transportControls.skipToNext() else audio.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun togglePlay() {
        val c = controller
        when {
            c == null -> audio.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            _state.value.playing -> c.transportControls.pause()
            else -> c.transportControls.play()
        }
    }

    /** Opens the player's own screen. Returns false if there is no session to open. */
    fun openPlayer(): Boolean {
        val pi = controller?.sessionActivity ?: return false
        return try {
            pi.send()
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }
    }
}
