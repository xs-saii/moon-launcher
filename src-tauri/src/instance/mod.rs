pub mod content;
pub mod mod_porter;
pub use content::{ContentManager, InstalledItem, ContentMeta};
pub use mod_porter::*;

use serde::{Deserialize, Serialize};
use std::fs;
use std::time::{SystemTime, UNIX_EPOCH};
use crate::AppHandle;

use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InstanceConfig {
    pub id: String,
    pub name: String,
    pub version: String,
    pub loader: String,
    pub min_ram_mb: u32,
    pub max_ram_mb: u32,
    pub java_path: Option<String>,
    pub jvm_flags: Option<String>,
    pub created_at: u64,
    #[serde(default = "default_enable_flux_mod")]
    pub enable_flux_mod: Option<bool>,
    #[serde(default)]
    pub last_played: Option<u64>,
}

fn default_enable_flux_mod() -> Option<bool> {
    Some(true)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn list_instances() -> Result<Vec<InstanceConfig>, String> {
    let instances_dir = FluxPaths::instances();
    if !instances_dir.exists() {
        let _ = fs::create_dir_all(&instances_dir);
    }

    let mut instances = Vec::new();
    if let Ok(entries) = fs::read_dir(&instances_dir) {
        for entry in entries.flatten() {
            let config_path = entry.path().join("instance.json");
            if config_path.exists() {
                if let Ok(content) = fs::read_to_string(&config_path) {
                    if let Ok(config) = serde_json::from_str::<InstanceConfig>(&content) {
                        instances.push(config);
                    }
                }
            }
        }
    }

    // Default instance if none exists
    if instances.is_empty() {
        let default_config = InstanceConfig {
            id: "minecraft-1-21-11-fabric".to_string(),
            name: "Minecraft 1.21.11 (Fabric)".to_string(),
            version: "1.21.11".to_string(),
            loader: "fabric".to_string(),
            min_ram_mb: 2048,
            max_ram_mb: 4096,
            java_path: None,
            jvm_flags: None,
            created_at: SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs(),
            enable_flux_mod: Some(true),
            last_played: None,
        };

        let default_dir = instances_dir.join(&default_config.id);
        let _ = fs::create_dir_all(default_dir.join("mods"));
        let _ = fs::create_dir_all(default_dir.join("saves"));
        let _ = fs::create_dir_all(default_dir.join("resourcepacks"));
        let _ = fs::create_dir_all(default_dir.join("config"));
        let _ = fs::write(
            default_dir.join("instance.json"),
            serde_json::to_string_pretty(&default_config).unwrap(),
        );

        instances.push(default_config);
    }

    // Auto-migrate any unplayed default instances that had old 1.21.1 to 1.21.11 Fabric
    for inst in &mut instances {
        if (inst.name == "Latest Release" || inst.id == "vanilla-1-21-1") && inst.version == "1.21.1" && inst.last_played.is_none() {
            inst.name = "Minecraft 1.21.11 (Fabric)".to_string();
            inst.version = "1.21.11".to_string();
            inst.loader = "fabric".to_string();
            inst.enable_flux_mod = Some(true);
            let config_path = instances_dir.join(&inst.id).join("instance.json");
            let _ = fs::write(&config_path, serde_json::to_string_pretty(&inst).unwrap());
        }
    }

    instances.sort_by(|a, b| {
        let b_time = b.last_played.unwrap_or(b.created_at);
        let a_time = a.last_played.unwrap_or(a.created_at);
        b_time.cmp(&a_time)
    });
    Ok(instances)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn create_instance(
    app: AppHandle,
    name: String,
    version: String,
    loader: String,
) -> Result<InstanceConfig, String> {
    let clean_name: String = name
        .to_lowercase()
        .chars()
        .map(|c| if c.is_alphanumeric() { c } else { '-' })
        .collect();
    let trimmed = clean_name.trim_matches('-');
    let base_id = if trimmed.is_empty() { "instance" } else { trimmed };
    let mut collapsed = String::new();
    let mut prev_hyphen = false;
    for c in base_id.chars() {
        if c == '-' {
            if !prev_hyphen {
                collapsed.push('-');
                prev_hyphen = true;
            }
        } else {
            collapsed.push(c);
            prev_hyphen = false;
        }
    }

    let id = format!(
        "{}-{}",
        collapsed,
        SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs() % 10000
    );

    let instance_dir = FluxPaths::instances().join(&id);
    fs::create_dir_all(instance_dir.join("mods")).map_err(|e| e.to_string())?;
    fs::create_dir_all(instance_dir.join("saves")).map_err(|e| e.to_string())?;
    fs::create_dir_all(instance_dir.join("resourcepacks")).map_err(|e| e.to_string())?;
    fs::create_dir_all(instance_dir.join("config")).map_err(|e| e.to_string())?;

    // Seed 1.21.11 flagship configs
    if version == "1.21.11" {
        let version_json_path = instance_dir.join("1.21.11.json");
        let _ = fs::write(&version_json_path, include_str!("../../resources/1.21.11.json"));
        if loader.to_lowercase() == "fabric" {
            let fabric_path = instance_dir.join("fabric-loader.json");
            let _ = fs::write(&fabric_path, include_str!("../../resources/1.21.11-fabric.json"));
        }
    }

    // Cache companion mod in launcher internal client/mods dir (loaded via -Dfabric.addMods)
    let companion_spec = crate::launch::get_companion_for_version(&version);
    let mut has_companion = false;
    if let Some((mod_filename, bundled_bytes)) = companion_spec {
        has_companion = true;
        let internal_mods_dir = crate::paths::FluxPaths::root().join("client").join("mods");
        let _ = fs::create_dir_all(&internal_mods_dir);
        let cached_mod = internal_mods_dir.join(mod_filename);
        if !cached_mod.exists() {
            let _ = fs::write(&cached_mod, bundled_bytes);
        }
    }

    // Deploy Fast Better Grass
    crate::launch::ensure_better_grass_pack(&instance_dir, &version, has_companion);

    // Auto-install performance mods for Fabric instances
    if loader.to_lowercase() == "fabric" {
        let _ = crate::launch::fabric::FabricManager::ensure_performance_pack(
            &app,
            &version,
            &instance_dir.join("mods"),
        ).await;
    }

    // Look for existing client jar from other instances or cache to avoid re-downloading
    let target_jar = instance_dir.join(format!("{}.jar", version));
    if !target_jar.exists() {
        if let Ok(entries) = fs::read_dir(FluxPaths::instances()) {
            for entry in entries.flatten() {
                let candidate = entry.path().join(format!("{}.jar", version));
                if candidate != target_jar && candidate.exists() && candidate.metadata().map(|m| m.len() > 1_000_000).unwrap_or(false) {
                    let _ = fs::copy(&candidate, &target_jar);
                    break;
                }
            }
        }
    }

    let config = InstanceConfig {
        id: id.clone(),
        name,
        version: version.clone(),
        loader: loader.clone(),
        min_ram_mb: 2048,
        max_ram_mb: 4096,
        java_path: None,
        jvm_flags: None,
        created_at: SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs(),
        enable_flux_mod: Some(true),
        last_played: None,
    };

    let config_json = serde_json::to_string_pretty(&config).map_err(|e| e.to_string())?;
    fs::write(instance_dir.join("instance.json"), config_json).map_err(|e| e.to_string())?;

    // Pre-download all dependencies (client jar, java runtime, libraries, fabric, assets, companion mod) before play
    // Non-fatal if interrupted or offline; launch_instance will seamlessly handle remaining files
    if let Err(e) = crate::launch::ensure_instance_ready(&app, &id).await {
        eprintln!("[create_instance] Pre-download warning: {}. Launch will complete any remaining items.", e);
    }

    Ok(config)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn download_instance_files(app: AppHandle, id: String) -> Result<(), String> {
    crate::launch::ensure_instance_ready(&app, &id).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn update_instance_config(config: InstanceConfig) -> Result<(), String> {
    let instance_dir = FluxPaths::instances().join(&config.id);
    if !instance_dir.exists() {
        return Err("Instance directory does not exist".to_string());
    }

    let config_path = instance_dir.join("instance.json");
    let content = serde_json::to_string_pretty(&config).map_err(|e| e.to_string())?;
    fs::write(config_path, content).map_err(|e| e.to_string())?;
    Ok(())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn delete_instance(id: String) -> Result<(), String> {
    let instance_dir = FluxPaths::instances().join(&id);
    if instance_dir.exists() {
        fs::remove_dir_all(instance_dir).map_err(|e| e.to_string())?;
    }
    Ok(())
}

fn open_dir_in_os(dir: &std::path::Path) -> Result<(), String> {
    if !dir.exists() {
        fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    }

    #[cfg(target_os = "windows")]
    {
        std::process::Command::new("explorer")
            .arg(dir)
            .spawn()
            .map_err(|e| e.to_string())?;
    }

    #[cfg(target_os = "macos")]
    {
        std::process::Command::new("open")
            .arg(dir)
            .spawn()
            .map_err(|e| e.to_string())?;
    }

    #[cfg(target_os = "linux")]
    {
        std::process::Command::new("xdg-open")
            .arg(dir)
            .spawn()
            .map_err(|e| e.to_string())?;
    }

    Ok(())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn open_instance_folder(id: String) -> Result<(), String> {
    let instance_dir = FluxPaths::instances().join(&id);
    open_dir_in_os(&instance_dir)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn open_data_folder() -> Result<(), String> {
    open_dir_in_os(&FluxPaths::root())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn open_crash_reports_folder(instance_id: String) -> Result<(), String> {
    let crash_dir = FluxPaths::instances().join(&instance_id).join("crash-reports");
    open_dir_in_os(&crash_dir)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_list_installed(instance_id: String) -> Result<Vec<InstalledItem>, String> {
    ContentManager::list_installed(&instance_id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_toggle_item(
    instance_id: String,
    category: String,
    filename: String,
    enabled: bool,
) -> Result<(), String> {
    ContentManager::toggle_item(&instance_id, &category, &filename, enabled)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_remove_item(
    instance_id: String,
    category: String,
    filename: String,
) -> Result<(), String> {
    ContentManager::remove_item(&instance_id, &category, &filename)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn content_install_item(
    app: AppHandle,
    instance_id: String,
    category: String,
    download_url: String,
    filename: String,
    sha1: Option<String>,
    _sha512: Option<String>,
    meta: Option<ContentMeta>,
) -> Result<(), String> {
    ContentManager::install_file(
        &instance_id,
        &category,
        &download_url,
        &filename,
        sha1,
        None,
        meta,
        Some(app),
    ).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_create_snapshot(instance_id: String) -> Result<String, String> {
    if crate::launch::is_instance_running(instance_id.clone()) {
        return Err("Cannot create or rollback snapshots while the game is running!".to_string());
    }
    ContentManager::create_snapshot(&instance_id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_list_snapshots(instance_id: String) -> Result<Vec<String>, String> {
    ContentManager::list_snapshots(&instance_id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn content_rollback_snapshot(instance_id: String, snapshot_name: String) -> Result<(), String> {
    if crate::launch::is_instance_running(instance_id.clone()) {
        return Err("Cannot rollback mods while the game is running!".to_string());
    }
    ContentManager::rollback_snapshot(&instance_id, &snapshot_name)
}
