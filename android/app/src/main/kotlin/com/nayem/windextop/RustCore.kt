package com.nayem.windextop

/**
 * Bridge to the Rust native core (libwindextop_core.so, built in CI from
 * rust/windextop-core). Spring physics, snap geometry and dock
 * magnification run in Rust; a pure-Kotlin fallback keeps the shell
 * alive if the .so is ever missing.
 */
object RustCore {
    val available: Boolean = try {
        System.loadLibrary("windextop_core")
        true
    } catch (e: Throwable) {
        false
    }

    private external fun nativeSpringStep(
        x: Double, v: Double, target: Double,
        stiffness: Double, damping: Double, dt: Double
    ): DoubleArray

    private external fun nativeSnapRect(zone: Int, w: Int, h: Int): IntArray

    private external fun nativeMagnify(distance: Double, radius: Double, maxScale: Double): Double

    private external fun nativeGlassBlurRadius(width: Double, density: Double): Double

    /** Returns [position, velocity] after one spring step. */
    fun springStep(
        x: Double, v: Double, target: Double,
        stiffness: Double, damping: Double, dt: Double
    ): DoubleArray {
        if (available) {
            try {
                return nativeSpringStep(x, v, target, stiffness, damping, dt)
            } catch (e: Throwable) { /* fall through */ }
        }
        val step = dt.coerceIn(0.0, 1.0 / 30.0)
        val force = -stiffness * (x - target) - damping * v
        val nv = v + force * step
        return doubleArrayOf(x + nv * step, nv)
    }

    /** Snap rect [left, top, width, height]; zone ids match the Rust core. */
    fun snapRect(zone: Int, w: Int, h: Int): IntArray {
        if (available) {
            try {
                return nativeSnapRect(zone, w, h)
            } catch (e: Throwable) { /* fall through */ }
        }
        val hw = w / 2
        val hh = h / 2
        return when (zone) {
            0 -> intArrayOf(0, 0, hw, h)
            1 -> intArrayOf(hw, 0, w - hw, h)
            2 -> intArrayOf(0, 0, hw, hh)
            3 -> intArrayOf(hw, 0, w - hw, hh)
            4 -> intArrayOf(0, hh, hw, h - hh)
            5 -> intArrayOf(hw, hh, w - hw, h - hh)
            else -> intArrayOf(0, 0, w, h)
        }
    }

    fun magnify(distance: Double, radius: Double, maxScale: Double): Double {
        if (available) {
            try {
                return nativeMagnify(distance, radius, maxScale)
            } catch (e: Throwable) { /* fall through */ }
        }
        if (radius <= 0 || distance >= radius) return 1.0
        val t = 1.0 - distance / radius
        return 1.0 + (maxScale - 1.0) * t * t * (3.0 - 2.0 * t)
    }

    fun glassBlurRadius(width: Double, density: Double): Double {
        if (available) {
            try {
                return nativeGlassBlurRadius(width, density)
            } catch (e: Throwable) { /* fall through */ }
        }
        return (width * 0.045 * maxOf(1.0, density)).coerceIn(8.0, 42.0)
    }
}
