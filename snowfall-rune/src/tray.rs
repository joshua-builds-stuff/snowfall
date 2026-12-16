use crate::snow::{LIGHT_MODES, Options, WEATHER_MODES};
use rune::tray::{TrayIcon, TrayItem};

/// Renders Snowfall's 6-arm snowflake icon (matching `src/icon.hpp`) as straight RGBA8 pixels.
#[cfg_attr(target_os = "linux", allow(dead_code))]
pub fn rasterize_snowflake_icon(size: u32, mono: bool) -> Vec<u8> {
    let n = size as usize;
    let mut px = vec![0u8; n * n * 4];
    let s = f64::from(size) / 64.0;

    let mut blend = |x: usize, y: usize, rgb: u32, alpha: f64| {
        let a = alpha.clamp(0.0, 1.0);
        if a <= 0.001 || x >= n || y >= n {
            return;
        }
        let idx = (y * n + x) * 4;
        let sr = ((rgb >> 16) & 255) as f64 / 255.0;
        let sg = ((rgb >> 8) & 255) as f64 / 255.0;
        let sb = (rgb & 255) as f64 / 255.0;
        let da = f64::from(px[idx + 3]) / 255.0;
        let dr = f64::from(px[idx]) / 255.0;
        let dg = f64::from(px[idx + 1]) / 255.0;
        let db = f64::from(px[idx + 2]) / 255.0;

        let out_a = a + da * (1.0 - a);
        if out_a > 0.0 {
            let out_r = (sr * a + dr * da * (1.0 - a)) / out_a;
            let out_g = (sg * a + dg * da * (1.0 - a)) / out_a;
            let out_b = (sb * a + db * da * (1.0 - a)) / out_a;
            px[idx] = (out_r * 255.0).round().clamp(0.0, 255.0) as u8;
            px[idx + 1] = (out_g * 255.0).round().clamp(0.0, 255.0) as u8;
            px[idx + 2] = (out_b * 255.0).round().clamp(0.0, 255.0) as u8;
            px[idx + 3] = (out_a * 255.0).round().clamp(0.0, 255.0) as u8;
        }
    };

    let dot =
        |blend: &mut dyn FnMut(usize, usize, u32, f64), cx: f64, cy: f64, r: f64, rgb: u32| {
            let x0 = (cx - r - 1.5).floor().max(0.0) as usize;
            let y0 = (cy - r - 1.5).floor().max(0.0) as usize;
            let x1 = ((cx + r + 1.5).ceil() as usize).min(n.saturating_sub(1));
            let y1 = ((cy + r + 1.5).ceil() as usize).min(n.saturating_sub(1));
            for y in y0..=y1 {
                for x in x0..=x1 {
                    let d = ((x as f64 + 0.5 - cx).hypot(y as f64 + 0.5 - cy)) - r;
                    let cov = (0.5 - d).clamp(0.0, 1.0);
                    if cov > 0.0 {
                        blend(x, y, rgb, cov);
                    }
                }
            }
        };

    let line = |blend: &mut dyn FnMut(usize, usize, u32, f64),
                x1: f64,
                y1: f64,
                x2: f64,
                y2: f64,
                width: f64,
                rgb: u32| {
        let r = width * 0.5;
        let min_x = (x1.min(x2) - r - 1.5).floor().max(0.0) as usize;
        let min_y = (y1.min(y2) - r - 1.5).floor().max(0.0) as usize;
        let max_x = ((x1.max(x2) + r + 1.5).ceil() as usize).min(n.saturating_sub(1));
        let max_y = ((y1.max(y2) + r + 1.5).ceil() as usize).min(n.saturating_sub(1));
        let dx = x2 - x1;
        let dy = y2 - y1;
        let l2 = (dx * dx + dy * dy).max(1e-9);
        for y in min_y..=max_y {
            for x in min_x..=max_x {
                let px_x = x as f64 + 0.5;
                let px_y = y as f64 + 0.5;
                let t = (((px_x - x1) * dx + (px_y - y1) * dy) / l2).clamp(0.0, 1.0);
                let d = (px_x - (x1 + t * dx)).hypot(px_y - (y1 + t * dy)) - r;
                let cov = (0.5 - d).clamp(0.0, 1.0);
                if cov > 0.0 {
                    blend(x, y, rgb, cov);
                }
            }
        }
    };

    if !mono {
        dot(&mut blend, 32.0 * s, 32.0 * s, 31.0 * s, 0x114a46);
        dot(&mut blend, 32.0 * s, 32.0 * s, 28.0 * s, 0x19615b);
    }

    let stroke = s * if mono { 4.7 } else { 3.7 };
    for k in 0..6 {
        let angle = f64::from(k) * std::f64::consts::FRAC_PI_3;
        let (u, v) = angle.sin_cos();
        let pt = |a: f64, b: f64| ((32.0 + a * u + b * v) * s, (32.0 + a * v - b * u) * s);
        let (ax, ay) = pt(0.0, 0.0);
        let (bx, by) = pt(if mono { 29.0 } else { 23.0 }, 0.0);
        line(&mut blend, ax, ay, bx, by, stroke, 0xffffff);
        let (mx, my) = pt(12.0, 0.0);
        let (l1x, l1y) = pt(18.0, 7.0);
        let (l2x, l2y) = pt(18.0, -7.0);
        line(&mut blend, mx, my, l1x, l1y, stroke, 0xffffff);
        line(&mut blend, mx, my, l2x, l2y, stroke, 0xffffff);
    }

    if !mono {
        dot(&mut blend, 32.0 * s, 32.0 * s, 7.0 * s, 0xffde93);
        dot(&mut blend, 32.0 * s, 32.0 * s, 5.0 * s, 0xd34043);
    }

    px
}

