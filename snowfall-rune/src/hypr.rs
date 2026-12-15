use std::io::{Read, Write};
use std::os::unix::net::UnixStream;
use std::path::{Path, PathBuf};
use std::time::Duration;

use serde_json::Value;

use crate::snow::{self, Layout, Rect, Window};

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Snapshot {
    pub monitors: Vec<Value>,
    pub clients: Vec<Value>,
}

pub fn socket_path() -> Option<PathBuf> {
    let runtime = std::env::var_os("XDG_RUNTIME_DIR")?;
    let sig = std::env::var_os("HYPRLAND_INSTANCE_SIGNATURE")?;
    if runtime.is_empty() || sig.is_empty() {
        return None;
    }
    let mut p = PathBuf::from(runtime);
    p.push("hypr");
    p.push(sig);
    p.push(".socket.sock");
    Some(p)
}

fn query_json(sock_path: &Path, request: &str) -> Option<Value> {
    let mut stream = UnixStream::connect(sock_path).ok()?;
    let timeout = Some(Duration::from_millis(40));
    stream.set_read_timeout(timeout).ok()?;
    stream.set_write_timeout(timeout).ok()?;
    stream.write_all(request.as_bytes()).ok()?;

    let mut buf = Vec::with_capacity(16 * 1024);
    let mut chunk = [0u8; 8192];
    const MAX_BYTES: usize = 8 * 1024 * 1024;
    while buf.len() < MAX_BYTES {
        match stream.read(&mut chunk) {
            Ok(0) => break,
            Ok(n) => buf.extend_from_slice(&chunk[..n]),
            Err(_) => return None,
        }
    }
    serde_json::from_slice(&buf).ok()
}

pub fn scan(sock_path: &Path) -> Option<Snapshot> {
    let monitors = query_json(sock_path, "j/monitors")?.as_array()?.clone();
    let clients = query_json(sock_path, "j/clients")?.as_array()?.clone();
    Some(Snapshot { monitors, clients })
}

fn same_space(a: &Value, b: &Value) -> bool {
    if let (Some(ai), Some(bi)) = (a.get("id"), b.get("id")) {
        return ai == bi;
    }
    if let (Some(aa), Some(ba)) = (a.get("address"), b.get("address")) {
        return aa == ba;
    }
    matches!((a.get("name"), b.get("name")), (Some(an), Some(bn)) if an == bn)
}

