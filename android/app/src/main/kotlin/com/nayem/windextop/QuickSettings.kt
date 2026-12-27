package com.nayem.windextop

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar

/**
 * Quick Settings panel. Every tile/slider performs a real action:
 * flashlight, volume, brightness, rotation lock, or the exact system
 * panel/settings screen where Android reserves the toggle for the system.
 */
object QuickSettings {

    private var torchOn = false
    private var torchCameraId: String? = null

    fun build(host: Host): View {
        val ctx = host.ctx
        val root = Ui.vbox(ctx).apply {
            Glass.apply(this, 18f, tintBoost = 0.12f)
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        }

        val header = Ui.hbox(ctx)
        header.addView(Ui.text(ctx, "Quick settings", 15f, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        val battery = SystemInfo.batteryPercent(ctx)
        header.addView(Ui.text(ctx,
            if (battery >= 0) "Battery $battery%${if (SystemInfo.isCharging(ctx)) " charging" else ""}"
            else "Battery unknown",
            12f, color = Ui.INK_SOFT))
        root.addView(header)
        root.addView(Ui.spacer(ctx, hDp = 12f))

        // Tile grid 3 per row
        val tiles = ArrayList<View>()
        fun tile(icon: String, label: String, active: () -> Boolean, action: () -> Unit): View {
            val box = Ui.vbox(ctx).apply {
                gravity = Gravity.CENTER
                setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f))
                isClickable = true; isFocusable = true
                setOnClickListener { action() }
            }
            val img = ImageView(ctx).apply {
                setImageDrawable(Icons.drawable(ctx, icon, Ui.INK))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
            }
            box.addView(img)
            box.addView(Ui.spacer(ctx, hDp = 5f))
            box.addView(Ui.text(ctx, label, 11f, gravity = Gravity.CENTER))
            fun paint() {
                box.background = Ui.rounded(
                    if (active()) android.graphics.Color.argb(200, 186, 225, 255)
                    else android.graphics.Color.argb(110, 255, 255, 255),
                    12f, ctx, android.graphics.Color.argb(150, 255, 255, 255))
            }
            paint()
            box.setOnClickListener { action(); box.postDelayed({ paint() }, 350) }
            return box
        }

        tiles.add(tile("wifi", "Wi-Fi", { SystemInfo.isWifiConnected(ctx) }) {
            openPanel(ctx, Settings.Panel.ACTION_WIFI, host)
        })
        tiles.add(tile("bluetooth", "Bluetooth", { bluetoothOn(ctx) }) {
            toggleBluetooth(host)
        })
        tiles.add(tile("flashlight", "Flashlight", { torchOn }) {
            toggleTorch(host)
        })
        tiles.add(tile("airplane", "Airplane mode", { airplaneOn(ctx) }) {
            openSettings(ctx, Settings.ACTION_AIRPLANE_MODE_SETTINGS, host)
        })
        tiles.add(tile("data", "Mobile data", { SystemInfo.networkType(ctx) == "Mobile data" }) {
            openSettings(ctx, Settings.ACTION_DATA_ROAMING_SETTINGS, host)
        })
        tiles.add(tile("rotate", "Rotation lock", { rotationLocked(ctx) }) {
            toggleRotation(host)
        })
        tiles.add(tile("location", "Location", { locationOn(ctx) }) {
            openSettings(ctx, Settings.ACTION_LOCATION_SOURCE_SETTINGS, host)
        })
        tiles.add(tile("moon", "Battery saver", { false }) {
            openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS, host)
        })
        tiles.add(tile("cast", "Cast", { false }) {
            openSettings(ctx, Settings.ACTION_CAST_SETTINGS, host)
        })

