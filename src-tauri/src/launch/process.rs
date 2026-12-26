use std::collections::HashMap;
use std::fs::{self, File, OpenOptions};
use std::io::{BufRead, BufReader, Write};
use std::path::Path;
use std::process::{Command, Stdio};
use std::sync::{Mutex, OnceLock};
use std::thread;
use crate::AppHandle;
#[cfg(feature = "tauri-app")]
use tauri::{Emitter, Manager};

use super::types::{GameExitEvent, GameLogEvent};

static RUNNING_PROCESSES: OnceLock<Mutex<HashMap<String, u32>>> = OnceLock::new();

fn get_running_processes() -> &'static Mutex<HashMap<String, u32>> {
    RUNNING_PROCESSES.get_or_init(|| Mutex::new(HashMap::new()))
}

pub struct ProcessManager;

impl ProcessManager {
    /// Spawns the Minecraft Java process, pipes logs, and tracks process lifecycle.
    pub fn spawn_game(
        app: AppHandle,
        instance_id: String,
        java_bin: &Path,
        args: &[String],
        working_dir: &Path,
        extra_env: &[(String, String)],
    ) -> Result<u32, String> {
        let logs_dir = working_dir.join("logs");
        let _ = fs::create_dir_all(&logs_dir);
        let log_file_path = logs_dir.join("latest.log");

        // Clear or create latest.log
        let _ = fs::write(&log_file_path, format!("[Moon Launcher] Starting instance {}...\n", instance_id));

        let mut cmd = Command::new(java_bin);
        cmd.args(args);
        cmd.current_dir(working_dir);
        for (k, v) in extra_env {
            cmd.env(k, v);
        }
        cmd.stdout(Stdio::piped());
        cmd.stderr(Stdio::piped());

        #[cfg(target_os = "windows")]
        {
            use std::os::windows::process::CommandExt;
            // Automatically ensure Minecraft runs on High-Performance Dedicated GPU (NVIDIA / AMD)
            win32::set_dedicated_gpu_preference(java_bin);

            // CREATE_NO_WINDOW hides the console window while preserving stdout/stderr piping
            const CREATE_NO_WINDOW: u32 = 0x08000000;
            // HIGH_PRIORITY_CLASS (0x80) gives Minecraft maximum CPU priority
            const HIGH_PRIORITY_CLASS: u32 = 0x00000080;
            cmd.creation_flags(CREATE_NO_WINDOW | HIGH_PRIORITY_CLASS);
        }

        let mut child = cmd.spawn().map_err(|e| format!("Failed to spawn Java runtime: {}", e))?;
        let pid = child.id();

        #[cfg(target_os = "windows")]
        {
            win32::boost_game_process(pid);
            win32::set_launcher_efficiency_mode(true);
        }

        // Register running instance
        {
            let mut procs = get_running_processes().lock().unwrap();
            procs.insert(instance_id.clone(), pid);
        }

        // Monitor when Minecraft window appears on screen before hiding the launcher
        let app_win = app.clone();
        let inst_id_win = instance_id.clone();
        thread::spawn(move || {
            let start = std::time::Instant::now();
            let max_wait = std::time::Duration::from_secs(120);

            while start.elapsed() < max_wait {
                thread::sleep(std::time::Duration::from_millis(150));

                #[cfg(target_os = "windows")]
                let found_hwnd = win32::find_game_window(pid);
                #[cfg(not(target_os = "windows"))]
                let found_hwnd: Option<()> = if start.elapsed() > std::time::Duration::from_secs(3) { Some(()) } else { None };

                if let Some(hwnd) = found_hwnd {
                    #[cfg(target_os = "windows")]
                    win32::focus_window(hwnd);

                    let _ = app_win.emit(
                        "game-window-shown",
                        serde_json::json!({
                            "instance_id": inst_id_win,
                            "pid": pid,
                        }),
                    );

                    // Once the game window is actually visible to the user on screen, hide launcher
                    #[cfg(feature = "tauri-app")]
                    if let Some(window) = app_win.get_webview_window("main") {
                        let _ = window.hide();
                    }
                    #[cfg(not(feature = "tauri-app"))]
                    let _ = app_win.emit("launcher-window-minimize", serde_json::json!({}));

                    #[cfg(target_os = "windows")]
                    win32::compact_memory();

                    return;
                }

                // Auto-hide safety fallback:
                // After 4 seconds of Java running, dismiss launcher overlay and hide window
                // so user never waits with a blocked screen!
                if start.elapsed() > std::time::Duration::from_secs(4) {
                    let _ = app_win.emit(
                        "game-window-shown",
                        serde_json::json!({
                            "instance_id": inst_id_win,
                            "pid": pid,
                        }),
                    );

                    #[cfg(feature = "tauri-app")]
                    if let Some(window) = app_win.get_webview_window("main") {
                        let _ = window.hide();
                    }
                    #[cfg(not(feature = "tauri-app"))]
                    let _ = app_win.emit("launcher-window-minimize", serde_json::json!({}));

                    // Keep polling briefly to bring Minecraft window to foreground when it renders
                    for _ in 0..80 {
                        thread::sleep(std::time::Duration::from_millis(150));
                        #[cfg(target_os = "windows")]
                        if let Some(h) = win32::find_game_window(pid) {
                            win32::focus_window(h);
                            win32::compact_memory();
                            break;
                        }
                    }
                    return;
                }
            }
        });

        let stdout = child.stdout.take();
        let stderr = child.stderr.take();

        // Stream stdout in background thread
        if let Some(out) = stdout {
            let app_out = app.clone();
            let id_out = instance_id.clone();
            let log_out = log_file_path.clone();

            thread::spawn(move || {
                let reader = BufReader::new(out);
                let file = OpenOptions::new().create(true).append(true).open(&log_out).ok();
                let mut buffered_file = file.map(|f| std::io::BufWriter::with_capacity(65536, f));

                for line_res in reader.lines() {
                    if let Ok(line) = line_res {
                        if let Some(ref mut f) = buffered_file {
                            let _ = writeln!(f, "{}", line);
                        }
                        let _ = app_out.emit(
                            "game-log",
                            GameLogEvent {
                                instance_id: id_out.clone(),
                                line,
                                stream: "stdout".to_string(),
                            },
                        );
                    }
                }
            });
        }

        // Stream stderr in background thread
        if let Some(err) = stderr {
            let app_err = app.clone();
            let id_err = instance_id.clone();
            let log_err = log_file_path.clone();

            thread::spawn(move || {
                let reader = BufReader::new(err);
                let file = OpenOptions::new().create(true).append(true).open(&log_err).ok();
                let mut buffered_file = file.map(|f| std::io::BufWriter::with_capacity(65536, f));

                for line_res in reader.lines() {
                    if let Ok(line) = line_res {
                        if let Some(ref mut f) = buffered_file {
                            let _ = writeln!(f, "[ERR] {}", line);
                        }
                        let _ = app_err.emit(
                            "game-log",
                            GameLogEvent {
                                instance_id: id_err.clone(),
                                line,
                                stream: "stderr".to_string(),
                            },
                        );
                    }
                }
            });
        }

        // Monitor process exit via active try_wait polling so closing Minecraft directly is detected immediately
        let app_exit = app.clone();
        let id_exit = instance_id.clone();
        thread::spawn(move || {
            let exit_code;
            loop {
                match child.try_wait() {
                    Ok(Some(status)) => {
                        exit_code = status.code().unwrap_or(0);
                        break;
                    }
                    Ok(None) => {
                        thread::sleep(std::time::Duration::from_millis(300));
                    }
                    Err(_) => {
                        exit_code = -1;
                        break;
                    }
                }
            }

            // Remove from running processes and clean up extracted companion jars when no instance is running
            let no_running_left = {
                let mut procs = get_running_processes().lock().unwrap();
                procs.remove(&id_exit);
                procs.is_empty()
            };
            if no_running_left {
                let internal_mods = crate::FluxPaths::root().join("client").join("mods");
                if let Ok(entries) = fs::read_dir(&internal_mods) {
                    for entry in entries.flatten() {
                        let fname = entry.file_name().to_string_lossy().to_lowercase();
                        if fname.starts_with("moonmod") || fname.starts_with("fluxmod") {
                            let _ = fs::remove_file(entry.path());
                        }
                    }
                }
            }

            // Restore and focus launcher window when Minecraft process exits or closes
            #[cfg(feature = "tauri-app")]
            if let Some(window) = app_exit.get_webview_window("main") {
                let _ = window.show();
                let _ = window.unminimize();
                let _ = window.set_focus();
            }
            #[cfg(not(feature = "tauri-app"))]
            let _ = app_exit.emit("launcher-window-restore", serde_json::json!({}));

            #[cfg(target_os = "windows")]
            if let Some(hwnd) = win32::find_launcher_window(std::process::id()) {
                win32::focus_window(hwnd);
            }

            #[cfg(target_os = "windows")]
            {
                win32::restore_timer_resolution();
                win32::set_launcher_efficiency_mode(false);
            }

            let _ = app_exit.emit(
                "game-exit",
                GameExitEvent {
                    instance_id: id_exit,
                    exit_code,
                },
            );
        });

        Ok(pid)
    }

