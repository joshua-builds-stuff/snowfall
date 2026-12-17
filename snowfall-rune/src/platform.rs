use std::path::PathBuf;
#[cfg(not(target_os = "linux"))]
use std::process::{Command, Stdio};
#[cfg(not(target_os = "linux"))]
use std::time::Duration;

use crate::snow::Layout;
#[cfg(any(not(target_os = "linux"), test))]
use crate::snow::{self, Rect, Window};

#[cfg(target_os = "linux")]
pub type DesktopSnapshot = crate::hypr::Snapshot;

#[cfg(any(not(target_os = "linux"), test))]
#[derive(Clone, Debug, Default, PartialEq)]
pub struct NativeDisplay {
    pub id: u64,
    pub screen: Rect,
    pub work: Rect,
}

#[cfg(any(not(target_os = "linux"), test))]
#[derive(Clone, Debug, Default, PartialEq)]
pub struct NativeSnapshot {
    pub displays: Vec<NativeDisplay>,
    pub windows: Vec<Window>,
}

#[cfg(not(target_os = "linux"))]
pub type DesktopSnapshot = NativeSnapshot;

#[derive(Clone, Copy, Debug)]
pub struct DisplayGeom {
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub id: Option<u64>,
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub position: (i32, i32),
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub phys_size: (u32, u32),
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub scale: f64,
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub surface_origin_offset: (f64, f64),
    #[cfg_attr(target_os = "linux", allow(dead_code))]
    pub surface_size: Option<(f64, f64)>,
}

/// Computes the macOS usable work-area rect `(inset_x, inset_y, width, height)` in logical
/// points relative to `display`'s full top-left bounds, keeping the desktop overlay below the
/// menu bar and above the Dock (matching `NSScreen.visibleFrame`).
#[cfg(any(target_os = "macos", test))]
pub fn macos_work_area_rect(
    native_bounds: [f64; 4],
    work_area_px: ((i32, i32), (u32, u32)),
    scale: f64,
) -> (f64, f64, f64, f64) {
    let [dx, dy, dw, dh] = native_bounds;
    let dw = dw.max(1.0);
    let dh = dh.max(1.0);
    let scale = scale.max(0.1);
    let ((wx_px, wy_px), (ww_px, wh_px)) = work_area_px;
    let wx = f64::from(wx_px) / scale;
    let wy = f64::from(wy_px) / scale;
    let ww = f64::from(ww_px) / scale;
    let wh = f64::from(wh_px) / scale;
    let inset_x = (wx - dx).clamp(0.0, (dw - 1.0).max(0.0));
    let inset_y = (wy - dy).clamp(0.0, (dh - 1.0).max(0.0));
    let width = ww.clamp(1.0, (dw - inset_x).max(1.0));
    let height = wh.clamp(1.0, (dh - inset_y).max(1.0));
    (inset_x, inset_y, width, height)
}

pub fn init_process() {
    #[cfg(unix)]
    unsafe {
        libc::setlocale(libc::LC_TIME, c"".as_ptr());
    }
    #[cfg(windows)]
    win_impl::attach_console_if_needed();
}

pub fn default_command_when_no_args() -> &'static str {
    #[cfg(target_os = "linux")]
    {
        "help"
    }
    #[cfg(not(target_os = "linux"))]
    {
        "run"
    }
}

pub fn settings_path() -> Option<PathBuf> {
    #[cfg(target_os = "linux")]
    {
        let config = std::env::var_os("XDG_CONFIG_HOME")
            .filter(|s| !s.is_empty())
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("HOME")
                    .filter(|s| !s.is_empty())
                    .map(|h| PathBuf::from(h).join(".config"))
            });
        config.map(|c| c.join("snowfall").join("settings"))
    }
    #[cfg(target_os = "macos")]
    {
        if let Some(xdg) = std::env::var_os("XDG_CONFIG_HOME").filter(|s| !s.is_empty()) {
            return Some(PathBuf::from(xdg).join("snowfall").join("settings"));
        }
        std::env::var_os("HOME").filter(|s| !s.is_empty()).map(|h| {
            PathBuf::from(h)
                .join("Library")
                .join("Application Support")
                .join("Snowfall")
                .join("settings")
        })
    }
    #[cfg(windows)]
    {
        std::env::var_os("APPDATA")
            .filter(|s| !s.is_empty())
            .or_else(|| std::env::var_os("LOCALAPPDATA").filter(|s| !s.is_empty()))
            .map(|base| PathBuf::from(base).join("Snowfall").join("settings"))
    }
}

pub fn runtime_dir() -> Option<PathBuf> {
    #[cfg(target_os = "linux")]
    {
        std::env::var_os("XDG_RUNTIME_DIR")
            .filter(|s| !s.is_empty())
            .map(PathBuf::from)
    }
    #[cfg(target_os = "macos")]
    {
        use std::os::unix::fs::{DirBuilderExt, MetadataExt};
        let uid = unsafe { libc::getuid() };
        let dir = std::env::temp_dir().join(format!("snowfall-{uid}"));
        let _ = std::fs::DirBuilder::new().mode(0o700).create(&dir);
        let meta = std::fs::symlink_metadata(&dir).ok()?;
        if meta.is_dir() && meta.uid() == uid && (meta.mode() & 0o077) == 0 {
            Some(dir)
        } else {
            None
        }
    }
    #[cfg(windows)]
    {
        let base = std::env::var_os("LOCALAPPDATA")
            .filter(|s| !s.is_empty())
            .map(PathBuf::from)?;
        let dir = base.join("Snowfall");
        std::fs::create_dir_all(&dir).ok()?;
        Some(dir)
    }
}

pub fn pid_alive(pid: u32) -> bool {
    if pid == 0 {
        return false;
    }
    #[cfg(unix)]
    {
        let rc = unsafe { libc::kill(pid as libc::pid_t, 0) };
        rc == 0 || std::io::Error::last_os_error().raw_os_error() != Some(libc::ESRCH)
    }
    #[cfg(windows)]
    {
        win_impl::pid_alive(pid)
    }
}

