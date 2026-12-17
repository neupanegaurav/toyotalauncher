package com.carlauncher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.carlauncher.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings shared with the preference screen (same default SharedPreferences file).
 * [changes] ticks on every write so flows can react without per-key plumbing.
 */
class AppPrefs(context: Context) {

    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    // Held in a field: SharedPreferences only keeps a weak reference to listeners.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _changes.value++ }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    var themeMode: ThemeMode
        get() = ThemeMode.from(sp.getString(THEME_MODE, null))
        set(value) = sp.edit().putString(THEME_MODE, value.key).apply()

    val brightnessFollowsTheme get() = sp.getBoolean(BRIGHTNESS_FOLLOWS_THEME, true)
    val dayBrightness get() = sp.getInt(DAY_BRIGHTNESS, 100)
    val nightBrightness get() = sp.getInt(NIGHT_BRIGHTNESS, 40)
    val minBrightness get() = sp.getInt(MIN_BRIGHTNESS, 10)

    val barEnabled get() = sp.getBoolean(BAR_ENABLED, true)
    val barAtTop get() = sp.getString(BAR_POSITION, "bottom") == "top"
    val barHeightDp get() = sp.getInt(BAR_HEIGHT, 64)
    /** Hide the firmware's top bar while the control bar is showing at the bottom. */
    val hideSystemBar get() = sp.getBoolean(HIDE_SYSTEM_BAR, true)
    /** Switch Android's own dark theme together with the launcher's day/night. */
    val systemDarkFollowsTheme get() = sp.getBoolean(SYSTEM_DARK_FOLLOWS_THEME, true)

    val navApp get() = sp.getString(NAV_APP, null).orEmpty().ifEmpty { MAPS }
    val musicApp get() = sp.getString(MUSIC_APP, null).orEmpty().ifEmpty { SPOTIFY }
    val carplayApp get() = sp.getString(CARPLAY_APP, null).orEmpty().ifEmpty { ZLINK }
    fun shortcut(slot: Int): String? = sp.getString("$SHORTCUT_PREFIX$slot", null)?.takeIf { it.isNotEmpty() }

    val useDemoVehicle get() = sp.getString(VEHICLE_SOURCE, "nwd") == "demo"

    val startupVolumeEnabled get() = sp.getBoolean(STARTUP_VOLUME_ENABLED, false)
    val startupVolume get() = sp.getInt(STARTUP_VOLUME, 40)
    val maxStartupVolume get() = sp.getInt(MAX_STARTUP_VOLUME, 70)

    // Last known weather, so the dashboard has something to show offline.
    var cachedTemperature: String?
        get() = sp.getString(CACHE_TEMP, null)
        set(v) = sp.edit().putString(CACHE_TEMP, v).apply()
    var cachedPlace: String?
        get() = sp.getString(CACHE_PLACE, null)
        set(v) = sp.edit().putString(CACHE_PLACE, v).apply()

    companion object {
        const val THEME_MODE = "theme_mode"
        const val ANIMATION_SCALE = "animation_scale"
        const val BRIGHTNESS_FOLLOWS_THEME = "brightness_follows_theme"
        const val DAY_BRIGHTNESS = "day_brightness"
        const val NIGHT_BRIGHTNESS = "night_brightness"
        const val MIN_BRIGHTNESS = "min_brightness"
        const val BAR_ENABLED = "bar_enabled"
        const val BAR_POSITION = "bar_position"
        const val BAR_HEIGHT = "bar_height"
        const val HIDE_SYSTEM_BAR = "hide_system_bar"
        const val SYSTEM_DARK_FOLLOWS_THEME = "system_dark_follows_theme"
        const val NAV_APP = "nav_app"
        const val MUSIC_APP = "music_app"
        const val CARPLAY_APP = "carplay_app"
        const val SHORTCUT_PREFIX = "shortcut_"
        const val VEHICLE_SOURCE = "vehicle_source"
        const val STARTUP_VOLUME_ENABLED = "startup_volume_enabled"
        const val STARTUP_VOLUME = "startup_volume"
        const val MAX_STARTUP_VOLUME = "max_startup_volume"
        private const val CACHE_TEMP = "cache_temperature"
        private const val CACHE_PLACE = "cache_place"

        const val MAPS = "com.google.android.apps.maps"
        const val WAZE = "com.waze"
        const val SPOTIFY = "com.spotify.music"
        const val ZLINK = "com.zjinnova.zlink"
        const val NWD_RADIO = "com.nwd.radio"
        const val NWD_BT_PHONE = "com.nwd.android.phone"
        const val NWD_BT_MUSIC = "com.nwd.bt.music"
    }
}
