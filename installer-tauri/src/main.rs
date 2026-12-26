#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use serde::Serialize;
use std::env;
use std::fs::{self, File};
use std::io::{Read, Seek, SeekFrom, Write};
use std::os::windows::process::CommandExt;
use std::path::PathBuf;
use std::process::Command;
use tauri::{AppHandle, Emitter};

const APP_VERSION: &str = "3.2.0";
const PAYLOAD_MAGIC: &[u8; 8] = b"MOONPKG1";
const CREATE_NO_WINDOW: u32 = 0x0800_0000;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct InitState {
    version: &'static str,
    installed: bool,
    installed_size_mb: u64,
    install_dir: String,
    data_dir: String,
    force_uninstall: bool,
    has_payload: bool,
}

#[derive(Serialize, Clone)]
#[serde(rename_all = "camelCase")]
struct ProgressEvent {
    pct: u32,
    status: String,
    sub: String,
    done: bool,
    error: Option<String>,
    mode: String,
}

fn get_install_dir() -> PathBuf {
    let local_app_data = env::var("LOCALAPPDATA").unwrap_or_else(|_| {
        let home = env::var("USERPROFILE").unwrap_or_else(|_| ".".to_string());
        format!("{}\\AppData\\Local", home)
    });
    PathBuf::from(local_app_data).join("Moon Launcher")
}

fn get_data_dir() -> PathBuf {
    let home = env::var("USERPROFILE").unwrap_or_else(|_| ".".to_string());
    PathBuf::from(home).join(".moonlauncher")
}

fn find_embedded_payload(self_exe: &PathBuf) -> Option<(u64, u64)> {
    let mut f = File::open(self_exe).ok()?;
    let file_len = f.metadata().ok()?.len();
    if file_len < 16 { return None; }
    f.seek(SeekFrom::End(-16)).ok()?;
    let mut footer = [0u8; 16];
    f.read_exact(&mut footer).ok()?;
    if &footer[8..16] != PAYLOAD_MAGIC { return None; }
    let payload_len = u64::from_le_bytes(footer[0..8].try_into().ok()?);
    if payload_len == 0 || payload_len + 16 > file_len { return None; }
    Some((file_len - 16 - payload_len, payload_len))
}

#[tauri::command]
fn get_init_state() -> InitState {
    let install_dir = get_install_dir();
    let exe = install_dir.join("moon-launcher.exe");
    let (installed, size_mb) = if let Ok(meta) = fs::metadata(&exe) {
        (true, (meta.len() / 1_048_576).max(1))
    } else {
        (false, 0)
    };
    let force_uninstall = env::args().any(|a| a.eq_ignore_ascii_case("--uninstall"));
    let has_payload = env::current_exe().ok().and_then(|p| find_embedded_payload(&p)).is_some();
    InitState {
        version: APP_VERSION,
        installed,
        installed_size_mb: size_mb,
        install_dir: install_dir.to_string_lossy().to_string(),
        data_dir: get_data_dir().to_string_lossy().to_string(),
        force_uninstall,
        has_payload,
    }
}

#[tauri::command]
fn launch_app(app: AppHandle) -> Result<(), String> {
    let exe = get_install_dir().join("moon-launcher.exe");
    if !exe.exists() {
        return Err("moon-launcher.exe not found".to_string());
    }
    Command::new(&exe).spawn().map_err(|e| e.to_string())?;
    app.exit(0);
    Ok(())
}

