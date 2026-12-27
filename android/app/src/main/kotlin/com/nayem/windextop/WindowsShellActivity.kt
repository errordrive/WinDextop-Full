package com.nayem.windextop

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.Toast

/**
 * WinDextop entry point. Also a HOME launcher activity, so it can be the
 * phone's default home screen. Landscape and portrait both work; insets
 * keep the shell clear of the M53 punch-hole camera and gesture bar.
 */
class WindowsShellActivity : Activity() {

    private lateinit var desktop: Desktop
    private val permissionCallbacks = HashMap<Int, (Boolean) -> Unit>()
    private var nextRequestCode = 100

    companion object {
        private const val REQ_WALLPAPER = 501
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // On a secondary/desktop display, route to the Dextop engine's own
        // launcher trampoline (it opens DesktopActivity there); the Windows
        // shell is the phone-display home UI only.
        val displayId = display?.displayId ?: android.view.Display.DEFAULT_DISPLAY
        if (displayId != android.view.Display.DEFAULT_DISPLAY) {
            try {
                startActivity(Intent().apply {
                    component = android.content.ComponentName(
                        packageName, "moe.n4tsu.dextop.DextopLauncherActivity")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (e: Exception) { /* fall through to shell */ }
            finish()
            return
        }
        Prefs.init(this)

        // Clean up a previous virtual-display session before anything else.
        Diagnostics.cleanupOnLaunch(this)?.let {
            Toast.makeText(this, it, Toast.LENGTH_LONG).show()
        }

        desktop = Desktop(
            activity = this,
            pickWallpaperAction = { pickWallpaper() },
            requestPermissionAction = { permission, callback ->
                requestRuntimePermission(permission, callback)
            }
        )
        setContentView(desktop.root)

        // Punch-hole / status / gesture-bar safe padding.
        desktop.root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
                    or WindowInsets.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        // Edge-to-edge so the wallpaper and glass fill the screen.
        window.setDecorFitsSystemWindows(false)
    }

    override fun onResume() {
        super.onResume()
        if (::desktop.isInitialized) desktop.onResume()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::desktop.isInitialized && desktop.onBack()) return
        // As a home screen, Back does nothing on the desktop itself.
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (::desktop.isInitialized) desktop.closePanels()
    }

    private fun pickWallpaper() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_WALLPAPER)
        } catch (e: Exception) {
            Toast.makeText(this, "Image picker unavailable", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestRuntimePermission(permission: String, callback: (Boolean) -> Unit) {
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            callback(true)
            return
        }
        val code = nextRequestCode++
        permissionCallbacks[code] = callback
        requestPermissions(arrayOf(permission), code)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        permissionCallbacks.remove(requestCode)?.invoke(granted)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_WALLPAPER && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri == null) {
                Toast.makeText(this, "No image selected", Toast.LENGTH_LONG).show()
                return
            }
            val error = WallpaperStore.saveCustom(this, uri)
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            } else {
                desktop.refreshWallpaper()
                Toast.makeText(this, "Desktop background updated", Toast.LENGTH_LONG).show()
            }
        }
    }
}
