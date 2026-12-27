package com.nayem.windextop

import android.content.ComponentName
import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Bridge to the full Dextop engine bundled in this app (GPL-3.0, NarYuki).
 * System DeX mode, Book mode, Linux, gaming and Android Auto live in the
 * Dextop activity; this window is the Windows-style entry point to them.
 */
object DesktopMode {

    fun launchEngine(host: Host) {
        try {
            val intent = Intent().apply {
                component = ComponentName(host.ctx.packageName, "moe.n4tsu.dextop.MainActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            host.ctx.startActivity(intent)
        } catch (e: Exception) {
            host.toast("Desktop engine could not start: ${e.message}")
        }
    }

    fun build(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx)
        val tabs = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 8f), Ui.dp(ctx, 10f), Ui.dp(ctx, 4f))
        }
        val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(ctx).apply { addView(body) }
        root.addView(tabs)
        root.addView(scroll, Ui.lp(-1, 0).apply { weight = 1f })

        fun card(title: String, text: String, button: String?, action: (() -> Unit)?) {
            val box = Ui.vbox(ctx).apply {
                setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 12f))
            }
            Glass.apply(box, 14f)
            box.addView(Ui.text(ctx, title, 15f, bold = true))
            box.addView(Ui.spacer(ctx, hDp = 4f))
            box.addView(Ui.text(ctx, text, 12.5f, color = Ui.INK_SOFT))
            if (button != null && action != null) {
                box.addView(Ui.spacer(ctx, hDp = 10f))
                box.addView(Ui.button(ctx, button) { action() })
            }
            body.addView(box, Ui.lp(-1, -2).apply {
                setMargins(Ui.dp(ctx, 12f), Ui.dp(ctx, 6f), Ui.dp(ctx, 12f), Ui.dp(ctx, 6f))
            })
        }

        fun show(section: String) {
            body.removeAllViews()
            when (section) {
                "desktop" -> {
                    card("System mode (Samsung DeX)",
                        "Creates a virtual display and launches Samsung's DeX desktop on it. " +
                        "Needs wireless-debugging pairing once. On Galaxy M53 this depends on " +
                        "whether the firmware exposes the DeX launcher — if it fails, use Book mode.",
                        "Open Desktop Mode") { launchEngine(host) }
                    card("Book mode (built-in window manager)",
                        "Dextop's own desktop: every app gets its own virtual display inside " +
                        "movable windows. Works without Samsung DeX. Pick Book in the engine " +
                        "settings if System mode shows a black or fullscreen desktop.",
                        "Open Desktop Mode") { launchEngine(host) }
                    card("Check this phone first",
                        "Diagnostics reports SecondaryLauncher, overlay display, freeform, " +
                        "Shizuku and wallpaper access with exact PASS/FAIL before you start.",
                        "Open Diagnostics") { host.openInternal("diagnostics") }
                }
                "linux" -> {
                    card("Linux desktop",
                        "Full Linux container with proot, PulseAudio, Wayland and Turnip Vulkan " +
                        "GPU driver. Set it up inside the desktop engine.",
                        "Open Linux Setup") { launchEngine(host) }
                    card("Gaming",
                        "Steam / gamescope / Mesa bundles from the Dextop engine. Test after " +
                        "desktop mode is stable; expect heat on Dimensity 900.",
                        "Open Gaming") { launchEngine(host) }
                    card("Android Auto",
                        "Car display mirroring from the Dextop engine.",
                        "Open Android Auto") { launchEngine(host) }
                }
                "about" -> {
                    card("WinDextop v3",
                        "Windows 11 Liquid Glass shell (this UI) merged with the full Dextop " +
                        "desktop engine. Default background is your phone's current wallpaper.",
                        null, null)
                    card("Credits and license",
                        "Desktop engine: Dextop by NarYuki, GPL-3.0-or-later. " +
                        "Source: github.com/NarYuki/Dextop — this fork: github.com/errordrive/WinDextop-Full. " +
                        "License text is included in the repository.",
                        null, null)
                }
                else -> {
                    card("Desktop Mode",
                        "Real desktop sessions on this phone: Samsung DeX System mode, " +
                        "Book window manager, Linux, gaming and Android Auto — powered by " +
                        "the bundled Dextop engine.",
                        "Start Desktop Mode") { launchEngine(host) }
                    card("This shell",
                        "Windows 11 Liquid Glass home: Start, Search, Task View, Widgets, " +
                        "Quick Settings, File Explorer, Browser, Notes and more, over your " +
                        "phone wallpaper.",
                        "Open Settings") { host.openInternal("settings") }
                }
            }
        }

        for ((id, label) in listOf(
            "overview" to "Overview", "desktop" to "Desktop",
            "linux" to "Linux & Gaming", "about" to "About"
        )) {
            tabs.addView(Ui.button(ctx, label) { show(id) },
                Ui.lp(-2, -2).apply { rightMargin = Ui.dp(ctx, 6f) })
        }
        show("overview")
        return root
    }
}
