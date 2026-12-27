package com.nayem.windextop

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hand-drawn vector icons (canvas). No emoji, no copied Microsoft assets —
 * Windows-style shapes recreated with original drawing code.
 */
object Icons {

    fun drawable(ctx: Context, kind: String, tint: Int = Ui.INK): Drawable =
        IconDrawable(kind, tint)

    /** Colored tile icon for internal apps (desktop / Start). */
    fun tile(ctx: Context, kind: String, bg: Int): Drawable = TileDrawable(kind, bg)

    private class IconDrawable(private val kind: String, private val tint: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = minOf(b.width(), b.height()).toFloat()
            if (s <= 0f) return
            canvas.save()
            canvas.translate(b.left + (b.width() - s) / 2f, b.top + (b.height() - s) / 2f)
            canvas.scale(s / 48f, s / 48f)
            drawKind(canvas, kind, tint, paint)
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        override fun getIntrinsicWidth(): Int = 48
        override fun getIntrinsicHeight(): Int = 48
    }

    private class TileDrawable(private val kind: String, private val bg: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val b = bounds
            val s = minOf(b.width(), b.height()).toFloat()
            if (s <= 0f) return
            canvas.save()
            canvas.translate(b.left + (b.width() - s) / 2f, b.top + (b.height() - s) / 2f)
            canvas.scale(s / 48f, s / 48f)
            paint.style = Paint.Style.FILL
            paint.color = bg
            canvas.drawRoundRect(RectF(2f, 2f, 46f, 46f), 10f, 10f, paint)
            // top glass reflection
            paint.color = Color.argb(70, 255, 255, 255)
            canvas.drawRoundRect(RectF(2f, 2f, 46f, 24f), 10f, 10f, paint)
            canvas.save()
            canvas.translate(7f, 7f)
            canvas.scale(34f / 48f, 34f / 48f)
            drawKind(canvas, kind, Color.WHITE, paint)
            canvas.restore()
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        override fun getIntrinsicWidth(): Int = 48
        override fun getIntrinsicHeight(): Int = 48
    }

