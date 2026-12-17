package com.carlauncher.ui

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.carlauncher.BuildConfig
import com.carlauncher.R
import com.carlauncher.app
import com.carlauncher.controlbar.ControlBarService
import com.carlauncher.data.AppPrefs
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Two-pane settings: a category rail on the left, the selected category on a card on the right. */
class SettingsActivity : AppCompatActivity() {

    private data class Category(val key: String, val title: String, val icon: Int)

    private val categories = listOf(
        Category("cat_appearance", "Appearance", R.drawable.ic_palette),
        Category("cat_display", "Display", R.drawable.ic_brightness),
        Category("cat_bar", "Control bar", R.drawable.ic_dock),
        Category("cat_audio", "Audio", R.drawable.ic_volume),
        Category("cat_apps", "Applications", R.drawable.ic_apps),
        Category("cat_vehicle", "Vehicle", R.drawable.ic_car),
        Category("cat_system", "System", R.drawable.ic_info),
    )
    private val railItems = mutableListOf<TextView>()
    private var current = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        bottomInsetForControlBar(findViewById(R.id.settingsRoot))
        buildRail()
        current = savedInstanceState?.getInt(STATE_CATEGORY) ?: 0
        select(current, replaceFragment = savedInstanceState == null)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CATEGORY, current)
    }

    private fun buildRail() {
        val rail = findViewById<LinearLayout>(R.id.rail)
        val dp = resources.displayMetrics.density
        categories.forEachIndexed { index, cat ->
            val item = TextView(this).apply {
                text = cat.title
                textSize = 18f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                compoundDrawablePadding = (16 * dp).toInt()
                val icon = ContextCompat.getDrawable(context, cat.icon)!!.mutate()
                icon.setBounds(0, 0, (24 * dp).toInt(), (24 * dp).toInt())
                setCompoundDrawables(icon, null, null, null)
                setBackgroundResource(R.drawable.rail_item_bg)
                isClickable = true
                setOnClickListener { select(index, replaceFragment = true) }
            }
            rail.addView(item, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (54 * dp).toInt())
                .apply { bottomMargin = (4 * dp).toInt() })
            railItems += item
        }
    }

    private fun select(index: Int, replaceFragment: Boolean) {
        current = index
        val accent = ContextCompat.getColor(this, R.color.accent)
        val normal = ContextCompat.getColor(this, R.color.text_primary)
        railItems.forEachIndexed { i, item ->
            val on = i == index
            item.isSelected = on
            item.setTextColor(if (on) accent else normal)
            item.typeface = if (on) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
            item.compoundDrawables[0]?.setTint(if (on) accent else normal)
        }
        findViewById<TextView>(R.id.categoryTitle).text = categories[index].title
        if (replaceFragment) {
            val fragment = SettingsFragment().apply {
                arguments = Bundle().apply { putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, categories[index].key) }
            }
            supportFragmentManager.beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.settingsContainer, fragment)
                .commit()
        }
    }

    companion object {
        private const val STATE_CATEGORY = "category"
    }
}

