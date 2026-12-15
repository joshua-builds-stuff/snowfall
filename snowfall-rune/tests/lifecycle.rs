//! Exercise cleanup in the actual process. Rune's default fast exit skips
//! everything after the event loop, even when a timed saver exits normally.
use std::os::unix::net::UnixDatagram;
use std::process::Command;
use std::time::Duration;

fn check_saver(display: &std::ffi::OsStr, success: bool) {
    let dir = std::env::temp_dir().join(format!("snowfall-test-{}-{success}", std::process::id()));
    std::fs::create_dir(&dir).unwrap();
    let socket = UnixDatagram::bind(dir.join("snowfall.sock")).unwrap();
    socket
        .set_read_timeout(Some(Duration::from_secs(1)))
        .unwrap();
    let result = Command::new(env!("CARGO_BIN_EXE_snowfall-rune"))
        .args(["screensaver", "--seconds", "1"])
        .env("XDG_RUNTIME_DIR", &dir)
        .env("XDG_CONFIG_HOME", &dir)
        .env("WAYLAND_DISPLAY", display)
        .env_remove("DISPLAY")
        .env_remove("WAYLAND_SOCKET")
        .env_remove("HYPRLAND_INSTANCE_SIGNATURE")
        .output()
        .unwrap();
    std::fs::remove_dir_all(&dir).unwrap();
    assert_eq!(
        result.status.success(),
        success,
        "{}",
        String::from_utf8_lossy(&result.stderr)
    );
    if success {
        assert!(
            String::from_utf8_lossy(&result.stderr).contains("Snowfall on "),
            "no rendered output"
        );
    }
    let mut buf = [0; 64];
    for expected in ["saver-begin", "saver-end"] {
        let n = socket
            .recv(&mut buf)
            .unwrap_or_else(|e| panic!("missing {expected}: {e}"));
        assert_eq!(&buf[..n], expected.as_bytes());
    }
}

#[test]
fn failed_start_restores_daemon() {
    check_saver("missing-display".as_ref(), false);
}

#[test]
#[ignore = "requires an isolated layer-shell compositor and a Vulkan adapter"]
fn timed_exit_restores_daemon() {
    let display = std::env::var_os("WAYLAND_DISPLAY").unwrap();
    let path = std::path::PathBuf::from(std::env::var_os("XDG_RUNTIME_DIR").unwrap()).join(display);
    check_saver(path.as_os_str(), true);
}