pub fn local_clock_minute() -> i64 {
    #[cfg(unix)]
    {
        let now = unsafe { libc::time(std::ptr::null_mut()) };
        #[allow(clippy::unnecessary_cast)]
        let secs = now as i64;
        secs.div_euclid(60)
    }
    #[cfg(windows)]
    {
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| (d.as_secs() / 60) as i64)
            .unwrap_or(0)
    }
}

pub fn format_local_clock(clock_24h: bool) -> (String, String) {
    #[cfg(unix)]
    {
        let now = unsafe { libc::time(std::ptr::null_mut()) };
        format_local_clock_at(now, clock_24h)
    }
    #[cfg(windows)]
    {
        win_impl::format_local_clock(clock_24h)
    }
}

#[cfg(unix)]
pub fn format_local_clock_at(now: libc::time_t, clock_24h: bool) -> (String, String) {
    let mut tm: libc::tm = unsafe { std::mem::zeroed() };
    unsafe {
        libc::localtime_r(&now, &mut tm);
    }
    let mut tbuf = [0u8; 32];
    let mut dbuf = [0u8; 64];
    let fmt = if clock_24h { c"%H:%M" } else { c"%I:%M %p" };
    let tlen = unsafe {
        libc::strftime(
            tbuf.as_mut_ptr() as *mut libc::c_char,
            tbuf.len(),
            fmt.as_ptr(),
            &tm,
        )
    };
    let dlen = unsafe {
        libc::strftime(
            dbuf.as_mut_ptr() as *mut libc::c_char,
            dbuf.len(),
            c"%A, %B %-d".as_ptr(),
            &tm,
        )
    };
    let time_raw = String::from_utf8_lossy(&tbuf[..tlen]);
    let time_s = if clock_24h {
        time_raw.to_string()
    } else {
        time_raw.trim_start_matches('0').to_string()
    };
    let date_s = String::from_utf8_lossy(&dbuf[..dlen]).to_string();
    (time_s, date_s)
}

#[cfg_attr(not(any(windows, test)), allow(dead_code))]
pub(crate) fn format_ymd_hm(
    weekday: usize,
    month: usize,
    day: u16,
    hour: u16,
    minute: u16,
    clock_24h: bool,
) -> (String, String) {
    const DAYS: [&str; 7] = [
        "Sunday",
        "Monday",
        "Tuesday",
        "Wednesday",
        "Thursday",
        "Friday",
        "Saturday",
    ];
    const MONTHS: [&str; 12] = [
        "January",
        "February",
        "March",
        "April",
        "May",
        "June",
        "July",
        "August",
        "September",
        "October",
        "November",
        "December",
    ];
    let time_s = if clock_24h {
        format!("{hour:02}:{minute:02}")
    } else {
        let (h12, suffix) = match hour {
            0 => (12, "AM"),
            1..=11 => (hour, "AM"),
            12 => (12, "PM"),
            _ => (hour - 12, "PM"),
        };
        format!("{h12}:{minute:02} {suffix}")
    };
    let wd = DAYS.get(weekday).copied().unwrap_or("");
    let mo = MONTHS.get(month.saturating_sub(1)).copied().unwrap_or("");
    let date_s = format!("{wd}, {mo} {day}");
    (time_s, date_s)
}

#[cfg(not(target_os = "linux"))]
pub fn spawn_screensaver_detached() {
    let Ok(exe) = std::env::current_exe() else {
        return;
    };
    let mut cmd = Command::new(exe);
    cmd.arg("screensaver")
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null());
    #[cfg(unix)]
    {
        use std::os::unix::process::CommandExt;
        unsafe {
            cmd.pre_exec(|| {
                libc::setsid();
                Ok(())
            });
        }
    }
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        cmd.creation_flags(CREATE_NO_WINDOW);
    }
    let _ = cmd.spawn();
}

pub fn compute_layout(
    snap: &DesktopSnapshot,
    output_name: &str,
    geom: DisplayGeom,
    lw: f64,
    lh: f64,
    screensaver: bool,
) -> Layout {
    #[cfg(target_os = "linux")]
    {
        let _ = geom;
        crate::hypr::layout(snap, output_name, lw, lh, screensaver, screensaver)
    }
    #[cfg(not(target_os = "linux"))]
    {
        let _ = output_name;
        compute_native_layout(snap, geom, lw, lh, screensaver, cfg!(target_os = "macos"))
    }
}