    /** Draw in a 48x48 space. */
    fun drawKind(c: Canvas, kind: String, tint: Int, p: Paint) {
        p.color = tint
        p.style = Paint.Style.FILL
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        when (kind) {
            "windows" -> {
                val cols = intArrayOf(
                    Color.rgb(10, 132, 255), Color.rgb(56, 189, 248),
                    Color.rgb(37, 99, 235), Color.rgb(125, 211, 252))
                val rects = arrayOf(
                    RectF(8f, 10f, 23f, 23f), RectF(25f, 9f, 41f, 23f),
                    RectF(8f, 25f, 23f, 38f), RectF(25f, 25f, 41f, 40f))
                for (i in 0..3) { p.color = cols[i]; c.drawRoundRect(rects[i], 1.5f, 1.5f, p) }
            }
            "search" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawCircle(21f, 21f, 12f, p)
                c.drawLine(30f, 30f, 41f, 41f, p)
            }
            "taskview" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(6f, 12f, 30f, 36f), 3f, 3f, p)
                p.style = Paint.Style.FILL
                c.drawRoundRect(RectF(20f, 6f, 43f, 30f), 3f, 3f, p)
            }
            "widgets" -> {
                c.drawRoundRect(RectF(7f, 7f, 23f, 23f), 4f, 4f, p)
                c.drawRoundRect(RectF(26f, 7f, 41f, 18f), 4f, 4f, p)
                c.drawRoundRect(RectF(26f, 21f, 41f, 41f), 4f, 4f, p)
                c.drawRoundRect(RectF(7f, 26f, 23f, 41f), 4f, 4f, p)
            }
            "folder", "explorer", "files" -> {
                val path = Path().apply {
                    moveTo(5f, 12f); lineTo(19f, 12f); lineTo(24f, 18f); lineTo(43f, 18f)
                    lineTo(43f, 38f); lineTo(5f, 38f); close()
                }
                p.color = Color.rgb(251, 191, 36); c.drawPath(path, p)
                p.color = Color.rgb(245, 158, 11)
                c.drawRoundRect(RectF(5f, 20f, 43f, 38f), 3f, 3f, p)
            }
            "browser", "globe" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawCircle(24f, 24f, 17f, p)
                c.drawLine(7f, 24f, 41f, 24f, p)
                val oval = RectF(16f, 7f, 32f, 41f)
                c.drawOval(oval, p)
            }
            "notes" -> {
                c.drawRoundRect(RectF(11f, 5f, 37f, 43f), 4f, 4f, p)
                p.color = Color.argb(200, 255, 255, 255); p.strokeWidth = 3f
                p.style = Paint.Style.STROKE
                c.drawLine(17f, 16f, 31f, 16f, p)
                c.drawLine(17f, 24f, 31f, 24f, p)
                c.drawLine(17f, 32f, 26f, 32f, p)
            }
            "calculator" -> {
                c.drawRoundRect(RectF(11f, 5f, 37f, 43f), 5f, 5f, p)
                p.color = Color.argb(220, 255, 255, 255)
                c.drawRoundRect(RectF(16f, 10f, 32f, 18f), 2f, 2f, p)
                for (r in 0..2) for (col in 0..2) {
                    c.drawCircle(18f + col * 6f, 25f + r * 6f, 2f, p)
                }
            }
            "settings", "gear" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawCircle(24f, 24f, 7f, p)
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    c.drawLine(
                        24f + 11f * cos(a).toFloat(), 24f + 11f * sin(a).toFloat(),
                        24f + 17f * cos(a).toFloat(), 24f + 17f * sin(a).toFloat(), p)
                }
            }
            "diagnostics", "gauge" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawArc(RectF(7f, 10f, 41f, 44f), 180f, 180f, false, p)
                c.drawLine(24f, 27f, 34f, 16f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(24f, 27f, 3.5f, p)
            }
            "clock" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawCircle(24f, 24f, 17f, p)
                c.drawLine(24f, 24f, 24f, 13f, p)
                c.drawLine(24f, 24f, 32f, 28f, p)
            }
            "calendar" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(7f, 10f, 41f, 41f), 4f, 4f, p)
                c.drawLine(7f, 19f, 41f, 19f, p)
                c.drawLine(15f, 6f, 15f, 14f, p)
                c.drawLine(33f, 6f, 33f, 14f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(16f, 27f, 2.4f, p); c.drawCircle(24f, 27f, 2.4f, p)
                c.drawCircle(32f, 35f, 2.4f, p)
            }
            "wifi" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawArc(RectF(6f, 8f, 42f, 44f), 215f, 110f, false, p)
                c.drawArc(RectF(13f, 15f, 35f, 37f), 215f, 110f, false, p)
                p.style = Paint.Style.FILL
                c.drawCircle(24f, 36f, 3.4f, p)
            }
            "volume" -> {
                val path = Path().apply {
                    moveTo(8f, 19f); lineTo(17f, 19f); lineTo(28f, 10f)
                    lineTo(28f, 38f); lineTo(17f, 29f); lineTo(8f, 29f); close()
                }
                c.drawPath(path, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawArc(RectF(26f, 14f, 42f, 34f), -55f, 110f, false, p)
            }
            "battery" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(5f, 15f, 39f, 33f), 4f, 4f, p)
                p.style = Paint.Style.FILL
                c.drawRoundRect(RectF(41f, 20f, 45f, 28f), 2f, 2f, p)
                c.drawRoundRect(RectF(8.5f, 18.5f, 30f, 29.5f), 2f, 2f, p)
            }
            "power" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawArc(RectF(11f, 12f, 37f, 40f), -60f, 300f, false, p)
                c.drawLine(24f, 6f, 24f, 21f, p)
            }
            "pin" -> {
                val path = Path().apply {
                    moveTo(28f, 6f); lineTo(42f, 20f); lineTo(33f, 23f); lineTo(30f, 33f)
                    lineTo(24f, 27f); lineTo(13f, 38f); lineTo(10f, 35f); lineTo(21f, 24f)
                    lineTo(15f, 18f); lineTo(25f, 15f); close()
                }
                c.drawPath(path, p)
            }
            "back" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4.5f
                c.drawLine(32f, 10f, 17f, 24f, p)
                c.drawLine(17f, 24f, 32f, 38f, p)
            }
            "forward" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4.5f
                c.drawLine(16f, 10f, 31f, 24f, p)
                c.drawLine(31f, 24f, 16f, 38f, p)
            }
            "refresh" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawArc(RectF(10f, 10f, 38f, 38f), -40f, 290f, false, p)
                p.style = Paint.Style.FILL
                val path = Path().apply {
                    moveTo(38f, 6f); lineTo(42f, 17f); lineTo(31f, 16f); close()
                }
                c.drawPath(path, p)
            }
            "home" -> {
                val path = Path().apply {
                    moveTo(24f, 7f); lineTo(42f, 24f); lineTo(36f, 24f); lineTo(36f, 41f)
                    lineTo(28f, 41f); lineTo(28f, 30f); lineTo(20f, 30f); lineTo(20f, 41f)
                    lineTo(12f, 41f); lineTo(12f, 24f); lineTo(6f, 24f); close()
                }
                c.drawPath(path, p)
            }
            "flashlight" -> {
                c.drawRoundRect(RectF(17f, 6f, 31f, 16f), 3f, 3f, p)
                c.drawRoundRect(RectF(20f, 18f, 28f, 42f), 3f, 3f, p)
            }
            "bluetooth" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                val path = Path().apply {
                    moveTo(17f, 14f); lineTo(33f, 30f); lineTo(24f, 38f); lineTo(24f, 10f)
                    lineTo(33f, 18f); lineTo(17f, 34f)
                }
                c.drawPath(path, p)
            }
            "airplane" -> {
                val path = Path().apply {
                    moveTo(24f, 5f); lineTo(28f, 20f); lineTo(42f, 27f); lineTo(42f, 33f)
                    lineTo(28f, 29f); lineTo(28f, 38f); lineTo(33f, 42f); lineTo(33f, 45f)
                    lineTo(24f, 43f); lineTo(15f, 45f); lineTo(15f, 42f); lineTo(20f, 38f)
                    lineTo(20f, 29f); lineTo(6f, 33f); lineTo(6f, 27f); lineTo(20f, 20f); close()
                }
                c.drawPath(path, p)
            }
            "sun", "brightness" -> {
                c.drawCircle(24f, 24f, 9f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    c.drawLine(
                        24f + 14f * cos(a).toFloat(), 24f + 14f * sin(a).toFloat(),
                        24f + 19f * cos(a).toFloat(), 24f + 19f * sin(a).toFloat(), p)
                }
            }
            "moon" -> {
                val path = Path().apply {
                    addArc(RectF(9f, 7f, 41f, 41f), 70f, 220f)
                    arcTo(RectF(17f, 5f, 45f, 39f), 250f, -215f)
                    close()
                }
                c.drawPath(path, p)
            }
            "location" -> {
                val path = Path().apply {
                    moveTo(24f, 43f)
                    cubicTo(24f, 43f, 10f, 29f, 10f, 19f)
                    cubicTo(10f, 11f, 16f, 5f, 24f, 5f)
                    cubicTo(32f, 5f, 38f, 11f, 38f, 19f)
                    cubicTo(38f, 29f, 24f, 43f, 24f, 43f)
                    close()
                }
                c.drawPath(path, p)
                p.color = Color.WHITE
                c.drawCircle(24f, 19f, 6f, p)
            }
            "cast" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(6f, 10f, 42f, 36f), 4f, 4f, p)
                c.drawArc(RectF(9f, 22f, 25f, 38f), 180f, 90f, false, p)
                p.style = Paint.Style.FILL
                c.drawCircle(12f, 33f, 2.6f, p)
            }
            "rotate" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f
                c.drawRoundRect(RectF(15f, 7f, 33f, 41f), 4f, 4f, p)
                c.drawArc(RectF(5f, 5f, 43f, 43f), 200f, 70f, false, p)
            }
            "data", "signal" -> {
                for (i in 0..3) {
                    val h = 8f + i * 7f
                    c.drawRoundRect(RectF(8f + i * 9f, 40f - h, 14f + i * 9f, 40f), 2f, 2f, p)
                }
            }
            "image" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(6f, 9f, 42f, 39f), 4f, 4f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(16f, 18f, 3.5f, p)
                val path = Path().apply {
                    moveTo(8f, 37f); lineTo(20f, 24f); lineTo(28f, 32f)
                    lineTo(34f, 26f); lineTo(40f, 37f); close()
                }
                c.drawPath(path, p)
            }
            "trash" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawLine(8f, 13f, 40f, 13f, p)
                c.drawRoundRect(RectF(13f, 13f, 35f, 42f), 3f, 3f, p)
                c.drawLine(20f, 13f, 20f, 8f, p); c.drawLine(28f, 13f, 28f, 8f, p)
                c.drawLine(20f, 8f, 28f, 8f, p)
                c.drawLine(20f, 20f, 20f, 35f, p); c.drawLine(28f, 20f, 28f, 35f, p)
            }
            "plus" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 5f
                c.drawLine(24f, 10f, 24f, 38f, p)
                c.drawLine(10f, 24f, 38f, 24f, p)
            }
            "check" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 5f
                c.drawLine(10f, 26f, 20f, 36f, p)
                c.drawLine(20f, 36f, 39f, 13f, p)
            }
            "info" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawCircle(24f, 24f, 17f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(24f, 15f, 3f, p)
                c.drawRoundRect(RectF(21.5f, 21f, 26.5f, 35f), 2f, 2f, p)
            }
            "user" -> {
                c.drawCircle(24f, 16f, 9f, p)
                val path = Path().apply {
                    moveTo(8f, 42f)
                    cubicTo(10f, 32f, 16f, 28f, 24f, 28f)
                    cubicTo(32f, 28f, 38f, 32f, 40f, 42f)
                    close()
                }
                c.drawPath(path, p)
            }
            "monitor", "pc" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f
                c.drawRoundRect(RectF(6f, 9f, 42f, 34f), 3f, 3f, p)
                c.drawLine(24f, 34f, 24f, 40f, p)
                c.drawLine(15f, 42f, 33f, 42f, p)
            }
            "app" -> {
                c.drawRoundRect(RectF(9f, 9f, 39f, 39f), 8f, 8f, p)
            }
            else -> {
                c.drawRoundRect(RectF(9f, 9f, 39f, 39f), 8f, 8f, p)
            }
        }
    }
}
