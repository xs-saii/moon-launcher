use std::fs;
use std::path::PathBuf;
use serde::{Deserialize, Serialize};
use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LauncherSettings {
    #[serde(default = "default_theme")]
    pub theme: String,
    #[serde(default = "default_ram_mb")]
    pub default_ram_mb: u32,
}

fn default_theme() -> String {
    "flux".to_string()
}

fn default_ram_mb() -> u32 {
    4096
}

impl Default for LauncherSettings {
    fn default() -> Self {
        Self {
            theme: default_theme(),
            default_ram_mb: default_ram_mb(),
        }
    }
}

pub fn set_default_ram_mb(mb: u32) -> Result<LauncherSettings, String> {
    let mut current = get_launcher_settings().unwrap_or_default();
    current.default_ram_mb = mb.clamp(2048, 16384);
    save_launcher_settings(current.clone())?;
    Ok(current)
}

pub fn settings_file_path() -> PathBuf {
    FluxPaths::settings()
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn get_launcher_settings() -> Result<LauncherSettings, String> {
    let path = settings_file_path();
    if !path.exists() {
        return Ok(LauncherSettings::default());
    }

    let contents = fs::read_to_string(&path)
        .map_err(|e| format!("Failed to read settings.json: {}", e))?;

    let settings: LauncherSettings = serde_json::from_str(&contents)
        .unwrap_or_else(|_| LauncherSettings::default());

    Ok(settings)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn save_launcher_settings(settings: LauncherSettings) -> Result<(), String> {
    let path = settings_file_path();
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent).map_err(|e| e.to_string())?;
    }

    let json = serde_json::to_string_pretty(&settings)
        .map_err(|e| format!("Failed to serialize settings: {}", e))?;

    fs::write(&path, json)
        .map_err(|e| format!("Failed to write settings.json: {}", e))?;

    // Synchronize theme to all instance fluxmod.json configs
    sync_theme_to_instances(&settings.theme)?;

    Ok(())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn set_launcher_theme(theme: String) -> Result<LauncherSettings, String> {
    let normalized = theme.to_lowercase();
    if normalized != "flux" && normalized != "black" && normalized != "rose" {
        return Err(format!("Invalid theme '{}'. Must be 'flux', 'black', or 'rose'", theme));
    }

    let mut current = get_launcher_settings().unwrap_or_default();
    current.theme = normalized.clone();

    save_launcher_settings(current.clone())?;

    Ok(current)
}

/// Iterates all instance configs and syncs the theme to fluxmod.json
fn sync_theme_to_instances(theme: &str) -> Result<(), String> {
    let instances_dir = FluxPaths::instances();
    if !instances_dir.exists() {
        return Ok(());
    }

    let upper_theme = theme.to_uppercase();

    if let Ok(entries) = fs::read_dir(&instances_dir) {
        for entry in entries.flatten() {
            let path = entry.path();
            if path.is_dir() {
                let config_dir = path.join("config");
                let flux_config_path = config_dir.join("fluxmod.json");

                // If config file already exists, update the "theme" field preserving everything else
                if flux_config_path.exists() {
                    if let Ok(content) = fs::read_to_string(&flux_config_path) {
                        if let Ok(mut json) = serde_json::from_str::<serde_json::Value>(&content) {
                            if let Some(obj) = json.as_object_mut() {
                                obj.insert("theme".to_string(), serde_json::Value::String(upper_theme.clone()));
                                if let Ok(pretty) = serde_json::to_string_pretty(&json) {
                                    let _ = fs::write(&flux_config_path, pretty);
                                }
                            }
                        }
                    }
                } else if config_dir.exists() {
                    // Config directory exists but fluxmod.json not yet created
                    let default_obj = serde_json::json!({
                        "masterEnabled": true,
                        "theme": upper_theme.clone()
                    });
                    if let Ok(pretty) = serde_json::to_string_pretty(&default_obj) {
                        let _ = fs::write(&flux_config_path, pretty);
                    }
                }
            }
        }
    }

    Ok(())
}
