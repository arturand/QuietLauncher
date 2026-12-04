@file:Suppress("DEPRECATION")

package com.quiet.launcher

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

data class App(val label: String, val pkg: String, val cls: String) {
    val key: String get() = "$pkg/$cls"
}

class MainActivity : Activity() {

    private lateinit var p: Prefs
    private var apps: List<App> = emptyList()
    private var shown: List<App> = emptyList()

    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var favBox: LinearLayout
    private lateinit var focusLine: TextView
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var adapter: AppAdapter
    private lateinit var gestures: GestureDetector

    private val ui = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateFocus()
            ui.postDelayed(this, 30_000L)
        }
    }

    private var fg = 0
    private var bg = 0
    private var dim = 0
    private var scale = 1f

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Prefs(this)
        fg = if (p.light) 0xFF0B0B0B.toInt() else 0xFFF2F2F2.toInt()
        bg = if (p.light) 0xFFFAFAFA.toInt() else Color.BLACK
        dim = if (p.light) 0xFF8A8A8A.toInt() else 0xFF6F6F6F.toInt()
        scale = when (p.size) { "s" -> 0.88f; "l" -> 1.15f; else -> 1f }

        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (p.light) {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }
        home = buildHome()
        drawer = buildDrawer()
        drawer.visibility = View.GONE
        root.addView(home, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (abs(dy) < abs(dx) || abs(dy) < dp(60)) return false
                val open = drawer.visibility == View.VISIBLE
                if (dy < 0 && !open) { openDrawer(); return true }
                if (dy > 0 && open && !list.canScrollVertically(-1)) { closeDrawer(); return true }
                return false
            }
        })

        if (!p.welcomed) welcome()
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        renderFavs()
        updateFocus()
        ui.removeCallbacks(ticker)
        ui.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(ticker)
    }

    override fun onStop() {
        super.onStop()
        closeDrawer()
    }

    // Pressing Home while already home closes the app list.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Back closes the app list; the launcher itself never finishes.")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    // ---------- building the screens ----------

    private fun dp(v: Int): Float = v * resources.displayMetrics.density
    private fun px(v: Int): Int = dp(v).toInt()

    private fun tv(text: String, sp: Float, color: Int, thin: Boolean = true): TextView =
        TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale)
            setTextColor(color)
            typeface = Typeface.create(if (thin) "sans-serif-light" else "sans-serif", Typeface.NORMAL)
        }

    private fun buildHome(): LinearLayout {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(28), px(36), px(28), px(14))
        }
        val clockFmt = if (p.h24) "HH:mm" else "h:mm"
        val clock = TextClock(this).apply {
            format24Hour = clockFmt
            format12Hour = clockFmt
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 84f * scale)
            setTextColor(fg)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.03f
            includeFontPadding = false
            setOnClickListener { safeStart(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        }
        val date = TextClock(this).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, d MMMM"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
            setTextColor(dim)
            setPadding(0, px(6), 0, 0)
            setOnClickListener { openCalendar() }
        }
        focusLine = tv("", 14f, fg, thin = false).apply { setPadding(0, px(6), 0, 0) }
        v.addView(clock)
        v.addView(date)
        v.addView(focusLine)
        v.addView(View(this), LinearLayout.LayoutParams(MATCH, 0, 1f))

        favBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        v.addView(favBox)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, px(26), 0, 0)
        }
        val actions: List<Pair<String, () -> Unit>> = listOf(
            "Phone" to { safeStart(Intent(Intent.ACTION_DIAL)); Unit },
            "Focus" to { focusDialog() },
            "Settings" to { settingsDialog() },
            "Camera" to { safeStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); Unit }
        )
        actions.forEachIndexed { i, (label, act) ->
            val b = tv(label, 15f, dim, thin = false).apply {
                gravity = when (i) {
                    0 -> Gravity.START
                    actions.size - 1 -> Gravity.END
                    else -> Gravity.CENTER_HORIZONTAL
                }
                setPadding(0, px(12), 0, px(12))
                setOnClickListener { act() }
            }
            bar.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        v.addView(bar)

        val hint = tv("Swipe up for all apps", 12f, dim, thin = false).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, px(4), 0, px(4))
            setOnClickListener { openDrawer() }
        }
        v.addView(hint, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        return v
    }

    private fun buildDrawer(): LinearLayout {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(28), px(24), px(28), px(10))
            setBackgroundColor(bg)
            isClickable = true
        }
        search = EditText(this).apply {
            hint = "Search apps"
            setHintTextColor(dim)
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, px(8), 0, px(8))
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { filter() }
            })
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_GO && shown.isNotEmpty()) {
                    launch(shown[0]); true
                } else false
            }
        }
        v.addView(search, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        v.addView(View(this).apply { setBackgroundColor(dim); alpha = 0.35f },
            LinearLayout.LayoutParams(MATCH, maxOf(1, px(1) / 2)))

        adapter = AppAdapter()
        list = ListView(this).apply {
            divider = null
            isVerticalScrollBarEnabled = false
            selector = ColorDrawable(Color.TRANSPARENT)
            setPadding(0, px(10), 0, 0)
            clipToPadding = false
            setOnItemClickListener { _, _, pos, _ -> launch(shown[pos]) }
            setOnItemLongClickListener { _, _, pos, _ -> appOptions(shown[pos]); true }
        }
        list.adapter = adapter
        v.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val close = tv("Close", 14f, dim, thin = false).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, px(10), 0, px(6))
            setOnClickListener { closeDrawer() }
        }
        v.addView(close, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        return v
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount(): Int = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val t = (convertView as? TextView) ?: tv("", 22f, fg).apply {
                setPadding(0, px(8), 0, px(8))
            }
            val a = shown[position]
            val sb = SpannableStringBuilder(a.label)
            if (a.pkg in p.distract) {
                val n = p.opens(a.pkg)
                val tag = if (n > 0) "   $n× today" else "   limited"
                val start = sb.length
                sb.append(tag)
                sb.setSpan(ForegroundColorSpan(dim), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(RelativeSizeSpan(0.55f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            t.text = sb
            t.setTextColor(if (blocked(a)) dim else fg)
            return t
        }
    }

    // ---------- rendering ----------

    private fun loadApps() {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { App(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .sortedBy { it.label.lowercase() }
        filter()
    }

    private fun filter() {
        val q = search.text.toString().trim().lowercase()
        shown = if (q.isEmpty()) apps else apps.filter { it.label.lowercase().contains(q) }
        adapter.notifyDataSetChanged()
    }

    private fun renderFavs() {
        favBox.removeAllViews()
        val favs = p.favs.mapNotNull { k -> apps.find { it.key == k } }
        if (favs.isEmpty()) {
            favBox.addView(tv("Long-press any app in the list to pin it here.", 15f, dim, thin = false).apply {
                setPadding(0, px(8), 0, px(8))
                setOnClickListener { openDrawer() }
            })
            return
        }
        for (a in favs) {
            val t = tv(a.label, 32f, if (blocked(a)) dim else fg).apply {
                setPadding(0, px(5), 0, px(5))
                if (blocked(a)) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                setOnClickListener { launch(a) }
                setOnLongClickListener { appOptions(a); true }
            }
            favBox.addView(t, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun refresh() {
        renderFavs()
        adapter.notifyDataSetChanged()
        updateFocus()
    }

    private fun updateFocus() {
        if (p.focusOn()) {
            focusLine.text = "Focus on · ${p.focusLeftMin()} min left"
        } else {
            focusLine.text = ""
            if (p.focusUntil != 0L) {
                p.focusUntil = 0L
                renderFavs()
                adapter.notifyDataSetChanged()
            }
        }
    }

    // ---------- drawer ----------

    private fun openDrawer() {
        if (drawer.visibility == View.VISIBLE) return
        search.setText("")
        list.setSelection(0)
        drawer.visibility = View.VISIBLE
        drawer.translationY = (drawer.parent as View).height.toFloat()
        drawer.animate().translationY(0f).setDuration(220L).start()
        search.requestFocus()
        ui.postDelayed({
            getSystemService(InputMethodManager::class.java)
                ?.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }, 240L)
    }

    private fun closeDrawer() {
        if (!::drawer.isInitialized || drawer.visibility != View.VISIBLE) return
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
        drawer.animate().cancel()
        drawer.visibility = View.GONE
        search.setText("")
    }

    // ---------- launching ----------

    private fun blocked(a: App): Boolean = p.focusOn() && a.pkg in p.distract

    private fun dlg(): AlertDialog.Builder = AlertDialog.Builder(
        this,
        if (p.light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        else android.R.style.Theme_DeviceDefault_Dialog_Alert
    )

    private fun launch(a: App) {
        if (blocked(a)) {
            dlg().setTitle("${a.label} is paused")
                .setMessage("Focus is on for ${p.focusLeftMin()} more min. Distracting apps stay locked until it ends.")
                .setPositiveButton("Keep focusing", null)
                .setNegativeButton("End focus") { _, _ -> p.focusUntil = 0L; refresh() }
                .show()
            return
        }
        if (a.pkg in p.distract) {
            val n = p.opens(a.pkg)
            val labels = arrayOf("1 minute", "5 minutes", "10 minutes", "15 minutes")
            val mins = intArrayOf(1, 5, 10, 15)
            dlg().setTitle("${a.label} · opened $n× today. How long?")
                .setItems(labels) { _, w ->
                    if (start(a)) scheduleLimit(a, mins[w])
                }
                .setNegativeButton("Never mind", null)
                .show()
            return
        }
        start(a)
    }

    private fun start(a: App): Boolean {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(a.pkg, a.cls))
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val ok = safeStart(i)
        if (ok) p.bump(a.pkg)
        return ok
    }

    private fun safeStart(i: Intent): Boolean = try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Toast.makeText(this, "Can't open that", Toast.LENGTH_SHORT).show()
        false
    }

    private fun scheduleLimit(a: App, minutes: Int) {
        val am = getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            this, a.pkg.hashCode(),
            Intent(this, LimitReceiver::class.java)
                .putExtra("label", a.label)
                .putExtra("min", minutes),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, pi)
    }

    private fun openCalendar() {
        val b = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
        ContentUris.appendId(b, System.currentTimeMillis())
        safeStart(Intent(Intent.ACTION_VIEW).setData(b.build()))
    }

    // ---------- dialogs ----------

    private fun welcome() {
        dlg().setTitle("Make it your home screen")
            .setMessage("Choose Quiet Launcher as your default home app. Long-press apps in the list to pin them, and mark distracting ones so they ask before opening.")
            .setPositiveButton("Set as home") { _, _ -> safeStart(Intent(Settings.ACTION_HOME_SETTINGS)) }
            .setNegativeButton("Later", null)
            .setOnDismissListener {
                p.welcomed = true
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                }
            }
            .show()
    }

    private fun appOptions(a: App) {
        val favs = p.favs
        val isFav = a.key in favs
        val isDis = a.pkg in p.distract
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items += (if (isFav) "Remove from home" else "Add to home") to { toggleFav(a) }
        if (isFav && favs.indexOf(a.key) > 0) {
            items += "Move up" to {
                val f = p.favs.toMutableList()
                val i = f.indexOf(a.key)
                if (i > 0) { f.removeAt(i); f.add(i - 1, a.key); p.favs = f; renderFavs() }
            }
        }
        items += (if (isDis) "Not distracting" else "Mark as distracting") to {
            p.distract = if (isDis) p.distract - a.pkg else p.distract + a.pkg
            refresh()
        }
        items += "App info" to {
            safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))); Unit
        }
        items += "Uninstall" to {
            safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))); Unit
        }
        dlg().setTitle(a.label)
            .setItems(items.map { it.first }.toTypedArray()) { _, w -> items[w].second() }
            .show()
    }

    private fun toggleFav(a: App) {
        val f = p.favs.toMutableList()
        when {
            a.key in f -> f.remove(a.key)
            f.size >= 7 -> { Toast.makeText(this, "Home holds up to 7 apps", Toast.LENGTH_SHORT).show(); return }
            else -> f.add(a.key)
        }
        p.favs = f
        renderFavs()
    }

    private fun focusDialog() {
        if (p.focusOn()) {
            dlg().setTitle("Focus is on")
                .setMessage("${p.focusLeftMin()} min left · ${p.distract.size} apps paused")
                .setPositiveButton("Keep going", null)
                .setNegativeButton("End focus") { _, _ -> p.focusUntil = 0L; refresh() }
                .show()
            return
        }
        val mins = longArrayOf(25, 60, 120, 240)
        dlg().setTitle("Focus: pause distracting apps")
            .setItems(arrayOf("25 minutes", "1 hour", "2 hours", "4 hours")) { _, w ->
                p.focusUntil = System.currentTimeMillis() + mins[w] * 60_000L
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun settingsDialog() {
        val sizeName = mapOf("s" to "Small", "m" to "Medium", "l" to "Large")
        val nextSize = mapOf("s" to "m", "m" to "l", "l" to "s")
        val items: List<Pair<String, () -> Unit>> = listOf(
            "Clock: ${if (p.h24) "24-hour" else "12-hour"}" to { p.h24 = !p.h24; recreate() },
            "Text size: ${sizeName[p.size]}" to { p.size = nextSize[p.size] ?: "m"; recreate() },
            "Theme: ${if (p.light) "Light" else "Dark"}" to { p.light = !p.light; recreate() },
            "Distracting apps (${p.distract.size})" to { pickDistracting() },
            "Today's usage" to { usageDialog() },
            "Set as default home app" to { safeStart(Intent(Settings.ACTION_HOME_SETTINGS)); Unit },
            "Phone settings" to { safeStart(Intent(Settings.ACTION_SETTINGS)); Unit }
        )
        dlg().setTitle("Quiet Launcher")
            .setItems(items.map { it.first }.toTypedArray()) { _, w -> items[w].second() }
            .show()
    }

    private fun pickDistracting() {
        val sel = p.distract.toMutableSet()
        val labels = apps.map { it.label }.toTypedArray()
        val checked = BooleanArray(apps.size) { apps[it].pkg in sel }
        dlg().setTitle("Distracting apps")
            .setMultiChoiceItems(labels, checked) { _, w, on ->
                if (on) sel.add(apps[w].pkg) else sel.remove(apps[w].pkg)
            }
            .setPositiveButton("Save") { _, _ -> p.distract = sel; refresh() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun usageDialog() {
        val rows = p.allOpens().entries.sortedByDescending { it.value }
        val total = rows.sumOf { it.value }
        val body = if (rows.isEmpty()) "Nothing opened yet today."
        else rows.joinToString("\n") { (pkg, n) ->
            val label = apps.find { it.pkg == pkg }?.label ?: pkg
            "$label — $n×"
        }
        dlg().setTitle("Today · $total app opens")
            .setMessage(body)
            .setPositiveButton("Done", null)
            .show()
    }

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}
