package com.carlauncher.controlbar

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.carlauncher.R
import com.carlauncher.app
import com.carlauncher.theme.ThemeMode
import com.carlauncher.vehicle.VehicleState
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The permanent multimedia/navigation bar, drawn as an accessibility overlay so it stays
 * above every app (and above the firmware status bar when placed at the top), and so Back,
 * Home and Recents are available as global actions.
 *
 * Safety: the bar is removed while reversing and while camera or permission screens are in
 * the foreground. Removing the window (not just hiding the view) guarantees it cannot
 * intercept touches there.
 */
class ControlBarService : AccessibilityService() {

    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var bar: View
    private var panel: View? = null
    private var barAttached = false
    private var draggingVolume = false
    private val foreground = MutableStateFlow<String?>(null)
    private val dismissPanel = Runnable { hidePanel() }

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)
        bar = LayoutInflater.from(themed).inflate(R.layout.control_bar, null)
        wireBar()
        _running.value = true

        val app = app
        scope.launch {
            combine(app.vehicle.state, foreground, app.prefs.changes) { vehicle, pkg, _ -> shouldShow(vehicle, pkg) }
                .distinctUntilChanged()
                .collect { setBarAttached(it) }
        }
        scope.launch {
            // The firmware's top bar is hidden only while our bar is actually on screen at the bottom,
            // so there is always some way to navigate.
            combine(_visible, app.prefs.changes) { visible, _ ->
                visible && !app.prefs.barAtTop && app.prefs.hideSystemBar
            }.distinctUntilChanged().collect { SystemBarPolicy.apply(this@ControlBarService, it) }
        }
        scope.launch {
            app.prefs.changes.map { app.prefs.barAtTop to app.prefs.barHeightDp }
                .distinctUntilChanged()
                .collect { if (barAttached) wm.updateViewLayout(bar, barParams()) }
        }
        scope.launch {
            app.audio.state.collect { audio ->
                val seek = bar.findViewById<SeekBar>(R.id.barVolume)
                seek.max = audio.max
                if (!draggingVolume) seek.progress = if (audio.muted) 0 else audio.volume
                bar.findViewById<ImageView>(R.id.barMute).apply {
                    setBackgroundResource(if (audio.muted) R.drawable.bar_mute_active else 0)
                    setColorFilter(if (audio.muted) ACCENT else WHITE)
                }
            }
        }
        scope.launch {
            app.media.state.collect {
                bar.findViewById<ImageView>(R.id.barPlay)
                    .setImageResource(if (it.playing) R.drawable.bar_pause else R.drawable.bar_play)
            }
        }
        scope.launch { app.theme.night.collect { bindTheme(it) } }
    }

    private fun shouldShow(vehicle: VehicleState, pkg: String?): Boolean =
        app.prefs.barEnabled && vehicle.reversing != true && pkg !in SAFETY_PACKAGES

    private fun barParams(): WindowManager.LayoutParams {
        val top = app.prefs.barAtTop
        val height = if (top) statusBarHeight() else dp(app.prefs.barHeightDp)
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply { gravity = if (top) Gravity.TOP else Gravity.BOTTOM }
    }

    private fun setBarAttached(show: Boolean) {
        if (show == barAttached) return
        if (show) {
            wm.addView(bar, barParams())
        } else {
            hidePanel()
            wm.removeView(bar)
        }
        barAttached = show
        _visible.value = show
    }

    private fun wireBar() {
        val app = app
        bar.findViewById<View>(R.id.barMute).setOnClickListener { app.audio.toggleMute() }
        bar.findViewById<View>(R.id.barVolumeUp).setOnClickListener { app.audio.step(up = true) }
        bar.findViewById<SeekBar>(R.id.barVolume).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) app.audio.setVolume(progress)
            }
            override fun onStartTrackingTouch(sb: SeekBar) { draggingVolume = true }
            override fun onStopTrackingTouch(sb: SeekBar) { draggingVolume = false }
        })

        bar.findViewById<View>(R.id.barPrev).setOnClickListener { app.media.previous() }
        bar.findViewById<View>(R.id.barPlay).setOnClickListener { app.media.togglePlay() }
        bar.findViewById<View>(R.id.barNext).setOnClickListener { app.media.next() }

        val day = bar.findViewById<View>(R.id.barDay)
        val night = bar.findViewById<View>(R.id.barNight)
        // Single tap: switch theme. Double tap or long press: brightness panel.
        // A single tap waits ~300 ms to make sure it isn't the first half of a double tap.
        for ((view, mode) in listOf(day to ThemeMode.DAY, night to ThemeMode.NIGHT)) {
            val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    app.prefs.themeMode = mode
                    return true
                }
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    showPanel()
                    return true
                }
                override fun onLongPress(e: MotionEvent) {
                    showPanel()
                }
            })
            view.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.isPressed = true
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.isPressed = false
                }
                detector.onTouchEvent(event)
            }
        }

        bar.findViewById<View>(R.id.barBack).setOnClickListener { performGlobalAction(GLOBAL_ACTION_BACK) }
        bar.findViewById<View>(R.id.barHome).setOnClickListener { performGlobalAction(GLOBAL_ACTION_HOME) }
        bar.findViewById<View>(R.id.barRecents).setOnClickListener { performGlobalAction(GLOBAL_ACTION_RECENTS) }
        bar.findViewById<View>(R.id.barNavigate).setOnClickListener { launch(app.prefs.navApp) }
    }

    private fun bindTheme(night: Boolean) {
        val day = bar.findViewById<ImageView>(R.id.barDay)
        val moon = bar.findViewById<ImageView>(R.id.barNight)
        day.setBackgroundResource(if (night) 0 else R.drawable.bar_toggle_active)
        moon.setBackgroundResource(if (night) R.drawable.bar_toggle_active else 0)
        panel?.let { bindPanel(it) }
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (ignored: Exception) {
        }
    }

    // ---------- Brightness / theme panel ----------

    private fun showPanel() {
        if (panel != null) {
            hidePanel()
            return
        }
        val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)
        val view = LayoutInflater.from(themed).inflate(R.layout.control_panel, null)
        val app = app
        val seek = view.findViewById<SeekBar>(R.id.panelBrightness)
        seek.min = app.prefs.minBrightness
        seek.max = 100
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                view.findViewById<TextView>(R.id.panelBrightnessValue).text = "$progress%"
                if (fromUser) app.brightness.set(progress)
                keepPanelOpen()
            }
            override fun onStartTrackingTouch(sb: SeekBar) = keepPanelOpen()
            override fun onStopTrackingTouch(sb: SeekBar) = keepPanelOpen()
        })
        val chips = mapOf(
            R.id.chipAutoLights to ThemeMode.AUTO_HEADLIGHTS,
            R.id.chipAutoSun to ThemeMode.AUTO_SUN,
            R.id.chipDay to ThemeMode.DAY,
            R.id.chipNight to ThemeMode.NIGHT,
        )
        for ((id, mode) in chips) {
            view.findViewById<View>(id).setOnClickListener {
                app.prefs.themeMode = mode
                bindPanel(view)
                keepPanelOpen()
            }
        }
        bindPanel(view)

        val top = app.prefs.barAtTop
        // Inflated without a parent, so the layout's own root width is ignored: set it here.
        val width = minOf(dp(PANEL_WIDTH_DP), resources.displayMetrics.widthPixels - dp(32))
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = (if (top) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
            y = (if (top) statusBarHeight() else dp(app.prefs.barHeightDp)) + dp(10)
        }
        wm.addView(view, params)
        panel = view
        keepPanelOpen()
    }

    private fun bindPanel(view: View) {
        val app = app
        val brightness = app.brightness.read()
        view.findViewById<SeekBar>(R.id.panelBrightness).progress = brightness
        view.findViewById<TextView>(R.id.panelBrightnessValue).text = "$brightness%"
        view.findViewById<View>(R.id.panelWarning).visibility = if (app.brightness.canWrite) View.GONE else View.VISIBLE
        val current = app.prefs.themeMode
        listOf(
            R.id.chipAutoLights to ThemeMode.AUTO_HEADLIGHTS,
            R.id.chipAutoSun to ThemeMode.AUTO_SUN,
            R.id.chipDay to ThemeMode.DAY,
            R.id.chipNight to ThemeMode.NIGHT,
        ).forEach { (id, mode) ->
            view.findViewById<View>(id).setBackgroundResource(
                if (mode == current) R.drawable.bar_chip_active else R.drawable.bar_chip_bg
            )
        }
    }

    private fun keepPanelOpen() {
        handler.removeCallbacks(dismissPanel)
        handler.postDelayed(dismissPanel, 6000)
    }

    private fun hidePanel() {
        handler.removeCallbacks(dismissPanel)
        panel?.let { wm.removeView(it) }
        panel = null
    }

    // ---------- Accessibility ----------

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in TRANSIENT_PACKAGES) return
        // The NWD firmware launches its stock launcher explicitly during boot, bypassing the default
        // home. Shortly after boot, send it Home once so the user's chosen launcher (this one) shows.
        if (pkg == STOCK_LAUNCHER && !bootHomeFixed &&
            android.os.SystemClock.elapsedRealtime() < BOOT_WINDOW_MS && isDefaultHome()
        ) {
            bootHomeFixed = true
            handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 1500)
        }
        foreground.value = pkg
    }

    private var bootHomeFixed = false

    private fun isDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == packageName
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        _running.value = false
        _visible.value = false
        hidePanel()
        if (barAttached) wm.removeView(bar)
        barAttached = false
        scope.cancel()
        // Never leave the device without a navigation bar.
        SystemBarPolicy.apply(this, hide = false)
        super.onDestroy()
    }

    private fun dp(value: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(48)
    }

    companion object {
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val ACCENT = 0xFF0A84FF.toInt()
        private const val PANEL_WIDTH_DP = 540

        private val _running = MutableStateFlow(false)
        /** True while the accessibility service is connected. */
        val running: StateFlow<Boolean> = _running
        private val _visible = MutableStateFlow(false)
        /** True while the bar is on screen. */
        val visible: StateFlow<Boolean> = _visible

        /** Never draw over reversing cameras or permission/security screens. */
        val SAFETY_PACKAGES = setOf(
            "com.nwd.backcar",
            "com.nwd.carkit360camera",
            "com.nwd.carkithd2cam",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
        )

        /** Windows that are not "the app on screen" (shade, keyboard) and should be ignored. */
        private const val STOCK_LAUNCHER = "com.android.launcher"
        private const val BOOT_WINDOW_MS = 5 * 60_000L

        private val TRANSIENT_PACKAGES = setOf(
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
        )
    }
}