#[cfg(any(not(target_os = "linux"), test))]
fn compute_native_layout(
    snap: &NativeSnapshot,
    geom: DisplayGeom,
    lw: f64,
    lh: f64,
    screensaver: bool,
    logical_desktop_coords: bool,
) -> Layout {
    if snap.displays.is_empty() {
        return Layout::default();
    }
    let scale = geom.scale.max(0.1);
    let matched = geom
        .id
        .and_then(|id| snap.displays.iter().find(|d| d.id == id))
        .or_else(|| {
            // On macOS, CoreGraphics coordinates are in logical points while winit reports
            // physical desktop pixels; on Windows, Win32 coordinates are physical pixels.
            let pos_inv = if logical_desktop_coords {
                1.0 / scale
            } else {
                1.0
            };
            let target_x = f64::from(geom.position.0) * pos_inv;
            let target_y = f64::from(geom.position.1) * pos_inv;
            let target_w = if logical_desktop_coords {
                f64::from(geom.phys_size.0) / scale
            } else {
                f64::from(geom.phys_size.0)
            };
            let target_h = if logical_desktop_coords {
                f64::from(geom.phys_size.1) / scale
            } else {
                f64::from(geom.phys_size.1)
            };
            snap.displays.iter().min_by(|a, b| {
                let score = |d: &NativeDisplay| {
                    let dw = d.screen.right - d.screen.x;
                    let dh = d.screen.bottom - d.screen.y;
                    (d.screen.x - target_x).abs()
                        + (d.screen.y - target_y).abs()
                        + (dw - target_w).abs()
                        + (dh - target_h).abs()
                };
                score(a).total_cmp(&score(b))
            })
        });

    let Some(display) = matched else {
        return Layout::default();
    };

    // Convert display and window coordinates into logical overlay space so ledges align 1:1
    // with SnowCompositor's logical coordinates.
    let inv = if logical_desktop_coords {
        1.0
    } else {
        1.0 / scale
    };
    let scale_rect = |r: Rect| Rect {
        x: r.x * inv,
        y: r.y * inv,
        right: r.right * inv,
        bottom: r.bottom * inv,
    };
    let _ = (lw, lh);
    let screen = scale_rect(display.screen);
    let work = if screensaver {
        screen
    } else if let Some((sw, sh)) = geom.surface_size {
        Rect {
            x: screen.x + geom.surface_origin_offset.0,
            y: screen.y + geom.surface_origin_offset.1,
            right: screen.x + geom.surface_origin_offset.0 + sw,
            bottom: screen.y + geom.surface_origin_offset.1 + sh,
        }
    } else {
        scale_rect(display.work)
    };
    let windows: Vec<Window> = snap
        .windows
        .iter()
        .map(|w| Window {
            id: w.id,
            r: scale_rect(w.r),
            maximized: w.maximized,
        })
        .collect();
    let mut out = snow::layout(screen, work, &windows, 1.0);
    // `snow::layout` expresses ledges relative to `work`. Translate into the overlay surface's
    // coordinate space (full `screen` on Windows/screensaver; `visibleFrame` on macOS desktop).
    let surf_x = screen.x + geom.surface_origin_offset.0;
    let surf_y = screen.y + geom.surface_origin_offset.1;
    let dx = work.x - surf_x;
    let dy = work.y - surf_y;
    if dx != 0.0 || dy != 0.0 {
        for ledge in &mut out.ledges {
            ledge.left += dx;
            ledge.right += dx;
            ledge.origin += dx;
            ledge.y += dy;
        }
    }
    if screensaver {
        out.hidden = false;
    }
    out
}

#[cfg(target_os = "macos")]
pub fn scan_native_desktop() -> Option<NativeSnapshot> {
    macos_impl::scan_desktop()
}

#[cfg(windows)]
pub fn scan_native_desktop() -> Option<NativeSnapshot> {
    win_impl::scan_desktop()
}

#[cfg(not(target_os = "linux"))]
pub const NATIVE_SCAN_INTERVAL: Duration = Duration::from_millis(350);

// ============================================================================
// macOS CoreGraphics window & display scanner
// ============================================================================
#[cfg(target_os = "macos")]
mod macos_impl {
    use std::ffi::{CStr, c_char, c_void};

    use super::{NativeDisplay, NativeSnapshot};
    use crate::snow::{Rect, Window};

    type CFTypeRef = *const c_void;
    type CFArrayRef = *const c_void;
    type CFDictionaryRef = *const c_void;
    type CFStringRef = *const c_void;
    type CFNumberRef = *const c_void;
    type CGDirectDisplayID = u32;

    #[repr(C)]
    #[derive(Clone, Copy, Default)]
    struct CGPoint {
        x: f64,
        y: f64,
    }

    #[repr(C)]
    #[derive(Clone, Copy, Default)]
    struct CGSize {
        width: f64,
        height: f64,
    }

    #[repr(C)]
    #[derive(Clone, Copy, Default)]
    struct CGRect {
        origin: CGPoint,
        size: CGSize,
    }

    const K_CG_WINDOW_LIST_OPTION_ON_SCREEN_ONLY: u32 = 1 << 0;
    const K_CG_WINDOW_LIST_EXCLUDE_DESKTOP_ELEMENTS: u32 = 1 << 4;
    const K_CF_NUMBER_SINT32_TYPE: isize = 3;
    const K_CF_NUMBER_SINT64_TYPE: isize = 4;
    const K_CF_NUMBER_FLOAT64_TYPE: isize = 6;
    const K_CF_STRING_ENCODING_UTF8: u32 = 0x0800_0100;

    #[link(name = "CoreGraphics", kind = "framework")]
    unsafe extern "C" {
        static kCGWindowLayer: CFStringRef;
        static kCGWindowAlpha: CFStringRef;
        static kCGWindowOwnerPID: CFStringRef;
        static kCGWindowOwnerName: CFStringRef;
        static kCGWindowNumber: CFStringRef;
        static kCGWindowBounds: CFStringRef;

        fn CGGetActiveDisplayList(
            max_displays: u32,
            active_displays: *mut CGDirectDisplayID,
            display_count: *mut u32,
        ) -> i32;
        fn CGDisplayBounds(display: CGDirectDisplayID) -> CGRect;
        fn CGWindowListCopyWindowInfo(option: u32, relative_to_window: u32) -> CFArrayRef;
        fn CGRectMakeWithDictionaryRepresentation(dict: CFDictionaryRef, rect: *mut CGRect)
        -> bool;
    }

    #[link(name = "CoreFoundation", kind = "framework")]
    unsafe extern "C" {
        fn CFArrayGetCount(the_array: CFArrayRef) -> isize;
        fn CFArrayGetValueAtIndex(the_array: CFArrayRef, idx: isize) -> *const c_void;
        fn CFDictionaryGetValue(the_dict: CFDictionaryRef, key: *const c_void) -> *const c_void;
        fn CFNumberGetValue(number: CFNumberRef, the_type: isize, value_ptr: *mut c_void) -> u8;
        fn CFStringGetCString(
            the_string: CFStringRef,
            buffer: *mut c_char,
            buffer_size: isize,
            encoding: u32,
        ) -> u8;
        fn CFRelease(cf: CFTypeRef);
    }

    struct CfReleaseGuard(CFTypeRef);
    impl Drop for CfReleaseGuard {
        fn drop(&mut self) {
            if !self.0.is_null() {
                unsafe { CFRelease(self.0) };
            }
        }
    }

