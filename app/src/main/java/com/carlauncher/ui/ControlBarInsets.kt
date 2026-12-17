package com.carlauncher.ui

import android.util.TypedValue
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.carlauncher.app
import com.carlauncher.controlbar.ControlBarService
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The bottom bar is an overlay and cannot shrink other apps, but our own screens can leave
 * room for it so nothing of ours sits underneath.
 */
fun AppCompatActivity.bottomInsetForControlBar(target: View) {
    val basePadding = target.paddingBottom
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            combine(ControlBarService.visible, app.prefs.changes) { visible, _ ->
                if (visible && !app.prefs.barAtTop) app.prefs.barHeightDp else 0
            }.collect { barDp ->
                val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, barDp.toFloat(), resources.displayMetrics).toInt()
                target.setPadding(target.paddingLeft, target.paddingTop, target.paddingRight, basePadding + px)
            }
        }
    }
}
