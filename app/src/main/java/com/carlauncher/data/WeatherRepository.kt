package com.carlauncher.data

import android.content.Context
import android.location.Geocoder
import android.location.Location
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherState(
    val temperature: String?,
    val sunUp: Boolean?,
    val place: String,
    val street: String?,
)

/**
 * Outside temperature and day/night from Open-Meteo (free, no key). Optional: the last
 * values are cached so the dashboard still shows something with no internet.
 */
class WeatherRepository(
    private val context: Context,
    private val prefs: AppPrefs,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(
        WeatherState(prefs.cachedTemperature, null, prefs.cachedPlace ?: DEFAULT_PLACE, null)
    )
    val state: StateFlow<WeatherState> = _state

    @Volatile private var location: Location? = null
    private var lastGeocoded: Location? = null

    fun start() {
        scope.launch {
            while (isActive) {
                val ok = fetch()
                delay(if (ok) 15 * 60_000L else 60_000L)
            }
        }
    }

    fun onLocation(loc: Location) {
        val first = location == null
        location = loc
        if (first) scope.launch { fetch() }
        val prev = lastGeocoded
        if (prev == null || prev.distanceTo(loc) > 150) {
            lastGeocoded = loc
            scope.launch { geocode(loc) }
        }
    }

    private suspend fun fetch(): Boolean = withContext(Dispatchers.IO) {
        val loc = location
        val lat = loc?.latitude ?: DEFAULT_LAT
        val lon = loc?.longitude ?: DEFAULT_LON
        val url = URL(String.format(Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,is_day", lat, lon))
        try {
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            val body = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val current = JSONObject(body).getJSONObject("current")
            val temp = "${current.getDouble("temperature_2m").roundToInt()}°C"
            val sunUp = current.getInt("is_day") == 1
            withContext(Dispatchers.Main) {
                prefs.cachedTemperature = temp
                _state.value = _state.value.copy(temperature = temp, sunUp = sunUp)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun geocode(loc: Location) = withContext(Dispatchers.IO) {
        try {
            @Suppress("DEPRECATION")
            val a = Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
                ?: return@withContext
            val place = a.locality ?: a.subAdminArea ?: _state.value.place
            withContext(Dispatchers.Main) {
                prefs.cachedPlace = place
                _state.value = _state.value.copy(place = place, street = a.thoroughfare)
            }
        } catch (ignored: Exception) {
        }
    }

    companion object {
        const val DEFAULT_LAT = -35.2809
        const val DEFAULT_LON = 149.1300
        const val DEFAULT_PLACE = "Canberra"
    }
}
