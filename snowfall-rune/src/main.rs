mod gpu;
mod hypr;
mod snow;

use std::fs::{self, OpenOptions};
use std::os::unix::fs::OpenOptionsExt;
use std::os::unix::io::AsRawFd;
use std::os::unix::net::UnixDatagram;
use std::os::unix::process::CommandExt;
use std::path::PathBuf;
use std::process::Command;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use rune::{
    App, AppHandle, AppSpec, Cx, Display, DisplayTarget, El, ExclusiveZone, KeyEvent, KeyPolicy,
    OverlayHandle, OverlayInput, OverlayOptions, OverlayPlacement, OverlaySpec, RunOptions, Tx,
    WaylandLayer, WindowOptions, WindowSpec, effect, el, text,
};

use crate::gpu::{EFFECT_SLOT, OverlayState, SharedConfig, SnowCompositor};
use crate::hypr::Snapshot;
use crate::snow::{Backdrop, LIGHT_MODES, Options, WEATHER_MODES};

type Handles = Arc<Mutex<Vec<OverlayHandle<OverlayState>>>>;

static SIGNAL_STOP: AtomicBool = AtomicBool::new(false);

extern "C" fn on_signal(_: libc::c_int) {
    SIGNAL_STOP.store(true, Ordering::Relaxed);
}

const USAGE: &str = "\
Usage: snowfall-rune [COMMAND]

Commands:
  start          Start the desktop snow overlay in the background
  run            Run the desktop snow overlay in the foreground
  status         Exit 0 if the overlay daemon is running
  screensaver    Run the fullscreen GPU screensaver until any input
  saver          Alias for screensaver
  pause          Hide everything
  resume         Resume the overlay
  clear          Clear the snow drifts
  santa          Send Santa across every display now
  lights         Toggle classic show / gentle twinkle
  garland        Toggle evergreens and lights
  ledges         Toggle snow on window tops
  sleigh         Toggle occasional sleigh
  tricks         Toggle sleigh stunts
  characters     Toggle winter characters
  potato         Toggle low-CPU mode
  tour           Cycle through the holiday lights
  quit           Stop Snowfall
  help           Show this help

Weather presets: flurries steady heavy blizzard powder diamond globe
Light presets:   classic twinkle warm candy aurora cascade rainbow fireplace stars bells tour
Screensaver flags: --backdrop night|frost|clear --no-clock --seconds N";

fn runtime_dir() -> Option<PathBuf> {
    std::env::var_os("XDG_RUNTIME_DIR")
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
}

fn socket_path() -> Option<PathBuf> {
    runtime_dir().map(|p| p.join("snowfall.sock"))
}

