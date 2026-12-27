package com.nayem.windextop

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max

/**
 * Internal desktop window manager: drag, resize, minimize, maximize,
 * snap zones, focus/z-order, close. Windows live above the desktop,
 * below shell panels.
 */
class WinManager(
    private val ctx: Context,
    private val container: FrameLayout,
    private val host: Host,
    private val onChanged: () -> Unit
) {
    data class WinInfo(val id: String, val title: String, val iconKind: String,
                       val minimized: Boolean, val focused: Boolean)

    private class Win(
        val id: String,
        var title: String,
        val iconKind: String,
        val root: FrameLayout,
        val titleText: TextView,
        var minimized: Boolean = false,
        var maximized: Boolean = false,
        var savedX: Int = 0, var savedY: Int = 0,
        var savedW: Int = 0, var savedH: Int = 0
    )

    private val windows = LinkedHashMap<String, Win>()
    private var focusedId: String? = null
    private var cascade = 0

    fun infos(): List<WinInfo> = windows.values.map {
        WinInfo(it.id, it.title, it.iconKind, it.minimized, it.id == focusedId)
    }

    fun isOpen(id: String): Boolean = windows.containsKey(id)

    /**
     * Open a window, or focus/restore it if already open.
     * [contentFactory] runs only on first open.
     */
    fun open(id: String, title: String, iconKind: String, contentFactory: () -> View) {
        val existing = windows[id]
        if (existing != null) {
            restore(existing)
            focus(id)
            onChanged()
            return
        }
        val content = contentFactory()
        val win = buildWindow(id, title, iconKind, content)
        windows[id] = win
        container.addView(win.root)
        focus(id)
        onChanged()
    }

    private fun buildWindow(id: String, title: String, iconKind: String, content: View): Win {
        val root = FrameLayout(ctx)
        Glass.apply(root, 12f, tintBoost = 0.30f)

        val column = Ui.vbox(ctx)
        root.addView(column, Ui.flp(-1, -1))

        // Title bar (glass, draggable)
        val titleBar = Ui.hbox(ctx).apply {
            Glass.apply(this, 0f, tintBoost = 0.10f)
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 2f), 0)
        }
        val icon = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, iconKind, Ui.INK))
            val s = Ui.dp(ctx, 20f)
            layoutParams = LinearLayout.LayoutParams(s, s)
        }
        titleBar.addView(icon)
        titleBar.addView(Ui.spacer(ctx, 8f))
        val titleText = Ui.text(ctx, title, 12.5f, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            maxLines = 1
        }
        titleBar.addView(titleText)

        lateinit var win: Win
        val minBtn = captionButton("—") { minimize(id) }
        val maxBtn = captionButton("▢") { toggleMaximize(id) }
        maxBtn.setOnLongClickListener { host.showSnapMenu(id, maxBtn); true }
        val closeBtn = captionButton("✕", danger = true) { close(id) }
        titleBar.addView(minBtn); titleBar.addView(maxBtn); titleBar.addView(closeBtn)
        column.addView(titleBar, Ui.lp(-1, Ui.dp(ctx, 40f)))

        // Content
        val contentHolder = FrameLayout(ctx).apply {
            setBackgroundColor(Color.argb(235, 250, 252, 255))
            addView(content, Ui.flp(-1, -1))
        }
        column.addView(contentHolder, LinearLayout.LayoutParams(-1, 0, 1f))

        // Resize handle (bottom-right corner)
        val handle = View(ctx).apply {
            setBackgroundColor(Color.argb(90, 10, 132, 255))
            layoutParams = Ui.flp(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f), Gravity.BOTTOM or Gravity.END)
        }
        root.addView(handle)

        // Initial geometry: centered-ish cascade, fits portrait and landscape.
        val areaW = container.width.takeIf { it > 0 } ?: ctx.resources.displayMetrics.widthPixels
        val areaH = container.height.takeIf { it > 0 } ?: ctx.resources.displayMetrics.heightPixels
        val w = (areaW * 0.86f).toInt().coerceAtLeast(Ui.dp(ctx, 300f))
        val h = (areaH * 0.78f).toInt().coerceAtLeast(Ui.dp(ctx, 340f))
        cascade = (cascade + 1) % 5
        val x = ((areaW - w) / 2 + cascade * Ui.dp(ctx, 18f)).coerceAtLeast(0)
        val y = ((areaH - h) / 2 + cascade * Ui.dp(ctx, 14f)).coerceAtLeast(0)
        root.layoutParams = FrameLayout.LayoutParams(w, h).apply {
            leftMargin = x; topMargin = y
        }

        win = Win(id, title, iconKind, root, titleText,
            savedX = x, savedY = y, savedW = w, savedH = h)

        attachDrag(win, titleBar)
        attachResize(win, handle)
        root.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) focus(id)
            false
        }
        return win
    }

    private fun captionButton(glyph: String, danger: Boolean = false, onClick: () -> Unit): TextView =
        Ui.text(ctx, glyph, 13f, bold = false, color = Ui.INK, gravity = Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 34f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            if (danger) {
                setOnTouchListener { v, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN ->
                            v.setBackgroundColor(Color.rgb(232, 17, 35))
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            v.setBackgroundColor(Color.TRANSPARENT)
                    }
                    false
                }
            }
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(win: Win, titleBar: View) {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        titleBar.setOnTouchListener { _, event ->
            val lp = win.root.layoutParams as FrameLayout.LayoutParams
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    focus(win.id)
                    downX = event.rawX; downY = event.rawY
                    startX = lp.leftMargin; startY = lp.topMargin
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > Ui.dp(ctx, 6f)) {
                        moved = true
                        if (win.maximized) {
                            // Dragging a maximized window restores it under the finger.
                            unmaximize(win)
                            val nlp = win.root.layoutParams as FrameLayout.LayoutParams
                            startX = (event.rawX - nlp.width / 2).toInt().coerceAtLeast(0)
                            startY = 0
                            downX = event.rawX; downY = event.rawY
                        } else {
                            lp.leftMargin = (startX + dx).coerceIn(
                                -lp.width + Ui.dp(ctx, 80f),
                                max(0, container.width - Ui.dp(ctx, 80f)))
                            lp.topMargin = (startY + dy).coerceIn(0,
                                max(0, container.height - Ui.dp(ctx, 60f)))
                            win.root.layoutParams = lp
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) snapOnDrop(win, event.rawX, event.rawY)
                    true
                }
                else -> false
            }
        }
        titleBar.setOnLongClickListener { host.showSnapMenu(win.id, titleBar); true }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachResize(win: Win, handle: View) {
        var downX = 0f; var downY = 0f; var startW = 0; var startH = 0
        handle.setOnTouchListener { _, event ->
            val lp = win.root.layoutParams as FrameLayout.LayoutParams
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    focus(win.id)
                    downX = event.rawX; downY = event.rawY
                    startW = lp.width; startH = lp.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!win.maximized) {
                        lp.width = (startW + (event.rawX - downX).toInt())
                            .coerceIn(Ui.dp(ctx, 280f), max(Ui.dp(ctx, 280f), container.width - lp.leftMargin))
                        lp.height = (startH + (event.rawY - downY).toInt())
                            .coerceIn(Ui.dp(ctx, 300f), max(Ui.dp(ctx, 300f), container.height - lp.topMargin))
                        win.root.layoutParams = lp
                        win.savedW = lp.width; win.savedH = lp.height
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapOnDrop(win: Win, rawX: Float, rawY: Float) {
        val loc = IntArray(2); container.getLocationOnScreen(loc)
        val x = rawX - loc[0]; val y = rawY - loc[1]
        val edge = Ui.dp(ctx, 14f)
        when {
            y <= edge -> maximize(win)
            x <= edge -> snap(win, "left")
            x >= container.width - edge -> snap(win, "right")
            else -> {
                val lp = win.root.layoutParams as FrameLayout.LayoutParams
                win.savedX = lp.leftMargin; win.savedY = lp.topMargin
            }
        }
        onChanged()
    }

    fun snap(id: String, zone: String) {
        val win = windows[id] ?: return
        restore(win)
        snap(win, zone)
        focus(id)
        onChanged()
    }

    private fun snap(win: Win, zone: String) {
        val w = container.width; val h = container.height
        if (w <= 0 || h <= 0) return
        val lp = win.root.layoutParams as FrameLayout.LayoutParams
        if (!win.maximized) saveBounds(win)
        win.maximized = false
        when (zone) {
            "left" -> { lp.leftMargin = 0; lp.topMargin = 0; lp.width = w / 2; lp.height = h }
            "right" -> { lp.leftMargin = w / 2; lp.topMargin = 0; lp.width = w - w / 2; lp.height = h }
            "top-left" -> { lp.leftMargin = 0; lp.topMargin = 0; lp.width = w / 2; lp.height = h / 2 }
            "top-right" -> { lp.leftMargin = w / 2; lp.topMargin = 0; lp.width = w - w / 2; lp.height = h / 2 }
            "bottom-left" -> { lp.leftMargin = 0; lp.topMargin = h / 2; lp.width = w / 2; lp.height = h - h / 2 }
            "bottom-right" -> { lp.leftMargin = w / 2; lp.topMargin = h / 2; lp.width = w - w / 2; lp.height = h - h / 2 }
            "full" -> { maximize(win); return }
        }
        win.root.layoutParams = lp
    }

    private fun saveBounds(win: Win) {
        val lp = win.root.layoutParams as FrameLayout.LayoutParams
        win.savedX = lp.leftMargin; win.savedY = lp.topMargin
        win.savedW = lp.width; win.savedH = lp.height
    }

    private fun maximize(win: Win) {
        if (!win.maximized) saveBounds(win)
        val lp = win.root.layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = 0; lp.topMargin = 0
        lp.width = container.width; lp.height = container.height
        win.root.layoutParams = lp
        win.maximized = true
    }

    private fun unmaximize(win: Win) {
        val lp = win.root.layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = win.savedX; lp.topMargin = win.savedY
        lp.width = win.savedW; lp.height = win.savedH
        win.root.layoutParams = lp
        win.maximized = false
    }

    fun toggleMaximize(id: String) {
        val win = windows[id] ?: return
        restore(win)
        if (win.maximized) unmaximize(win) else maximize(win)
        focus(id)
        onChanged()
    }

    fun minimize(id: String) {
        val win = windows[id] ?: return
        win.minimized = true
        win.root.visibility = View.GONE
        if (focusedId == id) focusedId = windows.values.lastOrNull { !it.minimized }?.id
        onChanged()
    }

    fun minimizeAll() {
        windows.values.forEach { it.minimized = true; it.root.visibility = View.GONE }
        focusedId = null
        onChanged()
    }

    private fun restore(win: Win) {
        win.minimized = false
        win.root.visibility = View.VISIBLE
    }

    fun focus(id: String) {
        val win = windows[id] ?: return
        restore(win)
        focusedId = id
        win.root.bringToFront()
        // Focused window gets a stronger edge; others dim slightly.
        for (w in windows.values) {
            w.root.alpha = if (w.id == id || w.minimized) 1f else 0.96f
            w.titleText.setTextColor(if (w.id == id) Ui.INK else Ui.INK_SOFT)
        }
        container.requestLayout()
    }

    /** Taskbar button behavior: focus if unfocused/minimized, minimize if focused. */
    fun taskbarToggle(id: String) {
        val win = windows[id] ?: return
        if (win.minimized || focusedId != id) focus(id) else minimize(id)
        onChanged()
    }

    fun close(id: String) {
        val win = windows.remove(id) ?: return
        container.removeView(win.root)
        if (focusedId == id) focusedId = windows.values.lastOrNull { !it.minimized }?.id
        onChanged()
    }

    fun setTitle(id: String, title: String) {
        val win = windows[id] ?: return
        win.title = title
        win.titleText.text = title
        onChanged()
    }
}
