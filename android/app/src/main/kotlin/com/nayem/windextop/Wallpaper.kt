package com.nayem.windextop

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Wallpaper source of truth.
 * Default = the phone's currently set wallpaper. Custom = user-picked image.
 * The blurred copy is cached and shared by every Liquid Glass surface.
 */
object WallpaperStore {
    private var full: Bitmap? = null
    private var blurred: Bitmap? = null
    private var loadedMode: String? = null
    /** True when we could read the actual wallpaper bitmap (glass blur is real). */
    var bitmapReadable: Boolean = false
        private set
    var lastError: String? = null
        private set

    fun customFile(ctx: Context): File = File(ctx.filesDir, "wallpaper_custom.jpg")

    /** Full-resolution wallpaper bitmap, or null if Android blocks reading it. */
    fun bitmap(ctx: Context): Bitmap? {
        val mode = Prefs.wallpaperMode
        if (full != null && loadedMode == mode) return full
        reload(ctx)
        return full
    }

    fun blurredBitmap(ctx: Context): Bitmap? {
        bitmap(ctx)
        return blurred
    }

    fun reload(ctx: Context) {
        val mode = Prefs.wallpaperMode
        loadedMode = mode
        full = null; blurred = null; bitmapReadable = false; lastError = null
        try {
            full = if (mode == "custom" && customFile(ctx).exists()) {
                BitmapFactory.decodeFile(customFile(ctx).absolutePath)
            } else {
                readPhoneWallpaper(ctx)
            }
        } catch (e: Exception) {
            lastError = e.javaClass.simpleName + ": " + (e.message ?: "unknown")
            full = null
        }
        if (full != null) {
            bitmapReadable = true
            blurred = makeBlurred(full!!)
        }
        Glass.refreshAll()
    }

    private fun readPhoneWallpaper(ctx: Context): Bitmap? {
        val wm = WallpaperManager.getInstance(ctx)
        // 1) Direct wallpaper file (works on most Samsung One UI builds).
        try {
            val pfd = wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
            if (pfd != null) {
                pfd.use { fd ->
                    val bmp = BitmapFactory.decodeFileDescriptor(fd.fileDescriptor)
                    if (bmp != null) return bmp
                }
            }
        } catch (e: Exception) {
            lastError = "getWallpaperFile: " + (e.message ?: e.javaClass.simpleName)
        }
        // 2) Drawable route.
        try {
            val d = wm.drawable
            if (d is BitmapDrawable && d.bitmap != null) return d.bitmap
            if (d != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                val bmp = Bitmap.createBitmap(
                    d.intrinsicWidth.coerceAtMost(1440),
                    d.intrinsicHeight.coerceAtMost(3200),
                    Bitmap.Config.ARGB_8888
                )
                val canvas = Canvas(bmp)
                d.setBounds(0, 0, bmp.width, bmp.height)
                d.draw(canvas)
                return bmp
            }
        } catch (e: Exception) {
            lastError = "drawable: " + (e.message ?: e.javaClass.simpleName)
        }
        return null
    }

    /** Save a picked image as the desktop wallpaper. Returns error text or null. */
    fun saveCustom(ctx: Context, uri: Uri): String? {
        return try {
            val input = ctx.contentResolver.openInputStream(uri)
                ?: return "Could not open the selected image."
            val bmp = BitmapFactory.decodeStream(input)
            input.close()
            if (bmp == null) return "Selected file is not a readable image."
            // Cap size for M53 memory: max 1600px wide.
            val scaled = if (bmp.width > 1600) {
                val h = (bmp.height * 1600f / bmp.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bmp, 1600, h, true)
            } else bmp
            FileOutputStream(customFile(ctx)).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            Prefs.wallpaperMode = "custom"
            reload(ctx)
            null
        } catch (e: Exception) {
            "Save failed: " + (e.message ?: e.javaClass.simpleName)
        }
    }

    fun resetToPhone(ctx: Context) {
        try { customFile(ctx).delete() } catch (_: Exception) {}
        Prefs.wallpaperMode = "phone"
        reload(ctx)
    }

    /** Downscale hard, then 3-pass box blur. Cached; glass surfaces share it. */
    private fun makeBlurred(src: Bitmap): Bitmap {
        val targetW = 110
        val targetH = (src.height * targetW / src.width.coerceAtLeast(1)).coerceIn(40, 260)
        var bmp = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        if (bmp.config != Bitmap.Config.ARGB_8888) {
            bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)
        }
        repeat(3) { bmp = boxBlur(bmp, 5) }
        return bmp
    }

    private fun boxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        // Horizontal pass
        for (y in 0 until h) {
            var r = 0; var g = 0; var b = 0; var count = 0
            for (x in -radius..radius) {
                val px = pixels[y * w + x.coerceIn(0, w - 1)]
                r += (px shr 16) and 0xFF; g += (px shr 8) and 0xFF; b += px and 0xFF; count++
            }
            for (x in 0 until w) {
                tmp[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                val outPx = pixels[y * w + (x - radius).coerceIn(0, w - 1)]
                val inPx = pixels[y * w + (x + radius + 1).coerceIn(0, w - 1)]
                r += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                g += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                b += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
        val out = IntArray(w * h)
        // Vertical pass
        for (x in 0 until w) {
            var r = 0; var g = 0; var b = 0; var count = 0
            for (y in -radius..radius) {
                val px = tmp[y.coerceIn(0, h - 1) * w + x]
                r += (px shr 16) and 0xFF; g += (px shr 8) and 0xFF; b += px and 0xFF; count++
            }
            for (y in 0 until h) {
                out[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                val outPx = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val inPx = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                r += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                g += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                b += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }
}
