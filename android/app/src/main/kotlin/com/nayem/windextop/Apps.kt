package com.nayem.windextop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings

/** Real installed launcher apps. */
object Apps {
    data class Entry(
        val label: String,
        val pkg: String,
        val activity: String,
        val icon: Drawable
    )

    private var cache: List<Entry>? = null

    fun all(ctx: Context, forceReload: Boolean = false): List<Entry> {
        if (cache != null && !forceReload) return cache!!
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, 0)
        } catch (_: Exception) { emptyList() }
        val seen = HashSet<String>()
        val list = ArrayList<Entry>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == ctx.packageName) continue
            if (!seen.add(pkg)) continue
            try {
                list.add(
                    Entry(
                        label = ri.loadLabel(pm).toString(),
                        pkg = pkg,
                        activity = ri.activityInfo.name,
                        icon = ri.loadIcon(pm)
                    )
                )
            } catch (_: Exception) { /* skip broken entry */ }
        }
        list.sortBy { it.label.lowercase() }
        cache = list
        return list
    }

    fun byPackage(ctx: Context, pkg: String): Entry? = all(ctx).firstOrNull { it.pkg == pkg }

    fun pinned(ctx: Context): List<Entry> =
        Prefs.pinnedApps().mapNotNull { byPackage(ctx, it) }

    fun recent(ctx: Context): List<Entry> =
        Prefs.recentApps().mapNotNull { byPackage(ctx, it) }

    /** Launch an external app. Returns error text, or null on success. */
    fun launch(ctx: Context, entry: Entry): String? {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(entry.pkg, entry.activity)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            ctx.startActivity(intent)
            Prefs.recordRecent(entry.pkg)
            null
        } catch (e: Exception) {
            "Could not open ${entry.label}: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun appInfo(ctx: Context, pkg: String) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    fun uninstall(ctx: Context, pkg: String) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    fun isInstalled(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: Exception) { false }
}