    /// Kills a running Minecraft instance process.
    pub fn kill_instance(instance_id: &str) -> Result<(), String> {
        let pid = {
            let mut procs = get_running_processes().lock().unwrap();
            procs.remove(instance_id)
        };

        if let Some(pid) = pid {
            #[cfg(target_os = "windows")]
            {
                use std::os::windows::process::CommandExt;
                const CREATE_NO_WINDOW: u32 = 0x08000000;
                let _ = Command::new("taskkill")
                    .args(["/F", "/T", "/PID", &pid.to_string()])
                    .creation_flags(CREATE_NO_WINDOW)
                    .output();
            }

            #[cfg(not(target_os = "windows"))]
            {
                let _ = Command::new("kill")
                    .args(["-9", &pid.to_string()])
                    .output();
            }

            Ok(())
        } else {
            Err("Instance is not currently running".to_string())
        }
    }

    /// Checks if an instance is running with thread-safe process registry verification.
    pub fn is_instance_running(instance_id: &str) -> bool {
        let mut procs = get_running_processes().lock().unwrap();
        if let Some(&pid) = procs.get(instance_id) {
            #[cfg(target_os = "windows")]
            {
                if !win32::is_pid_alive(pid) {
                    procs.remove(instance_id);
                    return false;
                }
            }
            #[cfg(target_os = "linux")]
            {
                if !std::path::Path::new(&format!("/proc/{}", pid)).exists() {
                    procs.remove(instance_id);
                    return false;
                }
            }
            true
        } else {
            false
        }
    }