fn settings_path() -> Option<PathBuf> {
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

fn load_options() -> Options {
    let Some(path) = settings_path() else {
        return Options::default();
    };
    let Ok(text) = fs::read_to_string(path) else {
        return Options::default();
    };
    match text.trim().parse::<i32>() {
        Ok(v) => Options::unpack(v),
        Err(_) => Options::default(),
    }
}

fn save_options(opt: Options) {
    let Some(path) = settings_path() else { return };
    if let Some(dir) = path.parent() {
        let _ = fs::create_dir_all(dir);
    }
    let _ = fs::write(path, format!("{}\n", opt.pack()));
}

fn status_running() -> bool {
    let Some(addr) = socket_path() else {
        return false;
    };
    let Ok(sock) = UnixDatagram::unbound() else {
        return false;
    };
    sock.connect(&addr).is_ok()
}

fn send_command(cmd: &str) -> bool {
    let Some(addr) = socket_path() else {
        return false;
    };
    let Ok(sock) = UnixDatagram::unbound() else {
        return false;
    };
    if sock.connect(&addr).is_err() {
        return false;
    }
    sock.send(cmd.as_bytes()).is_ok()
}

fn host_init() {}

fn host_view(_: &(), _: &mut Cx<()>) -> El {
    el()
}

fn overlay_poll(state: &mut OverlayState, _now: f64, _tx: &mut Tx) -> bool {
    if !state.screensaver || !state.show_clock {
        return false;
    }
    let (time, date) = gpu::format_local_clock();
    let changed = state.clock_time != time || state.clock_date != date;
    if changed {
        state.clock_time = time;
        state.clock_date = date;
    }
    changed
}

fn request_quit(state: &mut OverlayState, tx: &mut Tx) {
    if let Ok(mut cfg) = state.shared.lock() {
        cfg.quit_requested = true;
    }
    tx.quit();
}

fn overlay_key(state: &mut OverlayState, _event: &KeyEvent, tx: &mut Tx) -> bool {
    if state.screensaver {
        if state.launched_at.elapsed() > Duration::from_millis(280) {
            request_quit(state, tx);
        }
        true
    } else {
        false
    }
}

fn overlay_view(state: &OverlayState, _cx: &mut Cx<OverlayState>) -> El {
    let mut root = effect(EFFECT_SLOT).key("root").w_full().h_full();
    if state.screensaver {
        root = root
            .hit()
            .cursor(rune::Cursor::Hidden)
            .on_press(|s: &mut OverlayState, tx: &mut Tx| {
                if s.launched_at.elapsed() > Duration::from_millis(280) {
                    request_quit(s, tx);
                }
            })
            .on_pointer_move_local(|s: &mut OverlayState, p, tx| {
                if s.launched_at.elapsed() < Duration::from_millis(280) {
                    return;
                }
                match s.start_anchor {
                    None => s.start_anchor = Some((p.window_x, p.window_y)),
                    Some((x, y)) => {
                        let dx = p.window_x - x;
                        let dy = p.window_y - y;
                        if dx * dx + dy * dy > 12.0 * 12.0 {
                            request_quit(s, tx);
                        }
                    }
                }
            });
        if state.show_clock {
            let time_style = rune::TextStyle::new(92.0, 300.0).tracking(-2.0);
            let date_style = rune::TextStyle::new(20.0, 400.0).tracking(1.5);
            let white = rune::Color { r: 0.95, g: 0.975, b: 1.0, a: 0.94 };
            let soft = rune::Color { r: 0.78, g: 0.87, b: 0.98, a: 0.82 };
            root = root.child(
                rune::col()
                    .key("clock")
                    .w_full()
                    .h_full()
                    .center()
                    .gap(10.0)
                    .child(text(state.clock_time.as_str()).font(time_style).color(white))
                    .child(text(state.clock_date.as_str()).font(date_style).color(soft)),
            );
        }
    } else {
        root = root.child(el().w_full().h_full());
    }
    root
}

fn wake_all(handles: &Handles) {
    let Ok(list) = handles.lock() else { return };
    for handle in list.iter() {
        handle.update(|_, _| {});
    }
}

fn resolve_output_name(display: &Display, snapshot: &Snapshot) -> String {
    if let Some(name) = display.name.as_deref()
        && snapshot.monitors.iter().any(|m| m.get("name").and_then(|v| v.as_str()) == Some(name))
    {
        return name.to_string();
    }
    let logical_w = display.size.0 as f64 / display.scale.max(0.1);
    let logical_h = display.size.1 as f64 / display.scale.max(0.1);
    let mut best: Option<(f64, String)> = None;
    for m in &snapshot.monitors {
        let Some(name) = m.get("name").and_then(|v| v.as_str()) else {
            continue;
        };
        let mscale = m.get("scale").and_then(|v| v.as_f64()).unwrap_or(1.0).max(0.1);
        let raw_w = m.get("width").and_then(|v| v.as_f64()).unwrap_or(0.0);
        let raw_h = m.get("height").and_then(|v| v.as_f64()).unwrap_or(0.0);
        // Hyprland reports physical pixel dimensions in `width`/`height`.
        let wx = raw_w / mscale;
        let wy = raw_h / mscale;
        let mx = m.get("x").and_then(|v| v.as_f64()).unwrap_or(0.0);
        let my = m.get("y").and_then(|v| v.as_f64()).unwrap_or(0.0);
        let score = (wx - logical_w).abs() + (wy - logical_h).abs()
            + (mx - display.position.0 as f64).abs()
            + (my - display.position.1 as f64).abs();
        if best.as_ref().is_none_or(|(s, _)| score < *s) {
            best = Some((score, name.to_string()));
        }
    }
    if let Some((_, name)) = best {
        return name;
    }
    display
        .name
        .clone()
        .unwrap_or_else(|| format!("DISPLAY-{}", display.position.0))
}

fn handle_ipc_command(
    cmd: &str,
    shared: &Arc<Mutex<SharedConfig>>,
    handles: &Handles,
    app: &AppHandle<()>,
    saver_was_paused: &mut Option<bool>,
) {
    let mut changed = false;
    let mut save = false;
    match cmd {
        "quit" => {
            app.quit();
            return;
        }
        "status" => return,
        "pause" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.paused = true;
            }
            if let Some(prev) = saver_was_paused.as_mut() {
                *prev = true;
            }
            changed = true;
        }
        "resume" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.paused = false;
            }
            *saver_was_paused = None;
            changed = true;
        }
        "saver-begin" => {
            if saver_was_paused.is_none() {
                if let Ok(mut cfg) = shared.lock() {
                    *saver_was_paused = Some(cfg.paused);
                    cfg.paused = true;
                }
                changed = true;
            }
        }
        "saver-end" => {
            if let Some(prev) = saver_was_paused.take() {
                if let Ok(mut cfg) = shared.lock() {
                    cfg.paused = prev;
                }
                changed = true;
            }
        }
        "clear" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.clear_seq = cfg.clear_seq.wrapping_add(1);
            }
            changed = true;
        }
        "santa" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.sleigh = true;
                cfg.sleigh_seq = cfg.sleigh_seq.wrapping_add(1);
                save_options(cfg.options);
            }
            save = false;
            changed = true;
        }
        "lights" => {
            if let Ok(mut cfg) = shared.lock() {
                let next = if cfg.options.lights == 1 { 0 } else { 1 };
                cfg.options.set_lights(next);
                save_options(cfg.options);
            }
            changed = true;
        }
        "garland" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.greenery = !cfg.options.greenery;
                save_options(cfg.options);
            }
            changed = true;
        }
        "ledges" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.ledges = !cfg.options.ledges;
                save_options(cfg.options);
            }
            changed = true;
        }
        "sleigh" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.sleigh = !cfg.options.sleigh;
                save_options(cfg.options);
            }
            changed = true;
        }
        "tricks" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.tricks = !cfg.options.tricks;
                save_options(cfg.options);
            }
            changed = true;
        }
        "characters" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.characters = !cfg.options.characters;
                save_options(cfg.options);
            }
            changed = true;
        }
        "potato" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.potato = !cfg.options.potato;
                save_options(cfg.options);
            }
            changed = true;
        }
        "party" => {
            if let Ok(mut cfg) = shared.lock() {
                cfg.options.characters = true;
                save_options(cfg.options);
            }
            changed = true;
        }
        other => {
            if let Ok(mut cfg) = shared.lock() {
                if cfg.options.select(other) {
                    save_options(cfg.options);
                    changed = true;
                } else {
                    save = false;
                }
            }
        }
    }
    if changed {
        let _ = save;
        wake_all(handles);
    }
}

