package com.carlauncher.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.carlauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** App drawer: searchable grid of every launchable app, shown as rounded cards. */
class AppsActivity : AppCompatActivity() {

    private class AppEntry(val label: String, val packageName: String, val activity: String, val icon: Drawable)

    private var all: List<AppEntry> = emptyList()
    private var shown: List<AppEntry> = emptyList()
    private lateinit var adapter: BaseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_apps)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        bottomInsetForControlBar(findViewById(R.id.appsRoot))

        val grid = findViewById<GridView>(R.id.grid)
        adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(position: Int) = shown[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)
                val app = shown[position]
                v.findViewById<ImageView>(R.id.icon).setImageDrawable(app.icon)
                v.findViewById<TextView>(R.id.label).text = app.label
                return v
            }
        }
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, position, _ -> open(shown[position]) }
        grid.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, state: Int) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
            }
            override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {}
        })

        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })

        // Loading icons is slow on this CPU, so do it off the main thread.
        lifecycleScope.launch {
            all = withContext(Dispatchers.IO) { loadApps() }
            filter(findViewById<EditText>(R.id.search).text.toString())
        }
    }

    private fun loadApps(): List<AppEntry> {
        val pm = packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name, it.loadIcon(pm)) }
            .sortedBy { it.label.lowercase() }
    }

    private fun filter(query: String) {
        val q = query.trim()
        shown = if (q.isEmpty()) all else all.filter { it.label.contains(q, ignoreCase = true) }
        adapter.notifyDataSetChanged()
        findViewById<TextView>(R.id.appCount).text = if (q.isEmpty()) "${all.size} apps" else "${shown.size} of ${all.size}"
        val empty = shown.isEmpty() && all.isNotEmpty()
        findViewById<View>(R.id.empty).visibility = if (empty) View.VISIBLE else View.GONE
        findViewById<View>(R.id.grid).visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun open(app: AppEntry) {
        hideKeyboard()
        startActivity(Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.packageName, app.activity)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun hideKeyboard() {
        val search = findViewById<EditText>(R.id.search)
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
    }
}
