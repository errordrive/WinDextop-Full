//! WinDextop Rust core (GPL-3.0-or-later).
//! Real work called from the Kotlin shell every animation frame:
//! spring physics integration, snap-zone geometry, dock magnification.

/// One semi-implicit Euler spring step. Returns (position, velocity).
pub fn spring_step(x: f64, v: f64, target: f64, stiffness: f64, damping: f64, dt: f64) -> (f64, f64) {
    let dt = dt.clamp(0.0, 1.0 / 30.0);
    let force = -stiffness * (x - target) - damping * v;
    let v2 = v + force * dt;
    (x + v2 * dt, v2)
}

pub fn spring_settled(x: f64, v: f64, target: f64) -> bool {
    (x - target).abs() < 0.001 && v.abs() < 0.01
}

/// Snap rect [left, top, width, height] for zone ids:
/// 0 left, 1 right, 2 top-left, 3 top-right, 4 bottom-left, 5 bottom-right, 6 full.
pub fn snap_rect(zone: i32, w: i32, h: i32) -> [i32; 4] {
    let hw = w / 2;
    let hh = h / 2;
    match zone {
        0 => [0, 0, hw, h],
        1 => [hw, 0, w - hw, h],
        2 => [0, 0, hw, hh],
        3 => [hw, 0, w - hw, hh],
        4 => [0, hh, hw, h - hh],
        5 => [hw, hh, w - hw, h - hh],
        _ => [0, 0, w, h],
    }
}

/// Dock magnification scale for a pointer `distance_px` from icon centre.
pub fn magnify(distance_px: f64, radius_px: f64, max_scale: f64) -> f64 {
    if radius_px <= 0.0 || distance_px >= radius_px {
        return 1.0;
    }
    let t = 1.0 - (distance_px / radius_px);
    1.0 + (max_scale - 1.0) * t * t * (3.0 - 2.0 * t)
}

/// Glass blur radius (px) for a surface of given size/density; capped for M53 perf.
pub fn glass_blur_radius(width_px: f64, density: f64) -> f64 {
    (width_px * 0.045 * density.max(1.0)).clamp(8.0, 42.0)
}

#[cfg(target_os = "android")]
mod jni_bridge {
    use super::*;
    use jni::objects::{JClass, JDoubleArray, JIntArray};
    use jni::sys::{jdouble, jint};
    use jni::JNIEnv;

    #[no_mangle]
    pub extern "system" fn Java_com_nayem_windextop_RustCore_nativeSpringStep<'a>(
        mut env: JNIEnv<'a>,
        _class: JClass<'a>,
        x: jdouble, v: jdouble, target: jdouble,
        stiffness: jdouble, damping: jdouble, dt: jdouble,
    ) -> JDoubleArray<'a> {
        let (nx, nv) = spring_step(x, v, target, stiffness, damping, dt);
        let arr = env.new_double_array(2).expect("array");
        env.set_double_array_region(&arr, 0, &[nx, nv]).expect("set");
        arr
    }

    #[no_mangle]
    pub extern "system" fn Java_com_nayem_windextop_RustCore_nativeSnapRect<'a>(
        mut env: JNIEnv<'a>, _class: JClass<'a>, zone: jint, w: jint, h: jint,
    ) -> JIntArray<'a> {
        let r = snap_rect(zone, w, h);
        let arr = env.new_int_array(4).expect("array");
        env.set_int_array_region(&arr, 0, &r).expect("set");
        arr
    }

    #[no_mangle]
    pub extern "system" fn Java_com_nayem_windextop_RustCore_nativeMagnify(
        _env: JNIEnv, _class: JClass, distance: jdouble, radius: jdouble, max_scale: jdouble,
    ) -> jdouble {
        magnify(distance, radius, max_scale)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_nayem_windextop_RustCore_nativeGlassBlurRadius(
        _env: JNIEnv, _class: JClass, width: jdouble, density: jdouble,
    ) -> jdouble {
        glass_blur_radius(width, density)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn spring_converges_to_target() {
        let (mut x, mut v) = (0.0, 0.0);
        for _ in 0..600 {
            let (nx, nv) = spring_step(x, v, 1.0, 170.0, 22.0, 1.0 / 120.0);
            x = nx; v = nv;
            if spring_settled(x, v, 1.0) { break; }
        }
        assert!(spring_settled(x, v, 1.0), "x={x} v={v}");
    }

    #[test]
    fn spring_overshoots_slightly_for_premium_feel() {
        let (mut x, mut v, mut peak) = (0.0, 0.0, 0.0f64);
        for _ in 0..240 {
            let (nx, nv) = spring_step(x, v, 1.0, 210.0, 20.0, 1.0 / 120.0);
            x = nx; v = nv; peak = peak.max(x);
        }
        assert!(peak > 1.0 && peak < 1.15, "peak={peak}");
    }

    #[test]
    fn snap_zones_tile_exactly() {
        assert_eq!(snap_rect(0, 1920, 1080), [0, 0, 960, 1080]);
        assert_eq!(snap_rect(1, 1921, 1080), [960, 0, 961, 1080]);
        assert_eq!(snap_rect(5, 1920, 1081), [960, 540, 960, 541]);
        assert_eq!(snap_rect(6, 1920, 1080), [0, 0, 1920, 1080]);
    }

    #[test]
    fn magnify_falloff() {
        assert!((magnify(0.0, 90.0, 1.35) - 1.35).abs() < 1e-9);
        assert_eq!(magnify(90.0, 90.0, 1.35), 1.0);
        assert!(magnify(45.0, 90.0, 1.35) > 1.1);
    }

    #[test]
    fn blur_radius_capped() {
        assert_eq!(glass_blur_radius(4000.0, 3.0), 42.0);
        assert_eq!(glass_blur_radius(10.0, 1.0), 8.0);
    }
}
