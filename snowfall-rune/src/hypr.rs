#[cfg(target_os = "linux")]
use std::io::{Read, Write};
#[cfg(target_os = "linux")]
use std::os::unix::net::UnixStream;
#[cfg(target_os = "linux")]
use std::path::{Path, PathBuf};
#[cfg(target_os = "linux")]
use std::time::Duration;

use serde_json::Value;

use crate::snow::{self, Layout, Rect, Window};

#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct WorkspaceRef {
    pub id: Option<i64>,
    pub address: Option<String>,
    pub name: Option<String>,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Monitor {
    pub id: i64,
    pub name: String,
    pub x: f64,
    pub y: f64,
    pub width: f64,
    pub height: f64,
    pub scale: f64,
    pub transform: i64,
    pub reserved: [f64; 4],
    pub active_workspace: Option<WorkspaceRef>,
    pub special_workspace: Option<WorkspaceRef>,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Client {
    pub address_id: u64,
    pub monitor: Option<i64>,
    pub workspace: Option<WorkspaceRef>,
    pub at: Option<[f64; 2]>,
    pub size: Option<[f64; 2]>,
    pub mapped: bool,
    pub hidden: bool,
    pub visible: bool,
    pub pinned: bool,
    pub floating: bool,
    pub fullscreen: i64,
    pub focus_history_id: i64,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Snapshot {
    pub monitors: Vec<Monitor>,
    pub clients: Vec<Client>,
}

#[cfg(target_os = "linux")]
fn instance_dir() -> Option<PathBuf> {
    let runtime = std::env::var_os("XDG_RUNTIME_DIR")?;
    let sig = std::env::var_os("HYPRLAND_INSTANCE_SIGNATURE")?;
    if runtime.is_empty() || sig.is_empty() {
        return None;
    }
    let mut p = PathBuf::from(runtime);
    p.push("hypr");
    p.push(sig);
    Some(p)
}

#[cfg(target_os = "linux")]
pub fn socket_path() -> Option<PathBuf> {
    instance_dir().map(|mut p| {
        p.push(".socket.sock");
        p
    })
}

#[cfg(target_os = "linux")]
pub fn event_socket_path() -> Option<PathBuf> {
    instance_dir().map(|mut p| {
        p.push(".socket2.sock");
        p
    })
}

#[cfg(target_os = "linux")]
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

fn parse_workspace_ref(v: &Value) -> Option<WorkspaceRef> {
    let id = v.get("id").and_then(Value::as_i64);
    let address = v.get("address").and_then(Value::as_str).map(str::to_owned);
    let name = v.get("name").and_then(Value::as_str).map(str::to_owned);
    if id.is_none() && address.is_none() && name.is_none() {
        return None;
    }
    Some(WorkspaceRef { id, address, name })
}

fn parse_pair(v: Option<&Value>) -> Option<[f64; 2]> {
    let arr = v?.as_array()?;
    Some([arr.first()?.as_f64()?, arr.get(1)?.as_f64()?])
}

fn parse_reserved(v: Option<&Value>) -> [f64; 4] {
    let Some(arr) = v.and_then(Value::as_array) else {
        return [0.0; 4];
    };
    [
        arr.first().and_then(Value::as_f64).unwrap_or(0.0),
        arr.get(1).and_then(Value::as_f64).unwrap_or(0.0),
        arr.get(2).and_then(Value::as_f64).unwrap_or(0.0),
        arr.get(3).and_then(Value::as_f64).unwrap_or(0.0),
    ]
}

fn parse_monitor(v: &Value) -> Option<Monitor> {
    let id = v.get("id").and_then(Value::as_i64)?;
    let name = v.get("name").and_then(Value::as_str)?.to_owned();
    let special_workspace = v
        .get("specialWorkspace")
        .and_then(parse_workspace_ref)
        .filter(|ws| {
            !(ws.id == Some(0) && ws.address.is_none() && ws.name.as_deref() == Some(""))
        });
    Some(Monitor {
        id,
        name,
        x: v.get("x").and_then(Value::as_f64).unwrap_or(0.0),
        y: v.get("y").and_then(Value::as_f64).unwrap_or(0.0),
        width: v.get("width").and_then(Value::as_f64).unwrap_or(0.0),
        height: v.get("height").and_then(Value::as_f64).unwrap_or(0.0),
        scale: v.get("scale").and_then(Value::as_f64).unwrap_or(1.0),
        transform: v.get("transform").and_then(Value::as_i64).unwrap_or(0),
        reserved: parse_reserved(v.get("reserved")),
        active_workspace: v.get("activeWorkspace").and_then(parse_workspace_ref),
        special_workspace,
    })
}

fn parse_client(v: &Value) -> Client {
    let addr = v.get("address").and_then(Value::as_str).unwrap_or("0");
    let address_id = u64::from_str_radix(addr.trim_start_matches("0x"), 16).unwrap_or(0);
    Client {
        address_id,
        monitor: v.get("monitor").and_then(Value::as_i64),
        workspace: v.get("workspace").and_then(parse_workspace_ref),
        at: parse_pair(v.get("at")),
        size: parse_pair(v.get("size")),
        mapped: v.get("mapped").and_then(Value::as_bool).unwrap_or(true),
        hidden: v.get("hidden").and_then(Value::as_bool).unwrap_or(false),
        visible: v.get("visible").and_then(Value::as_bool).unwrap_or(true),
        pinned: v.get("pinned").and_then(Value::as_bool).unwrap_or(false),
        floating: v.get("floating").and_then(Value::as_bool).unwrap_or(false),
        fullscreen: v
            .get("fullscreen")
            .and_then(|fs| fs.as_i64().or_else(|| fs.as_bool().map(|b| i64::from(b) * 2)))
            .unwrap_or(0),
        focus_history_id: v
            .get("focusHistoryID")
            .and_then(Value::as_i64)
            .unwrap_or(-1),
    }
}

#[cfg_attr(not(target_os = "linux"), allow(dead_code))]
impl Snapshot {
    pub fn from_json(monitors: &[Value], clients: &[Value]) -> Self {
        Self {
            monitors: monitors.iter().filter_map(parse_monitor).collect(),
            clients: clients.iter().map(parse_client).collect(),
        }
    }
}

#[cfg(target_os = "linux")]
pub fn scan(sock_path: &Path) -> Option<Snapshot> {
    let monitors = query_json(sock_path, "j/monitors")?;
    let monitors = monitors.as_array()?;
    let clients = query_json(sock_path, "j/clients")?;
    let clients = clients.as_array()?;
    Some(Snapshot::from_json(monitors, clients))
}

#[cfg_attr(not(target_os = "linux"), allow(dead_code))]
fn same_space(a: &WorkspaceRef, b: &WorkspaceRef) -> bool {
    if let (Some(ai), Some(bi)) = (a.id, b.id) {
        return ai == bi;
    }
    if let (Some(aa), Some(ba)) = (a.address.as_deref(), b.address.as_deref()) {
        return aa == ba;
    }
    matches!(
        (a.name.as_deref(), b.name.as_deref()),
        (Some(an), Some(bn)) if an == bn
    )
}

/// Computes occlusion and window ledges for `output` using Hyprland logical coordinates.
/// If `ignore_reserved` is true (e.g. screensaver mode with `exclusive_zone = -1`),
/// coordinates start at the raw monitor origin instead of adding `reserved[0..2]`.
#[cfg_attr(not(target_os = "linux"), allow(dead_code))]
pub fn layout(
    data: &Snapshot,
    output: &str,
    width: f64,
    height: f64,
    ignore_reserved: bool,
    ignore_fullscreen: bool,
) -> Layout {
    for m in &data.monitors {
        if m.name != output {
            continue;
        }
        let Some(active_ws) = m.active_workspace.as_ref() else {
            continue;
        };
        let (rx, ry) = if ignore_reserved {
            (0.0, 0.0)
        } else {
            (m.reserved[0], m.reserved[1])
        };
        let x = m.x + rx;
        let y = m.y + ry;
        let area = Rect {
            x,
            y,
            right: x + width,
            bottom: y + height,
        };

        let mut visible: Vec<&Client> = Vec::new();
        for c in &data.clients {
            if !c.mapped || c.hidden || !c.visible {
                continue;
            }
            let Some(mon_id) = c.monitor else {
                continue;
            };
            let Some(ws) = c.workspace.as_ref() else {
                continue;
            };
            if mon_id == m.id {
                if !c.pinned
                    && !same_space(ws, active_ws)
                    && !m
                        .special_workspace
                        .as_ref()
                        .is_some_and(|sw| same_space(ws, sw))
                {
                    continue;
                }
                // Fullscreen is bit 2; maximized is bit 1. Strictly scoped to target monitor.
                if !ignore_fullscreen && (c.fullscreen & 2) != 0 {
                    return Layout {
                        hidden: true,
                        ledges: Vec::new(),
                    };
                }
                visible.push(c);
            } else {
                let Some(other) = data.monitors.iter().find(|om| om.id == mon_id) else {
                    continue;
                };
                let Some(other_active) = other.active_workspace.as_ref() else {
                    continue;
                };
                if !c.pinned
                    && !same_space(ws, other_active)
                    && !other
                        .special_workspace
                        .as_ref()
                        .is_some_and(|sw| same_space(ws, sw))
                {
                    continue;
                }
                visible.push(c);
            }
        }

        visible.sort_by_key(|c| {
            (
                !c.floating,
                if c.focus_history_id < 0 {
                    i64::MAX
                } else {
                    c.focus_history_id
                },
            )
        });

        let mut windows = Vec::with_capacity(visible.len());
        for c in visible {
            let (Some([l, t]), Some([w, h])) = (c.at, c.size) else {
                continue;
            };
            windows.push(Window {
                id: c.address_id,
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
        let mut data = Snapshot::from_json(
            json!([
                {"name":"eDP-1","id":4,"x":-1280,"y":0,"reserved":[0,30,0,0],"activeWorkspace":{"id":3}},
                {"name":"DP-1","id":5,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"address":"desk"}}
            ])
            .as_array()
            .unwrap(),
            json!([
                {"monitor":4,"workspace":{"id":3},"address":"0xff","at":[-1200,160],"size":[800,400]},
                {"monitor":4,"workspace":{"id":2},"fullscreen":2},
                {"monitor":5,"workspace":{"address":"desk"},"fullscreen":2}
            ])
            .as_array()
            .unwrap(),
        );
        let a = layout(&data, "eDP-1", 1280.0, 690.0, false, false);
        assert!(!a.hidden && a.ledges.len() == 1);
        assert_eq!(a.ledges[0].left, 86.0);
        assert_eq!(a.ledges[0].y, 130.0);
        assert!(layout(&data, "DP-1", 1920.0, 1080.0, false, false).hidden);
        // Screensaver ignores fullscreen hiding:
        assert!(!layout(&data, "DP-1", 1920.0, 1080.0, true, true).hidden);

        data.clients[0].at = Some([-1280.0, 30.0]);
        data.clients[0].size = Some([1280.0, 690.0]);
        data.clients[0].fullscreen = 1;
        assert!(!layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
        data.clients[0].fullscreen = 2;
        assert!(layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
        data.clients[0].hidden = true;
        assert!(!layout(&data, "eDP-1", 1280.0, 690.0, false, false).hidden);
    }

    #[test]
    fn cross_display_occlusion_and_monitor_scoped_fullscreen() {
        let data = Snapshot::from_json(
            json!([
                {"name":"LEFT","id":1,"x":-1920,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"id":10}},
                {"name":"RIGHT","id":2,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"id":20}}
            ])
            .as_array()
            .unwrap(),
            json!([
                // Floating window owned by RIGHT monitor that straddles into LEFT monitor
                {"monitor":2,"workspace":{"id":20},"address":"0x1","at":[-200,80],"size":[400,300],"floating":true,"focusHistoryID":0},
                // Fullscreen window on RIGHT monitor does not hide LEFT monitor
                {"monitor":2,"workspace":{"id":20},"address":"0x2","at":[0,0],"size":[1920,1080],"fullscreen":2,"focusHistoryID":1},
                // Tiled window on LEFT monitor behind the straddling floating window
                {"monitor":1,"workspace":{"id":10},"address":"0x3","at":[-500,100],"size":[480,500],"floating":false,"focusHistoryID":2}
            ])
            .as_array()
            .unwrap(),
        );
        let left = layout(&data, "LEFT", 1920.0, 1080.0, false, false);
        assert!(!left.hidden);
        // Floating window on RIGHT contributes a clipped ledge at x in [1726, 1920] (relative to -1920),
        // and occludes the right side of the tiled window's ledge at y=100 ([-500, -20] clipped at -200 -> [1426, 1720]).
        assert_eq!(left.ledges.len(), 2);
        assert_eq!(left.ledges[0].left, 1726.0);
        assert_eq!(left.ledges[0].right, 1920.0);
        assert_eq!(left.ledges[1].left, 1426.0);
        assert_eq!(left.ledges[1].right, 1720.0);

        // RIGHT monitor itself IS hidden because its own client is fullscreen=2.
        assert!(layout(&data, "RIGHT", 1920.0, 1080.0, false, false).hidden);
    }

    #[test]
    fn title_changes_do_not_make_snapshots_unequal() {
        let monitors = json!([
            {"name":"DP-1","id":1,"x":0,"y":0,"width":2560,"height":1440,"scale":1.0,"transform":0,"reserved":[0,0,0,0],"activeWorkspace":{"id":1}}
        ]);
        let a = Snapshot::from_json(
            monitors.as_array().unwrap(),
            json!([{"monitor":1,"workspace":{"id":1},"address":"0xa","title":"vim — a.rs","at":[10,20],"size":[500,400]}])
                .as_array()
                .unwrap(),
        );
        let b = Snapshot::from_json(
            monitors.as_array().unwrap(),
            json!([{"monitor":1,"workspace":{"id":1},"address":"0xa","title":"vim — b.rs","at":[10,20],"size":[500,400]}])
                .as_array()
                .unwrap(),
        );
        assert_eq!(a, b);
    }
}