    /// Reads latest.log lines directly from disk
    pub fn read_latest_log(instance_dir: &Path) -> Vec<String> {
        let log_file = instance_dir.join("logs").join("latest.log");
        if !log_file.exists() {
            return Vec::new();
        }

        if let Ok(file) = File::open(&log_file) {
            let reader = BufReader::new(file);
            reader.lines().flatten().collect()
        } else {
            Vec::new()
        }
    }
}

#[cfg(target_os = "windows")]
pub mod win32 {
    type BOOL = i32;
    type HWND = *mut std::ffi::c_void;
    type HANDLE = *mut std::ffi::c_void;
    type LPARAM = isize;
    type DWORD = u32;

    type WNDENUMPROC = Option<unsafe extern "system" fn(HWND, LPARAM) -> BOOL>;

    pub const IDLE_PRIORITY_CLASS: u32 = 0x00000040;
    pub const BELOW_NORMAL_PRIORITY_CLASS: u32 = 0x00004000;
    pub const NORMAL_PRIORITY_CLASS: u32 = 0x00000020;
    pub const ABOVE_NORMAL_PRIORITY_CLASS: u32 = 0x00008000;
    pub const HIGH_PRIORITY_CLASS: u32 = 0x00000080;

    const PROCESS_SET_INFORMATION: u32 = 0x0200;
    const PROCESS_QUERY_LIMITED_INFORMATION: u32 = 0x1000;

    #[allow(non_snake_case)]
    #[repr(C)]
    struct PROCESS_POWER_THROTTLING_STATE {
        Version: DWORD,
        ControlMask: DWORD,
        StateMask: DWORD,
    }

    #[allow(non_upper_case_globals)]
    const ProcessPowerThrottling: u32 = 4;
    const PROCESS_POWER_THROTTLING_CURRENT_VERSION: u32 = 1;
    const PROCESS_POWER_THROTTLING_EXECUTION_SPEED: u32 = 0x1;
    const PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION: u32 = 0x4;