    unsafe fn dict_i32(dict: CFDictionaryRef, key: CFStringRef) -> Option<i32> {
        let val = unsafe { CFDictionaryGetValue(dict, key) };
        if val.is_null() {
            return None;
        }
        let mut out: i32 = 0;
        let ok = unsafe {
            CFNumberGetValue(val, K_CF_NUMBER_SINT32_TYPE, (&mut out as *mut i32).cast())
        };
        (ok != 0).then_some(out)
    }

    unsafe fn dict_u64(dict: CFDictionaryRef, key: CFStringRef) -> Option<u64> {
        let val = unsafe { CFDictionaryGetValue(dict, key) };
        if val.is_null() {
            return None;
        }
        let mut out: i64 = 0;
        let ok = unsafe {
            CFNumberGetValue(val, K_CF_NUMBER_SINT64_TYPE, (&mut out as *mut i64).cast())
        };
        (ok != 0 && out >= 0).then_some(out as u64)
    }

    unsafe fn dict_f64(dict: CFDictionaryRef, key: CFStringRef) -> Option<f64> {
        let val = unsafe { CFDictionaryGetValue(dict, key) };
        if val.is_null() {
            return None;
        }
        let mut out: f64 = 0.0;
        let ok = unsafe {
            CFNumberGetValue(val, K_CF_NUMBER_FLOAT64_TYPE, (&mut out as *mut f64).cast())
        };
        (ok != 0).then_some(out)
    }

    unsafe fn dict_str(
        dict: CFDictionaryRef,
        key: CFStringRef,
        buf: &mut [u8; 128],
    ) -> Option<&str> {
        let val = unsafe { CFDictionaryGetValue(dict, key) };
        if val.is_null() {
            return None;
        }
        let ok = unsafe {
            CFStringGetCString(
                val,
                buf.as_mut_ptr().cast::<c_char>(),
                buf.len() as isize,
                K_CF_STRING_ENCODING_UTF8,
            )
        };
        if ok == 0 {
            return None;
        }
        unsafe { CStr::from_ptr(buf.as_ptr().cast::<c_char>()) }
            .to_str()
            .ok()
    }

    pub fn scan_desktop() -> Option<NativeSnapshot> {
        let mut ids = [0u32; 16];
        let mut count = 0u32;
        let rc = unsafe { CGGetActiveDisplayList(ids.len() as u32, ids.as_mut_ptr(), &mut count) };
        if rc != 0 || count == 0 {
            return None;
        }
        let mut displays = Vec::with_capacity(count as usize);
        for &id in &ids[..(count as usize).min(ids.len())] {
            let b = unsafe { CGDisplayBounds(id) };
            let screen = Rect {
                x: b.origin.x,
                y: b.origin.y,
                right: b.origin.x + b.size.width,
                bottom: b.origin.y + b.size.height,
            };
            displays.push(NativeDisplay {
                id: u64::from(id),
                screen,
                work: screen,
            });
        }

        let self_pid = std::process::id() as i32;
        let mut windows = Vec::new();
        let arr = unsafe {
            CGWindowListCopyWindowInfo(
                K_CG_WINDOW_LIST_OPTION_ON_SCREEN_ONLY | K_CG_WINDOW_LIST_EXCLUDE_DESKTOP_ELEMENTS,
                0,
            )
        };
        if !arr.is_null() {
            let _guard = CfReleaseGuard(arr);
            let n = unsafe { CFArrayGetCount(arr) };
            let mut owner_buf = [0u8; 128];
            for i in 0..n {
                let dict = unsafe { CFArrayGetValueAtIndex(arr, i) };
                if dict.is_null() {
                    continue;
                }
                let layer = unsafe { dict_i32(dict, kCGWindowLayer) }.unwrap_or(-1);
                if layer != 0 {
                    continue;
                }
                let alpha = unsafe { dict_f64(dict, kCGWindowAlpha) }.unwrap_or(1.0);
                if alpha < 0.03 {
                    continue;
                }
                let pid = unsafe { dict_i32(dict, kCGWindowOwnerPID) }.unwrap_or(0);
                if pid == self_pid {
                    continue;
                }
                if let Some(owner) = unsafe { dict_str(dict, kCGWindowOwnerName, &mut owner_buf) }
                    && matches!(
                        owner,
                        "Window Server" | "Wallpaper" | "Dock" | "Control Center"
                    )
                {
                    continue;
                }
                let bounds_dict = unsafe { CFDictionaryGetValue(dict, kCGWindowBounds) };
                if bounds_dict.is_null() {
                    continue;
                }
                let mut cg_rect = CGRect::default();
                if !unsafe { CGRectMakeWithDictionaryRepresentation(bounds_dict, &mut cg_rect) } {
                    continue;
                }
                let id = unsafe { dict_u64(dict, kCGWindowNumber) }.unwrap_or(0);
                windows.push(Window {
                    id,
                    r: Rect {
                        x: cg_rect.origin.x,
                        y: cg_rect.origin.y,
                        right: cg_rect.origin.x + cg_rect.size.width,
                        bottom: cg_rect.origin.y + cg_rect.size.height,
                    },
                    maximized: false,
                });
            }
        }

        Some(NativeSnapshot { displays, windows })
    }
}

// ============================================================================
// Windows Win32 IPC, console, process liveness, clock, & window scanner
// ============================================================================
#[cfg(windows)]
pub mod win_impl {
    use std::ffi::c_void;
    use std::fs;
    use std::net::{SocketAddr, UdpSocket};
    use std::os::windows::ffi::OsStrExt;
    use std::os::windows::process::CommandExt;
    use std::path::PathBuf;
    use std::process::{Command, Stdio};
    use std::sync::Arc;
    use std::sync::atomic::{AtomicBool, Ordering};
    use std::time::{Duration, Instant};

    use super::{NativeDisplay, NativeSnapshot, format_ymd_hm, runtime_dir};
    use crate::snow::{Rect, Window};

