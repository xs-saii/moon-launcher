pub mod events;
pub mod paths;
pub mod downloader;
pub mod java;
pub mod version;
pub mod instance;
pub mod auth;
pub mod launch;
pub mod provider;
pub mod settings;
pub mod profile;
pub mod updater;

#[cfg(feature = "native-ui")]
pub mod ui;

#[cfg(feature = "tauri-app")]
pub use tauri::AppHandle;
#[cfg(not(feature = "tauri-app"))]
pub type AppHandle = crate::events::EventBus;

use paths::FluxPaths;
#[cfg(feature = "tauri-app")]
use tauri::Manager;

#[cfg(feature = "tauri-app")]
#[tauri::command]
fn window_show(window: tauri::Window) {
    let _ = window.show();
    let _ = window.set_focus();
}

#[cfg(feature = "tauri-app")]
#[tauri::command]
fn window_start_dragging(window: tauri::Window) {
    let _ = window.start_dragging();
}

#[cfg(feature = "tauri-app")]
#[tauri::command]
fn window_minimize(window: tauri::Window) {
    let _ = window.minimize();
}

#[cfg(feature = "tauri-app")]
#[tauri::command]
fn window_toggle_maximize(window: tauri::Window) {
    if window.is_maximized().unwrap_or(false) {
        let _ = window.unmaximize();
    } else {
        let _ = window.maximize();
    }
}