    #[repr(C)]
    pub struct RECT {
        pub left: i32,
        pub top: i32,
        pub right: i32,
        pub bottom: i32,
    }

    #[link(name = "user32")]
    extern "system" {
        fn EnumWindows(lpEnumFunc: WNDENUMPROC, lParam: LPARAM) -> BOOL;
        fn GetWindowThreadProcessId(hWnd: HWND, lpdwProcessId: *mut DWORD) -> DWORD;
        fn IsWindowVisible(hWnd: HWND) -> BOOL;
        fn GetWindowRect(hWnd: HWND, lpRect: *mut RECT) -> BOOL;
        fn SetForegroundWindow(hWnd: HWND) -> BOOL;
        fn BringWindowToTop(hWnd: HWND) -> BOOL;
        fn ShowWindow(hWnd: HWND, nCmdShow: i32) -> BOOL;
    }

    #[link(name = "kernel32")]
    extern "system" {
        fn GetCurrentProcess() -> HANDLE;
        fn OpenProcess(dwDesiredAccess: DWORD, bInheritHandle: BOOL, dwProcessId: DWORD) -> HANDLE;
        fn WaitForSingleObject(hHandle: HANDLE, dwMilliseconds: DWORD) -> DWORD;
        fn CloseHandle(hObject: HANDLE) -> BOOL;
        fn SetPriorityClass(hProcess: HANDLE, dwPriorityClass: DWORD) -> BOOL;
        fn SetProcessInformation(
            hProcess: HANDLE,
            ProcessInformationClass: u32,
            ProcessInformation: *mut std::ffi::c_void,
            ProcessInformationSize: DWORD,
        ) -> BOOL;
        fn K32EmptyWorkingSet(hProcess: HANDLE) -> BOOL;
    }

    #[link(name = "winmm")]
    extern "system" {
        fn timeBeginPeriod(uPeriod: u32) -> u32;
        fn timeEndPeriod(uPeriod: u32) -> u32;
    }

    pub fn is_pid_alive(pid: u32) -> bool {
        const SYNCHRONIZE: u32 = 0x00100000;
        const WAIT_TIMEOUT: u32 = 0x00000102;
        unsafe {
            let handle = OpenProcess(SYNCHRONIZE, 0, pid);
            if handle.is_null() {
                return false;
            }
            let wait = WaitForSingleObject(handle, 0);
            CloseHandle(handle);
            wait == WAIT_TIMEOUT
        }
    }

    /// Puts the launcher process into Windows 11 EcoQoS (Efficiency Mode)
    pub fn set_launcher_efficiency_mode(enabled: bool) {
        unsafe {
            let proc = GetCurrentProcess();
            let mut state = PROCESS_POWER_THROTTLING_STATE {
                Version: PROCESS_POWER_THROTTLING_CURRENT_VERSION,
                ControlMask: PROCESS_POWER_THROTTLING_EXECUTION_SPEED,
                StateMask: if enabled { PROCESS_POWER_THROTTLING_EXECUTION_SPEED } else { 0 },
            };
            SetProcessInformation(
                proc,
                ProcessPowerThrottling,
                &mut state as *mut _ as *mut std::ffi::c_void,
                std::mem::size_of::<PROCESS_POWER_THROTTLING_STATE>() as DWORD,
            );
            let prio = if enabled { BELOW_NORMAL_PRIORITY_CLASS } else { NORMAL_PRIORITY_CLASS };
            SetPriorityClass(proc, prio);
        }
    }

    /// Boosts Minecraft game process to High Priority and unthrottled performance
    pub fn boost_game_process(target_pid: u32) {
        unsafe {
            let h_proc = OpenProcess(PROCESS_SET_INFORMATION | PROCESS_QUERY_LIMITED_INFORMATION, 0, target_pid);
            if !h_proc.is_null() {
                SetPriorityClass(h_proc, HIGH_PRIORITY_CLASS);
                let mut state = PROCESS_POWER_THROTTLING_STATE {
                    Version: PROCESS_POWER_THROTTLING_CURRENT_VERSION,
                    ControlMask: PROCESS_POWER_THROTTLING_EXECUTION_SPEED | PROCESS_POWER_THROTTLING_IGNORE_TIMER_RESOLUTION,
                    StateMask: 0, // Unthrottled!
                };
                SetProcessInformation(
                    h_proc,
                    ProcessPowerThrottling,
                    &mut state as *mut _ as *mut std::ffi::c_void,
                    std::mem::size_of::<PROCESS_POWER_THROTTLING_STATE>() as DWORD,
                );
                CloseHandle(h_proc);
            }
            // Lock kernel timer to 1ms
            timeBeginPeriod(1);
        }
    }