class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)
        val ctx = requireContext()
        val app = ctx.app

        // App pickers: "" means the built-in default for that slot. Only the Applications page has them.
        val apps = if (findPreference<Preference>(AppPrefs.NAV_APP) != null) installedApps() else emptyList()
        fun fillAppList(key: String, defaultLabel: String) {
            findPreference<ListPreference>(key)?.apply {
                entries = (listOf(defaultLabel) + apps.map { it.first }).toTypedArray()
                entryValues = (listOf("") + apps.map { it.second }).toTypedArray()
                if (value == null) value = ""
            }
        }
        fillAppList(AppPrefs.NAV_APP, "Default (Google Maps)")
        fillAppList(AppPrefs.MUSIC_APP, "Default (Spotify)")
        fillAppList(AppPrefs.CARPLAY_APP, "Default (ZLink)")
        for (slot in 0..5) fillAppList("${AppPrefs.SHORTCUT_PREFIX}$slot", "Default")

        findPreference<ListPreference>(AppPrefs.ANIMATION_SCALE)?.setOnPreferenceChangeListener { _, newValue ->
            applyAnimationScale(newValue.toString().toFloat())
        }
        findPreference<Preference>(AppPrefs.DAY_BRIGHTNESS)?.setOnPreferenceChangeListener { _, v ->
            if (!app.theme.night.value) app.brightness.set(v as Int)
            true
        }
        findPreference<Preference>(AppPrefs.NIGHT_BRIGHTNESS)?.setOnPreferenceChangeListener { _, v ->
            if (app.theme.night.value) app.brightness.set(v as Int)
            true
        }

        click("swc_learn") {
            val intent = Intent().setClassName("com.nwd.factory.setting", "com.nwd.factory.study.StudyMainActivity")
            startSafely(intent)
        }
        click("permissions") { openFirstMissingPermission() }
        click("android_settings") { startSafely(Intent(Settings.ACTION_SETTINGS)) }
        click("restore_launcher") { startSafely(Intent(Settings.ACTION_HOME_SETTINGS)) }
        click("restart") {
            val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(launch)
            Runtime.getRuntime().exit(0)
        }
        findPreference<Preference>("version")?.summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        findPreference<Preference>("hardware")?.summary = hardwareSummary()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val app = requireContext().app
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    app.vehicle.state.collect { v ->
                        fun yn(b: Boolean?, on: String, off: String) = when (b) { null -> "unavailable"; true -> on; false -> off }
                        findPreference<Preference>("vehicle_status")?.summary = buildString {
                            append("Source: ${v.source}\n")
                            append("Headlights: ${yn(v.headlightsOn, "on", "off")}\n")
                            append("Reverse: ${yn(v.reversing, "engaged", "not engaged")}\n")
                            append("Battery: ${v.batteryVoltage?.let { "%.1f V".format(it) } ?: "unavailable"}")
                        }
                    }
                }
                launch {
                    app.vehicle.lastKey.collect { k ->
                        findPreference<Preference>("last_key")?.summary = k?.let {
                            "${it.name} (code ${it.code}, type ${it.type}) at ${DateFormat.getTimeInstance().format(Date(it.timestamp))}"
                        } ?: "Press a steering wheel or panel button to see it here"
                    }
                }
                launch {
                    combine(ControlBarService.running, app.media.hasAccess) { a, b -> a to b }.collect {
                        findPreference<Preference>("permissions")?.summary = permissionSummary()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        findPreference<Preference>("permissions")?.summary = permissionSummary()
    }

    private fun click(key: String, action: () -> Unit) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener { action(); true }
    }

    private fun startSafely(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            view?.let { com.google.android.material.snackbar.Snackbar.make(it, "Not available on this head unit", 3000).show() }
        }
    }

    private fun installedApps(): List<Pair<String, String>> {
        val pm = requireContext().packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != requireContext().packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    private data class Permission(val label: String, val granted: Boolean, val fix: Intent?)

    private fun permissions(): List<Permission> {
        val ctx = requireContext()
        return listOf(
            Permission("Control bar (accessibility)", ControlBarService.running.value,
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
            Permission("Now playing & directions (notification access)",
                NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName),
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
            Permission("Brightness (modify system settings)", Settings.System.canWrite(ctx),
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))),
            Permission("Location", ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED, null),
            Permission("Animation speed (ADB grant only)", ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED, null),
        )
    }

    private fun permissionSummary() = permissions().joinToString("\n") { (if (it.granted) "✓ " else "✗ ") + it.label }

    private fun openFirstMissingPermission() {
        permissions().firstOrNull { !it.granted && it.fix != null }?.fix?.let { startSafely(it) }
    }

    private fun applyAnimationScale(scale: Float): Boolean {
        val resolver = requireContext().contentResolver
        return try {
            Settings.Global.putFloat(resolver, Settings.Global.WINDOW_ANIMATION_SCALE, scale)
            Settings.Global.putFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, scale)
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
            true
        } catch (e: SecurityException) {
            view?.let {
                com.google.android.material.snackbar.Snackbar.make(it, "Needs an ADB grant: see README", 4000).show()
            }
            false
        }
    }

    private fun hardwareSummary(): String {
        val ctx = requireContext()
        val dm = resources.displayMetrics
        val mem = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return buildString {
            append("${Build.MANUFACTURER} ${Build.MODEL} (${Build.HARDWARE})\n")
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.joinToString()}\n")
            append("Screen ${dm.widthPixels}×${dm.heightPixels} @ ${dm.densityDpi} dpi\n")
            append("RAM ${mem.totalMem / (1024 * 1024)} MB, ${Runtime.getRuntime().availableProcessors()} CPU cores online")
        }
    }
}
