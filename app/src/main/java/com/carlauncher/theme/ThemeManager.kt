package com.carlauncher.theme

import androidx.appcompat.app.AppCompatDelegate
import com.carlauncher.data.AppPrefs
import com.carlauncher.data.WeatherState
import com.carlauncher.system.BrightnessController
import com.carlauncher.vehicle.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Decides day vs night from the selected [ThemeMode] and applies it app-wide.
 * Brightness is only ramped on an actual transition, never on process start,
 * so a manual brightness choice survives a launcher restart.
 */
class ThemeManager(
    private val prefs: AppPrefs,
    private val vehicle: StateFlow<VehicleState>,
    private val weather: StateFlow<WeatherState>,
    private val brightness: BrightnessController,
    private val scope: CoroutineScope,
) {
    private val _night = MutableStateFlow(compute())
    val night: StateFlow<Boolean> = _night

    fun start() {
        applyUiMode(_night.value)
        val minuteTicks = flow { while (true) { emit(Unit); delay(60_000) } }
        scope.launch {
            combine(prefs.changes, vehicle, weather, minuteTicks) { _, _, _, _ -> compute() }
                .collect { night ->
                    if (night != _night.value) {
                        _night.value = night
                        applyUiMode(night)
                        if (prefs.brightnessFollowsTheme) {
                            brightness.rampTo(if (night) prefs.nightBrightness else prefs.dayBrightness, scope)
                        }
                    }
                }
        }
    }

    fun compute(): Boolean {
        val sunNight = weather.value.sunUp?.not() ?: clockNight()
        return when (prefs.themeMode) {
            ThemeMode.DAY -> false
            ThemeMode.NIGHT -> true
            ThemeMode.AUTO_SUN -> sunNight
            ThemeMode.AUTO_HEADLIGHTS -> vehicle.value.headlightsOn ?: sunNight
        }
    }

    private fun clockNight(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 19 || hour < 6
    }

    private fun applyUiMode(night: Boolean) {
        val mode = if (night) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }
}