#[tauri::command]
fn start_install(app: AppHandle, desktop: bool, start_menu: bool, launch_after: bool) {
    std::thread::spawn(move || {
        let emit = |pct: u32, status: &str, sub: &str, done: bool, error: Option<String>| {
            let _ = app.emit("install-progress", ProgressEvent {
                pct,
                status: status.to_string(),
                sub: sub.to_string(),
                done,
                error,
                mode: "install".to_string(),
            });
        };

        let self_exe = match env::current_exe() {
            Ok(p) => p,
            Err(e) => { emit(0, "Installer error", "", false, Some(e.to_string())); return; }
        };
        let Some((offset, payload_len)) = find_embedded_payload(&self_exe) else {
            emit(0, "Offline payload missing", "", false, Some("Embedded moon-launcher.exe payload was not found.".to_string()));
            return;
        };

        let install_dir = get_install_dir();
        if let Err(e) = fs::create_dir_all(&install_dir) {
            emit(0, "Folder error", "", false, Some(e.to_string()));
            return;
        }

        emit(5, "Closing running instances...", "Preparing installation directory", false, None);
        let _ = Command::new("taskkill.exe").creation_flags(CREATE_NO_WINDOW).args(["/F", "/IM", "moon-launcher.exe"]).status();
        std::thread::sleep(std::time::Duration::from_millis(160));

        let exe_path = install_dir.join("moon-launcher.exe");
        let tmp_path = install_dir.join("moon-launcher.exe.tmp");

        let copy_res = (|| -> std::io::Result<()> {
            let mut src = File::open(&self_exe)?;
            src.seek(SeekFrom::Start(offset))?;
            let mut dst = File::create(&tmp_path)?;
            let mut buf = vec![0u8; 256 * 1024];
            let mut remaining = payload_len;
            let mut written: u64 = 0;
            let mut last_pct: u32 = 0;
            while remaining > 0 {
                let to_read = (remaining as usize).min(buf.len());
                let n = src.read(&mut buf[..to_read])?;
                if n == 0 {
                    return Err(std::io::Error::new(std::io::ErrorKind::UnexpectedEof, "Truncated payload"));
                }
                dst.write_all(&buf[..n])?;
                remaining -= n as u64;
                written += n as u64;
                let pct = 8 + ((written as f64 / payload_len as f64) * 82.0) as u32;
                if pct != last_pct {
                    last_pct = pct;
                    emit(
                        pct,
                        "Extracting Moon Launcher...",
                        &format!("{:.1} / {:.1} MB", written as f64 / 1_048_576.0, payload_len as f64 / 1_048_576.0),
                        false,
                        None,
                    );
                }
            }
            dst.flush()?;
            Ok(())
        })();

        if let Err(e) = copy_res {
            let _ = fs::remove_file(&tmp_path);
            emit(0, "Extraction failed", "", false, Some(e.to_string()));
            return;
        }

        let _ = fs::remove_file(&exe_path);
        if let Err(e) = fs::rename(&tmp_path, &exe_path) {
            emit(0, "Could not place executable", "", false, Some(e.to_string()));
            return;
        }

        emit(93, "Registering with Windows...", "Adding uninstall entry in Settings -> Apps", false, None);
        let uninst_path = install_dir.join("Moon-Launcher-Uninstall.exe");
        let _ = copy_stub_only(&self_exe, &uninst_path, offset);
        register_uninstall_entry(&exe_path, &uninst_path, &install_dir);

        if desktop || start_menu {
            emit(97, "Creating shortcuts...", "Desktop & Start Menu", false, None);
            create_shortcuts(&exe_path, &install_dir, desktop, start_menu);
        }

        emit(100, "Installed successfully!", "Moon Launcher is ready to play.", true, None);
        if launch_after {
            std::thread::sleep(std::time::Duration::from_millis(450));
            let _ = Command::new(&exe_path).spawn();
            app.exit(0);
        }
    });
}

#[tauri::command]
fn start_uninstall(app: AppHandle, keep_data: bool) {
    std::thread::spawn(move || {
        let emit = |pct: u32, status: &str, sub: &str, done: bool| {
            let _ = app.emit("install-progress", ProgressEvent {
                pct,
                status: status.to_string(),
                sub: sub.to_string(),
                done,
                error: None,
                mode: "uninstall".to_string(),
            });
        };

        emit(15, "Closing Moon Launcher...", "Stopping running instances", false);
        let _ = Command::new("taskkill.exe").creation_flags(CREATE_NO_WINDOW).args(["/F", "/IM", "moon-launcher.exe"]).status();
        std::thread::sleep(std::time::Duration::from_millis(180));

        emit(45, "Removing shortcuts & Apps entry...", "Cleaning Windows registration", false);
        if let Ok(profile) = env::var("USERPROFILE") {
            let _ = fs::remove_file(PathBuf::from(profile).join("Desktop\\Moon Launcher.lnk"));
        }
        if let Ok(appdata) = env::var("APPDATA") {
            let _ = fs::remove_file(PathBuf::from(appdata).join("Microsoft\\Windows\\Start Menu\\Programs\\Moon Launcher.lnk"));
        }
        unregister_uninstall_entry();

        emit(75, "Removing application files...", "Deleting Moon Launcher binary", false);
        let install_dir = get_install_dir();
        if install_dir.exists() { let _ = fs::remove_dir_all(&install_dir); }

        if !keep_data {
            emit(92, "Removing user data...", "Deleting .moonlauncher folder", false);
            let data_dir = get_data_dir();
            if data_dir.exists() { let _ = fs::remove_dir_all(&data_dir); }
        }

        let sub = if keep_data {
            "Launcher removed. Your worlds, mods & instances in .moonlauncher were kept."
        } else {
            "Launcher and all local user data were removed."
        };
        emit(100, "Moon Launcher uninstalled.", sub, true);
    });
}

