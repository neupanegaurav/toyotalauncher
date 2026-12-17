package com.carlauncher.vehicle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Development-only data. Always flagged isDemo so the UI can label it as not real. */
class DemoVehicleDataProvider(private val scope: CoroutineScope) : VehicleDataProvider {

    private val _state = MutableStateFlow(VehicleState(SOURCE, true, false, false, 13.3f))
    override val state: StateFlow<VehicleState> = _state
    private val _keys = MutableSharedFlow<SteeringKey>(extraBufferCapacity = 8)
    override val keys: SharedFlow<SteeringKey> = _keys
    private var job: Job? = null

    override fun start() {
        if (job != null) return
        job = scope.launch {
            var lightsOn = false
            while (isActive) {
                delay(30_000)
                lightsOn = !lightsOn
                _state.value = _state.value.copy(
                    headlightsOn = lightsOn,
                    batteryVoltage = if (lightsOn) 13.9f else 13.3f,
                )
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val SOURCE = "DEMO DATA (not from the vehicle)"
    }
}
