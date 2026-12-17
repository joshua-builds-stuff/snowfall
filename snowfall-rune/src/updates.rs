#[cfg(target_os = "linux")]
mod linux_impl {
    use std::env::consts::ARCH;
    use std::fs::{self, File, Metadata, OpenOptions};
    use std::io::ErrorKind;
    use std::os::fd::AsRawFd;
    use std::os::unix::fs::{MetadataExt, OpenOptionsExt};
    use std::os::unix::process::CommandExt;
    use std::path::Path;
    use std::process::{Command, Stdio};

    // Keep directory and helper descriptors pinned across path checks. A running
    // daemon must not start an updater from a different install or a retired copy.
    fn open_helper(exe: &Path, running: &Metadata, uid: u32) -> Option<File> {
        let folder = exe.parent()?;
        let name = exe.file_name()?;
        if uid == 0
            || name != format!("snowfall-rune-{ARCH}").as_str()
            || folder
                .iter()
                .any(|part| part.as_encoded_bytes().starts_with(b".snowfall-update-"))
        {
            return None;
        }
        let trusted = |m: &Metadata| m.uid() == uid && m.mode() & 0o6022 == 0;
        let dir = OpenOptions::new()
            .read(true)
            .custom_flags(libc::O_DIRECTORY | libc::O_NOFOLLOW)
            .open(folder)
            .ok()?;
        if !trusted(&dir.metadata().ok()?) {
            return None;
        }
        let base = Path::new("/proc/self/fd").join(dir.as_raw_fd().to_string());
        let app = fs::symlink_metadata(base.join(name)).ok()?;
        if !app.is_file()
            || !trusted(&app)
            || app.nlink() != 1
            || app.dev() != running.dev()
            || app.ino() != running.ino()
        {
            return None;
        }
        let helper = OpenOptions::new()
            .read(true)
            .custom_flags(libc::O_PATH | libc::O_NOFOLLOW)
            .open(base.join(format!("snowfall-update-{ARCH}")))
            .ok()?;
        let m = helper.metadata().ok()?;
        (m.is_file() && trusted(&m) && m.nlink() == 1 && m.mode() & 0o100 != 0).then_some(helper)
    }

    pub fn check() {
        // Wait for and reap the process off the control and rendering threads.
        let _ = std::thread::Builder::new().spawn(|| {
            let Some(settings) = crate::platform::settings_path().filter(|p| p.is_absolute())
            else {
                return;
            };
            let marker = settings.with_file_name("updates-disabled");
            if !matches!(fs::symlink_metadata(marker), Err(e) if e.kind() == ErrorKind::NotFound)
                || unsafe { libc::getuid() != libc::geteuid() || libc::getgid() != libc::getegid() }
            {
                return;
            }
            let (Ok(exe), Ok(running)) = (std::env::current_exe(), fs::metadata("/proc/self/exe"))
            else {
                return;
            };
            let Some(helper) = open_helper(&exe, &running, unsafe { libc::getuid() }) else {
                return;
            };
            // Rust opens files, sockets and pipes with CLOEXEC.
            let _ = Command::new(format!("/proc/self/fd/{}", helper.as_raw_fd()))
                .arg("auto")
                .process_group(0)
                .stdin(Stdio::null())
                .stdout(Stdio::null())
                .stderr(Stdio::null())
                .status();
        });
    }

    #[cfg(test)]
    mod tests {
        use super::*;
        use std::os::unix::fs::{DirBuilderExt, PermissionsExt, symlink};

        #[test]
        fn pins_only_the_original_private_install() {
            let dir = std::env::temp_dir().join(format!("snowfall-test-{}", std::process::id()));
            fs::DirBuilder::new().mode(0o700).create(&dir).unwrap();
            let app = dir.join(format!("snowfall-rune-{ARCH}"));
            let helper = dir.join(format!("snowfall-update-{ARCH}"));
            fs::write(&app, "client").unwrap();
            let running = fs::metadata(&app).unwrap();
            let uid = running.uid();
            let open = || open_helper(&app, &running, uid);
            assert!(open().is_none());
            symlink(&app, &helper).unwrap();
            assert!(open().is_none());
            fs::remove_file(&helper).unwrap();
            fs::write(&helper, "test").unwrap();
            assert!(open().is_none());
            fs::set_permissions(&helper, fs::Permissions::from_mode(0o700)).unwrap();
            assert!(open_helper(&app, &running, 0).is_none());
            if uid != 0 {
                let fd = open().unwrap();
                let original = dir.join("original");
                fs::rename(&helper, &original).unwrap();
                fs::write(&helper, "replacement").unwrap();
                assert_eq!(
                    fd.metadata().unwrap().ino(),
                    fs::metadata(original).unwrap().ino()
                );
                fs::set_permissions(&helper, fs::Permissions::from_mode(0o777)).unwrap();
                assert!(open().is_none());
                fs::set_permissions(&helper, fs::Permissions::from_mode(0o700)).unwrap();
                fs::set_permissions(&dir, fs::Permissions::from_mode(0o777)).unwrap();
                assert!(open().is_none());
                fs::set_permissions(&dir, fs::Permissions::from_mode(0o700)).unwrap();
                fs::rename(&app, dir.join("previous")).unwrap();
                fs::write(&app, "new").unwrap();
                assert!(open().is_none());
            }
            fs::remove_dir_all(&dir).unwrap();
        }
    }
}

#[cfg(target_os = "linux")]
pub use linux_impl::check;

#[cfg(not(target_os = "linux"))]
pub fn check() {}
