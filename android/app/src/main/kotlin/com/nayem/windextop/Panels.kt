package com.nayem.windextop

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.CalendarContract
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Shell panels: Start, Search, Task View, Widgets, Calendar/Notifications. */
object Panels {

    private fun panelRoot(ctx: Context): LinearLayout = Ui.vbox(ctx).apply {
        Glass.apply(this, 18f, tintBoost = 0.12f)
        setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 16f), Ui.dp(ctx, 18f), Ui.dp(ctx, 16f))
    }

    private fun searchBox(ctx: Context, hint: String): EditText = EditText(ctx).apply {
        this.hint = hint
        textSize = 13.5f
        setSingleLine(true)
        background = Ui.rounded(Color.argb(180, 255, 255, 255), 99f, ctx,
            Color.argb(170, 255, 255, 255))
        setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 10f), Ui.dp(ctx, 18f), Ui.dp(ctx, 10f))
    }

    /** App tile (internal or external) used in Start / Search / desktop. */
    fun appTile(host: Host, label: String, icon: android.graphics.drawable.Drawable,
                onClick: () -> Unit, onLongClick: ((View) -> Unit)? = null): View {
        val ctx = host.ctx
        val box = Ui.vbox(ctx).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f))
            isClickable = true; isFocusable = true
            setOnClickListener { onClick() }
            if (onLongClick != null) {
                setOnLongClickListener { onLongClick(this); true }
            }
        }
        val img = ImageView(ctx).apply {
            setImageDrawable(icon)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 42f), Ui.dp(ctx, 42f))
        }
        box.addView(img)
        box.addView(Ui.spacer(ctx, hDp = 5f))
        box.addView(Ui.text(ctx, label, 11f, gravity = Gravity.CENTER).apply {
            maxLines = 2
        })
        return box
    }

    fun externalAppMenu(host: Host, app: Apps.Entry, anchor: View, afterChange: () -> Unit) {
        host.showContextMenu(listOf(
            "Open" to { host.closePanels(); host.launchApp(app) },
            (if (Prefs.isPinned(app.pkg)) "Unpin from Start" else "Pin to Start") to {
                Prefs.togglePin(app.pkg)
                host.refreshDesktopIcons()
                afterChange()
            },
            "App info" to { Apps.appInfo(host.ctx, app.pkg) },
            "Uninstall" to { Apps.uninstall(host.ctx, app.pkg) }
        ), anchor)
    }

    private fun grid(host: Host, items: List<View>, columns: Int): View {
        val ctx = host.ctx
        val box = Ui.vbox(ctx)
        var row: LinearLayout? = null
        items.forEachIndexed { index, view ->
            if (index % columns == 0) {
                row = Ui.hbox(ctx).apply { gravity = Gravity.TOP }
                box.addView(row, Ui.lp(-1, -2))
            }
            row!!.addView(view, LinearLayout.LayoutParams(0, -2, 1f))
        }
        // Fill last row so tiles keep equal width
        val remainder = items.size % columns
        if (remainder != 0 && row != null) {
            repeat(columns - remainder) {
                row!!.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            }
        }
        return box
    }

    // ------------------------------------------------------------------- Start
    fun start(host: Host): View {
        val ctx = host.ctx
        val root = panelRoot(ctx)
        val search = searchBox(ctx, "Search for apps, settings, and files")
        root.addView(search)
        root.addView(Ui.spacer(ctx, hDp = 14f))

        val body = Ui.vbox(ctx)
        root.addView(Ui.scroll(ctx, body), LinearLayout.LayoutParams(-1, 0, 1f))

        fun render(filter: String) {
            body.removeAllViews()
            if (filter.isNotBlank()) {
                body.addView(Ui.text(ctx, "Results", 13f, bold = true))
                body.addView(Ui.spacer(ctx, hDp = 8f))
                val tiles = ArrayList<View>()
                for ((id, title) in InternalApps.TITLES) {
                    if (title.contains(filter, true)) {
                        tiles.add(appTile(host, title,
                            Icons.tile(ctx, InternalApps.ICONS[id] ?: "app",
                                InternalApps.TILE_COLORS[id] ?: Ui.ACCENT),
                            onClick = { host.closePanels(); host.openInternal(id) }))
                    }
                }
                for (app in Apps.all(ctx).filter { it.label.contains(filter, true) }) {
                    tiles.add(appTile(host, app.label, app.icon,
                        onClick = { host.closePanels(); host.launchApp(app) },
                        onLongClick = { anchor ->
                            externalAppMenu(host, app, anchor) { render(filter) }
                        }))
                }
                if (tiles.isEmpty()) {
                    body.addView(Ui.text(ctx, "No apps match \"$filter\"", 12.5f,
                        color = Ui.INK_SOFT))
                } else {
                    body.addView(grid(host, tiles, 6))
                }
                return
            }

            // Pinned
            val headerRow = Ui.hbox(ctx)
            headerRow.addView(Ui.text(ctx, "Pinned", 13f, bold = true),
                LinearLayout.LayoutParams(0, -2, 1f))
            headerRow.addView(Ui.button(ctx, "All apps") {
                host.showPanel("search")
            })
            body.addView(headerRow)
            body.addView(Ui.spacer(ctx, hDp = 8f))
            val pinnedTiles = ArrayList<View>()
            for (id in listOf("desktopmode", "explorer", "browser", "notes", "calculator", "clock", "settings")) {
                pinnedTiles.add(appTile(host, InternalApps.TITLES[id] ?: id,
                    Icons.tile(ctx, InternalApps.ICONS[id] ?: "app",
                        InternalApps.TILE_COLORS[id] ?: Ui.ACCENT),
                    onClick = { host.closePanels(); host.openInternal(id) },
                    onLongClick = { anchor ->
                        host.showContextMenu(listOf(
                            "Open" to { host.closePanels(); host.openInternal(id) }
                        ), anchor)
                    }))
            }
            for (app in Apps.pinned(ctx)) {
                pinnedTiles.add(appTile(host, app.label, app.icon,
                    onClick = { host.closePanels(); host.launchApp(app) },
                    onLongClick = { anchor ->
                        externalAppMenu(host, app, anchor) { render("") }
                    }))
            }
            body.addView(grid(host, pinnedTiles, 6))
            body.addView(Ui.spacer(ctx, hDp = 14f))

            // Recommended = real recent apps
            body.addView(Ui.text(ctx, "Recommended", 13f, bold = true))
            body.addView(Ui.spacer(ctx, hDp = 8f))
            val recent = Apps.recent(ctx)
            if (recent.isEmpty()) {
                body.addView(Ui.text(ctx,
                    "Apps you open will appear here.", 12.5f, color = Ui.INK_SOFT))
            } else {
                val tiles = recent.take(6).map { app ->
                    appTile(host, app.label, app.icon,
                        onClick = { host.closePanels(); host.launchApp(app) },
                        onLongClick = { anchor ->
                            externalAppMenu(host, app, anchor) { render("") }
                        })
                }
                body.addView(grid(host, tiles, 6))
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { render(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        render("")

        root.addView(Ui.spacer(ctx, hDp = 10f))
        root.addView(Ui.divider(ctx))
        root.addView(Ui.spacer(ctx, hDp = 10f))
        val footer = Ui.hbox(ctx)
        val avatar = ImageView(ctx).apply {
            setImageDrawable(Icons.tile(ctx, "user", Ui.ACCENT))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 34f), Ui.dp(ctx, 34f))
        }
        footer.addView(avatar)
        footer.addView(Ui.spacer(ctx, 9f))
        footer.addView(Ui.text(ctx, "Nayem", 13f, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(Ui.iconButton(ctx, "settings", 38f) {
            host.closePanels(); host.openInternal("settings")
        })
        lateinit var powerBtn: ImageView
        powerBtn = Ui.iconButton(ctx, "power", 38f) {
            host.showContextMenu(listOf(
                "Restart WinDextop" to { host.activity.recreate() },
                "Exit to phone launcher" to {
                    try {
                        val intent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        ctx.startActivity(Intent.createChooser(intent, "Choose home app")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) { host.toast("No other launcher found") }
                },
                "Android settings" to {
                    QuickSettings.openSettings(ctx, android.provider.Settings.ACTION_SETTINGS, host)
                },
                "Diagnostics" to { host.closePanels(); host.openInternal("diagnostics") }
            ), powerBtn)
        }
        footer.addView(powerBtn)
        root.addView(footer)
        return root
    }

    // ------------------------------------------------------------------ Search
    fun search(host: Host): View {
        val ctx = host.ctx
        val root = panelRoot(ctx)
        root.addView(Ui.text(ctx, "Search", 16f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 10f))
        val box = searchBox(ctx, "Type here to search")
        root.addView(box)
        root.addView(Ui.spacer(ctx, hDp = 12f))
        val body = Ui.vbox(ctx)
        root.addView(Ui.scroll(ctx, body), LinearLayout.LayoutParams(-1, 0, 1f))

        fun render(filter: String) {
            body.removeAllViews()
            val apps = Apps.all(ctx)
                .filter { filter.isBlank() || it.label.contains(filter, true) }
            body.addView(Ui.text(ctx,
                if (filter.isBlank()) "All apps (${apps.size})" else "Apps (${apps.size})",
                13f, bold = true))
            body.addView(Ui.spacer(ctx, hDp = 8f))
            if (apps.isEmpty()) {
                body.addView(Ui.text(ctx, "No apps match", 12.5f, color = Ui.INK_SOFT))
            } else {
                val tiles = apps.map { app ->
                    appTile(host, app.label, app.icon,
                        onClick = { host.closePanels(); host.launchApp(app) },
                        onLongClick = { anchor ->
                            externalAppMenu(host, app, anchor) { render(filter) }
                        })
                }
                body.addView(grid(host, tiles, 6))
            }
            if (filter.isNotBlank()) {
                body.addView(Ui.spacer(ctx, hDp = 14f))
                body.addView(Ui.text(ctx, "Files", 13f, bold = true))
                body.addView(Ui.spacer(ctx, hDp = 6f))
                val files = searchFiles(filter)
                if (files.isEmpty()) {
                    body.addView(Ui.text(ctx,
                        "No matching files in Download/Documents (or storage access not granted)",
                        12f, color = Ui.INK_SOFT))
                } else {
                    for (file in files) {
                        val row = Ui.hbox(ctx).apply {
                            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 7f), Ui.dp(ctx, 6f), Ui.dp(ctx, 7f))
                            isClickable = true; isFocusable = true
                            setOnClickListener {
                                host.closePanels()
                                FileShareProvider.open(ctx, file)?.let { host.toast(it) }
                            }
                        }
                        val icon = ImageView(ctx).apply {
                            setImageDrawable(Icons.drawable(ctx, "image", Ui.INK_SOFT))
                            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
                        }
                        row.addView(icon)
                        row.addView(Ui.spacer(ctx, 9f))
                        val col = Ui.vbox(ctx)
                        col.addView(Ui.text(ctx, file.name, 12.5f))
                        col.addView(Ui.text(ctx, file.parent ?: "", 10.5f, color = Ui.INK_SOFT))
                        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                        body.addView(row)
                    }
                }
                body.addView(Ui.spacer(ctx, hDp = 12f))
                body.addView(Ui.button(ctx, "Search the web for \"$filter\"") {
                    host.openBrowserSearch(filter)
                })
            }
        }
        box.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { render(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        render("")
        return root
    }

    private fun searchFiles(filter: String): List<File> {
        val roots = listOf(
            File(android.os.Environment.getExternalStorageDirectory(), "Download"),
            File(android.os.Environment.getExternalStorageDirectory(), "Documents")
        )
        val results = ArrayList<File>()
        for (rootDir in roots) {
            try {
                rootDir.walkTopDown().maxDepth(3).forEach { file ->
                    if (results.size >= 20) return@forEach
                    if (file.isFile && file.name.contains(filter, true)) results.add(file)
                }
            } catch (_: Exception) { /* no access */ }
        }
        return results
    }

    // --------------------------------------------------------------- Task View
    fun taskView(host: Host): View {
        val ctx = host.ctx
        val root = panelRoot(ctx)
        root.addView(Ui.text(ctx, "Task View", 16f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 4f))
        root.addView(Ui.text(ctx, "Open windows on this desktop", 12f, color = Ui.INK_SOFT))
        root.addView(Ui.spacer(ctx, hDp = 12f))
        val body = Ui.vbox(ctx)
        root.addView(Ui.scroll(ctx, body), LinearLayout.LayoutParams(-1, 0, 1f))

        val windows = host.runningWindows()
        if (windows.isEmpty()) {
            body.addView(Ui.text(ctx,
                "No windows open. Open File Explorer, Browser, Notes or another app first.",
                12.5f, color = Ui.INK_SOFT))
        } else {
            val cards = windows.map { win ->
                val card = Ui.card(ctx, 12f).apply {
                    isClickable = true; isFocusable = true
                    setOnClickListener {
                        host.closePanels()
                        host.focusWindow(win.id)
                    }
                }
                val row = Ui.hbox(ctx)
                val icon = ImageView(ctx).apply {
                    setImageDrawable(Icons.tile(ctx, win.iconKind,
                        InternalApps.TILE_COLORS[win.id] ?: Ui.ACCENT))
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 40f), Ui.dp(ctx, 40f))
                }
                row.addView(icon)
                row.addView(Ui.spacer(ctx, 10f))
                val col = Ui.vbox(ctx)
                col.addView(Ui.text(ctx, win.title, 13.5f, bold = true))
                col.addView(Ui.text(ctx,
                    when {
                        win.minimized -> "Minimized"
                        win.focused -> "Active window"
                        else -> "Open"
                    }, 11.5f, color = Ui.INK_SOFT))
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(Ui.button(ctx, "Close") {
                    host.closeWindow(win.id)
                    host.showPanel("taskview")
                })
                card.addView(row)
                card as View
            }
            body.addView(grid(host, cards, 2))
        }

        val recent = Apps.recent(ctx)
        if (recent.isNotEmpty()) {
            body.addView(Ui.spacer(ctx, hDp = 14f))
            body.addView(Ui.text(ctx, "Recent apps", 13f, bold = true))
            body.addView(Ui.spacer(ctx, hDp = 8f))
            val tiles = recent.take(6).map { app ->
                appTile(host, app.label, app.icon,
                    onClick = { host.closePanels(); host.launchApp(app) },
                    onLongClick = { anchor ->
                        externalAppMenu(host, app, anchor) { host.showPanel("taskview") }
                    })
            }
            body.addView(grid(host, tiles, 6))
        }
        root.addView(Ui.spacer(ctx, hDp = 10f))
        root.addView(Ui.button(ctx, "Show desktop (minimize all)") {
            host.minimizeAllWindows()
            host.closePanels()
        })
        return root
    }

    // ----------------------------------------------------------------- Widgets
    fun widgets(host: Host): View {
        val ctx = host.ctx
        val root = panelRoot(ctx)
        val now = Date()
        root.addView(Ui.text(ctx,
            SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(now),
            16f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 12f))
        val body = Ui.vbox(ctx)
        root.addView(Ui.scroll(ctx, body), LinearLayout.LayoutParams(-1, 0, 1f))

        fun widgetCard(title: String, block: LinearLayout.() -> Unit) {
            val card = Ui.card(ctx, 14f)
            card.addView(Ui.text(ctx, title, 12f, bold = true, color = Ui.INK_SOFT))
            card.addView(Ui.spacer(ctx, hDp = 6f))
            card.block()
            body.addView(card, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 10f) })
        }

        widgetCard("Clock") {
            addView(Ui.text(ctx,
                SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()),
                30f, bold = true))
            addView(Ui.button(ctx, "Open Clock") {
                host.closePanels(); host.openInternal("clock")
            })
        }

        widgetCard("Battery") {
            val pct = SystemInfo.batteryPercent(ctx)
            addView(Ui.text(ctx,
                if (pct >= 0) "$pct%${if (SystemInfo.isCharging(ctx)) " · charging" else ""}"
                else "Unknown", 22f, bold = true))
            if (pct >= 0) {
                addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal)
                    .apply { max = 100; progress = pct })
            }
        }

        widgetCard("Storage") {
            val s = SystemInfo.storage()
            addView(Ui.text(ctx,
                "${SystemInfo.formatBytes(s.freeBytes)} free of ${SystemInfo.formatBytes(s.totalBytes)}",
                14f, bold = true))
            addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal)
                .apply { max = 100; progress = s.usedPercent })
            addView(Ui.spacer(ctx, hDp = 6f))
            addView(Ui.button(ctx, "Open File Explorer") {
                host.closePanels(); host.openInternal("explorer")
            })
        }

        widgetCard("Memory") {
            val ram = SystemInfo.ram(ctx)
            addView(Ui.text(ctx,
                "${SystemInfo.formatBytes(ram.usedBytes)} used of ${SystemInfo.formatBytes(ram.totalBytes)} (${ram.usedPercent}%)",
                14f, bold = true))
            addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal)
                .apply { max = 100; progress = ram.usedPercent })
        }

        widgetCard("Network") {
            addView(Ui.text(ctx, SystemInfo.networkType(ctx), 18f, bold = true))
            addView(Ui.spacer(ctx, hDp = 6f))
            addView(Ui.button(ctx, "Wi-Fi settings") {
                QuickSettings.openSettings(ctx, android.provider.Settings.ACTION_WIFI_SETTINGS, host)
            })
        }

        widgetCard("Calendar") {
            val events = upcomingEvents(host)
            if (events == null) {
                addView(Ui.text(ctx, "Calendar permission not granted.", 12.5f,
                    color = Ui.INK_SOFT))
                addView(Ui.spacer(ctx, hDp = 6f))
                addView(Ui.button(ctx, "Allow calendar access") {
                    host.requestPermission(android.Manifest.permission.READ_CALENDAR) { granted ->
                        if (granted) host.showPanel("widgets")
                        else host.toast("Calendar permission denied")
                    }
                })
            } else if (events.isEmpty()) {
                addView(Ui.text(ctx, "No upcoming events.", 12.5f, color = Ui.INK_SOFT))
            } else {
                for ((title, whenText) in events) {
                    addView(Ui.text(ctx, title, 13f, bold = true))
                    addView(Ui.text(ctx, whenText, 11.5f, color = Ui.INK_SOFT))
                    addView(Ui.spacer(ctx, hDp = 6f))
                }
            }
            addView(Ui.button(ctx, "Open Calendar app") {
                try {
                    val intent = Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("content://com.android.calendar/time"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(intent)
                } catch (_: Exception) { host.toast("No calendar app found") }
            })
        }
        return root
    }

    /** Null = permission missing; empty = no events. */
    private fun upcomingEvents(host: Host): List<Pair<String, String>>? {
        val ctx = host.ctx
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        return try {
            val now = System.currentTimeMillis()
            val uri = CalendarContract.Events.CONTENT_URI
            val projection = arrayOf(
                CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART)
            val cursor = ctx.contentResolver.query(
                uri, projection,
                "${CalendarContract.Events.DTSTART} >= ?",
                arrayOf(now.toString()),
                "${CalendarContract.Events.DTSTART} ASC"
            ) ?: return emptyList()
            val fmt = SimpleDateFormat("EEE dd MMM, h:mm a", Locale.ENGLISH)
            val list = ArrayList<Pair<String, String>>()
            cursor.use { c ->
                while (c.moveToNext() && list.size < 5) {
                    val title = c.getString(0) ?: "Event"
                    val start = c.getLong(1)
                    list.add(title to fmt.format(Date(start)))
                }
            }
            list
        } catch (_: Exception) { emptyList() }
    }

    // ------------------------------------------------- Calendar / notifications
    fun calendarNotifications(host: Host): View {
        val ctx = host.ctx
        val root = panelRoot(ctx)
        val now = Calendar.getInstance()
        root.addView(Ui.text(ctx,
            SimpleDateFormat("h:mm a", Locale.ENGLISH).format(now.time),
            26f, bold = true))
        root.addView(Ui.text(ctx,
            SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(now.time),
            12.5f, color = Ui.INK_SOFT))
        root.addView(Ui.spacer(ctx, hDp = 12f))

        // Month grid
        val calCard = Ui.card(ctx, 14f)
        calCard.addView(Ui.text(ctx,
            SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(now.time),
            13f, bold = true))
        calCard.addView(Ui.spacer(ctx, hDp = 8f))
        val weekRow = Ui.hbox(ctx)
        for (d in listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")) {
            weekRow.addView(Ui.text(ctx, d, 11f, bold = true, color = Ui.INK_SOFT,
                gravity = Gravity.CENTER), LinearLayout.LayoutParams(0, -2, 1f))
        }
        calCard.addView(weekRow)
        val first = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val startOffset = first.get(Calendar.DAY_OF_WEEK) - 1
        val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = now.get(Calendar.DAY_OF_MONTH)
        var day = 1
        for (week in 0 until 6) {
            if (day > daysInMonth) break
            val row = Ui.hbox(ctx)
            for (col in 0 until 7) {
                val cell: TextView = if (week == 0 && col < startOffset || day > daysInMonth) {
                    Ui.text(ctx, "", 12f, gravity = Gravity.CENTER)
                } else {
                    val d = day++
                    Ui.text(ctx, d.toString(), 12f,
                        bold = d == today,
                        color = if (d == today) Color.WHITE else Ui.INK,
                        gravity = Gravity.CENTER).apply {
                        setPadding(0, Ui.dp(ctx, 5f), 0, Ui.dp(ctx, 5f))
                        if (d == today) {
                            background = Ui.rounded(Ui.ACCENT, 99f, ctx)
                        }
                        isClickable = true
                        setOnClickListener {
                            host.toast(SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH)
                                .format(Calendar.getInstance().apply {
                                    set(Calendar.DAY_OF_MONTH, d)
                                }.time))
                        }
                    }
                }
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            calCard.addView(row)
        }
        root.addView(calCard)
        root.addView(Ui.spacer(ctx, hDp = 12f))

        // Notifications
        val header = Ui.hbox(ctx)
        header.addView(Ui.text(ctx, "Notifications", 14f, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        if (NotificationService.isEnabled(ctx) && NotificationService.items.isNotEmpty()) {
            header.addView(Ui.button(ctx, "Clear all") {
                if (NotificationService.clearAll()) {
                    host.toast("Notifications cleared")
                    host.showPanel("calendar")
                } else host.toast("Could not clear notifications")
            })
        }
        root.addView(header)
        root.addView(Ui.spacer(ctx, hDp = 8f))
        val body = Ui.vbox(ctx)
        root.addView(Ui.scroll(ctx, body), LinearLayout.LayoutParams(-1, 0, 1f))

        if (!NotificationService.isEnabled(ctx)) {
            val card = Ui.card(ctx, 12f)
            card.addView(Ui.text(ctx, "Notification access is off", 13f, bold = true))
            card.addView(Ui.spacer(ctx, hDp = 4f))
            card.addView(Ui.text(ctx,
                "Allow WinDextop to read notifications so they appear here, like Windows.",
                12f, color = Ui.INK_SOFT))
            card.addView(Ui.spacer(ctx, hDp = 8f))
            card.addView(Ui.button(ctx, "Enable notification access", primary = true) {
                NotificationService.openAccessSettings(ctx)
            })
            body.addView(card)
        } else if (NotificationService.items.isEmpty()) {
            body.addView(Ui.text(ctx, "No new notifications", 12.5f, color = Ui.INK_SOFT))
        } else {
            val timeFmt = SimpleDateFormat("h:mm a", Locale.ENGLISH)
            for (item in NotificationService.items) {
                val card = Ui.card(ctx, 12f).apply {
                    isClickable = true; isFocusable = true
                    setOnClickListener {
                        if (NotificationService.openNotification(item.key)) {
                            host.closePanels()
                        } else host.toast("This notification cannot be opened")
                    }
                }
                val row = Ui.hbox(ctx)
                val col = Ui.vbox(ctx)
                col.addView(Ui.text(ctx, item.title, 13f, bold = true))
                if (item.text.isNotEmpty()) {
                    col.addView(Ui.text(ctx, item.text, 12f, color = Ui.INK_SOFT))
                }
                col.addView(Ui.text(ctx,
                    "${item.pkg} · ${timeFmt.format(Date(item.time))}",
                    10.5f, color = Ui.INK_SOFT))
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(Ui.button(ctx, "Dismiss") {
                    if (NotificationService.dismiss(item.key)) {
                        host.showPanel("calendar")
                    } else host.toast("Could not dismiss")
                })
                card.addView(row)
                body.addView(card, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 8f) })
            }
        }
        return root
    }

    // ------------------------------------------------------------ Context menu
    fun contextMenu(host: Host, items: List<Pair<String, () -> Unit>>): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            Glass.apply(this, 12f, tintBoost = 0.22f)
            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f))
        }
        for ((label, action) in items) {
            val item = Ui.text(ctx, label, 13f).apply {
                setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
                isClickable = true; isFocusable = true
                setOnClickListener {
                    host.closePanels()
                    action()
                }
            }
            root.addView(item, Ui.lp(-1, -2))
        }
        return root
    }

    // -------------------------------------------------------------- Snap menu
    fun snapMenu(host: Host, windowId: String): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            Glass.apply(this, 12f, tintBoost = 0.22f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
        }
        root.addView(Ui.text(ctx, "Snap layout", 12.5f, bold = true))
        root.addView(Ui.spacer(ctx, hDp = 8f))
        val zones = listOf(
            listOf("left" to "Left half", "right" to "Right half", "full" to "Full"),
            listOf("top-left" to "Top left", "top-right" to "Top right", "bottom-left" to "Bottom left"),
            listOf("bottom-right" to "Bottom right")
        )
        for (rowZones in zones) {
            val row = Ui.hbox(ctx)
            for ((zone, label) in rowZones) {
                row.addView(Ui.button(ctx, label) {
                    host.closePanels()
                    host.snapWindow(windowId, zone)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                        rightMargin = Ui.dp(ctx, 6f); bottomMargin = Ui.dp(ctx, 6f)
                    }
                })
            }
            root.addView(row)
        }
        return root
    }
}
