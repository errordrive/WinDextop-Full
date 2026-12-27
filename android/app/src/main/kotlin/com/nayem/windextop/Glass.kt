package com.nayem.windextop

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import java.util.Collections
import java.util.WeakHashMap

/**
 * Real Liquid Glass material.
 *
 * Each glass surface draws the wallpaper-derived blurred bitmap, aligned to
 * where the view actually sits on screen (so the glass refracts the part of
 * the wallpaper behind it), plus a white tint, a bright top edge highlight,
 * an inner reflection band, and a soft elevation shadow. This is NOT a flat
 * translucent rectangle: change the wallpaper and every panel changes with it.
 */
object Glass {
    private val registry: MutableMap<View, GlassDrawable> =
        Collections.synchronizedMap(WeakHashMap())

    /**
     * Apply glass to [view]. [tintBoost] adds extra white tint (0..0.5) for
     * surfaces that need stronger readability (cards, menus).
     */
    fun apply(view: View, radiusDp: Float, tintBoost: Float = 0f) {
        val drawable = GlassDrawable(view.context, radiusDp, tintBoost)
        registry[view] = drawable
        view.background = drawable
        view.clipToOutline = true
        val radiusPx = Ui.dp(view.context, radiusDp).toFloat()
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, radiusPx)
            }
        }
        view.elevation = Ui.dp(view.context, 10f).toFloat()
        // Keep the blur aligned with the wallpaper behind the view.
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val loc = IntArray(2)
            v.getLocationInWindow(loc)
            drawable.offsetX = loc[0]
            drawable.offsetY = loc[1]
            drawable.invalidateSelf()
        }
        view.post {
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            drawable.offsetX = loc[0]
            drawable.offsetY = loc[1]
            drawable.invalidateSelf()
        }
    }

    /** Call after wallpaper / tint changes so every surface redraws. */
    fun refreshAll() {
        synchronized(registry) {
            for ((view, drawable) in registry) {
                drawable.invalidateSelf()
                view.invalidate()
            }
        }
    }

    class GlassDrawable(
        private val ctx: Context,
        radiusDp: Float,
        private val tintBoost: Float
    ) : Drawable() {
        var offsetX: Int = 0
        var offsetY: Int = 0
        private val radiusPx = Ui.dp(ctx, radiusDp).toFloat()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val path = Path()
        private var alphaValue = 255

        override fun draw(canvas: Canvas) {
            val b: Rect = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val rect = RectF(b)
            path.reset()
            path.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)

            canvas.save()
            canvas.clipPath(path)

            // 1) Wallpaper-derived blurred bitmap, screen-aligned.
            val blurred = WallpaperStore.blurredBitmap(ctx)
            val metrics = ctx.resources.displayMetrics
            val screenW = metrics.widthPixels.toFloat()
            val screenH = metrics.heightPixels.toFloat()
            if (blurred != null) {
                // Cover-fit the blurred bitmap to the full screen, then shift
                // by this view's screen position.
                val scale = maxOf(screenW / blurred.width, screenH / blurred.height)
                val dw = blurred.width * scale
                val dh = blurred.height * scale
                val dx = (screenW - dw) / 2f - offsetX
                val dy = (screenH - dh) / 2f - offsetY
                paint.alpha = alphaValue
                paint.color = Color.WHITE
                canvas.drawBitmap(blurred, null, RectF(dx, dy, dx + dw, dy + dh), paint)
            } else {
                // Wallpaper bitmap unreadable: system wallpaper shows through
                // the translucent window; use a stronger frost tint here.
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(190, 238, 244, 252)
                canvas.drawRect(rect, paint)
            }

            // 2) White glass tint (user-adjustable + per-surface boost).
            val tint = ((Prefs.glassTint / 100f) + tintBoost).coerceIn(0.08f, 0.92f)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((tint * 255).toInt(), 255, 255, 255)
            canvas.drawRect(rect, paint)

            // 3) Inner reflection: brighter band across the top third.
            paint.color = Color.argb(46, 255, 255, 255)
            canvas.drawRect(RectF(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.34f), paint)

            // 4) Bottom shade for depth (very subtle, not a glow blob).
            paint.color = Color.argb(18, 10, 30, 70)
            canvas.drawRect(RectF(rect.left, rect.bottom - rect.height() * 0.22f, rect.right, rect.bottom), paint)

            canvas.restore()

            // 5) Bright edge highlight + hairline border.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = Ui.dp(ctx, 1f).toFloat().coerceAtLeast(1f)
            paint.color = Color.argb(215, 255, 255, 255)
            val inset = paint.strokeWidth / 2f
            canvas.drawRoundRect(
                RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset),
                radiusPx, radiusPx, paint
            )
            // Top specular line
            paint.color = Color.argb(255, 255, 255, 255)
            paint.strokeWidth = Ui.dp(ctx, 1.4f).toFloat()
            canvas.drawLine(
                rect.left + radiusPx, rect.top + inset,
                rect.right - radiusPx, rect.top + inset, paint
            )
        }

        override fun setAlpha(alpha: Int) { alphaValue = alpha; invalidateSelf() }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf; invalidateSelf() }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
