package com.nayem.windextop

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Internal window apps. Every control performs a real action. */
object InternalApps {

    val TITLES = mapOf(
        "explorer" to "File Explorer",
        "browser" to "Browser",
        "notes" to "Notes",
        "calculator" to "Calculator",
        "clock" to "Clock",
        "settings" to "Settings",
        "diagnostics" to "Diagnostics",
        "desktopmode" to "Desktop Mode"
    )
    val ICONS = mapOf(
        "explorer" to "explorer", "browser" to "browser", "notes" to "notes",
        "calculator" to "calculator", "clock" to "clock",
        "settings" to "settings", "diagnostics" to "diagnostics",
        "desktopmode" to "widgets"
    )
    val TILE_COLORS = mapOf(
        "explorer" to Color.rgb(245, 158, 11),
        "browser" to Color.rgb(10, 132, 255),
        "notes" to Color.rgb(234, 179, 8),
        "calculator" to Color.rgb(71, 85, 105),
        "clock" to Color.rgb(30, 41, 59),
        "settings" to Color.rgb(100, 116, 139),
        "diagnostics" to Color.rgb(5, 150, 105),
        "desktopmode" to Color.rgb(0, 103, 192)
    )

    fun build(host: Host, id: String): View = when (id) {
        "explorer" -> explorer(host)
        "browser" -> browser(host)
        "notes" -> notes(host)
        "calculator" -> calculator(host)
        "clock" -> clock(host)
        "settings" -> SettingsApp.build(host)
        "diagnostics" -> Diagnostics.buildView(host)
        "desktopmode" -> DesktopMode.build(host)
        else -> Ui.text(host.ctx, "Unknown app: $id")
    }

