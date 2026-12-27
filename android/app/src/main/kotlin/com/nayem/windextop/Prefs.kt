package com.nayem.windextop

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/** All persisted state. One place, no scattered preference keys. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences("windextop", Context.MODE_PRIVATE)
    }

    // Wallpaper: "phone" (default, current system wallpaper) or "custom" (picked image)
    var wallpaperMode: String
        get() = sp.getString("wallpaper_mode", "phone") ?: "phone"
        set(v) = sp.edit().putString("wallpaper_mode", v).apply()

    /** Glass tint strength 0..100 (user slider in Settings > Personalization). */
    var glassTint: Int
        get() = sp.getInt("glass_tint", 42)
        set(v) = sp.edit().putInt("glass_tint", v.coerceIn(10, 90)).apply()

    /** Taskbar alignment: "center" (Windows 11 default) or "left". */
    var taskbarAlign: String
        get() = sp.getString("taskbar_align", "center") ?: "center"
        set(v) = sp.edit().putString("taskbar_align", v).apply()

    var browserDesktopUa: Boolean
        get() = sp.getBoolean("browser_desktop_ua", false)
        set(v) = sp.edit().putBoolean("browser_desktop_ua", v).apply()

    var browserHome: String
        get() = sp.getString("browser_home", "https://www.google.com") ?: "https://www.google.com"
        set(v) = sp.edit().putString("browser_home", v).apply()

    /** One-shot web search handed from Search panel to Browser window. */
    var browserPendingQuery: String?
        get() = sp.getString("browser_pending_query", null)
        set(v) = sp.edit().putString("browser_pending_query", v).apply()

    // Pinned external apps (package names, ordered)
    fun pinnedApps(): MutableList<String> = readList("pinned_apps")
    fun setPinnedApps(list: List<String>) = writeList("pinned_apps", list)
    fun isPinned(pkg: String): Boolean = pinnedApps().contains(pkg)
    fun togglePin(pkg: String): Boolean {
        val list = pinnedApps()
        val nowPinned = if (list.contains(pkg)) { list.remove(pkg); false } else { list.add(pkg); true }
        setPinnedApps(list)
        return nowPinned
    }

    // Recent external apps (most recent first, max 12)
    fun recentApps(): MutableList<String> = readList("recent_apps")
    fun recordRecent(pkg: String) {
        val list = recentApps()
        list.remove(pkg)
        list.add(0, pkg)
        writeList("recent_apps", list.take(12))
    }

    // Virtual-display session journal: previous overlay_display_devices value.
    // Non-null means WE changed it and must restore it on stop/crash/next launch.
    var overlayJournal: String?
        get() = if (sp.contains("overlay_journal")) sp.getString("overlay_journal", "") else null
        set(v) {
            val e = sp.edit()
            if (v == null) e.remove("overlay_journal") else e.putString("overlay_journal", v)
            e.apply()
        }

    var overlaySpecUsed: String?
        get() = sp.getString("overlay_spec_used", null)
        set(v) = sp.edit().putString("overlay_spec_used", v).apply()

    private fun readList(key: String): MutableList<String> {
        val raw = sp.getString(key, null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { arr.optString(it) }.filter { it.isNotEmpty() }.toMutableList()
        } catch (_: Exception) { mutableListOf() }
    }

    private fun writeList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString(key, arr.toString()).apply()
    }
}