    pub fn restore_timer_resolution() {
        unsafe {
            timeEndPeriod(1);
        }
    }

    pub fn compact_memory() {
        unsafe {
            let proc = GetCurrentProcess();
            K32EmptyWorkingSet(proc);
        }
    }

    /// Automatically registers the Java runtime executable in Windows DirectX UserGpuPreferences
    /// to guarantee Minecraft executes on the high-performance discrete GPU (NVIDIA / AMD)
    /// instead of power-saving integrated graphics.
    pub fn set_dedicated_gpu_preference(java_bin: &std::path::Path) {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x08000000;

        let dir = match java_bin.parent() {
            Some(d) => d,
            None => return,
        };

        let mut targets = Vec::new();
        for name in &["java.exe", "javaw.exe"] {
            let p = dir.join(name);
            if p.is_file() {
                targets.push(p);
            }
        }

        if targets.is_empty() {
            targets.push(java_bin.to_path_buf());
        }

        for path in targets {
            let path_str = path.to_string_lossy();
            let _ = std::process::Command::new("reg.exe")
                .args(["add", r"HKCU\Software\Microsoft\DirectX\UserGpuPreferences", "/v", &path_str, "/t", "REG_SZ", "/d", "GpuPreference=2;", "/f"])
                .creation_flags(CREATE_NO_WINDOW)
                .output();
        }
    }

    struct SearchState {
        target_pid: u32,
        found_hwnd: Option<HWND>,
    }

    unsafe extern "system" fn enum_callback(hwnd: HWND, lparam: LPARAM) -> BOOL {
        let state = &mut *(lparam as *mut SearchState);
        let mut proc_id: u32 = 0;
        GetWindowThreadProcessId(hwnd, &mut proc_id);
        if proc_id == state.target_pid {
            if IsWindowVisible(hwnd) != 0 {
                let mut rect = RECT { left: 0, top: 0, right: 0, bottom: 0 };
                if GetWindowRect(hwnd, &mut rect) != 0 {
                    let width = rect.right - rect.left;
                    let height = rect.bottom - rect.top;
                    // Detect substantial Minecraft window (>200x200), not an invisible helper
                    if width > 200 && height > 200 {
                        state.found_hwnd = Some(hwnd);
                        return 0; // stop enumeration
                    }
                }
            }
        }
        1
    }

    pub fn find_game_window(target_pid: u32) -> Option<HWND> {
        let mut state = SearchState {
            target_pid,
            found_hwnd: None,
        };
        unsafe {
            EnumWindows(Some(enum_callback), &mut state as *mut _ as LPARAM);
        }
        state.found_hwnd
    }

    pub fn is_window_visible_for_pid(target_pid: u32) -> bool {
        find_game_window(target_pid).is_some()
    }

    unsafe extern "system" fn enum_launcher_callback(hwnd: HWND, lparam: LPARAM) -> BOOL {
        let state = &mut *(lparam as *mut SearchState);
        let mut proc_id: u32 = 0;
        GetWindowThreadProcessId(hwnd, &mut proc_id);
        if proc_id == state.target_pid {
            // Match the top-level launcher window even when minimized (where GetWindowRect is ~160x28)
            state.found_hwnd = Some(hwnd);
            return 0;
        }
        1
    }

    pub fn find_launcher_window(target_pid: u32) -> Option<HWND> {
        let mut state = SearchState {
            target_pid,
            found_hwnd: None,
        };
        unsafe {
            EnumWindows(Some(enum_launcher_callback), &mut state as *mut _ as LPARAM);
        }
        state.found_hwnd
    }

    pub fn focus_window(hwnd: HWND) {
        unsafe {
            ShowWindow(hwnd, 9); // SW_RESTORE
            BringWindowToTop(hwnd);
            SetForegroundWindow(hwnd);
        }
    }
}
