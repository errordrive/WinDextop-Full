package com.nayem.windextop

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Windows Settings-style app: left navigation, each section its own view. */
object SettingsApp {

    private val SECTIONS = listOf(
        "system" to "System",
        "personalization" to "Personalization",
        "apps" to "Apps",
        "input" to "Input",
        "desktop" to "Desktop / DeX",
        "about" to "About"
    )

    fun build(host: Host): View {
        val ctx = host.ctx
        val root = Ui.hbox(ctx).apply { gravity = android.view.Gravity.TOP }
        val nav = Ui.vbox(ctx).apply {
            Glass.apply(this, 0f, tintBoost = 0.08f)
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 168f), -1)
        }
        val contentHolder = android.widget.FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
        }
        val navItems = HashMap<String, TextView>()
        fun show(section: String) {
            for ((id, view) in navItems) {
                view.background = if (id == section)
                    Ui.rounded(Color.argb(190, 255, 255, 255), 8f, ctx)
                else null
                view.setTextColor(if (id == section) Ui.INK else Ui.INK_SOFT)
            }
            contentHolder.removeAllViews()
            contentHolder.addView(sectionView(host, section))
        }
        val profile = Ui.hbox(ctx)
        val avatar = ImageView(ctx).apply {
            setImageDrawable(Icons.tile(ctx, "user", Ui.ACCENT))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 38f), Ui.dp(ctx, 38f))
        }
        profile.addView(avatar)
        profile.addView(Ui.spacer(ctx, 9f))
        val profileCol = Ui.vbox(ctx)
        profileCol.addView(Ui.text(ctx, "Nayem", 13.5f, bold = true))
        profileCol.addView(Ui.text(ctx, "${Build.MANUFACTURER} ${Build.MODEL}", 10.5f,
            color = Ui.INK_SOFT))
        profile.addView(profileCol)
        nav.addView(profile)
        nav.addView(Ui.spacer(ctx, hDp = 14f))
        for ((id, label) in SECTIONS) {
            val item = Ui.text(ctx, label, 13f).apply {
                setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
                isClickable = true; isFocusable = true
                setOnClickListener { show(id) }
            }
            navItems[id] = item
            nav.addView(item, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 2f) })
        }
        root.addView(nav)
        root.addView(contentHolder)
        show("system")
        return root
    }

    private fun sectionView(host: Host, section: String): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 16f), Ui.dp(ctx, 18f), Ui.dp(ctx, 18f))
        }
        fun title(t: String, sub: String) {
            root.addView(Ui.text(ctx, t, 20f, bold = true))
            root.addView(Ui.spacer(ctx, hDp = 3f))
            root.addView(Ui.text(ctx, sub, 12f, color = Ui.INK_SOFT))
            root.addView(Ui.spacer(ctx, hDp = 14f))
        }
        fun card(block: LinearLayout.() -> Unit) {
            val c = Ui.card(ctx)
            c.block()
            root.addView(c, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 10f) })
        }
        fun row(label: String, value: String) {
            val r = Ui.hbox(ctx)
            r.addView(Ui.text(ctx, label, 12.5f), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(Ui.text(ctx, value, 12.5f, bold = true))
            root.addView(r)
            root.addView(Ui.spacer(ctx, hDp = 7f))
        }

        when (section) {
            "system" -> {
                title("System", "Device, storage, memory and Android settings")
                card {
                    addView(Ui.text(ctx, "Device", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 8f))
                }
                // rows appended to root for simplicity of layout
                row("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
                row("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                row("Build", Build.DISPLAY ?: "-")
                val battery = SystemInfo.batteryPercent(ctx)
                row("Battery", if (battery >= 0)
                    "$battery%${if (SystemInfo.isCharging(ctx)) " · charging" else ""}"
                    else "Unknown")
                val storage = SystemInfo.storage()
                row("Storage", "${SystemInfo.formatBytes(storage.usedBytes)} of " +
                    "${SystemInfo.formatBytes(storage.totalBytes)} used (${storage.usedPercent}%)")
                val ram = SystemInfo.ram(ctx)
                row("Memory", "${SystemInfo.formatBytes(ram.usedBytes)} of " +
                    "${SystemInfo.formatBytes(ram.totalBytes)} used (${ram.usedPercent}%)")
                row("Network", SystemInfo.networkType(ctx))
                root.addView(Ui.spacer(ctx, hDp = 8f))
                card {
                    addView(Ui.text(ctx, "Android settings", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    val r1 = Ui.hbox(ctx)
                    r1.addView(Ui.button(ctx, "Display") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS, host)
                    })
                    r1.addView(Ui.spacer(ctx, 8f))
                    r1.addView(Ui.button(ctx, "Sound") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_SOUND_SETTINGS, host)
                    })
                    r1.addView(Ui.spacer(ctx, 8f))
                    r1.addView(Ui.button(ctx, "Battery") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS, host)
                    })
                    addView(r1)
                    addView(Ui.spacer(ctx, hDp = 8f))
                    val r2 = Ui.hbox(ctx)
                    r2.addView(Ui.button(ctx, "Storage") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_INTERNAL_STORAGE_SETTINGS, host)
                    })
                    r2.addView(Ui.spacer(ctx, 8f))
                    r2.addView(Ui.button(ctx, "About phone") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_DEVICE_INFO_SETTINGS, host)
                    })
                    addView(r2)
                }
            }
            "personalization" -> {
                title("Personalization", "Wallpaper, Liquid Glass and taskbar")
                card {
                    addView(Ui.text(ctx, "Desktop background", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        if (Prefs.wallpaperMode == "custom")
                            "Using your picked image."
                        else "Using your phone's current wallpaper.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 10f))
                    val r = Ui.hbox(ctx)
                    r.addView(Ui.button(ctx, "Pick image", primary = true) { host.pickWallpaper() })
                    r.addView(Ui.spacer(ctx, 8f))
                    r.addView(Ui.button(ctx, "Use phone wallpaper") { host.resetWallpaper() })
                    addView(r)
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.button(ctx, "Phone wallpaper settings") {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_SET_WALLPAPER)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) { host.toast("Wallpaper picker unavailable") }
                    })
                }
                card {
                    addView(Ui.text(ctx, "Liquid Glass tint", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        "Glass blur comes from your wallpaper. Tint controls how frosted it looks.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    val seek = SeekBar(ctx).apply {
                        max = 80
                        progress = (Prefs.glassTint - 10).coerceIn(0, 80)
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                                if (fromUser) {
                                    Prefs.glassTint = p + 10
                                    Glass.refreshAll()
                                }
                            }
                            override fun onStartTrackingTouch(sb: SeekBar?) {}
                            override fun onStopTrackingTouch(sb: SeekBar?) {}
                        })
                    }
                    addView(seek)
                }
                card {
                    addView(Ui.text(ctx, "Taskbar alignment", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    val r = Ui.hbox(ctx)
                    r.addView(Ui.button(ctx, "Center", primary = Prefs.taskbarAlign == "center") {
                        Prefs.taskbarAlign = "center"; host.refreshTaskbar()
                    })
                    r.addView(Ui.spacer(ctx, 8f))
                    r.addView(Ui.button(ctx, "Left", primary = Prefs.taskbarAlign == "left") {
                        Prefs.taskbarAlign = "left"; host.refreshTaskbar()
                    })
                    addView(r)
                }
                card {
                    addView(Ui.text(ctx, "Default home app", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        "Make WinDextop your home screen so the Home button opens this desktop.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.button(ctx, "Choose home app") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_HOME_SETTINGS, host)
                    })
                }
            }
            "apps" -> {
                title("Apps", "Installed apps — open, pin, info, uninstall")
                val search = EditText(ctx).apply {
                    hint = "Search apps"
                    textSize = 13f
                    background = Ui.rounded(Color.argb(160, 255, 255, 255), 99f, ctx,
                        Color.argb(140, 255, 255, 255))
                    setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
                }
                root.addView(search)
                root.addView(Ui.spacer(ctx, hDp = 10f))
                val listBox = Ui.vbox(ctx)
                fun render(filter: String) {
                    listBox.removeAllViews()
                    val apps = Apps.all(ctx)
                        .filter { filter.isEmpty() || it.label.contains(filter, true) }
                    if (apps.isEmpty()) {
                        listBox.addView(Ui.text(ctx, "No apps match", 12.5f, color = Ui.INK_SOFT))
                    }
                    for (app in apps) {
                        val rowView = Ui.hbox(ctx).apply {
                            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f))
                        }
                        val icon = ImageView(ctx).apply {
                            setImageDrawable(app.icon)
                            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 34f), Ui.dp(ctx, 34f))
                        }
                        rowView.addView(icon)
                        rowView.addView(Ui.spacer(ctx, 10f))
                        val col = Ui.vbox(ctx)
                        col.addView(Ui.text(ctx, app.label, 13f))
                        col.addView(Ui.text(ctx, app.pkg, 10.5f, color = Ui.INK_SOFT))
                        rowView.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                        rowView.addView(Ui.button(ctx, "Open") { host.launchApp(app) })
                        rowView.addView(Ui.spacer(ctx, 6f))
                        rowView.addView(Ui.button(ctx,
                            if (Prefs.isPinned(app.pkg)) "Unpin" else "Pin") {
                            Prefs.togglePin(app.pkg)
                            host.refreshDesktopIcons()
                            render(filter)
                        })
                        rowView.setOnLongClickListener {
                            host.showContextMenu(listOf(
                                "Open" to { host.launchApp(app) },
                                "App info" to { Apps.appInfo(ctx, app.pkg) },
                                "Uninstall" to { Apps.uninstall(ctx, app.pkg) }
                            ), rowView)
                            true
                        }
                        listBox.addView(rowView)
                        listBox.addView(Ui.divider(ctx))
                    }
                }
                search.addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) {
                        render(s?.toString() ?: "")
                    }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
                root.addView(listBox)
                render("")
            }
            "input" -> {
                title("Input", "Keyboard, mouse, touch and accessibility")
                card {
                    addView(Ui.text(ctx, "Keyboard & mouse", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    val r = Ui.hbox(ctx)
                    r.addView(Ui.button(ctx, "Keyboard settings") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_INPUT_METHOD_SETTINGS, host)
                    })
                    r.addView(Ui.spacer(ctx, 8f))
                    r.addView(Ui.button(ctx, "Bluetooth (mouse/keyboard)") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS, host)
                    })
                    addView(r)
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.text(ctx,
                        "Pair a Bluetooth mouse or keyboard in Android settings; " +
                            "the pointer and keys work on this desktop and in windows.",
                        12f, color = Ui.INK_SOFT))
                }
                card {
                    addView(Ui.text(ctx, "Accessibility", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.button(ctx, "Accessibility settings") {
                        QuickSettings.openSettings(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS, host)
                    })
                }
                card {
                    addView(Ui.text(ctx, "Notification access", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        if (NotificationService.isEnabled(ctx))
                            "Granted — notification panel shows real notifications."
                        else "Not granted yet.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.button(ctx, "Notification access settings") {
                        NotificationService.openAccessSettings(ctx)
                    })
                }
            }
            "desktop" -> {
                title("Desktop / DeX", "Virtual display and Samsung DeX shell")
                card {
                    val secondary = Diagnostics.secondaryLauncherPresent(ctx)
                    addView(Ui.text(ctx, "Samsung DeX shell", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        if (secondary)
                            "SecondaryLauncher found. Virtual DeX may launch after the one-time ADB/Shizuku grant."
                        else "SecondaryLauncher not present on this firmware. " +
                            "System DeX is gated; this Windows desktop is the working path.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 10f))
                    val r = Ui.hbox(ctx)
                    r.addView(Ui.button(ctx, "Open Diagnostics", primary = true) {
                        host.openInternal("diagnostics")
                    })
                    r.addView(Ui.spacer(ctx, 8f))
                    r.addView(Ui.button(ctx, "Copy ADB grant") {
                        Diagnostics.copyToClipboard(ctx, "adb grant",
                            Diagnostics.adbGrantCommand(ctx))
                        host.toast("ADB command copied")
                    })
                    addView(r)
                }
                card {
                    addView(Ui.text(ctx, "Session safety", 14f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        "If a virtual display session changes a system setting, the previous " +
                            "value is journaled and restored on Stop, crash, or next launch.",
                        12f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 8f))
                    addView(Ui.button(ctx, "Stop / restore now") {
                        val ok = Diagnostics.restoreOverlay(ctx)
                        host.toast(if (ok) "Restored" else "Restore needs the ADB grant")
                    })
                }
            }
            "about" -> {
                title("About", "WinDextop")
                card {
                    addView(Ui.text(ctx, "WinDextop 1.0.0", 15f, bold = true))
                    addView(Ui.spacer(ctx, hDp = 4f))
                    addView(Ui.text(ctx,
                        "Clean-core desktop for Galaxy M53: Windows 11 layout, real Liquid Glass " +
                            "from your wallpaper, working windows, apps, files, browser, notes, " +
                            "calculator, clock, quick settings and diagnostics.\n\n" +
                            "System Samsung DeX depends on this phone's firmware probe — " +
                            "see Diagnostics for the exact result.",
                        12.5f, color = Ui.INK_SOFT))
                }
                row("Package", ctx.packageName)
                row("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
                row("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                root.addView(Ui.spacer(ctx, hDp = 8f))
                card {
                    addView(Ui.button(ctx, "Copy diagnostics report") {
                        Diagnostics.copyToClipboard(ctx, "WinDextop diagnostics",
                            Diagnostics.reportText(ctx))
                        host.toast("Report copied")
                    })
                }
            }
        }
        return Ui.scroll(ctx, root)
    }
}