#[cfg_attr(target_os = "linux", allow(dead_code))]
pub fn build_tray_icon() -> TrayIcon {
    if cfg!(target_os = "macos") {
        let px_1x = rasterize_snowflake_icon(18, true);
        let px_2x = rasterize_snowflake_icon(36, true);
        TrayIcon::rgba(18, 18, px_1x)
            .with_rgba(36, 36, px_2x)
            .point_size(18.0, 18.0)
            .template(true)
    } else {
        let px_1x = rasterize_snowflake_icon(16, false);
        let px_2x = rasterize_snowflake_icon(32, false);
        TrayIcon::rgba(16, 16, px_1x).with_rgba(32, 32, px_2x)
    }
}

#[cfg_attr(target_os = "linux", allow(dead_code))]
pub fn build_tray_menu(opt: Options, paused: bool) -> Vec<TrayItem> {
    let weather_items = WEATHER_MODES.iter().enumerate().map(|(idx, (key, label))| {
        TrayItem::check(*key, *label, usize::from(opt.intensity) == idx)
    });

    let light_items = LIGHT_MODES
        .iter()
        .enumerate()
        .map(|(idx, (key, label))| TrayItem::check(*key, *label, usize::from(opt.lights) == idx));

    vec![
        TrayItem::action(
            if paused { "resume" } else { "pause" },
            if paused {
                "Resume snowfall"
            } else {
                "Pause snowfall"
            },
        ),
        TrayItem::action("clear", "Clear drifts"),
        TrayItem::action("screensaver", "Run screensaver"),
        TrayItem::Separator,
        TrayItem::submenu("Snow style", weather_items),
        TrayItem::submenu("Light mode", light_items),
        TrayItem::Separator,
        TrayItem::check("garland", "Evergreens and lights", opt.greenery),
        TrayItem::check("ledges", "Snow on window tops", opt.ledges),
        TrayItem::check("sleigh", "Occasional sleigh", opt.sleigh),
        TrayItem::check("tricks", "Santa tricks", opt.tricks),
        TrayItem::check("characters", "Winter characters", opt.characters),
        TrayItem::check("potato", "Potato mode (low GPU/CPU)", opt.potato),
        TrayItem::Separator,
        TrayItem::action("santa", "Send Santa now"),
        TrayItem::action("party", "Dance party now"),
        TrayItem::Separator,
        TrayItem::action("quit", "Quit Snowfall"),
    ]
}

