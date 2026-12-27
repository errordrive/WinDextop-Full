package com.nayem.windextop

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Small programmatic-UI helpers. Windows 11 light-glass palette, dark text. */
object Ui {
    val INK: Int = Color.rgb(18, 35, 61)          // primary text on glass
    val INK_SOFT: Int = Color.rgb(82, 101, 125)   // secondary text
    val ACCENT: Int = Color.rgb(10, 132, 255)
    val DANGER: Int = Color.rgb(200, 30, 45)
    val OK: Int = Color.rgb(16, 140, 80)

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun text(ctx: Context, s: String, sizeSp: Float = 13f, bold: Boolean = false,
             color: Int = INK, gravity: Int = Gravity.START): TextView =
        TextView(ctx).apply {
            text = s
            textSize = sizeSp
            setTextColor(color)
            this.gravity = gravity
            if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            includeFontPadding = false
        }

    fun rounded(color: Int, radiusDp: Float, ctx: Context, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(ctx, 1f).coerceAtLeast(1), strokeColor)
        }

    /** Windows-style button: pale glass fill, bright edge, dark text. */
    fun button(ctx: Context, label: String, primary: Boolean = false, onClick: () -> Unit): Button =
        Button(ctx).apply {
            text = label
            textSize = 12.5f
            isAllCaps = false
            setTextColor(if (primary) Color.WHITE else INK)
            background = rounded(
                if (primary) ACCENT else Color.argb(150, 255, 255, 255),
                8f, ctx, Color.argb(160, 255, 255, 255)
            )
            stateListAnimator = null
            minHeight = dp(ctx, 36f)
            setPadding(dp(ctx, 14f), dp(ctx, 6f), dp(ctx, 14f), dp(ctx, 6f))
            setOnClickListener { onClick() }
        }

    /** Icon button with a drawn vector icon (never emoji). */
    fun iconButton(ctx: Context, kind: String, sizeDp: Float = 40f, tint: Int = INK,
                   onClick: () -> Unit): ImageView =
        ImageView(ctx).apply {
            setImageDrawable(Icons.drawable(ctx, kind, tint))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = dp(ctx, sizeDp * 0.22f)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    fun vbox(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    fun hbox(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

    fun spacer(ctx: Context, wDp: Float = 0f, hDp: Float = 0f): View =
        View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(ctx, wDp), dp(ctx, hDp))
        }

    fun scroll(ctx: Context, child: View): ScrollView =
        ScrollView(ctx).apply {
            isFillViewport = true
            addView(child, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

    /** Glass card container (wallpaper-blur background via Glass.apply). */
    fun card(ctx: Context, radiusDp: Float = 12f): LinearLayout =
        vbox(ctx).apply {
            Glass.apply(this, radiusDp, tintBoost = 0.16f)
            setPadding(dp(ctx, 14f), dp(ctx, 12f), dp(ctx, 14f), dp(ctx, 12f))
        }

    fun divider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(Color.argb(70, 18, 35, 61))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1f).coerceAtLeast(1))
    }

    fun frame(ctx: Context): FrameLayout = FrameLayout(ctx)

    fun lp(w: Int, h: Int): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h)
    fun flp(w: Int, h: Int, gravity: Int = Gravity.TOP or Gravity.START): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(w, h, gravity)
}
