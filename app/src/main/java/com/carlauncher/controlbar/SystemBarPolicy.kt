package com.carlauncher.controlbar

import android.content.Context
import android.provider.Settings
import android.util.Log

/**
 * Hides the firmware's own top bar (back/home/recents/clock) in every app, so the control bar
 * is the only navigation bar. Uses Android 10's global immersive policy, which needs
 * WRITE_SECURE_SETTINGS (granted over adb). Swiping down from the top edge still reveals the
 * firmware bar briefly.
 *
 * Only ever writes our own value or clears it, so a policy set by someone else is left alone.
 * Undo by hand: adb shell settings put global policy_control null
 */
object SystemBarPolicy {

    private const val TAG = "SystemBarPolicy"
    private const val KEY = "policy_control"
    private const val HIDE_STATUS = "immersive.status=*"

    fun apply(context: Context, hide: Boolean) {
        if (!ControlBarEnabler.canSelfEnable(context)) return
        val cr = context.contentResolver
        try {
            val current = Settings.Global.getString(cr, KEY)
            when {
                hide && current != HIDE_STATUS && current.isNullOrEmpty() || hide && current == "null" ->
                    Settings.Global.putString(cr, KEY, HIDE_STATUS)
                !hide && current == HIDE_STATUS ->
                    Settings.Global.putString(cr, KEY, null)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot change system bar policy", e)
        }
    }
}