#[cfg(not(target_os = "linux"))]
pub fn create_tray(
    shared: std::sync::Arc<std::sync::Mutex<crate::gpu::SharedConfig>>,
    handles: crate::Handles,
    app: rune::AppHandle<()>,
) -> Option<std::sync::Arc<rune::tray::Tray>> {
    use std::sync::{Arc, Mutex, Weak};

    use rune::tray::{Tray, TrayEvent, TraySpec};

    let (initial_opt, initial_paused) = shared
        .lock()
        .map(|c| (c.options, c.paused))
        .unwrap_or((Options::default(), false));

    let spec = TraySpec::new("local.snowfall.rune", "Snowfall", build_tray_icon())
        .tooltip("Snowfall (Rune GPU)")
        .menu(build_tray_menu(initial_opt, initial_paused))
        .menu_on_primary_click(true);

    let weak_slot: Arc<Mutex<Option<Weak<Tray>>>> = Arc::new(Mutex::new(None));
    let weak_cb = weak_slot.clone();

    let tray = Tray::new(spec, move |event| match event {
        TrayEvent::MenuOpened => {
            if let Ok(guard) = weak_cb.lock()
                && let Some(tray) = guard.as_ref().and_then(Weak::upgrade)
                && let Ok(cfg) = shared.lock()
            {
                tray.set_menu(build_tray_menu(cfg.options, cfg.paused));
            }
        }
        TrayEvent::Menu(id) => {
            if id == "quit" {
                app.quit();
                return;
            }
            if id == "screensaver" {
                crate::platform::spawn_screensaver_detached();
                return;
            }
            let updated = {
                let mut cfg = shared.lock().unwrap();
                cfg.prune_dead_savers();
                let previous = cfg.options;
                if !crate::apply_command(&mut cfg, &id) {
                    return;
                }
                let opt = cfg.options;
                let paused = cfg.paused;
                ((previous != opt).then_some(opt), opt, paused)
            };
            if let Some(opt) = updated.0 {
                crate::save_options(opt);
            }
            if let Ok(guard) = weak_cb.lock()
                && let Some(tray) = guard.as_ref().and_then(Weak::upgrade)
            {
                tray.set_menu(build_tray_menu(updated.1, updated.2));
            }
            crate::wake_all(&handles);
        }
        _ => {}
    })
    .ok()?;

    let tray = Arc::new(tray);
    if let Ok(mut guard) = weak_slot.lock() {
        *guard = Some(Arc::downgrade(&tray));
    }
    Some(tray)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tray_icon_and_menu_cover_all_modes() {
        let color = rasterize_snowflake_icon(32, false);
        assert_eq!(color.len(), 32 * 32 * 4);
        assert!(color.as_chunks::<4>().0.iter().any(|p| p[3] > 200));

        let mono = rasterize_snowflake_icon(18, true);
        assert_eq!(mono.len(), 18 * 18 * 4);
        assert!(mono.as_chunks::<4>().0.iter().any(|p| p[3] > 200));

        let menu = build_tray_menu(Options::default(), false);
        let weather_sub = menu.iter().find_map(|item| match item {
            TrayItem::Submenu { label, items, .. } if label == "Snow style" => Some(items),
            _ => None,
        });
        assert_eq!(weather_sub.unwrap().len(), WEATHER_MODES.len());

        let light_sub = menu.iter().find_map(|item| match item {
            TrayItem::Submenu { label, items, .. } if label == "Light mode" => Some(items),
            _ => None,
        });
        assert_eq!(light_sub.unwrap().len(), LIGHT_MODES.len());
    }
}
