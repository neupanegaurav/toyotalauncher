package com.carlauncher.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.carlauncher.NavState
import com.carlauncher.R
import com.carlauncher.app
import com.carlauncher.controlbar.ControlBarService
import com.carlauncher.data.AppPrefs
import com.carlauncher.data.WeatherRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var map: MapView
    private lateinit var locationOverlay: MyLocationNewOverlay
    private var locationManager: LocationManager? = null
    private val clockFormat = SimpleDateFormat("h:mm a", Locale.getDefault())

    // API 29 has no default methods on LocationListener, so all four must be implemented.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = app.weather.onLocation(location)
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = packageName
            val base = File(cacheDir, "osmdroid")
            osmdroidBasePath = base
            osmdroidTileCache = File(base, "tiles")
        }
        setContentView(R.layout.activity_main)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })
        bottomInsetForControlBar(findViewById(R.id.root))

        setupMap()
        setupShortcuts()
        setupMedia()
        observe()

        if (hasLocationPermission()) startLocation()
        else ActivityCompat.requestPermissions(this,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
    }

    private fun isNightUi() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    // ---------- State → views ----------

    private fun observe() {
        val app = app
        val tvTime = findViewById<TextView>(R.id.tvTime)
        val tvWeather = findViewById<TextView>(R.id.tvWeather)
        val ivWeather = findViewById<ImageView>(R.id.ivWeather)
        val ivWifi = findViewById<ImageView>(R.id.ivWifi)
        val tvLights = findViewById<TextView>(R.id.tvLights)
        val tvDemo = findViewById<View>(R.id.tvDemo)
        val voltageGroup = findViewById<View>(R.id.voltageGroup)
        val tvVoltage = findViewById<TextView>(R.id.tvVoltage)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    // Clock and Wi-Fi only: everything else is event-driven.
                    while (isActive) {
                        tvTime.text = clockFormat.format(Date()).uppercase(Locale.getDefault())
                        ivWifi.alpha = if (onWifi()) 1f else 0.3f
                        delay(1000)
                    }
                }
                launch {
                    app.weather.state.collect { w ->
                        val sun = w.sunUp ?: !isNightUi()
                        ivWeather.setImageResource(if (sun) R.drawable.ic_sun else R.drawable.ic_moon)
                        tvWeather.text = listOfNotNull(w.temperature, w.place).joinToString("  ")
                        bindNav()
                    }
                }
                launch {
                    app.vehicle.state.collect { v ->
                        tvLights.setText(when (v.headlightsOn) {
                            null -> R.string.lights_unknown
                            true -> R.string.lights_on
                            false -> R.string.lights_off
                        })
                        tvDemo.visibility = if (v.isDemo) View.VISIBLE else View.GONE
                        voltageGroup.visibility = if (v.batteryVoltage != null) View.VISIBLE else View.GONE
                        v.batteryVoltage?.let { tvVoltage.text = "%.1f V".format(it) }
                    }
                }
                launch { NavState.current.collect { bindNav() } }
                launch { app.media.state.collect { bindMedia() } }
                launch { app.prefs.changes.collect { bindShortcuts() } }
                launch {
                    combine(ControlBarService.visible, app.prefs.changes) { _, _ -> }.collect { applySystemBars() }
                }
            }
        }
    }

    private fun onWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        return caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun bindNav() {
        val icon = findViewById<ImageView>(R.id.ivNavIcon)
        val distance = findViewById<TextView>(R.id.tvNavDistance)
        val street = findViewById<TextView>(R.id.tvNavStreet)
        val nav = NavState.current.value
        if (nav != null) {
            icon.setImageResource(R.drawable.ic_turn_right)
            distance.visibility = if (nav.distance != null) View.VISIBLE else View.GONE
            distance.text = nav.distance
            street.text = nav.street.orEmpty()
        } else {
            icon.setImageResource(R.drawable.ic_navigation)
            distance.visibility = View.GONE
            street.text = app.weather.state.value.street ?: getString(R.string.where_to)
        }
    }

    // ---------- Map ----------

    private fun setupMap() {
        map = findViewById(R.id.map)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(false)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.isTilesScaledToDpi = true
        map.controller.setZoom(15.5)
        map.controller.setCenter(GeoPoint(WeatherRepository.DEFAULT_LAT, WeatherRepository.DEFAULT_LON))
        if (isNightUi()) map.overlayManager.tilesOverlay.setColorFilter(nightMapFilter())

        locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(this), map)
        val puck = bitmapFromVector(R.drawable.ic_location_puck)
        locationOverlay.setDirectionArrow(puck, puck)
        map.overlays.add(locationOverlay)

        findViewById<View>(R.id.mapTouch).setOnClickListener { launchOrStore(app.prefs.navApp) }
    }

    /** Inverts lightness but keeps hues, so water stays blue and parks stay green. */
    private fun nightMapFilter(): ColorMatrixColorFilter {
        val m = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f))
        m.postConcat(ColorMatrix(floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f)))
        m.postConcat(ColorMatrix().apply { setSaturation(0.35f) })
        m.postConcat(ColorMatrix().apply { setScale(0.72f, 0.80f, 0.95f, 1f) })
        return ColorMatrixColorFilter(m)
    }

    private fun bitmapFromVector(res: Int): Bitmap {
        val d = ContextCompat.getDrawable(this, res)!!
        val b = Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        d.setBounds(0, 0, c.width, c.height)
        d.draw(c)
        return b
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION && hasLocationPermission()) startLocation()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val lm = getSystemService(LocationManager::class.java)
        locationManager = lm
        val providers = lm.allProviders
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (p !in providers) continue
            val l = lm.getLastKnownLocation(p)
            if (l != null && (best == null || l.time > best.time)) best = l
            lm.requestLocationUpdates(p, 10_000L, 25f, locationListener, Looper.getMainLooper())
        }
        locationOverlay.enableMyLocation()
        locationOverlay.enableFollowLocation()
        best?.let {
            map.controller.setCenter(GeoPoint(it))
            app.weather.onLocation(it)
        }
    }

    // ---------- Shortcuts ----------

    private val tileIds = intArrayOf(R.id.tileCarPlay, R.id.tileBluetooth, R.id.tileSpotify, R.id.tileRadio, R.id.tileApps, R.id.tileSettings)

    private fun setupShortcuts() {
        tileIds.forEachIndexed { slot, id ->
            findViewById<View>(id).setOnClickListener { openShortcut(slot) }
        }
    }

    private fun openShortcut(slot: Int) {
        val prefs = app.prefs
        prefs.shortcut(slot)?.let { launchOrStore(it); return }
        when (slot) {
            0 -> launchOrStore(prefs.carplayApp)
            1 -> launchFirstInstalled(AppPrefs.NWD_BT_PHONE, AppPrefs.NWD_BT_MUSIC)
                ?: startSafely(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            2 -> launchOrStore(prefs.musicApp)
            3 -> launchOrStore(AppPrefs.NWD_RADIO)
            4 -> startActivity(Intent(this, AppsActivity::class.java))
            5 -> startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    /** Custom slots and a non-Spotify music app show that app's own icon and name. */
    private fun bindShortcuts() {
        val prefs = app.prefs
        tileIds.forEachIndexed { slot, id ->
            val tile = findViewById<LinearLayout>(id)
            val icon = tile.getChildAt(0) as ImageView
            val label = tile.getChildAt(1) as TextView
            val custom = prefs.shortcut(slot) ?: if (slot == 2 && prefs.musicApp != AppPrefs.SPOTIFY) prefs.musicApp else null
            val info = custom?.let {
                try { packageManager.getApplicationInfo(it, 0) } catch (e: PackageManager.NameNotFoundException) { null }
            }
            if (info != null) {
                icon.setImageDrawable(packageManager.getApplicationIcon(info))
                icon.background = null
                icon.setPadding(0, 0, 0, 0)
                label.text = packageManager.getApplicationLabel(info)
                tile.tag = "custom"
            } else if (tile.tag == "custom") {
                recreate()
                return
            }
        }
    }

    // ---------- Media ----------

    private fun setupMedia() {
        val media = app.media
        findViewById<View>(R.id.btnPrev).setOnClickListener { media.previous() }
        findViewById<View>(R.id.btnNext).setOnClickListener { media.next() }
        findViewById<View>(R.id.btnPlayPause).setOnClickListener { media.togglePlay() }
        findViewById<View>(R.id.musicRow).setOnClickListener {
            if (!media.openPlayer()) launchOrStore(media.state.value.packageName ?: app.prefs.musicApp)
        }
    }

    private fun bindMedia() {
        val np = app.media.state.value
        findViewById<TextView>(R.id.tvSong).text = np.title ?: getString(R.string.not_playing)
        findViewById<TextView>(R.id.tvArtist).apply {
            text = np.artist
            visibility = if (np.artist.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val art = findViewById<ImageView>(R.id.ivArt)
        if (np.art != null) art.setImageBitmap(np.art) else art.setImageResource(R.drawable.art_placeholder)
        findViewById<ImageView>(R.id.btnPlayPause).setImageResource(if (np.playing) R.drawable.ic_pause else R.drawable.ic_play)
    }

    // ---------- Launching ----------

    private fun launchFirstInstalled(vararg packages: String): Unit? {
        for (pkg in packages) {
            val intent = packageManager.getLaunchIntentForPackage(pkg) ?: continue
            startSafely(intent)
            return Unit
        }
        return null
    }

    private fun launchOrStore(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        startSafely(intent)
    }

    private fun startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (ignored: ActivityNotFoundException) {
        }
    }

    // ---------- Lifecycle ----------

    override fun onResume() {
        super.onResume()
        map.onResume()
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        locationManager?.removeUpdates(locationListener)
        locationOverlay.disableMyLocation()
        map.onDetach()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    /**
     * With the bar at the top it sits over the firmware status bar, so that bar must stay
     * (it reserves the space). Otherwise the dashboard uses the full screen.
     */
    @Suppress("DEPRECATION")
    private fun applySystemBars() {
        val barOnTop = ControlBarService.visible.value && app.prefs.barAtTop
        window.decorView.systemUiVisibility = if (barOnTop) {
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else {
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        if (barOnTop) window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        else window.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }

    companion object {
        private const val REQ_LOCATION = 1
    }
}