    const PROCESS_QUERY_LIMITED_INFORMATION: u32 = 0x1000;
    const STILL_ACTIVE: u32 = 259;
    const ERROR_ACCESS_DENIED: u32 = 5;
    const ERROR_ALREADY_EXISTS: u32 = 183;
    const MOVEFILE_REPLACE_EXISTING: u32 = 0x0000_0001;
    const BCRYPT_USE_SYSTEM_PREFERRED_RNG: u32 = 0x0000_0002;
    const STD_OUTPUT_HANDLE: u32 = 0xFFFF_FFF5;
    const ATTACH_PARENT_PROCESS: u32 = 0xFFFF_FFFF;

    const GWL_STYLE: i32 = -16;
    const GWL_EXSTYLE: i32 = -20;
    const WS_CAPTION: isize = 0x00C0_0000;
    const WS_EX_TOOLWINDOW: isize = 0x0000_0080;
    const WS_EX_NOACTIVATE: isize = 0x0800_0000;
    const WS_EX_TRANSPARENT: isize = 0x0000_0020;
    const WS_EX_LAYERED: isize = 0x0008_0000;
    const LWA_ALPHA: u32 = 0x0000_0002;
    const DWMWA_EXTENDED_FRAME_BOUNDS: u32 = 9;
    const DWMWA_CLOAKED: u32 = 14;

    static CTRL_STOP: AtomicBool = AtomicBool::new(false);

    #[repr(C)]
    struct SystemTimeWin {
        year: u16,
        month: u16,
        day_of_week: u16,
        day: u16,
        hour: u16,
        minute: u16,
        second: u16,
        milliseconds: u16,
    }

    #[repr(C)]
    #[derive(Clone, Copy, Default)]
    struct RectWin {
        left: i32,
        top: i32,
        right: i32,
        bottom: i32,
    }

    #[repr(C)]
    struct MonitorInfo {
        cb_size: u32,
        rc_monitor: RectWin,
        rc_work: RectWin,
        dw_flags: u32,
    }

    #[link(name = "kernel32")]
    unsafe extern "system" {
        fn GetLocalTime(st: *mut SystemTimeWin);
        fn OpenProcess(access: u32, inherit: i32, pid: u32) -> isize;
        fn GetExitCodeProcess(handle: isize, code: *mut u32) -> i32;
        fn CloseHandle(handle: isize) -> i32;
        fn GetLastError() -> u32;
        fn CreateMutexW(attrs: *const c_void, initial_owner: i32, name: *const u16) -> isize;
        fn SetConsoleCtrlHandler(
            handler: Option<unsafe extern "system" fn(u32) -> i32>,
            add: i32,
        ) -> i32;
        fn GetStdHandle(which: u32) -> isize;
        fn AttachConsole(pid: u32) -> i32;
        fn MoveFileExW(existing: *const u16, new: *const u16, flags: u32) -> i32;
    }

    #[link(name = "bcrypt")]
    unsafe extern "system" {
        fn BCryptGenRandom(alg: *mut c_void, buf: *mut u8, len: u32, flags: u32) -> i32;
    }

    #[link(name = "user32")]
    unsafe extern "system" {
        fn EnumDisplayMonitors(
            hdc: isize,
            clip: *const RectWin,
            cb: unsafe extern "system" fn(isize, isize, *mut RectWin, isize) -> i32,
            data: isize,
        ) -> i32;
        fn GetMonitorInfoW(monitor: isize, info: *mut MonitorInfo) -> i32;
        fn EnumWindows(cb: unsafe extern "system" fn(isize, isize) -> i32, lparam: isize) -> i32;
        fn IsWindowVisible(hwnd: isize) -> i32;
        fn IsIconic(hwnd: isize) -> i32;
        fn IsZoomed(hwnd: isize) -> i32;
        fn GetShellWindow() -> isize;
        fn GetWindowThreadProcessId(hwnd: isize, pid: *mut u32) -> u32;
        fn GetWindowLongPtrW(hwnd: isize, index: i32) -> isize;
        fn GetLayeredWindowAttributes(
            hwnd: isize,
            key: *mut u32,
            alpha: *mut u8,
            flags: *mut u32,
        ) -> i32;
        fn GetClassNameW(hwnd: isize, buf: *mut u16, max: i32) -> i32;
        fn GetWindowRect(hwnd: isize, rect: *mut RectWin) -> i32;
    }

    #[link(name = "dwmapi")]
    unsafe extern "system" {
        fn DwmGetWindowAttribute(hwnd: isize, attr: u32, val: *mut c_void, size: u32) -> i32;
    }

    pub fn attach_console_if_needed() {
        if std::env::args_os().len() <= 1 {
            return;
        }
        let h = unsafe { GetStdHandle(STD_OUTPUT_HANDLE) };
        if h == 0 || h == -1 {
            unsafe {
                AttachConsole(ATTACH_PARENT_PROCESS);
            }
        }
    }

    pub fn format_local_clock(clock_24h: bool) -> (String, String) {
        let mut st = SystemTimeWin {
            year: 0,
            month: 0,
            day_of_week: 0,
            day: 0,
            hour: 0,
            minute: 0,
            second: 0,
            milliseconds: 0,
        };
        unsafe { GetLocalTime(&mut st) };
        format_ymd_hm(
            usize::from(st.day_of_week),
            usize::from(st.month),
            st.day,
            st.hour,
            st.minute,
            clock_24h,
        )
    }