fn spawn_control_thread(
    sock: Arc<UnixDatagram>,
    shared: Arc<Mutex<SharedConfig>>,
    handles: Handles,
    app: AppHandle<()>,
    stop: Arc<AtomicBool>,
) {
    std::thread::spawn(move || {
        let mut saver_was_paused: Option<bool> = None;
        let mut buf = [0u8; 128];
        while !stop.load(Ordering::Relaxed) && !SIGNAL_STOP.load(Ordering::Relaxed) {
            match sock.recv_from(&mut buf) {
                Ok((n, _peer)) => {
                    let text = String::from_utf8_lossy(&buf[..n]);
                    let cmd = text.trim();
                    if cmd == "status" {
                        continue;
                    } else if !cmd.is_empty() {
                        handle_ipc_command(
                            cmd,
                            &shared,
                            &handles,
                            &app,
                            &mut saver_was_paused,
                        );
                    }
                }
                Err(e)
                    if e.kind() == std::io::ErrorKind::WouldBlock
                        || e.kind() == std::io::ErrorKind::TimedOut =>
                {
                    continue;
                }
                Err(_) => {
                    if stop.load(Ordering::Relaxed) {
                        break;
                    }
                    std::thread::sleep(Duration::from_millis(50));
                }
            }
        }
    });
}

