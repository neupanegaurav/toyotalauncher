package com.carlauncher.vehicle

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Read-only data from the NWD (Allwinner T3) firmware. Everything here was found by
 * inspecting the device; see SYSTEM_INTEGRATION.md. Nothing is ever written to the MCU.
 *
 * - Headlights: Settings.System "mcu_light_state" (1 = on). Observed, not polled.
 * - Reverse:    Settings.System "mcu_backcar_state" (non-zero = reversing). Unverified in gear.
 * - Buttons:    broadcast "com.nwd.action.ACTION_OS_KEY_VALUE" with extra_key_name/code/type.
 * - Voltage:    only reachable through the MCU's private UART protocol, so not provided.
 */
class NwdVehicleDataProvider(private val context: Context) : VehicleDataProvider {

    private val resolver = context.contentResolver
    private val _state = MutableStateFlow(read())
    override val state: StateFlow<VehicleState> = _state
    private val _keys = MutableSharedFlow<SteeringKey>(extraBufferCapacity = 8)
    override val keys: SharedFlow<SteeringKey> = _keys
    private var started = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _state.value = read()
        }
    }

    private val keyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            _keys.tryEmit(
                SteeringKey(
                    name = intent.getStringExtra(EXTRA_KEY_NAME) ?: "UNKNOWN",
                    // The firmware sends some of these as Byte, others as Integer.
                    code = intent.numberExtra(EXTRA_KEY_CODE),
                    type = intent.numberExtra(EXTRA_KEY_TYPE),
                    timestamp = System.currentTimeMillis(),
                )
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.numberExtra(key: String): Int = (extras?.get(key) as? Number)?.toInt() ?: -1

    override fun start() {
        if (started) return
        started = true
        for (key in listOf(KEY_LIGHTS, KEY_REVERSE)) {
            resolver.registerContentObserver(Settings.System.getUriFor(key), false, observer)
        }
        ContextCompat.registerReceiver(context, keyReceiver, IntentFilter(ACTION_KEY), ContextCompat.RECEIVER_EXPORTED)
        _state.value = read()
    }

    override fun stop() {
        if (!started) return
        started = false
        resolver.unregisterContentObserver(observer)
        context.unregisterReceiver(keyReceiver)
    }

    private fun read(): VehicleState {
        fun opt(key: String): Int? = try {
            Settings.System.getInt(resolver, key)
        } catch (e: Settings.SettingNotFoundException) {
            null
        }
        return VehicleState(
            source = "Head unit MCU (NWD firmware)",
            isDemo = false,
            headlightsOn = opt(KEY_LIGHTS)?.let { it == 1 },
            reversing = opt(KEY_REVERSE)?.let { it != 0 },
            batteryVoltage = null,
        )
    }

    companion object {
        const val KEY_LIGHTS = "mcu_light_state"
        const val KEY_REVERSE = "mcu_backcar_state"
        const val ACTION_KEY = "com.nwd.action.ACTION_OS_KEY_VALUE"
        const val EXTRA_KEY_NAME = "extra_key_name"
        const val EXTRA_KEY_CODE = "extra_key_code"
        const val EXTRA_KEY_TYPE = "extra_key_type"
    }
}