/// Computes occlusion and window ledges for `output` using Hyprland logical coordinates.
/// If `ignore_reserved` is true (e.g. screensaver mode with `exclusive_zone = -1`),
/// coordinates start at the raw monitor origin instead of adding `reserved[0..2]`.
pub fn layout(
    data: &Snapshot,
    output: &str,
    width: f64,
    height: f64,
    ignore_reserved: bool,
    ignore_fullscreen: bool,
) -> Layout {
    for m in &data.monitors {
        let Some(name) = m.get("name").and_then(Value::as_str) else {
            continue;
        };
        if name != output {
            continue;
        }
        let mx = m.get("x").and_then(Value::as_f64).unwrap_or(0.0);
        let my = m.get("y").and_then(Value::as_f64).unwrap_or(0.0);
        let (rx, ry) = if ignore_reserved {
            (0.0, 0.0)
        } else {
            let res = m.get("reserved").and_then(Value::as_array);
            (
                res.and_then(|a| a.first())
                    .and_then(Value::as_f64)
                    .unwrap_or(0.0),
                res.and_then(|a| a.get(1))
                    .and_then(Value::as_f64)
                    .unwrap_or(0.0),
            )
        };
        let x = mx + rx;
        let y = my + ry;
        let area = Rect {
            x,
            y,
            right: x + width,
            bottom: y + height,
        };
        let Some(mon_id) = m.get("id") else {
            continue;
        };
        let Some(active_ws) = m.get("activeWorkspace") else {
            continue;
        };
        let special_ws = m.get("specialWorkspace");

        let mut visible: Vec<&Value> = Vec::new();
        for c in &data.clients {
            if !c.get("mapped").and_then(Value::as_bool).unwrap_or(true)
                || c.get("hidden").and_then(Value::as_bool).unwrap_or(false)
                || !c.get("visible").and_then(Value::as_bool).unwrap_or(true)
            {
                continue;
            }
            if c.get("monitor") != Some(mon_id) {
                continue;
            }
            let pinned = c.get("pinned").and_then(Value::as_bool).unwrap_or(false);
            let Some(ws) = c.get("workspace") else {
                continue;
            };
            if !pinned
                && !same_space(ws, active_ws)
                && !special_ws.is_some_and(|sw| same_space(ws, sw))
            {
                continue;
            }
            // Fullscreen is bit 2; maximized is bit 1.
            let fs = c.get("fullscreen").and_then(Value::as_i64).unwrap_or(0);
            if !ignore_fullscreen && (fs & 2) != 0 {
                return Layout {
                    hidden: true,
                    ledges: Vec::new(),
                };
            }
            visible.push(c);
        }

        visible.sort_by_key(|c| {
            let floating = c.get("floating").and_then(Value::as_bool).unwrap_or(false);
            let focus = c
                .get("focusHistoryID")
                .and_then(Value::as_i64)
                .unwrap_or(-1);
            (!floating, if focus < 0 { i64::MAX } else { focus })
        });

        let mut windows = Vec::with_capacity(visible.len());
        for c in visible {
            let Some(at) = c.get("at").and_then(Value::as_array) else {
                continue;
            };
            let Some(size) = c.get("size").and_then(Value::as_array) else {
                continue;
            };
            let (Some(l), Some(t)) = (
                at.first().and_then(Value::as_f64),
                at.get(1).and_then(Value::as_f64),
            ) else {
                continue;
            };
            let (Some(w), Some(h)) = (
                size.first().and_then(Value::as_f64),
                size.get(1).and_then(Value::as_f64),
            ) else {
                continue;
            };
            let addr = c.get("address").and_then(Value::as_str).unwrap_or("0");
            let id = u64::from_str_radix(addr.trim_start_matches("0x"), 16).unwrap_or(0);
            windows.push(Window {
                id,
                r: Rect {
                    x: l,
                    y: t,
                    right: l + w,
                    bottom: t + h,
                },
                maximized: true,
            });
        }
        return snow::layout(area, area, &windows, 1.0);
    }
    Layout::default()
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn hypr_layout_matches_reference() {
        let mut data = Snapshot {
            monitors: serde_json::from_value(json!([
                {"name":"eDP-1","id":4,"x":-1280,"y":0,"reserved":[0,30,0,0],"activeWorkspace":{"id":3}},
                {"name":"DP-1","id":5,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"address":"desk"}}
            ]))
            .unwrap(),
            clients: serde_json::from_value(json!([
                {"monitor":4,"workspace":{"id":3},"address":"0xff","at":[-1200,160],"size":[800,400]},
                {"monitor":4,"workspace":{"id":2},"fullscreen":2},
                {"monitor":5,"workspace":{"address":"desk"},"fullscreen":2}
            ]))
            .unwrap(),
        };
        let a = layout(&data, "eDP-1", 1280.0, 690.0, false, false);
        assert!(!a.hidden && a.ledges.len() == 1);
        assert_eq!(a.ledges[0].left, 86.0);
        assert_eq!(a.ledges[0].y, 130.0);
        assert!(layout(&data, "DP-1", 1920.0, 1080.0, false, false).hidden);
        // Screensaver ignores fullscreen hiding:
        assert!(!layout(&data, "DP-1", 1920.0, 1080.0, true, true).hidden);

        data.clients[0]["at"] = json!([-1280, 30]);
        data.clients[0]["size"] = json!([1280, 690]);
        data.clients[0]["fullscreen"] = json!(1);
        assert!(!layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
        data.clients[0]["fullscreen"] = json!(2);
        assert!(layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
        data.clients[0]["hidden"] = json!(true);
        assert!(!layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
    }
}