fn spawn_hypr_scanner(
    shared: Arc<Mutex<SharedConfig>>,
    handles: Handles,
    stop: Arc<AtomicBool>,
) {
    let Some(sock_path) = hypr::socket_path() else {
        return;
    };
    let (initial, had_initial) = {
        let cfg = shared.lock().unwrap();
        (cfg.snapshot.clone(), cfg.snapshot_seq > 0)
    };
    std::thread::spawn(move || {
        let mut last: Option<Snapshot> = if had_initial { Some(initial) } else { None };
        let mut warned = false;
        while !stop.load(Ordering::Relaxed) && !SIGNAL_STOP.load(Ordering::Relaxed) {
            match hypr::scan(&sock_path) {
                Some(snapshot) => {
                    if last.as_ref() != Some(&snapshot) {
                        if let Ok(mut cfg) = shared.lock() {
                            cfg.snapshot = snapshot.clone();
                            cfg.snapshot_seq = cfg.snapshot_seq.wrapping_add(1);
                        }
                        last = Some(snapshot);
                        wake_all(&handles);
                    }
                    warned = false;
                }
                None => {
                    if !warned {
                        eprintln!(
                            "Hyprland window data unavailable. Check the session or pause for fullscreen."
                        );
                        warned = true;
                    }
                    if last.is_some() {
                        if let Ok(mut cfg) = shared.lock() {
                            cfg.snapshot = Snapshot::default();
                            cfg.snapshot_seq = cfg.snapshot_seq.wrapping_add(1);
                        }
                        last = None;
                        wake_all(&handles);
                    }
                }
            }
            std::thread::sleep(Duration::from_millis(300));
        }
    });
}