#[cfg(feature = "tauri-app")]
#[tauri::command]
fn window_close(window: tauri::Window) {
    let _ = window.close();
    std::process::exit(0);
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn get_system_info() -> Result<serde_json::Value, String> {
    use sysinfo::{System, Pid};
    let mut sys = System::new_all();
    sys.refresh_all();
    let total_ram_mb = sys.total_memory() / 1024 / 1024;
    let available_ram_mb = sys.available_memory() / 1024 / 1024;
    let cpu_count = sys.cpus().len();

    let current_pid = Pid::from_u32(std::process::id());
    let (flux_mem_mb, flux_cpu_pct) = if let Some(proc) = sys.process(current_pid) {
        let mem = (proc.memory() as f64 / 1024.0 / 1024.0 * 10.0).round() / 10.0;
        let cpu = (proc.cpu_usage() as f64 * 10.0).round() / 10.0;
        (mem, cpu)
    } else {
        (0.0, 0.0)
    };

    Ok(serde_json::json!({
        "app_name": "Moon Launcher",
        "app_version": env!("CARGO_PKG_VERSION"),
        "total_ram_mb": total_ram_mb,
        "available_ram_mb": available_ram_mb,
        "cpu_count": cpu_count,
        "flux_memory_mb": flux_mem_mb,
        "flux_cpu_pct": flux_cpu_pct
    }))
}

#[cfg(all(feature = "native-ui", not(feature = "tauri-app")))]
pub fn run() {
    if let Err(e) = FluxPaths::ensure_all_dirs() {
        eprintln!("Warning: Failed to initialize Flux directory layout: {}", e);
    }
    ui::run();
}

#[cfg(feature = "tauri-app")]
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    // Ensure all directories exist on startup
    if let Err(e) = FluxPaths::ensure_all_dirs() {
        eprintln!("Warning: Failed to initialize Flux directory layout: {}", e);
    }

    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_process::init())
        .on_window_event(|_window, event| {
            match event {
                tauri::WindowEvent::CloseRequested { .. } | tauri::WindowEvent::Destroyed => {
                    std::process::exit(0);
                }
                _ => {}
            }
        })
        .invoke_handler(tauri::generate_handler![
            get_system_info,
            window_show,
            window_start_dragging,
            window_minimize,
            window_toggle_maximize,
            window_close,
            downloader::verify_file,
            downloader::download_single_file,
            downloader::download_batch_files,
            java::detect_java_runtimes,
            java::install_adoptium_java,
            java::get_required_java,
            version::fetch_version_manifest,
            instance::list_instances,
            instance::create_instance,
            instance::download_instance_files,
            instance::update_instance_config,
            instance::delete_instance,
            instance::open_instance_folder,
            instance::open_data_folder,
            instance::open_crash_reports_folder,
            instance::content_list_installed,
            instance::content_toggle_item,
            instance::content_remove_item,
            instance::content_install_item,
            instance::content_create_snapshot,
            instance::content_list_snapshots,
            instance::content_rollback_snapshot,
            instance::port_scan_mods,
            instance::port_install_mods,
            auth::auth_list_accounts,
            auth::auth_get_active_account,
            auth::auth_set_active_account,
            auth::auth_add_offline_account,
            auth::auth_remove_account,
            auth::auth_start_microsoft_login,
            auth::auth_poll_microsoft_login,
            auth::auth_set_offline_skin,
            auth::auth_fetch_skin_by_username,
            auth::auth_remove_offline_skin,
            launch::launch_instance,
            launch::kill_instance,
            launch::is_instance_running,
            launch::launch_get_latest_log,
            launch::launch_list_crash_reports,
            launch::launch_read_crash_report,
            launch::launch_get_latest_crash_report,
            launch::launch_open_crash_reports_dir,
            provider::modrinth_search,
            provider::modrinth_get_project,
            provider::modrinth_list_versions,
            provider::modrinth_get_version,
            provider::modrinth_resolve_dependencies,
            provider::modrinth_check_updates_by_hashes,
            provider::modrinth_install_modpack,
            provider::modrinth_import_mrpack,
            settings::get_launcher_settings,
            settings::save_launcher_settings,
            settings::set_launcher_theme,
            profile::list_profiles,
            profile::create_profile,
            profile::switch_profile,
            profile::rename_profile,
            profile::delete_profile,
            profile::export_profile,
            profile::import_profile,
            updater::check_for_launcher_updates,
            updater::download_and_install_nsis_update
        ])
        .setup(|app| {
            #[cfg(target_os = "windows")]
            std::thread::spawn(|| {
                use std::os::windows::process::CommandExt;
                const CREATE_NO_WINDOW: u32 = 0x08000000;
                if let Ok(exe) = std::env::current_exe() {
                    let exe_str = exe.to_string_lossy().replace('\'', "''");
                    let dir_str = exe.parent().map(|p| p.to_string_lossy().to_string()).unwrap_or_default().replace('\'', "''");
                    let ps = format!(
                        "$sh = New-Object -ComObject WScript.Shell; \
                        @(\"$env:USERPROFILE\\Desktop\", \"$env:PUBLIC\\Desktop\", \"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\", \"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\\Flux Launcher\") | ForEach-Object {{ \
                            $oldLnk = Join-Path $_ 'Flux Launcher.lnk'; \
                            if (Test-Path $oldLnk) {{ \
                                $newDir = if ($_ -like '*Flux Launcher') {{ Join-Path (Split-Path -Parent $_) 'Moon Launcher' }} else {{ $_ }}; \
                                if (-not (Test-Path $newDir)) {{ New-Item -ItemType Directory -Path $newDir -Force | Out-Null }}; \
                                $sc = $sh.CreateShortcut((Join-Path $newDir 'Moon Launcher.lnk')); $sc.TargetPath = '{}'; $sc.WorkingDirectory = '{}'; $sc.Save(); \
                                Remove-Item $oldLnk -Force -ErrorAction SilentlyContinue; \
                            }} \
                        }}",
                        exe_str, dir_str
                    );
                    let _ = std::process::Command::new("powershell.exe")
                        .args(["-NoProfile", "-WindowStyle", "Hidden", "-Command", &ps])
                        .creation_flags(CREATE_NO_WINDOW)
                        .spawn();
                }
            });
            if let Some(main_window) = app.get_webview_window("main") {
                let win = main_window.clone();
                std::thread::spawn(move || {
                    std::thread::sleep(std::time::Duration::from_millis(1500));
                    let _ = win.show();
                });
            }
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("error while running Moon Launcher application");
}
