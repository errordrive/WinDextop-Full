package com.nayem.windextop

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Windows 11 desktop shell: wallpaper, desktop icons, window layer,
 * shell panels, centered Liquid Glass taskbar with system tray.
 */
class Desktop(
    override val activity: Activity,
    private val pickWallpaperAction: () -> Unit,
    private val requestPermissionAction: (String, (Boolean) -> Unit) -> Unit
) : Host {

    override val ctx: Context get() = activity

    val root = FrameLayout(activity)
    private val wallpaperView = ImageView(activity).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    private val iconsLayer = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val windowsLayer = FrameLayout(activity)
    private val panelLayer = FrameLayout(activity)
    private val taskbar = FrameLayout(activity)
    private lateinit var winManager: WinManager
    private var openPanelName: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var trayClock: TextView? = null
    private var trayBattery: TextView? = null

    init {
        root.addView(wallpaperView, Ui.flp(-1, -1))
        root.addView(iconsLayer, Ui.flp(-2, -2).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = Ui.dp(ctx, 10f)
            topMargin = Ui.dp(ctx, 12f)
        })
        root.addView(windowsLayer, Ui.flp(-1, -1).apply {
            bottomMargin = Ui.dp(ctx, TASKBAR_DP)
        })
        root.addView(panelLayer, Ui.flp(-1, -1).apply {
            bottomMargin = Ui.dp(ctx, TASKBAR_DP)
        })
        root.addView(taskbar, Ui.flp(-1, Ui.dp(ctx, TASKBAR_DP), Gravity.BOTTOM))
        Glass.apply(taskbar, 0f, tintBoost = 0.06f)

        winManager = WinManager(ctx, windowsLayer, this) { refreshTaskbar() }

        // Empty desktop: tap closes panels, long-press opens desktop menu.
        wallpaperView.isClickable = true
        wallpaperView.setOnClickListener { closePanels() }
        wallpaperView.setOnLongClickListener { anchor ->
            showContextMenu(listOf(
                "Refresh wallpaper" to { refreshWallpaper(); toast("Wallpaper refreshed") },
                "Change background…" to { pickWallpaper() },
                "Use phone wallpaper" to { resetWallpaper() },
                "Personalization" to { openInternal("settings") },
                "Desktop Mode" to { openInternal("desktopmode") },
                "Diagnostics" to { openInternal("diagnostics") },
                "Show desktop" to { minimizeAllWindows() }
            ), anchor)
            true
        }
        // Only intercept taps while a panel is open; otherwise the layer
        // must let touches fall through to windows and desktop icons.
        panelLayer.isClickable = false
        panelLayer.setOnClickListener { closePanels() }

        NotificationService.onChanged = {
            if (openPanelName == "calendar") {
                handler.post { if (openPanelName == "calendar") showPanel("calendar") }
            }
        }

        refreshWallpaper()
        refreshDesktopIcons()
        refreshTaskbar()
        startClockTicker()
    }

    companion object { const val TASKBAR_DP = 56f }

    // ------------------------------------------------------------- Host impl
    override fun openInternal(id: String) {
        closePanels()
        winManager.open(id, InternalApps.TITLES[id] ?: id,
            InternalApps.ICONS[id] ?: "app") { InternalApps.build(this, id) }
    }

    override fun launchApp(entry: Apps.Entry) {
        closePanels()
        Apps.launch(ctx, entry)?.let { toast(it) }
    }

    override fun openBrowserSearch(query: String) {
        Prefs.browserPendingQuery = query
        closePanels()
        // Rebuild the Browser window so it consumes the pending query.
        if (winManager.isOpen("browser")) winManager.close("browser")
        openInternal("browser")
    }

    override fun showPanel(name: String?, anchor: View?) {
        panelLayer.removeAllViews()
        openPanelName = name
        panelLayer.isClickable = name != null
        if (name == null) return
        val view: View = when (name) {
            "start" -> Panels.start(this)
            "search" -> Panels.search(this)
            "taskview" -> Panels.taskView(this)
            "widgets" -> Panels.widgets(this)
            "quick" -> QuickSettings.build(this)
            "calendar" -> Panels.calendarNotifications(this)
            else -> return
        }
        val areaW = panelLayer.width.takeIf { it > 0 }
            ?: ctx.resources.displayMetrics.widthPixels
        val areaH = panelLayer.height.takeIf { it > 0 }
            ?: ctx.resources.displayMetrics.heightPixels
        val lp = when (name) {
            "widgets" -> Ui.flp(
                minOf(Ui.dp(ctx, 400f), areaW - Ui.dp(ctx, 16f)),
                areaH - Ui.dp(ctx, 16f), Gravity.START or Gravity.BOTTOM).apply {
                leftMargin = Ui.dp(ctx, 8f); bottomMargin = Ui.dp(ctx, 8f)
            }
            "quick", "calendar" -> Ui.flp(
                minOf(Ui.dp(ctx, 400f), areaW - Ui.dp(ctx, 16f)),
                minOf(Ui.dp(ctx, 640f), areaH - Ui.dp(ctx, 16f)),
                Gravity.END or Gravity.BOTTOM).apply {
                rightMargin = Ui.dp(ctx, 8f); bottomMargin = Ui.dp(ctx, 8f)
            }
            "taskview" -> Ui.flp(
                minOf(Ui.dp(ctx, 760f), areaW - Ui.dp(ctx, 16f)),
                areaH - Ui.dp(ctx, 16f), Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                bottomMargin = Ui.dp(ctx, 8f)
            }
            else -> Ui.flp(
                minOf(Ui.dp(ctx, 660f), areaW - Ui.dp(ctx, 16f)),
                minOf(Ui.dp(ctx, 680f), areaH - Ui.dp(ctx, 16f)),
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                bottomMargin = Ui.dp(ctx, 8f)
            }
        }
        view.isClickable = true
        panelLayer.addView(view, lp)
        Anim.panelIn(view, Ui.dp(ctx, 28f).toFloat())
        view.post {
            val loc = IntArray(2); view.getLocationInWindow(loc)
            Glass.refreshAll()
        }
    }

    override fun closePanels() {
        panelLayer.removeAllViews()
        panelLayer.isClickable = false
        openPanelName = null
    }

    override fun togglePanel(name: String, anchor: View?) {
        if (openPanelName == name) closePanels() else showPanel(name, anchor)
    }

    override fun showContextMenu(items: List<Pair<String, () -> Unit>>, anchor: View) {
        panelLayer.removeAllViews()
        panelLayer.isClickable = true
        openPanelName = "context"
        val menu = Panels.contextMenu(this, items)
        menu.isClickable = true
        val areaW = panelLayer.width.takeIf { it > 0 }
            ?: ctx.resources.displayMetrics.widthPixels
        val areaH = panelLayer.height.takeIf { it > 0 }
            ?: ctx.resources.displayMetrics.heightPixels
        val loc = IntArray(2); anchor.getLocationInWindow(loc)
        val panelLoc = IntArray(2); panelLayer.getLocationInWindow(panelLoc)
        val menuW = Ui.dp(ctx, 240f)
        val x = (loc[0] - panelLoc[0]).coerceIn(0, maxOf(0, areaW - menuW - Ui.dp(ctx, 8f)))
        val y = (loc[1] - panelLoc[1] + anchor.height)
            .coerceIn(0, maxOf(0, areaH - Ui.dp(ctx, 280f)))
        panelLayer.addView(menu, Ui.flp(menuW, -2).apply {
            leftMargin = x; topMargin = y
        })
        Anim.menuIn(menu)
    }

    override fun showSnapMenu(windowId: String, anchor: View) {
        panelLayer.removeAllViews()
        panelLayer.isClickable = true
        openPanelName = "snap"
        val menu = Panels.snapMenu(this, windowId)
        menu.isClickable = true
        val areaW = panelLayer.width.takeIf { it > 0 }
            ?: ctx.resources.displayMetrics.widthPixels
        val menuW = minOf(Ui.dp(ctx, 420f), areaW - Ui.dp(ctx, 16f))
        panelLayer.addView(menu, Ui.flp(menuW, -2,
            Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply {
            topMargin = Ui.dp(ctx, 12f)
        })
        Anim.menuIn(menu)
    }

    override fun snapWindow(windowId: String, zone: String) {
        winManager.snap(windowId, zone)
    }

    override fun runningWindows(): List<WinManager.WinInfo> = winManager.infos()
    override fun focusWindow(id: String) { winManager.focus(id); refreshTaskbar() }
    override fun closeWindow(id: String) { winManager.close(id) }
    override fun minimizeAllWindows() { winManager.minimizeAll() }

    override fun pickWallpaper() = pickWallpaperAction()
    override fun resetWallpaper() {
        WallpaperStore.resetToPhone(ctx)
        refreshWallpaper()
        toast("Desktop background: phone wallpaper")
    }

    override fun requestPermission(permission: String, callback: (Boolean) -> Unit) =
        requestPermissionAction(permission, callback)

    override fun toast(message: String) {
        Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
    }

    fun onBack(): Boolean {
        if (openPanelName != null) { closePanels(); return true }
        return false
    }

    fun onResume() {
        // Phone wallpaper may have changed while we were away.
        if (Prefs.wallpaperMode == "phone") refreshWallpaper()
        refreshDesktopIcons()
        refreshTaskbar()
    }

    // -------------------------------------------------------------- Wallpaper
    override fun refreshWallpaper() {
        WallpaperStore.reload(ctx)
        val bmp = WallpaperStore.bitmap(ctx)
        if (bmp != null) {
            wallpaperView.setImageBitmap(bmp)
            wallpaperView.setBackgroundColor(Color.TRANSPARENT)
        } else {
            // Bitmap blocked: transparent window shows the real system wallpaper.
            wallpaperView.setImageDrawable(null)
            wallpaperView.setBackgroundColor(Color.TRANSPARENT)
        }
        Glass.refreshAll()
    }

    // ----------------------------------------------------------- Desktop icons
    override fun refreshDesktopIcons() {
        iconsLayer.removeAllViews()
        // Windows-style icon grid: fill a column top-to-bottom, then
        // start the next column to the right.
        val dm = ctx.resources.displayMetrics
        val usableH = minOf(dm.widthPixels, dm.heightPixels) - Ui.dp(ctx, TASKBAR_DP + 24f)
        val tileH = Ui.dp(ctx, 92f)
        val rows = maxOf(2, usableH / tileH)
        val grid = Ui.hbox(ctx)
        iconsLayer.addView(grid)
        var column = Ui.vbox(ctx)
        grid.addView(column, Ui.lp(Ui.dp(ctx, 88f), -2))
        var inColumn = 0
        fun nextSlot() {
            inColumn++
            if (inColumn >= rows) {
                inColumn = 0
                column = Ui.vbox(ctx)
                grid.addView(column, Ui.lp(Ui.dp(ctx, 88f), -2))
            }
        }

        fun desktopTile(label: String, icon: android.graphics.drawable.Drawable,
                        onClick: () -> Unit, onLong: (View) -> Unit) {
            val tile = Panels.appTile(this, label, icon, onClick, onLong)
            // White label with shadow reads on any wallpaper.
            (tile as? LinearLayout)?.let { box ->
                for (i in 0 until box.childCount) {
                    (box.getChildAt(i) as? TextView)?.apply {
                        setTextColor(Color.WHITE)
                        setShadowLayer(6f, 0f, 1.5f, Color.argb(190, 0, 0, 0))
                    }
                }
            }
            Anim.pressMagnify(tile)
            column.addView(tile, Ui.lp(-1, tileH))
            nextSlot()
        }

        for (id in listOf("desktopmode", "explorer", "browser", "notes", "calculator", "clock",
                          "settings", "diagnostics")) {
            desktopTile(
                if (id == "explorer") "This PC" else InternalApps.TITLES[id] ?: id,
                Icons.tile(ctx, InternalApps.ICONS[id] ?: "app",
                    InternalApps.TILE_COLORS[id] ?: Ui.ACCENT),
                onClick = { openInternal(id) },
                onLong = { anchor ->
                    showContextMenu(listOf(
                        "Open" to { openInternal(id) }
                    ), anchor)
                })
        }
        for (app in Apps.pinned(ctx).take(6)) {
            desktopTile(app.label, app.icon,
                onClick = { launchApp(app) },
                onLong = { anchor ->
                    Panels.externalAppMenu(this, app, anchor) { refreshDesktopIcons() }
                })
        }
    }

    // ---------------------------------------------------------------- Taskbar
    override fun refreshTaskbar() {
        taskbar.removeAllViews()
        val row = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f))
        }
        taskbar.addView(row, Ui.flp(-1, -1))

        // Left: widgets button with date
        val widgetsBtn = Ui.hbox(ctx).apply {
            isClickable = true; isFocusable = true
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), Ui.dp(ctx, 4f))
            setOnClickListener { togglePanel("widgets", this) }
        }
        val wIcon = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, "widgets", Ui.INK))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 24f), Ui.dp(ctx, 24f))
        }
        widgetsBtn.addView(wIcon)
        widgetsBtn.addView(Ui.spacer(ctx, 7f))
        widgetsBtn.addView(Ui.text(ctx,
            SimpleDateFormat("EEE dd MMM", Locale.ENGLISH).format(Date()), 11.5f))
        row.addView(widgetsBtn)

        // Center (or left) app group
        val group = Ui.hbox(ctx)
        fun taskButton(icon: android.graphics.drawable.Drawable, label: String,
                       running: Boolean, focused: Boolean, onClick: () -> Unit,
                       onLong: ((View) -> Unit)? = null) {
            val box = FrameLayout(ctx).apply {
                isClickable = true; isFocusable = true
                contentDescription = label
                setOnClickListener { onClick() }
                if (onLong != null) setOnLongClickListener { onLong(this); true }
                Anim.pressMagnify(this)
                background = if (focused)
                    Ui.rounded(Color.argb(150, 255, 255, 255), 10f, ctx,
                        Color.argb(170, 255, 255, 255))
                else null
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(ctx, 46f), Ui.dp(ctx, 44f)).apply {
                    rightMargin = Ui.dp(ctx, 2f)
                }
            }
            val img = ImageView(ctx).apply {
                setImageDrawable(icon)
                layoutParams = Ui.flp(Ui.dp(ctx, 30f), Ui.dp(ctx, 30f), Gravity.CENTER)
            }
            box.addView(img)
            if (running) {
                val dot = View(ctx).apply {
                    background = Ui.rounded(
                        if (focused) Ui.ACCENT else Color.argb(160, 18, 35, 61), 99f, ctx)
                    layoutParams = Ui.flp(
                        Ui.dp(ctx, if (focused) 14f else 6f), Ui.dp(ctx, 3f),
                        Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                        bottomMargin = Ui.dp(ctx, 2f)
                    }
                }
                box.addView(dot)
            }
            group.addView(box)
        }

        taskButton(Icons.drawable(ctx, "windows"), "Start",
            running = false, focused = openPanelName == "start",
            onClick = { togglePanel("start") })
        taskButton(Icons.drawable(ctx, "search", Ui.INK), "Search",
            running = false, focused = openPanelName == "search",
            onClick = { togglePanel("search") })
        taskButton(Icons.drawable(ctx, "taskview", Ui.INK), "Task View",
            running = false, focused = openPanelName == "taskview",
            onClick = { togglePanel("taskview") })

        val running = winManager.infos()
        val runningIds = running.map { it.id }.toSet()
        for (id in listOf("explorer", "browser", "settings")) {
            val info = running.firstOrNull { it.id == id }
            taskButton(
                Icons.tile(ctx, InternalApps.ICONS[id] ?: "app",
                    InternalApps.TILE_COLORS[id] ?: Ui.ACCENT),
                InternalApps.TITLES[id] ?: id,
                running = info != null,
                focused = info?.focused == true && info.minimized.not(),
                onClick = {
                    if (info == null) openInternal(id)
                    else { winManager.taskbarToggle(id); refreshTaskbar() }
                },
                onLong = { anchor ->
                    showContextMenu(listOf(
                        "Open" to { openInternal(id) },
                        "Close window" to { closeWindow(id); refreshTaskbar() }
                    ), anchor)
                })
        }
        // Other running windows not in the pinned trio
        for (info in running.filter { it.id !in listOf("explorer", "browser", "settings") }) {
            taskButton(
                Icons.tile(ctx, info.iconKind,
                    InternalApps.TILE_COLORS[info.id] ?: Ui.ACCENT),
                info.title,
                running = true,
                focused = info.focused && !info.minimized,
                onClick = { winManager.taskbarToggle(info.id); refreshTaskbar() },
                onLong = { anchor ->
                    showContextMenu(listOf(
                        "Open" to { focusWindow(info.id) },
                        "Close window" to { closeWindow(info.id); refreshTaskbar() }
                    ), anchor)
                })
        }
        // Pinned external apps
        for (app in Apps.pinned(ctx).take(4)) {
            taskButton(app.icon, app.label, running = false, focused = false,
                onClick = { launchApp(app) },
                onLong = { anchor ->
                    Panels.externalAppMenu(this, app, anchor) {
                        refreshDesktopIcons(); refreshTaskbar()
                    }
                })
        }
        if (Prefs.taskbarAlign == "left") {
            row.addView(Ui.spacer(ctx, 10f))
            row.addView(group)
            row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        } else {
            row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            row.addView(group)
            row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        }

        // System tray
        val tray = Ui.hbox(ctx).apply {
            isClickable = true; isFocusable = true
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), Ui.dp(ctx, 4f))
            setOnClickListener { togglePanel("quick", this) }
        }
        val wifi = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, "wifi",
                if (SystemInfo.isWifiConnected(ctx)) Ui.INK else Ui.INK_SOFT))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 20f), Ui.dp(ctx, 20f))
        }
        tray.addView(wifi)
        tray.addView(Ui.spacer(ctx, 6f))
        val volume = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, "volume", Ui.INK))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 20f), Ui.dp(ctx, 20f))
        }
        tray.addView(volume)
        tray.addView(Ui.spacer(ctx, 6f))
        val battIcon = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, "battery", Ui.INK))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 24f), Ui.dp(ctx, 24f))
        }
        tray.addView(battIcon)
        trayBattery = Ui.text(ctx, batteryText(), 11f)
        tray.addView(trayBattery)
        row.addView(tray)

        // Clock / date -> calendar + notifications
        val clockBox = Ui.vbox(ctx).apply {
            gravity = Gravity.CENTER
            isClickable = true; isFocusable = true
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 2f), Ui.dp(ctx, 8f), Ui.dp(ctx, 2f))
            setOnClickListener { togglePanel("calendar", this) }
        }
        trayClock = Ui.text(ctx, clockText(), 11.5f, gravity = Gravity.CENTER)
        clockBox.addView(trayClock)
        clockBox.addView(Ui.text(ctx,
            SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date()),
            10.5f, color = Ui.INK_SOFT, gravity = Gravity.CENTER))
        row.addView(clockBox)

        // Show desktop strip
        val showDesktop = View(ctx).apply {
            setBackgroundColor(Color.argb(70, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 7f), -1)
            isClickable = true
            contentDescription = "Show desktop"
            setOnClickListener { minimizeAllWindows(); closePanels() }
        }
        row.addView(showDesktop)
    }

    private fun batteryText(): String {
        val pct = SystemInfo.batteryPercent(ctx)
        return if (pct >= 0) "$pct%" else "--%"
    }

    private fun clockText(): String =
        SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())

    private fun startClockTicker() {
        val tick = object : Runnable {
            override fun run() {
                trayClock?.text = clockText()
                trayBattery?.text = batteryText()
                handler.postDelayed(this, 20_000)
            }
        }
        handler.postDelayed(tick, 20_000)
    }
}