fn run_gui(
    screensaver: bool,
    backdrop: Backdrop,
    show_clock: bool,
    seconds: Option<f32>,
    control: Option<Arc<UnixDatagram>>,
) -> i32 {
    let options = load_options();
    let shared = Arc::new(Mutex::new(SharedConfig::new(options, screensaver, backdrop)));
    if let Some(sock_path) = hypr::socket_path()
        && let Some(snapshot) = hypr::scan(&sock_path)
        && let Ok(mut cfg) = shared.lock()
    {
        cfg.snapshot = snapshot;
        cfg.snapshot_seq = 1;
    }

    let handles: Handles = Arc::new(Mutex::new(Vec::new()));
    let stop = Arc::new(AtomicBool::new(false));
    let shared_in = shared.clone();
    let handles_in = handles.clone();
    let stop_in = stop.clone();

    let _ = unsafe {
        libc::signal(libc::SIGINT, on_signal as *const () as libc::sighandler_t);
        libc::signal(libc::SIGTERM, on_signal as *const () as libc::sighandler_t);
    };

    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(move || {
        rune::run_windows_with_args(RunOptions { accessory: true }, [], move |displays| {
            let mut app = App::new(AppSpec::new(
                "Snowfall",
                (1.0, 1.0),
                host_init,
                host_view,
            ))
            .windowless();

            let initial_snapshot = shared_in.lock().unwrap().snapshot.clone();
            for (index, display) in displays.iter().enumerate() {
                let name = resolve_output_name(display, &initial_snapshot);
                let lw = (display.size.0 as f32 / display.scale.max(0.1) as f32).max(1.0);
                let lh = (display.size.1 as f32 / display.scale.max(0.1) as f32).max(1.0);
                let target = display
                    .id
                    .clone()
                    .map_or(DisplayTarget::Primary, DisplayTarget::Id);
                let state = OverlayState::new(screensaver, show_clock, shared_in.clone());
                let seed = std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .map(|d| d.as_nanos() as u64)
                    .unwrap_or(1)
                    ^ (index as u64).wrapping_mul(0x9e37_79b9_7f4a_7c15);
                let options = OverlayOptions {
                    display: target,
                    placement: Some(OverlayPlacement::FullScreen),
                    input: if screensaver {
                        OverlayInput::All
                    } else {
                        OverlayInput::None
                    },
                    keys: if screensaver {
                        KeyPolicy::Exclusive
                    } else {
                        KeyPolicy::None
                    },
                    ..Default::default()
                };
                let spec = OverlaySpec::new("snowfall", (lw, lh), overlay_view)
                    .options(options)
                    .wayland_layer(WaylandLayer::Overlay)
                    .exclusive_zone(if screensaver {
                        ExclusiveZone::Ignore
                    } else {
                        ExclusiveZone::None
                    })
                    .compositor(SnowCompositor::new(
                        name,
                        lw as f64,
                        lh as f64,
                        seed,
                        shared_in.clone(),
                    ))
                    .on_key(overlay_key)
                    .poll(overlay_poll);
                let handle = app.overlay(spec, state);
                handle.show();
                if screensaver {
                    handle.request_keys();
                }
                if let Ok(mut list) = handles_in.lock() {
                    list.push(handle);
                }
            }

            let app_handle = app.handle();
            if let Some(sock) = control {
                spawn_control_thread(
                    sock,
                    shared_in.clone(),
                    handles_in.clone(),
                    app_handle.clone(),
                    stop_in.clone(),
                );
            }
            spawn_hypr_scanner(shared_in.clone(), handles_in.clone(), stop_in.clone());

            if let Some(secs) = seconds {
                let app_handle = app_handle.clone();
                std::thread::spawn(move || {
                    std::thread::sleep(Duration::from_secs_f32(secs.max(0.05)));
                    app_handle.quit();
                });
            }

            {
                let app_handle = app_handle.clone();
                let stop = stop_in.clone();
                let shared = shared_in.clone();
                std::thread::spawn(move || {
                    while !stop.load(Ordering::Relaxed) {
                        if SIGNAL_STOP.load(Ordering::Relaxed)
                            || shared
                                .lock()
                                .map(|cfg| cfg.quit_requested)
                                .unwrap_or(false)
                        {
                            app_handle.quit();
                            break;
                        }
                        std::thread::sleep(Duration::from_millis(50));
                    }
                });
            }

            vec![
                WindowSpec::from_app("snowfall-host", app)
                    .options(WindowOptions::default().transparent(true).visible(false)),
            ]
        });
    }));

    stop.store(true, Ordering::Relaxed);
    match result {
        Ok(()) => 0,
        Err(_) => 1,
    }
}

fn start_background() -> i32 {
    if status_running() {
        println!("Snowfall is running. Use `snowfall-rune pause` or `snowfall-rune quit`.");
        return 0;
    }
    let Some(runtime) = runtime_dir() else {
        eprintln!("Run inside your Linux desktop session.");
        return 1;
    };
    let log_path = runtime.join("snowfall.log");
    let Ok(log) = OpenOptions::new()
        .create(true)
        .truncate(true)
        .write(true)
        .open(&log_path)
    else {
        eprintln!("Could not open {}", log_path.display());
        return 1;
    };
    let Ok(log_err) = log.try_clone() else {
        return 1;
    };
    let Ok(exe) = std::env::current_exe() else {
        return 1;
    };
    let mut cmd = Command::new(exe);
    cmd.arg("run").stdin(std::process::Stdio::null());
    cmd.stdout(std::process::Stdio::from(log));
    cmd.stderr(std::process::Stdio::from(log_err));
    unsafe {
        cmd.pre_exec(|| {
            libc::setsid();
            Ok(())
        });
    }
    let Ok(mut child) = cmd.spawn() else {
        eprintln!("Could not start Snowfall.");
        return 1;
    };
    let mut last_log = String::new();
    for _ in 0..25 {
        std::thread::sleep(Duration::from_millis(100));
        if let Ok(content) = fs::read_to_string(&log_path) {
            last_log = content;
        }
        if status_running() && last_log.lines().any(|l| l.starts_with("Snowfall on ")) {
            println!(
                "Snowfall started. Use `snowfall-rune pause` or `snowfall-rune quit`."
            );
            return 0;
        }
        if let Ok(Some(_)) = child.try_wait() {
            break;
        }
    }
    if status_running() {
        println!("Snowfall started. Waiting for a display.");
        return 0;
    }
    if let Ok(content) = fs::read_to_string(&log_path) {
        eprint!("{}", content);
    }
    1
}