        var row: LinearLayout? = null
        tiles.forEachIndexed { index, view ->
            if (index % 3 == 0) {
                row = Ui.hbox(ctx)
                root.addView(row, Ui.lp(-1, -2).apply { bottomMargin = Ui.dp(ctx, 8f) })
            }
            row!!.addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (index % 3 != 0) leftMargin = Ui.dp(ctx, 8f)
            })
        }

        root.addView(Ui.spacer(ctx, hDp = 4f))

        // Brightness
        root.addView(sliderRow(host, "brightness", "Brightness",
            current = { brightnessPercent(ctx) },
            onChange = { percent -> setBrightness(host, percent) }))
        // Volume sliders
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        root.addView(sliderRow(host, "volume", "Media volume",
            current = { volumePercent(audio, AudioManager.STREAM_MUSIC) },
            onChange = { p -> setVolume(audio, AudioManager.STREAM_MUSIC, p) }))
        root.addView(sliderRow(host, "volume", "Ring volume",
            current = { volumePercent(audio, AudioManager.STREAM_RING) },
            onChange = { p -> setVolume(audio, AudioManager.STREAM_RING, p) }))
        root.addView(sliderRow(host, "volume", "Alarm volume",
            current = { volumePercent(audio, AudioManager.STREAM_ALARM) },
            onChange = { p -> setVolume(audio, AudioManager.STREAM_ALARM, p) }))

        root.addView(Ui.spacer(ctx, hDp = 8f))
        val footer = Ui.hbox(ctx)
        footer.addView(Ui.button(ctx, "All settings") {
            host.closePanels(); host.openInternal("settings")
        })
        footer.addView(Ui.spacer(ctx, 8f))
        footer.addView(Ui.button(ctx, "Android settings") {
            openSettings(ctx, Settings.ACTION_SETTINGS, host)
        })
        root.addView(footer)
        return root
    }

    private fun sliderRow(host: Host, icon: String, label: String,
                          current: () -> Int, onChange: (Int) -> Unit): View {
        val ctx = host.ctx
        val row = Ui.hbox(ctx).apply {
            setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f))
        }
        val img = ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, icon, Ui.INK))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 22f), Ui.dp(ctx, 22f))
        }
        row.addView(img)
        row.addView(Ui.spacer(ctx, 8f))
        row.addView(Ui.text(ctx, label, 12f), LinearLayout.LayoutParams(Ui.dp(ctx, 104f), -2))
        val seek = SeekBar(ctx).apply {
            max = 100
            progress = current().coerceIn(0, 100)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) onChange(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        row.addView(seek)
        return row
    }

    // --- Real actions -------------------------------------------------------

    private fun openPanel(ctx: Context, action: String, host: Host) {
        try {
            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            openSettings(ctx, Settings.ACTION_WIFI_SETTINGS, host)
        }
    }

    fun openSettings(ctx: Context, action: String, host: Host? = null) {
        try {
            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            host?.toast("Settings screen unavailable: ${e.message ?: action}")
            try {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }

    private fun bluetoothOn(ctx: Context): Boolean = try {
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bm.adapter?.isEnabled == true
    } catch (_: Exception) { false }

    private fun toggleBluetooth(host: Host) {
        val ctx = host.ctx
        if (ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED) {
            host.requestPermission(android.Manifest.permission.BLUETOOTH_CONNECT) { granted ->
                if (granted) toggleBluetooth(host)
                else host.toast("Bluetooth permission denied")
            }
            return
        }
        try {
            val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = bm.adapter
            if (adapter == null) { host.toast("No Bluetooth adapter"); return }
            if (!adapter.isEnabled) {
                // Android 13+: system consent dialog is the real route.
                ctx.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                // Apps cannot disable Bluetooth since Android 13; open the panel.
                openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS, host)
                host.toast("Turn Bluetooth off in system settings")
            }
        } catch (e: Exception) {
            host.toast("Bluetooth failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun toggleTorch(host: Host) {
        val ctx = host.ctx
        if (ctx.checkSelfPermission(android.Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            host.requestPermission(android.Manifest.permission.CAMERA) { granted ->
                if (granted) toggleTorch(host) else host.toast("Camera permission denied")
            }
            return
        }
        try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            if (torchCameraId == null) {
                torchCameraId = cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }
            val id = torchCameraId ?: run { host.toast("No flashlight on this device"); return }
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        } catch (e: Exception) {
            torchOn = false
            host.toast("Flashlight failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun airplaneOn(ctx: Context): Boolean = try {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    } catch (_: Exception) { false }

    private fun locationOn(ctx: Context): Boolean = try {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        lm.isLocationEnabled
    } catch (_: Exception) { false }

    private fun rotationLocked(ctx: Context): Boolean = try {
        Settings.System.getInt(ctx.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION, 1) == 0
    } catch (_: Exception) { false }

    private fun toggleRotation(host: Host) {
        val ctx = host.ctx
        if (!Settings.System.canWrite(ctx)) {
            requestWriteSettings(host) { toggleRotation(host) }
            return
        }
        try {
            val locked = rotationLocked(ctx)
            Settings.System.putInt(ctx.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION, if (locked) 1 else 0)
            host.toast(if (locked) "Auto-rotate on" else "Rotation locked")
        } catch (e: Exception) {
            host.toast("Rotation failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun requestWriteSettings(host: Host, retry: () -> Unit) {
        val ctx = host.ctx
        host.toast("Allow WinDextop to modify system settings, then try again")
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            openSettings(ctx, Settings.ACTION_SETTINGS, host)
        }
    }

    private fun brightnessPercent(ctx: Context): Int = try {
        val v = Settings.System.getInt(ctx.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS, 128)
        (v * 100 / 255).coerceIn(0, 100)
    } catch (_: Exception) { 50 }

    private fun setBrightness(host: Host, percent: Int) {
        val ctx = host.ctx
        if (!Settings.System.canWrite(ctx)) {
            requestWriteSettings(host) {}
            return
        }
        try {
            Settings.System.putInt(ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(ctx.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                (percent * 255 / 100).coerceIn(1, 255))
        } catch (e: Exception) {
            host.toast("Brightness failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun volumePercent(audio: AudioManager, stream: Int): Int {
        val max = audio.getStreamMaxVolume(stream)
        if (max <= 0) return 0
        return audio.getStreamVolume(stream) * 100 / max
    }

    private fun setVolume(audio: AudioManager, stream: Int, percent: Int) {
        val max = audio.getStreamMaxVolume(stream)
        audio.setStreamVolume(stream, (percent * max / 100).coerceIn(0, max), 0)
    }
}
