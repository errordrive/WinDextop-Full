package com.nayem.windextop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.view.Display
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Capability probe + virtual-display (Samsung DeX) attempt.
 * Every stage reports its exact result. Nothing here fakes success:
 * the overlay display is only changed when WRITE_SECURE_SETTINGS is
 * actually granted, the previous value is journaled first, and stop /
 * crash / next launch restores it.
 */
object Diagnostics {

    data class Probe(val name: String, val status: String, val detail: String)
    // status: PASS / FAIL / INFO

    const val SAMSUNG_LAUNCHER = "com.sec.android.app.launcher"
    const val SECONDARY_LAUNCHER = "com.honeyspace.dexservice.SecondaryLauncher"
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    const val OVERLAY_KEY = "overlay_display_devices"
    const val DEFAULT_SPEC = "1920x1080/160"

    fun adbGrantCommand(ctx: Context): String =
        "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun hasSecureSettings(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun secondaryLauncherPresent(ctx: Context): Boolean = try {
        ctx.packageManager.getActivityInfo(
            ComponentName(SAMSUNG_LAUNCHER, SECONDARY_LAUNCHER), 0)
        true
    } catch (_: Exception) { false }

    fun currentOverlayValue(ctx: Context): String? = try {
        Settings.Global.getString(ctx.contentResolver, OVERLAY_KEY)
    } catch (_: Exception) { null }

    fun probes(ctx: Context): List<Probe> {
        val list = ArrayList<Probe>()
        list.add(Probe("Device", "INFO",
            "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"))
        list.add(Probe("Build", "INFO", Build.FINGERPRINT))

        val launcher = Apps.isInstalled(ctx, SAMSUNG_LAUNCHER)
        list.add(Probe("Samsung One UI Home", if (launcher) "PASS" else "FAIL",
            if (launcher) "$SAMSUNG_LAUNCHER installed" else "$SAMSUNG_LAUNCHER not found"))

        val secondary = secondaryLauncherPresent(ctx)
        list.add(Probe("DeX SecondaryLauncher", if (secondary) "PASS" else "FAIL",
            if (secondary) "$SECONDARY_LAUNCHER exists — System DeX shell may launch on a virtual display"
            else "$SECONDARY_LAUNCHER not present/gated on this firmware — System DeX cannot launch; internal Windows desktop still works"))

        val overlay = currentOverlayValue(ctx)
        list.add(Probe("Overlay display setting", "INFO",
            "$OVERLAY_KEY = ${overlay ?: "(not set)"}"))

        val secure = hasSecureSettings(ctx)
        list.add(Probe("WRITE_SECURE_SETTINGS", if (secure) "PASS" else "FAIL",
            if (secure) "Granted — virtual display can be created from here"
            else "Not granted — grant via ADB/Shizuku: ${adbGrantCommand(ctx)}"))

        val freeform = ctx.packageManager.hasSystemFeature(
            PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        list.add(Probe("Freeform windows", if (freeform) "PASS" else "INFO",
            if (freeform) "FEATURE_FREEFORM_WINDOW_MANAGEMENT present"
            else "Feature flag absent (normal on phones); internal window manager does not need it"))

        val shizuku = Apps.isInstalled(ctx, SHIZUKU_PKG)
        list.add(Probe("Shizuku", if (shizuku) "PASS" else "INFO",
            if (shizuku) "Installed — can grant WRITE_SECURE_SETTINGS from a shell"
            else "Not installed (optional). ADB grant also works."))

        val wifiAdb = try {
            Settings.Global.getInt(ctx.contentResolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Exception) { false }
        list.add(Probe("Wireless debugging", if (wifiAdb) "PASS" else "INFO",
            if (wifiAdb) "adb_wifi_enabled = 1" else "Off. Enable in Developer options if you want ADB grant without a PC."))

        val devOptions = try {
            Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Exception) { false }
        list.add(Probe("Developer options", if (devOptions) "PASS" else "INFO",
            if (devOptions) "Enabled" else "Disabled"))

        list.add(Probe("Modify system settings", if (Settings.System.canWrite(ctx)) "PASS" else "INFO",
            if (Settings.System.canWrite(ctx)) "WRITE_SETTINGS granted (brightness/rotation tiles work directly)"
            else "Not granted — Quick Settings brightness tile will ask once"))

        val allFiles = Environment.isExternalStorageManager()
        list.add(Probe("All-files access", if (allFiles) "PASS" else "INFO",
            if (allFiles) "Granted (File Explorer full access)"
            else "Not granted — File Explorer will ask when opened"))

        val notifAccess = NotificationService.isEnabled(ctx)
        list.add(Probe("Notification access", if (notifAccess) "PASS" else "INFO",
            if (notifAccess) "Granted (notification panel shows real notifications)"
            else "Not granted — notification panel offers the enable button"))

        list.add(Probe("Wallpaper bitmap", if (WallpaperStore.bitmapReadable) "PASS" else "INFO",
            if (WallpaperStore.bitmapReadable)
                "Readable — Liquid Glass blur is derived from your actual wallpaper"
            else "Not readable (${WallpaperStore.lastError ?: "blocked"}) — system wallpaper shows behind the shell; pick an image for full blur"))

        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val displays = dm.displays.joinToString(", ") {
            "#${it.displayId} ${it.name} ${it.mode.physicalWidth}x${it.mode.physicalHeight}" +
                if (it.displayId != Display.DEFAULT_DISPLAY) " (secondary)" else " (default)"
        }
        list.add(Probe("Rust core", if (RustCore.available) "PASS" else "FAIL",
            if (RustCore.available)
                "libwindextop_core.so loaded; spring/snap/magnify run in Rust"
            else "native library missing; Kotlin fallback active"))
        list.add(Probe("Displays", "INFO", displays))

        val journal = Prefs.overlayJournal
        list.add(Probe("Session journal", "INFO",
            if (journal == null) "Clean — no pending restore"
            else "Pending restore of $OVERLAY_KEY to '${journal.ifEmpty { "(unset)" }}'"))

        return list
    }

    fun reportText(ctx: Context): String {
        val sb = StringBuilder()
        sb.appendLine("WinDextop diagnostics")
        for (p in probes(ctx)) sb.appendLine("[${p.status}] ${p.name}: ${p.detail}")
        return sb.toString()
    }

    fun copyToClipboard(ctx: Context, label: String, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Attempt: create overlay display + launch Samsung DeX shell on it.
     * Returns exact stage result text. On any failure, restores the journal.
     */
    fun startVirtualDisplay(ctx: Context, spec: String = DEFAULT_SPEC): String {
        if (!hasSecureSettings(ctx)) {
            return "FAILED at privilege stage: WRITE_SECURE_SETTINGS not granted.\n" +
                "Grant it with:\n${adbGrantCommand(ctx)}\n" +
                "or run the same command in a Shizuku shell. Nothing was changed."
        }
        if (!secondaryLauncherPresent(ctx)) {
            return "FAILED at probe stage: $SECONDARY_LAUNCHER is not present on this firmware.\n" +
                "System DeX shell cannot launch on this device. Nothing was changed. " +
                "The internal Windows desktop remains fully usable."
        }
        return try {
            val previous = currentOverlayValue(ctx) ?: ""
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val beforeIds = dm.displays.map { it.displayId }.toSet()
            // Journal BEFORE changing anything.
            Prefs.overlayJournal = previous
            Prefs.overlaySpecUsed = spec
            Settings.Global.putString(ctx.contentResolver, OVERLAY_KEY, spec)

            // Wait briefly for the new overlay display to appear.
            // (Display type is a hidden API; a newly appeared non-default
            // display after setting the overlay spec is the overlay display.)
            var overlay: Display? = null
            var waited = 0
            while (waited < 3000) {
                overlay = dm.displays.firstOrNull {
                    it.displayId != Display.DEFAULT_DISPLAY &&
                        (it.displayId !in beforeIds ||
                            it.name.contains("overlay", ignoreCase = true))
                }
                if (overlay != null) break
                Thread.sleep(150); waited += 150
            }
            if (overlay == null) {
                restoreOverlay(ctx)
                return "FAILED at display stage: overlay display did not appear within 3s " +
                    "for spec '$spec'. Previous setting restored."
            }
            // Launch Samsung DeX shell on the overlay display.
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(SAMSUNG_LAUNCHER, SECONDARY_LAUNCHER)
                addCategory("android.intent.category.SECONDARY_HOME")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val options = android.app.ActivityOptions.makeBasic()
                .setLaunchDisplayId(overlay.displayId)
            ctx.startActivity(intent, options.toBundle())
            "STARTED: overlay display #${overlay.displayId} (${overlay.mode.physicalWidth}x" +
                "${overlay.mode.physicalHeight}) created with spec '$spec', DeX shell launch sent. " +
                "Use Stop to restore the previous setting. If the DeX desktop is not visible, " +
                "this firmware gates it — press Stop and check the probe results."
        } catch (e: Exception) {
            val restored = restoreOverlay(ctx)
            "FAILED: ${e.javaClass.simpleName}: ${e.message ?: "unknown"}. " +
                if (restored) "Previous setting restored." else "Restore also failed — reboot clears overlay displays."
        }
    }

    /** Restore journaled overlay value. Returns true when clean. */
    fun restoreOverlay(ctx: Context): Boolean {
        val journal = Prefs.overlayJournal ?: return true
        if (!hasSecureSettings(ctx)) return false
        return try {
            if (journal.isEmpty()) {
                Settings.Global.putString(ctx.contentResolver, OVERLAY_KEY, null)
            } else {
                Settings.Global.putString(ctx.contentResolver, OVERLAY_KEY, journal)
            }
            Prefs.overlayJournal = null
            Prefs.overlaySpecUsed = null
            true
        } catch (_: Exception) { false }
    }

    /** Called on every app launch: clean up a crashed/killed session. */
    fun cleanupOnLaunch(ctx: Context): String? {
        if (Prefs.overlayJournal == null) return null
        return if (restoreOverlay(ctx)) {
            "Recovered: restored $OVERLAY_KEY from a previous session."
        } else {
            "A previous virtual-display session needs restore, but WRITE_SECURE_SETTINGS " +
                "is not granted now. Reboot also clears overlay displays."
        }
    }

    fun openDeveloperOptions(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }

    fun openShizuku(ctx: Context): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(SHIZUKU_PKG) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        return true
    }

    fun openUrl(ctx: Context, url: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /** Diagnostics window content. */
    fun buildView(host: Host): android.view.View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        }
        root.addView(Ui.text(ctx, "Diagnostics", 20f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 4f))
        root.addView(Ui.text(ctx,
            "Exact capability results for this phone. System DeX depends on the " +
                "SecondaryLauncher probe; the internal Windows desktop works either way.",
            12f, color = Ui.INK_SOFT))
        root.addView(Ui.spacer(ctx, hDp = 12f))

        val probeBox = Ui.vbox(ctx)
        root.addView(probeBox)

        val result = Ui.text(ctx, "", 12f).apply {
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
            visibility = android.view.View.GONE
        }
        val resultCard = Ui.card(ctx).apply {
            addView(result)
            visibility = android.view.View.GONE
        }

        fun renderProbes() {
            probeBox.removeAllViews()
            for (p in probes(ctx)) {
                val card = Ui.card(ctx, 10f)
                val row = Ui.hbox(ctx)
                val badge = Ui.text(ctx, p.status, 10.5f, bold = true,
                    color = when (p.status) {
                        "PASS" -> Ui.OK; "FAIL" -> Ui.DANGER; else -> Ui.INK_SOFT
                    })
                row.addView(badge)
                row.addView(Ui.spacer(ctx, 10f))
                val col = Ui.vbox(ctx)
                col.addView(Ui.text(ctx, p.name, 13f, bold = true))
                col.addView(Ui.text(ctx, p.detail, 11.5f, color = Ui.INK_SOFT))
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                card.addView(row)
                probeBox.addView(card, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 8f) })
            }
        }
        renderProbes()

        root.addView(Ui.spacer(ctx, hDp = 6f))
        root.addView(resultCard)
        root.addView(Ui.spacer(ctx, hDp = 10f))

        fun showResult(text: String) {
            result.text = text
            result.visibility = android.view.View.VISIBLE
            resultCard.visibility = android.view.View.VISIBLE
            renderProbes()
        }

        val actions1 = Ui.hbox(ctx)
        actions1.addView(Ui.button(ctx, "Start virtual DeX", primary = true) {
            showResult("Working…")
            Thread {
                val r = startVirtualDisplay(ctx)
                (ctx as? android.app.Activity)?.runOnUiThread { showResult(r) }
            }.start()
        })
        actions1.addView(Ui.spacer(ctx, 8f))
        actions1.addView(Ui.button(ctx, "Stop / restore") {
            val ok = restoreOverlay(ctx)
            showResult(if (ok) "Stopped. Previous overlay display setting restored."
                else "Restore failed: WRITE_SECURE_SETTINGS not granted. Reboot clears overlay displays.")
        })
        root.addView(actions1)
        root.addView(Ui.spacer(ctx, hDp = 8f))

        val actions2 = Ui.hbox(ctx)
        actions2.addView(Ui.button(ctx, "Copy ADB grant command") {
            copyToClipboard(ctx, "adb grant", adbGrantCommand(ctx))
            host.toast("ADB command copied")
        })
        actions2.addView(Ui.spacer(ctx, 8f))
        actions2.addView(Ui.button(ctx, "Copy full report") {
            copyToClipboard(ctx, "WinDextop diagnostics", reportText(ctx))
            host.toast("Report copied")
        })
        root.addView(actions2)
        root.addView(Ui.spacer(ctx, hDp = 8f))

        val actions3 = Ui.hbox(ctx)
        actions3.addView(Ui.button(ctx, "Developer options") { openDeveloperOptions(ctx) })
        actions3.addView(Ui.spacer(ctx, 8f))
        actions3.addView(Ui.button(ctx, "Open Shizuku") {
            if (!openShizuku(ctx)) host.toast("Shizuku is not installed")
        })
        actions3.addView(Ui.spacer(ctx, 8f))
        actions3.addView(Ui.button(ctx, "Re-run probes") { renderProbes(); host.toast("Probes updated") })
        root.addView(actions3)

        root.addView(Ui.spacer(ctx, hDp = 14f))
        root.addView(Ui.text(ctx, "Setup path for System DeX", 14f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 4f))
        root.addView(Ui.text(ctx,
            "1. Enable Developer options and Wireless debugging (or connect USB).\n" +
                "2. From a PC or Shizuku shell run the copied grant command once.\n" +
                "3. Press Start virtual DeX. Stop restores everything.\n" +
                "If SecondaryLauncher probe is FAIL, this firmware gates DeX — " +
                "no setting can force it, and the internal desktop is the working path.",
            12f, color = Ui.INK_SOFT))

        return Ui.scroll(ctx, root)
    }
}