fn run_daemon() -> i32 {
    let Some(runtime) = runtime_dir() else {
        eprintln!("Run inside your Linux desktop session.");
        return 1;
    };
    let Some(path) = socket_path() else {
        eprintln!("Run inside your Linux desktop session.");
        return 1;
    };
    let lock_path = runtime.join("snowfall.sock.lock");
    let Ok(lock) = OpenOptions::new()
        .create(true)
        .read(true)
        .write(true)
        .mode(0o600)
        .open(&lock_path)
    else {
        eprintln!("Could not open Snowfall lock file.");
        return 1;
    };
    let locked = unsafe { libc::flock(lock.as_raw_fd(), libc::LOCK_EX | libc::LOCK_NB) };
    if locked != 0 {
        eprintln!("Cannot lock Snowfall. Is it already running?");
        return 1;
    }
    let _ = fs::remove_file(&path);
    let Ok(sock) = UnixDatagram::bind(&path) else {
        eprintln!("Snowfall control socket failed: {}", path.display());
        return 1;
    };
    let _ = sock.set_read_timeout(Some(Duration::from_millis(120)));
    let sock = Arc::new(sock);
    let code = run_gui(false, Backdrop::Clear, false, None, Some(sock));
    let _ = fs::remove_file(&path);
    code
}

fn run_screensaver(args: &[String]) -> i32 {
    let mut backdrop = Backdrop::Night;
    let mut show_clock = true;
    let mut seconds: Option<f32> = None;
    let mut i = 0;
    while i < args.len() {
        match args[i].as_str() {
            "--backdrop" | "-b" => {
                i += 1;
                if let Some(v) = args.get(i) {
                    if let Some(b) = Backdrop::parse(v) {
                        backdrop = b;
                    } else {
                        eprintln!("Unknown backdrop: {v}");
                        return 2;
                    }
                }
            }
            "--no-clock" => show_clock = false,
            "--clock" => show_clock = true,
            "--seconds" => {
                i += 1;
                seconds = args.get(i).and_then(|s| s.parse::<f32>().ok());
            }
            other if other.starts_with("--backdrop=") => {
                if let Some(b) = Backdrop::parse(&other["--backdrop=".len()..]) {
                    backdrop = b;
                }
            }
            other if other.starts_with("--seconds=") => {
                seconds = other["--seconds=".len()..].parse::<f32>().ok();
            }
            _ => {}
        }
        i += 1;
    }
    let daemon_running = status_running();
    if daemon_running {
        let _ = send_command("saver-begin");
    }
    let code = run_gui(true, backdrop, show_clock, seconds, None);
    if daemon_running {
        let _ = send_command("saver-end");
    }
    code
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let cmd = args.get(1).map(|s| s.as_str()).unwrap_or("help");
    let code = match cmd {
        "help" | "-h" | "--help" => {
            println!("{USAGE}");
            0
        }
        "run" => run_daemon(),
        "start" => start_background(),
        "status" => {
            if status_running() { 0 } else { 1 }
        }
        "screensaver" | "saver" => run_screensaver(&args[2..]),
        "pause" | "resume" | "clear" | "santa" | "lights" | "garland" | "ledges" | "sleigh"
        | "tricks" | "characters" | "potato" | "party" | "quit" => {
            if send_command(cmd) {
                0
            } else {
                eprintln!("Snowfall is stopped. Start with `snowfall-rune start`.");
                1
            }
        }
        other => {
            let weather = WEATHER_MODES.iter().any(|(k, _)| *k == other);
            let lights = LIGHT_MODES.iter().any(|(k, _)| *k == other);
            if weather || lights {
                if send_command(other) { 0 } else {
                    eprintln!("Snowfall is stopped. Start with `snowfall-rune start`.");
                    1
                }
            } else {
                eprintln!("Unknown command: {other}\n\n{USAGE}");
                2
            }
        }
    };
    std::process::exit(code);
}