    // ---------------------------------------------------------------- Explorer
    private fun explorer(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx)
        val toolbar = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 8f), Ui.dp(ctx, 10f), Ui.dp(ctx, 8f))
        }
        val pathText = Ui.text(ctx, "", 12f, bold = true).apply { maxLines = 1 }
        val listBox = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f))
        }
        val status = Ui.text(ctx, "", 11f, color = Ui.INK_SOFT).apply {
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 6f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
        }

        val storageRoot = Environment.getExternalStorageDirectory()
        var current: File = storageRoot
        var filter = ""

        fun hasAccess(): Boolean = Environment.isExternalStorageManager()

        fun render() {
            pathText.text = current.absolutePath
            listBox.removeAllViews()
            if (!hasAccess()) {
                val card = Ui.card(ctx)
                card.addView(Ui.text(ctx, "Storage access needed", 14f, bold = true))
                card.addView(Ui.spacer(ctx, hDp = 4f))
                card.addView(Ui.text(ctx,
                    "File Explorer needs all-files access to browse real storage. " +
                        "Grant it once in system settings.", 12f, color = Ui.INK_SOFT))
                card.addView(Ui.spacer(ctx, hDp = 10f))
                card.addView(Ui.button(ctx, "Grant storage access", primary = true) {
                    try {
                        ctx.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        try {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                            host.toast("Could not open storage settings")
                        }
                    }
                })
                card.addView(Ui.spacer(ctx, hDp = 8f))
                card.addView(Ui.button(ctx, "I granted it — refresh") { render() })
                listBox.addView(card)
                status.text = "Waiting for storage permission"
                return
            }
            val children = try {
                current.listFiles()?.toList() ?: emptyList()
            } catch (_: Exception) { emptyList() }
            val filtered = children
                .filter { filter.isEmpty() || it.name.contains(filter, ignoreCase = true) }
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            if (filtered.isEmpty()) {
                listBox.addView(Ui.text(ctx,
                    if (filter.isEmpty()) "This folder is empty" else "No matches for \"$filter\"",
                    12.5f, color = Ui.INK_SOFT))
            }
            for (file in filtered) {
                val row = Ui.hbox(ctx).apply {
                    setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 7f), Ui.dp(ctx, 8f), Ui.dp(ctx, 7f))
                    isClickable = true; isFocusable = true
                }
                val icon = ImageView(ctx).apply {
                    setImageDrawable(Icons.drawable(ctx,
                        if (file.isDirectory) "folder" else "image",
                        if (file.isDirectory) Color.rgb(245, 158, 11) else Ui.INK_SOFT))
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 30f), Ui.dp(ctx, 30f))
                }
                row.addView(icon)
                row.addView(Ui.spacer(ctx, 10f))
                val col = Ui.vbox(ctx)
                col.addView(Ui.text(ctx, file.name, 13f).apply { maxLines = 1 })
                val meta = if (file.isDirectory) {
                    val count = try { file.listFiles()?.size ?: 0 } catch (_: Exception) { 0 }
                    "Folder · $count items"
                } else {
                    "${SystemInfo.formatBytes(file.length())} · " +
                        SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH)
                            .format(Date(file.lastModified()))
                }
                col.addView(Ui.text(ctx, meta, 11f, color = Ui.INK_SOFT))
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                row.setOnClickListener {
                    if (file.isDirectory) { current = file; filter = ""; render() }
                    else FileShareProvider.open(ctx, file)?.let { host.toast(it) }
                }
                row.setOnLongClickListener {
                    val items = ArrayList<Pair<String, () -> Unit>>()
                    if (!file.isDirectory) {
                        items.add("Open" to {
                            FileShareProvider.open(ctx, file)?.let { host.toast(it) }
                        })
                        items.add("Share" to {
                            FileShareProvider.share(ctx, file)?.let { host.toast(it) }
                        })
                    } else {
                        items.add("Open folder" to { current = file; filter = ""; render() })
                    }
                    items.add("Rename" to {
                        val input = EditText(ctx).apply { setText(file.name); selectAll() }
                        AlertDialog.Builder(ctx)
                            .setTitle("Rename")
                            .setView(input)
                            .setPositiveButton("Rename") { _, _ ->
                                val name = input.text.toString().trim()
                                if (name.isNotEmpty()) {
                                    val dest = File(file.parentFile, name)
                                    if (file.renameTo(dest)) render()
                                    else host.toast("Rename failed")
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    })
                    items.add("Delete" to {
                        AlertDialog.Builder(ctx)
                            .setTitle("Delete ${file.name}?")
                            .setMessage("This permanently deletes it from storage.")
                            .setPositiveButton("Delete") { _, _ ->
                                val ok = if (file.isDirectory) file.deleteRecursively()
                                         else file.delete()
                                if (ok) render() else host.toast("Delete failed")
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    })
                    host.showContextMenu(items, row)
                    true
                }
                listBox.addView(row)
                listBox.addView(Ui.divider(ctx))
            }
            status.text = "${filtered.size} items · ${current.absolutePath}"
        }

        toolbar.addView(Ui.iconButton(ctx, "back", 36f) {
            val parent = current.parentFile
            if (parent != null && current.absolutePath != storageRoot.absolutePath) {
                current = parent; filter = ""; render()
            } else host.toast("Already at storage root")
        })
        toolbar.addView(Ui.iconButton(ctx, "home", 36f) {
            current = storageRoot; filter = ""; render()
        })
        toolbar.addView(Ui.spacer(ctx, 6f))
        toolbar.addView(pathText, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(Ui.iconButton(ctx, "plus", 36f) {
            if (!hasAccess()) { host.toast("Grant storage access first"); return@iconButton }
            val input = EditText(ctx).apply { hint = "Folder name" }
            AlertDialog.Builder(ctx)
                .setTitle("New folder")
                .setView(input)
                .setPositiveButton("Create") { _, _ ->
                    val name = input.text.toString().trim()
                    if (name.isNotEmpty()) {
                        if (File(current, name).mkdirs()) render()
                        else host.toast("Could not create folder")
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        toolbar.addView(Ui.iconButton(ctx, "refresh", 36f) { render() })
        root.addView(toolbar)

        // Quick roots + search
        val roots = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f), Ui.dp(ctx, 6f))
        }
        val rootDirs = listOf(
            "Internal" to storageRoot,
            "Download" to File(storageRoot, "Download"),
            "Documents" to File(storageRoot, "Documents"),
            "Pictures" to File(storageRoot, "Pictures"),
            "DCIM" to File(storageRoot, "DCIM")
        )
        for ((label, dir) in rootDirs) {
            roots.addView(Ui.button(ctx, label) {
                if (dir.exists() || label == "Internal") {
                    current = dir; filter = ""; render()
                } else host.toast("$label folder does not exist yet")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                    rightMargin = Ui.dp(ctx, 6f)
                }
            })
        }
        val rootsScroll = android.widget.HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(roots)
        }
        root.addView(rootsScroll)

        val search = EditText(ctx).apply {
            hint = "Search in this folder"
            textSize = 13f
            background = Ui.rounded(Color.argb(160, 255, 255, 255), 99f, ctx,
                Color.argb(140, 255, 255, 255))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { filter = s?.toString() ?: ""; render() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val searchWrap = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f), Ui.dp(ctx, 6f))
            addView(search)
        }
        root.addView(searchWrap)
        root.addView(Ui.scroll(ctx, listBox), LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(status)
        render()
        return root
    }

    // ----------------------------------------------------------------- Browser
    @SuppressLint("SetJavaScriptEnabled")
    private fun browser(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx)
        val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(ctx, 3f))
        }
        val web = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            if (Prefs.browserDesktopUa) {
                settings.userAgentString =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/124.0 Safari/537.36"
            }
        }
        val address = EditText(ctx).apply {
            hint = "Search or enter address"
            textSize = 13f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            background = Ui.rounded(Color.argb(170, 255, 255, 255), 99f, ctx,
                Color.argb(140, 255, 255, 255))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
        }
        fun navigate(raw: String) {
            val q = raw.trim()
            if (q.isEmpty()) return
            val url = when {
                q.startsWith("http://") || q.startsWith("https://") -> q
                q.contains(".") && !q.contains(" ") -> "https://$q"
                else -> "https://www.google.com/search?q=" + Uri.encode(q)
            }
            web.loadUrl(url)
        }
        address.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)) {
                navigate(address.text.toString()); true
            } else false
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (url != null && !address.hasFocus()) address.setText(url)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }

        val toolbar = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 8f), Ui.dp(ctx, 8f), Ui.dp(ctx, 8f))
        }
        toolbar.addView(Ui.iconButton(ctx, "back", 36f) {
            if (web.canGoBack()) web.goBack() else host.toast("No previous page")
        })
        toolbar.addView(Ui.iconButton(ctx, "forward", 36f) {
            if (web.canGoForward()) web.goForward() else host.toast("No next page")
        })
        toolbar.addView(Ui.iconButton(ctx, "refresh", 36f) { web.reload() })
        toolbar.addView(Ui.iconButton(ctx, "home", 36f) { web.loadUrl(Prefs.browserHome) })
        toolbar.addView(address, LinearLayout.LayoutParams(0, -2, 1f).apply {
            leftMargin = Ui.dp(ctx, 6f); rightMargin = Ui.dp(ctx, 6f)
        })
        toolbar.addView(Ui.button(ctx, "Go") { navigate(address.text.toString()) })
        root.addView(toolbar)
        root.addView(progress)

        val options = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f), Ui.dp(ctx, 6f))
        }
        val uaSwitch = android.widget.Switch(ctx).apply {
            text = "Desktop site"
            textSize = 12f
            isChecked = Prefs.browserDesktopUa
            setOnCheckedChangeListener { _, checked ->
                Prefs.browserDesktopUa = checked
                web.settings.userAgentString = if (checked)
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/124.0 Safari/537.36"
                else null
                web.reload()
            }
        }
        options.addView(uaSwitch)
        options.addView(Ui.spacer(ctx, 10f))
        options.addView(Ui.button(ctx, "Open in Chrome") {
            val url = web.url ?: Prefs.browserHome
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) { host.toast("No external browser found") }
        })
        options.addView(Ui.spacer(ctx, 8f))
        options.addView(Ui.button(ctx, "Set as home page") {
            web.url?.let { Prefs.browserHome = it; host.toast("Home page saved") }
                ?: host.toast("No page loaded yet")
        })
        root.addView(options)
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        val pending = Prefs.browserPendingQuery
        if (!pending.isNullOrBlank()) {
            Prefs.browserPendingQuery = null
            address.setText(pending)
            navigate(pending)
        } else {
            web.loadUrl(Prefs.browserHome)
        }
        return root
    }

    // ------------------------------------------------------------------- Notes
    private fun notes(host: Host): View {
        val ctx = host.ctx
        val dir = File(ctx.filesDir, "notes").apply { mkdirs() }
        val root = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 14f))
        }
        val header = Ui.hbox(ctx)
        header.addView(Ui.text(ctx, "Notes", 18f, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)
        root.addView(Ui.spacer(ctx, hDp = 10f))

        val listBox = Ui.vbox(ctx)
        val editorBox = Ui.vbox(ctx).apply { visibility = View.GONE }
        val titleInput = EditText(ctx).apply { hint = "Title"; textSize = 15f }
        val bodyInput = EditText(ctx).apply {
            hint = "Write your note"
            textSize = 13.5f
            gravity = Gravity.TOP
            minLines = 8
        }
        var editingFile: File? = null

        fun renderList() {
            editorBox.visibility = View.GONE
            listBox.visibility = View.VISIBLE
            listBox.removeAllViews()
            val files = dir.listFiles { f -> f.extension == "txt" }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
            if (files.isEmpty()) {
                listBox.addView(Ui.text(ctx, "No notes yet. Tap New note.", 12.5f,
                    color = Ui.INK_SOFT))
            }
            for (file in files) {
                val content = try { file.readText() } catch (_: Exception) { "" }
                val lines = content.lines()
                val title = lines.firstOrNull()?.ifEmpty { "Untitled" } ?: "Untitled"
                val preview = lines.drop(1).joinToString(" ").take(90)
                val card = Ui.card(ctx, 10f).apply {
                    isClickable = true; isFocusable = true
                    setOnClickListener {
                        editingFile = file
                        titleInput.setText(title)
                        bodyInput.setText(lines.drop(1).joinToString("\n"))
                        listBox.visibility = View.GONE
                        editorBox.visibility = View.VISIBLE
                    }
                    setOnLongClickListener {
                        host.showContextMenu(listOf(
                            "Open" to {
                                editingFile = file
                                titleInput.setText(title)
                                bodyInput.setText(lines.drop(1).joinToString("\n"))
                                listBox.visibility = View.GONE
                                editorBox.visibility = View.VISIBLE
                            },
                            "Delete" to {
                                AlertDialog.Builder(ctx)
                                    .setTitle("Delete note?")
                                    .setMessage(title)
                                    .setPositiveButton("Delete") { _, _ ->
                                        if (file.delete()) renderList()
                                        else host.toast("Delete failed")
                                    }
                                    .setNegativeButton("Cancel", null)
                                    .show()
                            }
                        ), this)
                        true
                    }
                }
                card.addView(Ui.text(ctx, title, 14f, bold = true))
                if (preview.isNotEmpty()) {
                    card.addView(Ui.text(ctx, preview, 12f, color = Ui.INK_SOFT))
                }
                card.addView(Ui.text(ctx,
                    SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH)
                        .format(Date(file.lastModified())),
                    11f, color = Ui.INK_SOFT))
                listBox.addView(card, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 8f) })
            }
        }

        header.addView(Ui.button(ctx, "New note", primary = true) {
            editingFile = null
            titleInput.setText("")
            bodyInput.setText("")
            listBox.visibility = View.GONE
            editorBox.visibility = View.VISIBLE
            titleInput.requestFocus()
        })

        editorBox.addView(titleInput)
        editorBox.addView(Ui.spacer(ctx, hDp = 8f))
        editorBox.addView(bodyInput, LinearLayout.LayoutParams(-1, 0, 1f))
        editorBox.addView(Ui.spacer(ctx, hDp = 10f))
        val editorActions = Ui.hbox(ctx)
        editorActions.addView(Ui.button(ctx, "Save", primary = true) {
            val title = titleInput.text.toString().trim().ifEmpty { "Untitled" }
            val body = bodyInput.text.toString()
            val file = editingFile ?: File(dir, "note_${System.currentTimeMillis()}.txt")
            try {
                file.writeText(title + "\n" + body)
                editingFile = file
                host.toast("Note saved")
                renderList()
            } catch (e: Exception) {
                host.toast("Save failed: ${e.message ?: e.javaClass.simpleName}")
            }
        })
        editorActions.addView(Ui.spacer(ctx, 8f))
        editorActions.addView(Ui.button(ctx, "Back to list") { renderList() })
        editorActions.addView(Ui.spacer(ctx, 8f))
        editorActions.addView(Ui.button(ctx, "Delete") {
            val file = editingFile
            if (file == null) { renderList(); return@button }
            AlertDialog.Builder(ctx)
                .setTitle("Delete note?")
                .setPositiveButton("Delete") { _, _ ->
                    if (file.delete()) renderList() else host.toast("Delete failed")
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        editorBox.addView(editorActions)

        root.addView(Ui.scroll(ctx, listBox), LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(editorBox, LinearLayout.LayoutParams(-1, 0, 1f))
        renderList()
        return root
    }

    // -------------------------------------------------------------- Calculator
    private fun calculator(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        }
        val display = Ui.text(ctx, "0", 34f, bold = true, gravity = Gravity.END).apply {
            maxLines = 2
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 10f), Ui.dp(ctx, 8f), Ui.dp(ctx, 4f))
        }
        val history = Ui.text(ctx, "", 13f, color = Ui.INK_SOFT, gravity = Gravity.END)
        root.addView(history)
        root.addView(display)
        root.addView(Ui.spacer(ctx, hDp = 12f))

        var expr = ""
        fun render() { display.text = if (expr.isEmpty()) "0" else expr }
        fun press(key: String) {
            when (key) {
                "C" -> { expr = ""; history.text = "" }
                "⌫" -> expr = expr.dropLast(1)
                "=" -> {
                    try {
                        val value = CalcEval.evaluate(expr)
                        history.text = "$expr ="
                        expr = CalcEval.format(value)
                    } catch (e: Exception) {
                        history.text = expr
                        expr = ""
                        display.text = "Error"
                        return
                    }
                }
                "%" -> {
                    try {
                        val value = CalcEval.evaluate(expr) / 100.0
                        expr = CalcEval.format(value)
                    } catch (_: Exception) { display.text = "Error"; expr = ""; return }
                }
                "+/-" -> {
                    expr = if (expr.startsWith("-")) expr.drop(1) else "-$expr"
                }
                else -> expr += key
            }
            render()
        }

        val keys = listOf(
            listOf("%", "C", "⌫", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("+/-", "0", ".", "=")
        )
        for (rowKeys in keys) {
            val row = Ui.hbox(ctx)
            for (key in rowKeys) {
                val isOp = key in listOf("÷", "×", "-", "+", "=", "%", "C", "⌫")
                val btn = Ui.button(ctx, key, primary = key == "=") { press(key) }.apply {
                    textSize = 17f
                    if (isOp && key != "=") setTextColor(Ui.ACCENT)
                    layoutParams = LinearLayout.LayoutParams(0, Ui.dp(ctx, 56f), 1f).apply {
                        rightMargin = Ui.dp(ctx, 6f); bottomMargin = Ui.dp(ctx, 6f)
                    }
                }
                row.addView(btn)
            }
            root.addView(row)
        }
        render()
        return Ui.scroll(ctx, root)
    }

    object CalcEval {
        fun format(v: Double): String {
            if (v.isNaN() || v.isInfinite()) throw IllegalArgumentException("bad value")
            return if (v == v.toLong().toDouble() && kotlin.math.abs(v) < 1e15) {
                v.toLong().toString()
            } else {
                String.format(Locale.ENGLISH, "%.10f", v).trimEnd('0').trimEnd('.')
            }
        }

        fun evaluate(raw: String): Double {
            val s = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
            if (s.isEmpty()) throw IllegalArgumentException("empty")
            val parser = Parser(s)
            val value = parser.parseExpr()
            if (!parser.atEnd()) throw IllegalArgumentException("trailing input")
            return value
        }

        private class Parser(private val s: String) {
            private var pos = 0
            fun atEnd(): Boolean = pos >= s.length
            private fun peek(): Char? = s.getOrNull(pos)

            fun parseExpr(): Double {
                var value = parseTerm()
                while (true) {
                    when (peek()) {
                        '+' -> { pos++; value += parseTerm() }
                        '-' -> { pos++; value -= parseTerm() }
                        else -> return value
                    }
                }
            }

            private fun parseTerm(): Double {
                var value = parseFactor()
                while (true) {
                    when (peek()) {
                        '*' -> { pos++; value *= parseFactor() }
                        '/' -> {
                            pos++
                            val divisor = parseFactor()
                            if (divisor == 0.0) throw IllegalArgumentException("divide by zero")
                            value /= divisor
                        }
                        else -> return value
                    }
                }
            }

            private fun parseFactor(): Double {
                return when (val c = peek()) {
                    '-' -> { pos++; -parseFactor() }
                    '+' -> { pos++; parseFactor() }
                    '(' -> {
                        pos++
                        val value = parseExpr()
                        if (peek() != ')') throw IllegalArgumentException("missing )")
                        pos++
                        value
                    }
                    null -> throw IllegalArgumentException("unexpected end")
                    else -> {
                        if (!c.isDigit() && c != '.') throw IllegalArgumentException("bad char $c")
                        val start = pos
                        var dots = 0
                        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                            if (s[pos] == '.') dots++
                            pos++
                        }
                        if (dots > 1) throw IllegalArgumentException("bad number")
                        s.substring(start, pos).toDouble()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------- Clock
    private fun clock(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        }
        val analog = AnalogClockView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 210f), Ui.dp(ctx, 210f))
        }
        root.addView(analog)
        root.addView(Ui.spacer(ctx, hDp = 12f))
        val digital = Ui.text(ctx, "", 30f, bold = true, gravity = Gravity.CENTER)
        val dateLine = Ui.text(ctx, "", 13f, color = Ui.INK_SOFT, gravity = Gravity.CENTER)
        root.addView(digital)
        root.addView(dateLine)
        root.addView(Ui.spacer(ctx, hDp = 18f))

        // Stopwatch
        val swCard = Ui.card(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        swCard.addView(Ui.text(ctx, "Stopwatch", 14f, bold = true))
        val swText = Ui.text(ctx, "00:00.0", 26f, bold = true, gravity = Gravity.CENTER)
        swCard.addView(swText)
        var swStart = 0L
        var swElapsed = 0L
        var swRunning = false
        val handler = Handler(Looper.getMainLooper())
        lateinit var swTick: Runnable
        swTick = Runnable {
            if (swRunning) {
                val total = swElapsed + (System.currentTimeMillis() - swStart)
                swText.text = formatStopwatch(total)
                handler.postDelayed(swTick, 90)
            }
        }
        val swRow = Ui.hbox(ctx).apply { gravity = Gravity.CENTER }
        lateinit var swToggle: android.widget.Button
        swToggle = Ui.button(ctx, "Start", primary = true) {
            if (swRunning) {
                swElapsed += System.currentTimeMillis() - swStart
                swRunning = false
                swToggle.text = "Resume"
            } else {
                swStart = System.currentTimeMillis()
                swRunning = true
                swToggle.text = "Pause"
                handler.post(swTick)
            }
        }
        swRow.addView(swToggle)
        swRow.addView(Ui.spacer(ctx, 8f))
        swRow.addView(Ui.button(ctx, "Reset") {
            swRunning = false; swElapsed = 0; swText.text = "00:00.0"; swToggle.text = "Start"
        })
        swCard.addView(Ui.spacer(ctx, hDp = 8f))
        swCard.addView(swRow)
        root.addView(swCard)
        root.addView(Ui.spacer(ctx, hDp = 12f))

        val actions = Ui.hbox(ctx).apply { gravity = Gravity.CENTER }
        actions.addView(Ui.button(ctx, "Open Alarms") {
            try {
                ctx.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) { host.toast("No alarm app found") }
        })
        actions.addView(Ui.spacer(ctx, 8f))
        actions.addView(Ui.button(ctx, "Date & time settings") {
            QuickSettings.openSettings(ctx, Settings.ACTION_DATE_SETTINGS, host)
        })
        root.addView(actions)

        val timeFmt = SimpleDateFormat("h:mm:ss a", Locale.ENGLISH)
        val dateFmt = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH)
        val tick = object : Runnable {
            override fun run() {
                val now = Date()
                digital.text = timeFmt.format(now)
                dateLine.text = dateFmt.format(now)
                analog.invalidate()
                if (root.isAttachedToWindow) handler.postDelayed(this, 500)
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { handler.post(tick) }
            override fun onViewDetachedFromWindow(v: View) {
                handler.removeCallbacks(tick)
                swRunning = false
            }
        })
        return Ui.scroll(ctx, root)
    }

    private fun formatStopwatch(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        val tenth = (ms % 1000) / 100
        return String.format(Locale.ENGLISH, "%02d:%02d.%d", min, sec, tenth)
    }

    class AnalogClockView(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f
            val r = minOf(cx, cy) - Ui.dp(context, 6f)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(170, 255, 255, 255)
            canvas.drawCircle(cx, cy, r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = Ui.dp(context, 2f).toFloat()
            paint.color = Color.argb(200, 255, 255, 255)
            canvas.drawCircle(cx, cy, r, paint)
            // Hour ticks
            paint.color = Ui.INK
            for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0 - 90)
                val x1 = cx + (r * 0.86f * Math.cos(a)).toFloat()
                val y1 = cy + (r * 0.86f * Math.sin(a)).toFloat()
                val x2 = cx + (r * 0.94f * Math.cos(a)).toFloat()
                val y2 = cy + (r * 0.94f * Math.sin(a)).toFloat()
                paint.strokeWidth = Ui.dp(context, if (i % 3 == 0) 3f else 1.6f).toFloat()
                canvas.drawLine(x1, y1, x2, y2, paint)
            }
            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f
            val minute = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
            val second = cal.get(Calendar.SECOND)
            fun hand(angleDeg: Double, len: Float, widthDp: Float, color: Int) {
                val a = Math.toRadians(angleDeg - 90)
                paint.color = color
                paint.strokeWidth = Ui.dp(context, widthDp).toFloat()
                paint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(cx, cy,
                    cx + (r * len * Math.cos(a)).toFloat(),
                    cy + (r * len * Math.sin(a)).toFloat(), paint)
            }
            hand(hour * 30.0, 0.52f, 5f, Ui.INK)
            hand(minute * 6.0, 0.76f, 3.4f, Ui.INK)
            hand(second * 6.0, 0.84f, 1.6f, Ui.ACCENT)
            paint.style = Paint.Style.FILL
            paint.color = Ui.ACCENT
            canvas.drawCircle(cx, cy, Ui.dp(context, 4f).toFloat(), paint)
        }
    }
}
