package com.carlauncher.vehicle

import android.content.Context
import com.carlauncher.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Forwards whichever provider is selected in settings, so consumers never resubscribe. */
class VehicleHub(context: Context, private val prefs: AppPrefs, private val scope: CoroutineScope) {

    private val nwd = NwdVehicleDataProvider(context)
    private val demo = DemoVehicleDataProvider(scope)

    private val _state = MutableStateFlow(VehicleState.UNAVAILABLE)
    val state: StateFlow<VehicleState> = _state
    private val _keys = MutableSharedFlow<SteeringKey>(extraBufferCapacity = 8)
    val keys: SharedFlow<SteeringKey> = _keys
    private val _lastKey = MutableStateFlow<SteeringKey?>(null)
    val lastKey: StateFlow<SteeringKey?> = _lastKey

    private var active: VehicleDataProvider? = null
    private var forwarding: Job? = null

    fun start() {
        scope.launch {
            prefs.changes.map { prefs.useDemoVehicle }.distinctUntilChanged().collect { useDemo ->
                switchTo(if (useDemo) demo else nwd)
            }
        }
    }

    private fun switchTo(provider: VehicleDataProvider) {
        forwarding?.cancel()
        active?.stop()
        active = provider
        provider.start()
        forwarding = scope.launch {
            launch { provider.state.collect { _state.value = it } }
            launch {
                provider.keys.collect {
                    _lastKey.value = it
                    _keys.emit(it)
                }
            }
        }
    }
}
