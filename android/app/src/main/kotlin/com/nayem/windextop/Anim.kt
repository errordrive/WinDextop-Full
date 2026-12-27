package com.nayem.windextop

import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Shell animation engine. Every frame is integrated by the Rust core
 * (spring physics), driven by Choreographer vsync. Transform/alpha
 * only, so it stays smooth on the M53.
 */
object Anim {

    private class SpringAnim(
        val view: View,
        val from: Double,
        val stiffness: Double,
        val damping: Double,
        val apply: (Double) -> Unit,
        val onEnd: (() -> Unit)?
    ) {
        var x: Double = from
        var v: Double = 0.0
        var lastNs: Long = 0L
        var cancelled: Boolean = false
    }

    private val running = HashMap<View, SpringAnim>()
    private var framePosted = false

    private val frameCallback = Choreographer.FrameCallback { frameNs ->
        framePosted = false
        val done = ArrayList<SpringAnim>()
        for (anim in running.values.toList()) {
            if (anim.cancelled) { done.add(anim); continue }
            val dt = if (anim.lastNs == 0L) 1.0 / 60.0
                else (frameNs - anim.lastNs) / 1_000_000_000.0
            anim.lastNs = frameNs
            // Two substeps keep the spring stable at low frame rates.
            repeat(2) {
                val r = RustCore.springStep(
                    anim.x, anim.v, 1.0, anim.stiffness, anim.damping, dt / 2.0)
                anim.x = r[0]; anim.v = r[1]
            }
            anim.apply(anim.x)
            if (abs(anim.x - 1.0) < 0.001 && abs(anim.v) < 0.01) {
                anim.apply(1.0)
                done.add(anim)
            }
        }
        for (anim in done) {
            if (running[anim.view] === anim) running.remove(anim.view)
            if (!anim.cancelled) anim.onEnd?.invoke()
        }
        if (running.isNotEmpty()) postFrame()
    }

    private fun postFrame() {
        if (!framePosted) {
            framePosted = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun cancel(view: View) {
        running.remove(view)?.cancelled = true
    }

    /** Generic 0 -> 1 spring; [apply] receives progress (may overshoot). */
    fun spring(
        view: View,
        stiffness: Double = 210.0,
        damping: Double = 22.0,
        apply: (Double) -> Unit,
        onEnd: (() -> Unit)? = null
    ) {
        cancel(view)
        val anim = SpringAnim(view, 0.0, stiffness, damping, apply, onEnd)
        running[view] = anim
        apply(0.0)
        postFrame()
    }

    // ------------------------------------------------------------- presets

    /** Window open: zoom from 92% + fade, slight overshoot. */
    fun windowIn(view: View) {
        view.alpha = 0f
        spring(view, stiffness = 230.0, damping = 21.0, apply = { t ->
            val s = (0.92 + 0.08 * t).toFloat()
            view.scaleX = s; view.scaleY = s
            view.alpha = t.toFloat().coerceIn(0f, 1f)
        })
    }

    /** Window close: shrink + fade, then [onEnd] removes it. */
    fun windowOut(view: View, onEnd: () -> Unit) {
        spring(view, stiffness = 320.0, damping = 30.0, apply = { t ->
            val s = (1.0 - 0.08 * t).toFloat()
            view.scaleX = s; view.scaleY = s
            view.alpha = (1.0 - t).toFloat().coerceIn(0f, 1f)
        }, onEnd = onEnd)
    }

    /** Minimize: genie-style shrink toward the taskbar. */
    fun minimizeOut(view: View, onEnd: () -> Unit) {
        view.pivotY = view.height.toFloat()
        spring(view, stiffness = 260.0, damping = 28.0, apply = { t ->
            val s = (1.0 - 0.85 * t).toFloat().coerceAtLeast(0.05f)
            view.scaleX = s; view.scaleY = s
            view.alpha = (1.0 - t).toFloat().coerceIn(0f, 1f)
        }, onEnd = {
            view.scaleX = 1f; view.scaleY = 1f; view.alpha = 1f
            view.pivotY = view.height / 2f
            onEnd()
        })
    }

    /** Restore from taskbar: grow back from the bottom edge. */
    fun restoreIn(view: View) {
        view.pivotY = view.height.toFloat()
        spring(view, stiffness = 230.0, damping = 21.0, apply = { t ->
            val s = (0.15 + 0.85 * t).toFloat()
            view.scaleX = s; view.scaleY = s
            view.alpha = t.toFloat().coerceIn(0f, 1f)
        }, onEnd = { view.pivotY = view.height / 2f })
    }

    /** Start / Search / Widgets / tray panels: slide up + fade. */
    fun panelIn(view: View, risePx: Float = 56f) {
        spring(view, stiffness = 240.0, damping = 24.0, apply = { t ->
            view.translationY = (risePx * (1.0 - t)).toFloat()
            view.alpha = t.toFloat().coerceIn(0f, 1f)
            val s = (0.97 + 0.03 * t).toFloat()
            view.scaleX = s; view.scaleY = s
        })
    }

    /** Context / snap menus: pop from 94%. */
    fun menuIn(view: View) {
        spring(view, stiffness = 300.0, damping = 24.0, apply = { t ->
            val s = (0.94 + 0.06 * t).toFloat()
            view.scaleX = s; view.scaleY = s
            view.alpha = t.toFloat().coerceIn(0f, 1f)
        })
    }

    /** Animated window bounds (maximize / snap / restore). */
    fun bounds(view: View, left: Int, top: Int, width: Int, height: Int) {
        val lp = view.layoutParams as? FrameLayout.LayoutParams ?: return
        val fromL = lp.leftMargin; val fromT = lp.topMargin
        val fromW = lp.width; val fromH = lp.height
        if (fromL == left && fromT == top && fromW == width && fromH == height) return
        spring(view, stiffness = 240.0, damping = 26.0, apply = { t ->
            val p = t.coerceIn(0.0, 1.0)
            lp.leftMargin = (fromL + (left - fromL) * p).toInt()
            lp.topMargin = (fromT + (top - fromT) * p).toInt()
            lp.width = (fromW + (width - fromW) * p).toInt().coerceAtLeast(1)
            lp.height = (fromH + (height - fromH) * p).toInt().coerceAtLeast(1)
            view.layoutParams = lp
        })
    }

    /**
     * Press magnification for taskbar buttons and desktop icons.
     * Scale comes from the Rust magnification curve.
     */
    fun pressMagnify(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val cx = v.width / 2.0
                    val dist = abs(event.x - cx)
                    val s = RustCore.magnify(dist, v.width.toDouble(), 1.28).toFloat()
                    v.scaleX = s; v.scaleY = s
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    spring(v, stiffness = 300.0, damping = 20.0, apply = { t ->
                        val s = (v.scaleX + (1f - v.scaleX) * t.toFloat())
                        v.scaleX = s; v.scaleY = s
                    })
                }
            }
            false // never consume: click/long-click still fire
        }
    }
}
