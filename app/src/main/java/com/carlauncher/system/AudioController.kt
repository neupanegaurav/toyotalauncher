package com.carlauncher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AudioState(val volume: Int, val max: Int, val muted: Boolean) {
    val percent get() = if (max > 0) volume * 100 / max else 0
}

/** Media-stream volume. Reacts to system volume broadcasts instead of polling. */
class AudioController(private val context: Context) {

    private val am = context.getSystemService(AudioManager::class.java)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AudioState> = _state

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) = refresh()
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun read() = AudioState(
        am.getStreamVolume(STREAM),
        am.getStreamMaxVolume(STREAM),
        am.isStreamMute(STREAM),
    )

    fun refresh() {
        _state.value = read()
    }

    fun setVolume(volume: Int) {
        am.setStreamVolume(STREAM, volume.coerceIn(0, am.getStreamMaxVolume(STREAM)), 0)
        refresh()
    }

    fun setPercent(percent: Int) = setVolume(Math.round(percent * am.getStreamMaxVolume(STREAM) / 100f))

    fun step(up: Boolean) {
        am.adjustStreamVolume(STREAM, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
        refresh()
    }

    fun toggleMute() {
        am.adjustStreamVolume(STREAM, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        refresh()
    }

    fun mediaKey(keyCode: Int) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    companion object {
        private const val STREAM = AudioManager.STREAM_MUSIC
    }
}