    pub fn pid_alive(pid: u32) -> bool {
        let handle = unsafe { OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, 0, pid) };
        if handle == 0 {
            return unsafe { GetLastError() } == ERROR_ACCESS_DENIED;
        }
        let mut exit_code: u32 = 0;
        let ok = unsafe { GetExitCodeProcess(handle, &mut exit_code) } != 0;
        unsafe { CloseHandle(handle) };
        ok && exit_code == STILL_ACTIVE
    }

    unsafe extern "system" fn on_ctrl(_ctrl_type: u32) -> i32 {
        CTRL_STOP.store(true, Ordering::Relaxed);
        1
    }

    pub fn install_ctrl_handler() {
        CTRL_STOP.store(false, Ordering::Relaxed);
        unsafe {
            SetConsoleCtrlHandler(Some(on_ctrl), 1);
        }
    }

    pub fn clear_ctrl_handler() {
        unsafe {
            SetConsoleCtrlHandler(Some(on_ctrl), 0);
        }
    }

    pub fn ctrl_stopped() -> bool {
        CTRL_STOP.load(Ordering::Relaxed)
    }

    pub struct SingleInstanceGuard(isize);
    impl Drop for SingleInstanceGuard {
        fn drop(&mut self) {
            if self.0 != 0 {
                unsafe { CloseHandle(self.0) };
            }
        }
    }

    pub fn acquire_single_instance() -> Option<SingleInstanceGuard> {
        let name: Vec<u16> = "Local\\SnowfallRuneDaemon\0".encode_utf16().collect();
        let h = unsafe { CreateMutexW(std::ptr::null(), 1, name.as_ptr()) };
        if h == 0 {
            return None;
        }
        if unsafe { GetLastError() } == ERROR_ALREADY_EXISTS {
            unsafe { CloseHandle(h) };
            return None;
        }
        Some(SingleInstanceGuard(h))
    }

    fn ctl_path() -> Option<PathBuf> {
        runtime_dir().map(|d| d.join("snowfall.ctl"))
    }

    fn make_token() -> Option<String> {
        let mut bytes = [0u8; 16];
        let status = unsafe {
            BCryptGenRandom(
                std::ptr::null_mut(),
                bytes.as_mut_ptr(),
                bytes.len() as u32,
                BCRYPT_USE_SYSTEM_PREFERRED_RNG,
            )
        };
        if status < 0 {
            return None;
        }
        let mut hex = String::with_capacity(bytes.len() * 2);
        for b in bytes {
            use std::fmt::Write as _;
            let _ = write!(&mut hex, "{b:02x}");
        }
        Some(hex)
    }

    fn write_file_atomic(path: &std::path::Path, content: &str) -> bool {
        let tmp = path.with_extension(format!("ctl.{}.tmp", std::process::id()));
        if fs::write(&tmp, content).is_err() {
            return false;
        }
        let src: Vec<u16> = tmp
            .as_os_str()
            .encode_wide()
            .chain(std::iter::once(0))
            .collect();
        let dst: Vec<u16> = path
            .as_os_str()
            .encode_wide()
            .chain(std::iter::once(0))
            .collect();
        let ok = unsafe { MoveFileExW(src.as_ptr(), dst.as_ptr(), MOVEFILE_REPLACE_EXISTING) } != 0;
        if !ok {
            let _ = fs::remove_file(&tmp);
        }
        ok
    }

    pub struct WinControl {
        pub sock: Arc<UdpSocket>,
        pub token: String,
        path: PathBuf,
    }

    impl WinControl {
        pub fn bind() -> Option<Self> {
            let path = ctl_path()?;
            let sock = UdpSocket::bind("127.0.0.1:0").ok()?;
            let port = sock.local_addr().ok()?.port();
            let _ = sock.set_read_timeout(Some(Duration::from_millis(250)));
            let token = make_token()?;
            if !write_file_atomic(&path, &format!("{port} {token}\n")) {
                return None;
            }
            Some(Self {
                sock: Arc::new(sock),
                token,
                path,
            })
        }
    }

    impl Drop for WinControl {
        fn drop(&mut self) {
            let _ = fs::remove_file(&self.path);
        }
    }

    fn read_endpoint() -> Option<(SocketAddr, String)> {
        let text = fs::read_to_string(ctl_path()?).ok()?;
        let mut parts = text.split_whitespace();
        let port: u16 = parts.next()?.parse().ok()?;
        let token = parts.next()?.to_owned();
        if token.len() < 16 {
            return None;
        }
        Some((SocketAddr::from(([127, 0, 0, 1], port)), token))
    }

    pub fn send_command(cmd: &str) -> bool {
        let Some((addr, token)) = read_endpoint() else {
            return false;
        };
        let Ok(sock) = UdpSocket::bind("127.0.0.1:0") else {
            return false;
        };
        let _ = sock.set_read_timeout(Some(Duration::from_millis(250)));
        let payload = format!("{token} {cmd}");
        if sock.send_to(payload.as_bytes(), addr).is_err() {
            return false;
        }
        let mut reply = [0u8; 16];
        match sock.recv(&mut reply) {
            Ok(n) => &reply[..n] == b"ok",
            Err(_) => false,
        }
    }

    pub fn status_running() -> bool {
        send_command("ping")
    }

    pub fn start_background() -> i32 {
        if status_running() {
            println!("Snowfall is running. Use `snowfall-rune pause` or `snowfall-rune quit`.");
            return 0;
        }
        let Some(runtime) = runtime_dir() else {
            eprintln!("Could not determine Snowfall runtime directory.");
            return 1;
        };
        let log_path = runtime.join("snowfall.log");
        let Ok(log) = fs::File::create(&log_path) else {
            eprintln!("Could not open {}", log_path.display());
            return 1;
        };
        let Ok(log_err) = log.try_clone() else {
            return 1;
        };
        let Ok(exe) = std::env::current_exe() else {
            return 1;
        };
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        let Ok(mut child) = Command::new(exe)
            .arg("run")
            .stdin(Stdio::null())
            .stdout(Stdio::from(log))
            .stderr(Stdio::from(log_err))
            .creation_flags(CREATE_NO_WINDOW)
            .spawn()
        else {
            eprintln!("Could not start Snowfall.");
            return 1;
        };
        let start = Instant::now();
        while start.elapsed() < Duration::from_millis(2500) {
            std::thread::sleep(Duration::from_millis(100));
            if status_running() {
                println!("Snowfall started. Use the tray icon or `snowfall-rune quit`.");
                return 0;
            }
            if let Ok(Some(_)) = child.try_wait() {
                break;
            }
        }
        if let Ok(content) = fs::read_to_string(&log_path) {
            eprint!("{content}");
        }
        1
    }

    pub fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
        if a.len() != b.len() {
            return false;
        }
        let mut diff = 0u8;
        for (&x, &y) in a.iter().zip(b.iter()) {
            diff |= x ^ y;
        }
        diff == 0
    }

    fn rect_from_win(r: RectWin) -> Rect {
        Rect {
            x: f64::from(r.left),
            y: f64::from(r.top),
            right: f64::from(r.right),
            bottom: f64::from(r.bottom),
        }
    }

    unsafe extern "system" fn enum_monitor(
        monitor: isize,
        _hdc: isize,
        _clip: *mut RectWin,
        data: isize,
    ) -> i32 {
        let list = unsafe { &mut *(data as *mut Vec<NativeDisplay>) };
        let mut mi = MonitorInfo {
            cb_size: std::mem::size_of::<MonitorInfo>() as u32,
            rc_monitor: RectWin::default(),
            rc_work: RectWin::default(),
            dw_flags: 0,
        };
        if unsafe { GetMonitorInfoW(monitor, &mut mi) } != 0 {
            list.push(NativeDisplay {
                id: monitor as u64,
                screen: rect_from_win(mi.rc_monitor),
                work: rect_from_win(mi.rc_work),
            });
        }
        1
    }

    struct WinScanCtx {
        self_pid: u32,
        shell_hwnd: isize,
        windows: Vec<Window>,
    }

    unsafe extern "system" fn enum_window(hwnd: isize, lparam: isize) -> i32 {
        let ctx = unsafe { &mut *(lparam as *mut WinScanCtx) };
        if unsafe { IsWindowVisible(hwnd) } == 0
            || unsafe { IsIconic(hwnd) } != 0
            || hwnd == ctx.shell_hwnd
        {
            return 1;
        }
        let mut pid = 0u32;
        unsafe { GetWindowThreadProcessId(hwnd, &mut pid) };
        if pid == ctx.self_pid {
            return 1;
        }
        let ex_style = unsafe { GetWindowLongPtrW(hwnd, GWL_EXSTYLE) };
        if (ex_style & (WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE | WS_EX_TRANSPARENT)) != 0 {
            return 1;
        }
        if (ex_style & WS_EX_LAYERED) != 0 {
            let mut alpha = 255u8;
            let mut flags = 0u32;
            if unsafe {
                GetLayeredWindowAttributes(hwnd, std::ptr::null_mut(), &mut alpha, &mut flags)
            } != 0
                && (flags & LWA_ALPHA) != 0
                && alpha < 8
            {
                return 1;
            }
        }
        let mut class_buf = [0u16; 128];
        let len = unsafe { GetClassNameW(hwnd, class_buf.as_mut_ptr(), class_buf.len() as i32) };
        if len > 0 {
            let class_name = String::from_utf16_lossy(&class_buf[..len as usize]);
            if matches!(
                class_name.as_str(),
                "Progman" | "WorkerW" | "Shell_TrayWnd" | "Shell_SecondaryTrayWnd" | "#32768"
            ) {
                return 1;
            }
        }
        let mut cloaked = 0u32;
        if unsafe {
            DwmGetWindowAttribute(
                hwnd,
                DWMWA_CLOAKED,
                (&mut cloaked as *mut u32).cast(),
                std::mem::size_of::<u32>() as u32,
            )
        } >= 0
            && cloaked != 0
        {
            return 1;
        }
        let mut r = RectWin::default();
        let hr = unsafe {
            DwmGetWindowAttribute(
                hwnd,
                DWMWA_EXTENDED_FRAME_BOUNDS,
                (&mut r as *mut RectWin).cast(),
                std::mem::size_of::<RectWin>() as u32,
            )
        };
        if hr < 0 && unsafe { GetWindowRect(hwnd, &mut r) } == 0 {
            return 1;
        }
        let style = unsafe { GetWindowLongPtrW(hwnd, GWL_STYLE) };
        let normal_max = unsafe { IsZoomed(hwnd) } != 0 && (style & WS_CAPTION) == WS_CAPTION;
        ctx.windows.push(Window {
            id: hwnd as u64,
            r: rect_from_win(r),
            maximized: normal_max,
        });
        1
    }

    pub fn scan_desktop() -> Option<NativeSnapshot> {
        let mut displays: Vec<NativeDisplay> = Vec::new();
        unsafe {
            EnumDisplayMonitors(
                0,
                std::ptr::null(),
                enum_monitor,
                (&mut displays as *mut Vec<NativeDisplay>) as isize,
            );
        }
        if displays.is_empty() {
            return None;
        }
        let mut ctx = WinScanCtx {
            self_pid: std::process::id(),
            shell_hwnd: unsafe { GetShellWindow() },
            windows: Vec::new(),
        };
        unsafe {
            EnumWindows(enum_window, (&mut ctx as *mut WinScanCtx) as isize);
        }
        Some(NativeSnapshot {
            displays,
            windows: ctx.windows,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn clock_formatting_handles_12h_and_24h() {
        assert_eq!(
            format_ymd_hm(3, 12, 16, 0, 5, false),
            ("12:05 AM".to_owned(), "Wednesday, December 16".to_owned())
        );
        assert_eq!(
            format_ymd_hm(3, 12, 16, 0, 5, true),
            ("00:05".to_owned(), "Wednesday, December 16".to_owned())
        );
        assert_eq!(
            format_ymd_hm(5, 12, 25, 12, 0, false),
            ("12:00 PM".to_owned(), "Friday, December 25".to_owned())
        );
        assert_eq!(
            format_ymd_hm(5, 12, 25, 17, 42, false),
            ("5:42 PM".to_owned(), "Friday, December 25".to_owned())
        );
        assert_eq!(
            format_ymd_hm(5, 12, 25, 17, 42, true),
            ("17:42".to_owned(), "Friday, December 25".to_owned())
        );
    }

    #[test]
    fn native_layout_keeps_windows_ledges_aligned_with_top_or_left_taskbar() {
        let snap = NativeSnapshot {
            displays: vec![NativeDisplay {
                id: 1,
                screen: Rect {
                    x: 0.0,
                    y: 0.0,
                    right: 1920.0,
                    bottom: 1080.0,
                },
                work: Rect {
                    x: 80.0,
                    y: 60.0,
                    right: 1920.0,
                    bottom: 1080.0,
                },
            }],
            windows: vec![Window {
                id: 42,
                r: Rect {
                    x: 200.0,
                    y: 160.0,
                    right: 1000.0,
                    bottom: 700.0,
                },
                maximized: false,
            }],
        };
        let geom = DisplayGeom {
            id: Some(1),
            position: (0, 0),
            phys_size: (1920, 1080),
            scale: 2.0,
            surface_origin_offset: (0.0, 0.0),
            surface_size: None,
        };
        let layout = compute_native_layout(&snap, geom, 960.0, 540.0, false, false);
        assert!(!layout.hidden);
        assert_eq!(layout.ledges.len(), 1);
        let ledge = layout.ledges[0];
        // Physical (200, 160) -> (1000, 700) at scale 2.0 -> logical x in [100, 500], y = 80
        // relative to the FullScreen overlay anchored at display.screen (0, 0).
        assert!((ledge.y - 80.0).abs() < 1e-6, "ledge.y = {}", ledge.y);
        assert!(
            (ledge.left - 106.0).abs() < 1e-6,
            "ledge.left = {}",
            ledge.left
        );
        assert!(
            (ledge.right - 494.0).abs() < 1e-6,
            "ledge.right = {}",
            ledge.right
        );
        assert!(
            (ledge.origin - 100.0).abs() < 1e-6,
            "ledge.origin = {}",
            ledge.origin
        );
    }

    #[test]
    fn native_layout_macos_fallback_matches_retina_secondary_display() {
        let snap = NativeSnapshot {
            displays: vec![
                NativeDisplay {
                    id: 10,
                    screen: Rect {
                        x: 0.0,
                        y: 0.0,
                        right: 1512.0,
                        bottom: 982.0,
                    },
                    work: Rect {
                        x: 0.0,
                        y: 0.0,
                        right: 1512.0,
                        bottom: 982.0,
                    },
                },
                NativeDisplay {
                    id: 20,
                    screen: Rect {
                        x: 1512.0,
                        y: 0.0,
                        right: 3432.0,
                        bottom: 1080.0,
                    },
                    work: Rect {
                        x: 1512.0,
                        y: 0.0,
                        right: 3432.0,
                        bottom: 1080.0,
                    },
                },
            ],
            windows: vec![Window {
                id: 99,
                r: Rect {
                    x: 1612.0,
                    y: 120.0,
                    right: 2212.0,
                    bottom: 600.0,
                },
                maximized: false,
            }],
        };
        // Winit reports physical position (3024, 0) for logical x = 1512 at scale 2.0.
        let geom = DisplayGeom {
            id: None,
            position: (3024, 0),
            phys_size: (3840, 2160),
            scale: 2.0,
            surface_origin_offset: (0.0, 0.0),
            surface_size: None,
        };
        let layout = compute_native_layout(&snap, geom, 1920.0, 1080.0, false, true);
        assert!(!layout.hidden);
        assert_eq!(layout.ledges.len(), 1);
        assert!((layout.ledges[0].origin - 100.0).abs() < 1e-6);
        assert!((layout.ledges[0].y - 120.0).abs() < 1e-6);
    }

    #[test]
    fn macos_work_area_keeps_overlay_below_menu_bar_and_aligns_ledges() {
        // Primary 1512x982 Retina (2x) display with 37pt menu bar and 65pt bottom Dock.
        let (ix, iy, w, h) =
            macos_work_area_rect([0.0, 0.0, 1512.0, 982.0], ((0, 74), (3024, 1760)), 2.0);
        assert!((ix - 0.0).abs() < 1e-6);
        assert!((iy - 37.0).abs() < 1e-6);
        assert!((w - 1512.0).abs() < 1e-6);
        assert!((h - 880.0).abs() < 1e-6);

        let display = NativeDisplay {
            id: 1,
            screen: Rect {
                x: 0.0,
                y: 0.0,
                right: 1512.0,
                bottom: 982.0,
            },
            work: Rect {
                x: 0.0,
                y: 0.0,
                right: 1512.0,
                bottom: 982.0,
            },
        };
        let geom = DisplayGeom {
            id: Some(1),
            position: (0, 0),
            phys_size: (3024, 1964),
            scale: 2.0,
            surface_origin_offset: (ix, iy),
            surface_size: Some((w, h)),
        };

        // Window at y=120pt in screen coordinates sits at y=83pt inside the visibleFrame overlay.
        let snap = NativeSnapshot {
            displays: vec![display.clone()],
            windows: vec![Window {
                id: 7,
                r: Rect {
                    x: 100.0,
                    y: 120.0,
                    right: 900.0,
                    bottom: 700.0,
                },
                maximized: false,
            }],
        };
        let layout = compute_native_layout(&snap, geom, w, h, false, true);
        assert!(!layout.hidden);
        assert_eq!(layout.ledges.len(), 1);
        assert!((layout.ledges[0].y - 83.0).abs() < 1e-6);

        // Maximized window below menu bar (y=37..917) must not hide the overlay.
        let max_snap = NativeSnapshot {
            displays: vec![display.clone()],
            windows: vec![Window {
                id: 8,
                r: Rect {
                    x: 0.0,
                    y: 37.0,
                    right: 1512.0,
                    bottom: 917.0,
                },
                maximized: false,
            }],
        };
        let max_layout = compute_native_layout(&max_snap, geom, w, h, false, true);
        assert!(!max_layout.hidden);
        assert!(max_layout.ledges.is_empty());

        // True fullscreen app (0..1512, 0..982) hides the overlay.
        let fs_snap = NativeSnapshot {
            displays: vec![display],
            windows: vec![Window {
                id: 9,
                r: Rect {
                    x: 0.0,
                    y: 0.0,
                    right: 1512.0,
                    bottom: 982.0,
                },
                maximized: false,
            }],
        };
        let fs_layout = compute_native_layout(&fs_snap, geom, w, h, false, true);
        assert!(fs_layout.hidden);
    }
}