fn copy_stub_only(src_exe: &PathBuf, dst_exe: &PathBuf, stub_len: u64) -> std::io::Result<()> {
    let mut src = File::open(src_exe)?;
    let mut dst = File::create(dst_exe)?;
    let mut buf = vec![0u8; 64 * 1024];
    let mut remaining = stub_len;
    while remaining > 0 {
        let to_read = (remaining as usize).min(buf.len());
        let n = src.read(&mut buf[..to_read])?;
        if n == 0 { break; }
        dst.write_all(&buf[..n])?;
        remaining -= n as u64;
    }
    dst.flush()?;
    Ok(())
}

fn create_shortcuts(exe_path: &PathBuf, work_dir: &PathBuf, desktop: bool, start_menu: bool) {
    let exe_s = exe_path.to_string_lossy().replace('\'', "''");
    let dir_s = work_dir.to_string_lossy().replace('\'', "''");
    let mut paths: Vec<&str> = Vec::new();
    if desktop { paths.push("\"$env:USERPROFILE\\Desktop\\Moon Launcher.lnk\""); }
    if start_menu { paths.push("\"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\\Moon Launcher.lnk\""); }
    if paths.is_empty() { return; }
    let ps = format!(
        "$sh = New-Object -ComObject WScript.Shell; $paths = @({}); foreach ($p in $paths) {{ $sc = $sh.CreateShortcut($p); $sc.TargetPath = '{exe_s}'; $sc.WorkingDirectory = '{dir_s}'; $sc.IconLocation = '{exe_s},0'; $sc.Save(); }}",
        paths.join(",")
    );
    let _ = Command::new("powershell.exe").creation_flags(CREATE_NO_WINDOW).args(["-NoProfile", "-WindowStyle", "Hidden", "-Command", &ps]).status();
}

fn register_uninstall_entry(exe_path: &PathBuf, uninst_path: &PathBuf, install_dir: &PathBuf) {
    let exe_s = exe_path.to_string_lossy().replace('\'', "''");
    let uninst_s = uninst_path.to_string_lossy().replace('\'', "''");
    let dir_s = install_dir.to_string_lossy().replace('\'', "''");
    let ps = format!(
        "$k = 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\MoonLauncher'; \
        New-Item -Path $k -Force | Out-Null; \
        Set-ItemProperty -Path $k -Name 'DisplayName' -Value 'Moon Launcher'; \
        Set-ItemProperty -Path $k -Name 'DisplayVersion' -Value '{APP_VERSION}'; \
        Set-ItemProperty -Path $k -Name 'Publisher' -Value 'Moon Client'; \
        Set-ItemProperty -Path $k -Name 'InstallLocation' -Value '{dir_s}'; \
        Set-ItemProperty -Path $k -Name 'DisplayIcon' -Value '{exe_s},0'; \
        Set-ItemProperty -Path $k -Name 'UninstallString' -Value '\"{uninst_s}\" --uninstall'; \
        Set-ItemProperty -Path $k -Name 'NoModify' -Value 1 -Type DWord; \
        Set-ItemProperty -Path $k -Name 'NoRepair' -Value 0 -Type DWord;"
    );
    let _ = Command::new("powershell.exe").creation_flags(CREATE_NO_WINDOW).args(["-NoProfile", "-WindowStyle", "Hidden", "-Command", &ps]).status();
}

fn unregister_uninstall_entry() {
    let ps = "Remove-Item -Path 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\MoonLauncher' -Recurse -Force -ErrorAction SilentlyContinue";
    let _ = Command::new("powershell.exe").creation_flags(CREATE_NO_WINDOW).args(["-NoProfile", "-WindowStyle", "Hidden", "-Command", ps]).status();
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            get_init_state,
            launch_app,
            start_install,
            start_uninstall
        ])
        .run(tauri::generate_context!())
        .expect("error while running Moon Client Setup");
}
