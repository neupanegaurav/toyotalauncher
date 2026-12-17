package com.carlauncher

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.carlauncher.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NavInstruction(val distance: String?, val street: String?, val packageName: String)

/** Turn-by-turn text taken from the navigation app's ongoing notification. */
object NavState {
    private val _current = MutableStateFlow<NavInstruction?>(null)
    val current: StateFlow<NavInstruction?> = _current

    fun update(i: NavInstruction) {
        _current.value = i
    }

    fun clear(packageName: String) {
        if (_current.value?.packageName == packageName) _current.value = null
    }
}

/**
 * Notification access lets the launcher read media sessions and the navigation app's
 * turn-by-turn notification. It never reads or stores other notifications.
 */
class MediaListener : NotificationListenerService() {

    override fun onListenerConnected() {
        app.media.start()
        activeNotifications?.forEach { onNotificationPosted(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!isNavigation(sbn)) return
        val extras = sbn.notification.extras
        NavState.update(
            NavInstruction(
                distance = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.ifBlank { null },
                street = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.ifBlank { null },
                packageName = sbn.packageName,
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (isNavigation(sbn)) NavState.clear(sbn.packageName)
    }

    private fun isNavigation(sbn: StatusBarNotification) =
        sbn.isOngoing && (sbn.packageName == AppPrefs.MAPS || sbn.packageName == AppPrefs.WAZE)
}
