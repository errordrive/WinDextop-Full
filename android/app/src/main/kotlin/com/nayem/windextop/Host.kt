package com.nayem.windextop

import android.app.Activity
import android.content.Context
import android.view.View

/** Contract between the desktop shell and panel/app builders. */
interface Host {
    val ctx: Context
    val activity: Activity

    /** Open (or focus) an internal window app: explorer/browser/notes/calculator/clock/settings/diagnostics. */
    fun openInternal(id: String)

    /** Launch an external installed app, with error toast on failure. */
    fun launchApp(entry: Apps.Entry)

    /** Open Browser window running a web search for [query]. */
    fun openBrowserSearch(query: String)

    /** Show one shell panel: start/search/taskview/widgets/quick/calendar/context, or null to close all. */
    fun showPanel(name: String?, anchor: View? = null)
    fun closePanels()
    fun togglePanel(name: String, anchor: View? = null)

    fun refreshDesktopIcons()
    fun refreshTaskbar()
    fun refreshWallpaper()

    fun pickWallpaper()
    fun resetWallpaper()

    /** Runtime permission request with callback (true = granted). */
    fun requestPermission(permission: String, callback: (Boolean) -> Unit)

    fun toast(message: String)

    /** Running internal windows for Task View / taskbar. */
    fun runningWindows(): List<WinManager.WinInfo>
    fun focusWindow(id: String)
    fun closeWindow(id: String)
    fun minimizeAllWindows()

    /** Long-press / right-click context menu at a screen position. */
    fun showContextMenu(items: List<Pair<String, () -> Unit>>, anchor: View)

    /** Snap-layout chooser for a window (from maximize long-press). */
    fun showSnapMenu(windowId: String, anchor: View)
    fun snapWindow(windowId: String, zone: String)
}
