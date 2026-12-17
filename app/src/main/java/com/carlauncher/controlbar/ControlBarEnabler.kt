package com.carlauncher.controlbar

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log

/**
 * The NWD firmware switches third-party accessibility services off whenever the APK is
 * updated. If the user granted WRITE_SECURE_SETTINGS over adb, this turns ours back on.
 * Without that grant it does nothing and Settings shows the manual step instead.
 *
 * Undo: adb shell settings put secure enabled_accessibility_services null
 */
object ControlBarEnabler {

    private const val TAG = "ControlBarEnabler"

    fun component(context: Context) = ComponentName(context, ControlBarService::class.java).flattenToString()

    fun isEnabled(context: Context): Boolean {
        val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return list?.split(':')?.any { it.equals(component(context), ignoreCase = true) } == true
    }

    fun canSelfEnable(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** @return true if the service is enabled after the call. */
    fun ensureEnabled(context: Context): Boolean {
        if (isEnabled(context)) return true
        if (!canSelfEnable(context)) return false
        return try {
            val cr = context.contentResolver
            val existing = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.split(':')?.filter { it.isNotBlank() && it != "null" }.orEmpty()
            val updated = (existing + component(context)).distinct().joinToString(":")
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            Log.i(TAG, "Re-enabled control bar service")
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot enable control bar service", e)
            false
        }
    }

    /** Turns the service off, leaving any other enabled services alone. */
    fun disable(context: Context) {
        if (!canSelfEnable(context)) return
        val cr = context.contentResolver
        val rest = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.filter { it.isNotBlank() && it != "null" && !it.equals(component(context), true) }.orEmpty()
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, rest.joinToString(":"))
    }
}
