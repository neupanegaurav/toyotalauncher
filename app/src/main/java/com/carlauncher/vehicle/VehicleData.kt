package com.carlauncher.vehicle

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Null means "not available from this provider" — never fill it with a guess. */
data class VehicleState(
    val source: String,
    val isDemo: Boolean,
    val headlightsOn: Boolean?,
    val reversing: Boolean?,
    val batteryVoltage: Float?,
) {
    companion object {
        val UNAVAILABLE = VehicleState("None", false, null, null, null)
    }
}

/** A steering-wheel or panel button press as reported by the head unit firmware. */
data class SteeringKey(val name: String, val code: Int, val type: Int, val timestamp: Long)

interface VehicleDataProvider {
    val state: StateFlow<VehicleState>
    val keys: SharedFlow<SteeringKey>
    fun start()
    fun stop()
}
