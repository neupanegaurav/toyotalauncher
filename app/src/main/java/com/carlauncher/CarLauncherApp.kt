package com.carlauncher

import android.app.Application
import android.content.Context
import com.carlauncher.controlbar.ControlBarEnabler
import com.carlauncher.data.AppPrefs
import com.carlauncher.data.WeatherRepository
import com.carlauncher.media.MediaRepository
import com.carlauncher.system.AudioController
import com.carlauncher.system.BrightnessController
import com.carlauncher.theme.ThemeManager
import com.carlauncher.vehicle.VehicleHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Process-wide singletons shared by the dashboard, the control bar and settings. */
class CarLauncherApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var prefs: AppPrefs private set
    lateinit var vehicle: VehicleHub private set
    lateinit var audio: AudioController private set
    lateinit var brightness: BrightnessController private set
    lateinit var media: MediaRepository private set
    lateinit var weather: WeatherRepository private set
    lateinit var theme: ThemeManager private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        vehicle = VehicleHub(this, prefs, appScope).also { it.start() }
        audio = AudioController(this).also { it.start() }
        brightness = BrightnessController(this, prefs)
        media = MediaRepository(this, audio).also { it.start() }
        weather = WeatherRepository(this, prefs, appScope).also { it.start() }
        theme = ThemeManager(this, prefs, vehicle.state, weather.state, brightness, appScope).also { it.start() }
        if (prefs.barEnabled) ControlBarEnabler.ensureEnabled(this)
    }
}

val Context.app: CarLauncherApp get() = applicationContext as CarLauncherApp
