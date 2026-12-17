package com.carlauncher.system

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.carlauncher.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Backlight in percent. The NWD firmware maps screen_brightness onto its MCU backlight as
 * (raw - key_system_min_backlight) / (max - min); raw values below the minimum produce a
 * negative backlight, so everything here works in backlight percent. On other firmware the
 * keys are absent and this falls back to the standard 0..255 range.
 */
class BrightnessController(private val context: Context, private val prefs: AppPrefs) {

    private val resolver = context.contentResolver
    private val _percent = MutableStateFlow(read())
    val percent: StateFlow<Int> = _percent
    private var rampJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _percent.value = read()
        }
    }

    init {
        resolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, observer)
    }

    val canWrite get() = Settings.System.canWrite(context)
    private val minRaw get() = Settings.System.getInt(resolver, "key_system_min_backlight", 0)
    private val maxRaw get() = Settings.System.getInt(resolver, "key_system_max_backlight", 255)

    fun read(): Int {
        val raw = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 255)
        val min = minRaw
        val max = maxRaw
        return ((raw - min) * 100f / maxOf(1, max - min)).roundToInt().coerceIn(0, 100)
    }

    /** Returns false when the WRITE_SETTINGS permission has not been granted. */
    fun set(percent: Int): Boolean {
        if (!canWrite) return false
        val p = percent.coerceIn(prefs.minBrightness, 100)
        val min = minRaw
        val max = maxRaw
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (min + p * (max - min) / 100f).roundToInt())
        return true
    }

    /** Fades over about a second so day/night switches are not jarring. */
    fun rampTo(target: Int, scope: CoroutineScope) {
        rampJob?.cancel()
        val start = read()
        rampJob = scope.launch {
            val steps = 16
            for (i in 1..steps) {
                if (!set(start + (target - start) * i / steps)) return@launch
                delay(60)
            }
        }
    }
}
