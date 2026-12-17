package com.carlauncher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.carlauncher.app
import com.carlauncher.controlbar.ControlBarEnabler

/**
 * After boot: applies the startup volume rules.
 * After boot or an app update: re-enables the control bar service (the firmware turns it off on update).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val prefs = app.prefs
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                val audio = app.audio
                when {
                    prefs.startupVolumeEnabled -> audio.setPercent(prefs.startupVolume)
                    audio.state.value.percent > prefs.maxStartupVolume -> audio.setPercent(prefs.maxStartupVolume)
                }
                if (prefs.barEnabled) ControlBarEnabler.ensureEnabled(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> if (prefs.barEnabled) ControlBarEnabler.ensureEnabled(context)
        }
    }
}
