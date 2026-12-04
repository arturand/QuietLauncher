package com.quiet.launcher

import android.content.Context
import java.time.LocalDate

/** All launcher settings and today's open counts, kept in SharedPreferences. */
class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("quiet", Context.MODE_PRIVATE)
    private val op = c.getSharedPreferences("opens", Context.MODE_PRIVATE)

    /** Home-screen apps as "package/activity" keys, in order. */
    var favs: List<String>
        get() = (sp.getString("favs", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("favs", v.joinToString("\n")).apply() }

    /** Package names that ask before opening and are paused in Focus. */
    var distract: Set<String>
        get() = sp.getStringSet("distract", null)?.toSet() ?: DEFAULT_DISTRACT
        set(v) { sp.edit().putStringSet("distract", v).apply() }

    var h24: Boolean
        get() = sp.getBoolean("h24", true)
        set(v) { sp.edit().putBoolean("h24", v).apply() }

    var light: Boolean
        get() = sp.getBoolean("light", false)
        set(v) { sp.edit().putBoolean("light", v).apply() }

    /** "s", "m" or "l". */
    var size: String
        get() = sp.getString("size", "m") ?: "m"
        set(v) { sp.edit().putString("size", v).apply() }

    var focusUntil: Long
        get() = sp.getLong("focusUntil", 0L)
        set(v) { sp.edit().putLong("focusUntil", v).apply() }

    var welcomed: Boolean
        get() = sp.getBoolean("welcomed", false)
        set(v) { sp.edit().putBoolean("welcomed", v).apply() }

    fun focusOn(): Boolean = focusUntil > System.currentTimeMillis()

    fun focusLeftMin(): Int = ((focusUntil - System.currentTimeMillis() + 59_999L) / 60_000L).toInt()

    private fun rollDay() {
        val d = LocalDate.now().toString()
        if (op.getString("_day", "") != d) op.edit().clear().putString("_day", d).apply()
    }

    fun opens(pkg: String): Int {
        rollDay()
        return op.getInt(pkg, 0)
    }

    fun bump(pkg: String) {
        rollDay()
        op.edit().putInt(pkg, op.getInt(pkg, 0) + 1).apply()
    }

    fun allOpens(): Map<String, Int> {
        rollDay()
        return op.all.filterKeys { it != "_day" }.mapValues { (it.value as? Int) ?: 0 }
    }

    companion object {
        val DEFAULT_DISTRACT = setOf(
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.google.android.youtube",
            "com.reddit.frontpage",
            "com.netflix.mediaclient",
            "com.facebook.katana",
            "com.twitter.android",
            "com.snapchat.android",
            "com.linkedin.android"
        )
    }
}
