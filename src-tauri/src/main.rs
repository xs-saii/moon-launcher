// Prevents additional console window on Windows in release, DO NOT REMOVE!!
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

#[cfg(target_os = "windows")]
fn ensure_single_instance_or_clean_orphans() {
    use sysinfo::System;
    let mut sys = System::new();
    sys.refresh_processes(sysinfo::ProcessesToUpdate::All, true);
    let my_pid = std::process::id();

    let my_exe = std::env::current_exe().unwrap_or_default();
    let my_exe_str = my_exe.to_string_lossy().to_lowercase();
    let is_test = my_exe_str.contains("test") || std::env::var("FLUX_TEST_MODE").is_ok();

    let target_names = if is_test {
        vec!["moon launcher test.exe", "moon-launcher-test.exe", "flux launcher test.exe", "flux-launcher-test.exe"]
    } else {
        vec!["moon launcher.exe", "moon-launcher.exe", "flux launcher.exe", "flux-launcher.exe"]
    };

    let target_title = if is_test {
        "Moon Launcher Test\0"
    } else {
        "Moon Launcher\0"
    };

    let mut other_flux_pids = Vec::new();
    let mut webview_pids = Vec::new();

    for (pid, proc_) in sys.processes() {
        let p_u32 = pid.as_u32();
        if p_u32 == my_pid {
            continue;
        }
        let name = proc_.name().to_string_lossy().to_lowercase();
        if target_names.iter().any(|&tn| name == tn) {
            other_flux_pids.push(p_u32);
        } else if name == "msedgewebview2.exe" {
            let cmd_line = proc_.cmd().iter().map(|s| s.to_string_lossy()).collect::<Vec<_>>().join(" ");
            let app_id = if is_test { "com.fluxlauncher.test" } else { "com.fluxlauncher.app" };
            if cmd_line.contains(app_id) {
                webview_pids.push(p_u32);
            }
        }
    }

    if !other_flux_pids.is_empty() {
        extern "system" {
            fn FindWindowW(lpClassName: *const u16, lpWindowName: *const u16) -> isize;
            fn SetForegroundWindow(hWnd: isize) -> i32;
            fn ShowWindow(hWnd: isize, nCmdShow: i32) -> i32;
        }

        let title: Vec<u16> = target_title.encode_utf16().collect();
        let hwnd = unsafe { FindWindowW(std::ptr::null(), title.as_ptr()) };

        if hwnd != 0 {
            // Already running with visible window -> restore and bring to front, then exit cleanly
            unsafe {
                ShowWindow(hwnd, 9); // SW_RESTORE
                SetForegroundWindow(hwnd);
            }
            std::process::exit(0);
        } else {
            // Previous instance is a dead zombie without window -> kill it and orphan webviews
            use std::os::windows::process::CommandExt;
            const CREATE_NO_WINDOW: u32 = 0x08000000;
            for pid in other_flux_pids {
                let _ = std::process::Command::new("taskkill")
                    .args(["/F", "/PID", &pid.to_string()])
                    .creation_flags(CREATE_NO_WINDOW)
                    .output();
            }
            for pid in webview_pids {
                let _ = std::process::Command::new("taskkill")
                    .args(["/F", "/PID", &pid.to_string()])
                    .creation_flags(CREATE_NO_WINDOW)
                    .output();
            }
            std::thread::sleep(std::time::Duration::from_millis(300));
        }
    } else if !webview_pids.is_empty() {
        // Lingering orphan webviews from previous crash holding lock -> kill them
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x08000000;
        for pid in webview_pids {
            let _ = std::process::Command::new("taskkill")
                .args(["/F", "/PID", &pid.to_string()])
                .creation_flags(CREATE_NO_WINDOW)
                .output();
        }
        std::thread::sleep(std::time::Duration::from_millis(200));
    }
}

fn main() {
    std::panic::set_hook(Box::new(|info| {
        let mut path = flux_launcher_lib::paths::FluxPaths::root();
        let _ = std::fs::create_dir_all(&path);
        path.push("crash.log");
        let msg = format!("Rust Panic at {:?}:\n{}\n", std::time::SystemTime::now(), info);
        let _ = std::fs::write(&path, msg);
    }));

    #[cfg(target_os = "linux")]
    {
        // Prevent blank/corrupted WebKitGTK rendering on Wayland/NVIDIA/Mesa Linux
        if std::env::var_os("WEBKIT_DISABLE_DMABUF_RENDERER").is_none() {
            std::env::set_var("WEBKIT_DISABLE_DMABUF_RENDERER", "1");
        }
    }

    #[cfg(target_os = "windows")]
    {
        ensure_single_instance_or_clean_orphans();
        flux_launcher_lib::launch::process::win32::set_launcher_efficiency_mode(true);
    }

    flux_launcher_lib::run();
}
