use std::fs;
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use serde::{Deserialize, Serialize};
use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProfileMetadata {
    pub id: String,
    pub name: String,
    pub theme: String,
    pub instance_count: usize,
    pub created_at: i64,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProfileRegistryResponse {
    pub active_profile_id: String,
    pub profiles: Vec<ProfileMetadata>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StoredProfile {
    pub id: String,
    pub name: String,
    #[serde(default = "default_theme")]
    pub theme: String,
    pub created_at: i64,
    pub updated_at: i64,
}

fn default_theme() -> String {
    "flux".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct StoredRegistry {
    pub active_profile_id: String,
    pub profiles: Vec<StoredProfile>,
}

fn count_instances(profile_id: &str) -> usize {
    let instances_dir = FluxPaths::profiles_dir().join(profile_id).join("instances");
    if !instances_dir.exists() {
        return 0;
    }
    match fs::read_dir(instances_dir) {
        Ok(entries) => entries
            .flatten()
            .filter(|e| e.path().is_dir())
            .count(),
        Err(_) => 0,
    }
}

fn read_registry() -> Result<StoredRegistry, String> {
    let path = FluxPaths::profiles_registry();
    if !path.exists() {
        let _ = FluxPaths::ensure_all_dirs();
    }

    let contents = fs::read_to_string(&path)
        .map_err(|e| format!("Failed to read profiles.json: {}", e))?;

    let registry: StoredRegistry = serde_json::from_str(&contents)
        .map_err(|e| format!("Failed to parse profiles.json: {}", e))?;

    Ok(registry)
}

fn save_registry(registry: &StoredRegistry) -> Result<(), String> {
    let path = FluxPaths::profiles_registry();
    let json = serde_json::to_string_pretty(registry)
        .map_err(|e| format!("Failed to serialize profiles.json: {}", e))?;
    fs::write(&path, json)
        .map_err(|e| format!("Failed to write profiles.json: {}", e))?;
    Ok(())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn list_profiles() -> Result<ProfileRegistryResponse, String> {
    let registry = read_registry()?;
    let active_id = registry.active_profile_id.clone();

    let profiles = registry.profiles.into_iter().map(|p| {
        let count = count_instances(&p.id);
        ProfileMetadata {
            id: p.id,
            name: p.name,
            theme: p.theme,
            instance_count: count,
            created_at: p.created_at,
            updated_at: p.updated_at,
        }
    }).collect();

    Ok(ProfileRegistryResponse {
        active_profile_id: active_id,
        profiles,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn create_profile(name: String, theme: Option<String>) -> Result<ProfileMetadata, String> {
    let trimmed_name = name.trim();
    if trimmed_name.is_empty() {
        return Err("Profile name cannot be empty".to_string());
    }

    let mut registry = read_registry()?;

    // Check for duplicate name
    if registry.profiles.iter().any(|p| p.name.eq_ignore_ascii_case(trimmed_name)) {
        return Err(format!("A profile named '{}' already exists", trimmed_name));
    }

    let id = format!("prof_{}", &uuid::Uuid::new_v4().to_string()[..8]);
    let now = chrono::Utc::now().timestamp_millis();
    let selected_theme = theme.unwrap_or_else(|| "flux".to_string());

    let profile_dir = FluxPaths::profiles_dir().join(&id);
    let instances_dir = profile_dir.join("instances");
    fs::create_dir_all(&instances_dir)
        .map_err(|e| format!("Failed to create profile directories: {}", e))?;

    // Create profile-scoped settings.json
    let settings_path = profile_dir.join("settings.json");
    let initial_settings = serde_json::json!({
        "theme": selected_theme
    });
    let _ = fs::write(&settings_path, serde_json::to_string_pretty(&initial_settings).unwrap_or_default());

    let stored = StoredProfile {
        id: id.clone(),
        name: trimmed_name.to_string(),
        theme: selected_theme.clone(),
        created_at: now,
        updated_at: now,
    };

    registry.profiles.push(stored);
    save_registry(&registry)?;

    Ok(ProfileMetadata {
        id,
        name: trimmed_name.to_string(),
        theme: selected_theme,
        instance_count: 0,
        created_at: now,
        updated_at: now,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn switch_profile(profile_id: String) -> Result<ProfileMetadata, String> {
    let mut registry = read_registry()?;

    let target = registry.profiles.iter().find(|p| p.id == profile_id)
        .cloned()
        .ok_or_else(|| format!("Profile '{}' not found", profile_id))?;

    registry.active_profile_id = profile_id.clone();
    save_registry(&registry)?;

    FluxPaths::set_active_profile_id(&profile_id);

    // Ensure profile directories exist
    let _ = fs::create_dir_all(FluxPaths::instances());

    // Synchronize active profile theme
    let _ = crate::settings::set_launcher_theme(target.theme.clone());

    let count = count_instances(&target.id);
    Ok(ProfileMetadata {
        id: target.id,
        name: target.name,
        theme: target.theme,
        instance_count: count,
        created_at: target.created_at,
        updated_at: target.updated_at,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn rename_profile(profile_id: String, new_name: String) -> Result<ProfileMetadata, String> {
    let trimmed = new_name.trim();
    if trimmed.is_empty() {
        return Err("Profile name cannot be empty".to_string());
    }

    let mut registry = read_registry()?;

    if registry.profiles.iter().any(|p| p.id != profile_id && p.name.eq_ignore_ascii_case(trimmed)) {
        return Err(format!("A profile named '{}' already exists", trimmed));
    }

    let idx = registry.profiles.iter().position(|p| p.id == profile_id)
        .ok_or_else(|| format!("Profile '{}' not found", profile_id))?;

    let now = chrono::Utc::now().timestamp_millis();
    registry.profiles[idx].name = trimmed.to_string();
    registry.profiles[idx].updated_at = now;

    let updated = registry.profiles[idx].clone();
    save_registry(&registry)?;

    let count = count_instances(&updated.id);
    Ok(ProfileMetadata {
        id: updated.id,
        name: updated.name,
        theme: updated.theme,
        instance_count: count,
        created_at: updated.created_at,
        updated_at: updated.updated_at,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn delete_profile(profile_id: String) -> Result<ProfileRegistryResponse, String> {
    let mut registry = read_registry()?;

    if registry.profiles.len() <= 1 {
        return Err("Cannot delete the only remaining profile".to_string());
    }

    let exists = registry.profiles.iter().any(|p| p.id == profile_id);
    if !exists {
        return Err(format!("Profile '{}' not found", profile_id));
    }

    // If deleting the active profile, switch to the first remaining profile
    if registry.active_profile_id == profile_id {
        let fallback = registry.profiles.iter().find(|p| p.id != profile_id)
            .map(|p| p.id.clone())
            .ok_or_else(|| "No fallback profile available".to_string())?;

        registry.active_profile_id = fallback.clone();
        FluxPaths::set_active_profile_id(&fallback);
    }

    // Remove from registry
    registry.profiles.retain(|p| p.id != profile_id);
    save_registry(&registry)?;

    // Safely remove the profile directory
    // NOTE: Shared download cache (~/.fluxlauncher/cache/), Java runtimes, and auth credentials
    // are strictly outside the profiles directory and remain 100% intact.
    let profile_dir = FluxPaths::profiles_dir().join(&profile_id);
    if profile_dir.exists() {
        let _ = fs::remove_dir_all(&profile_dir);
    }

    list_profiles()
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn export_profile(profile_id: String, export_path: String) -> Result<String, String> {
    let registry = read_registry()?;
    let profile = registry.profiles.iter().find(|p| p.id == profile_id)
        .ok_or_else(|| format!("Profile '{}' not found", profile_id))?;

    let profile_dir = FluxPaths::profiles_dir().join(&profile_id);
    if !profile_dir.exists() {
        return Err("Profile folder does not exist on disk".to_string());
    }

    let dest_path = PathBuf::from(&export_path);
    if let Some(parent) = dest_path.parent() {
        let _ = fs::create_dir_all(parent);
    }

    let file = fs::File::create(&dest_path)
        .map_err(|e| format!("Failed to create export file: {}", e))?;

    let mut zip = zip::ZipWriter::new(file);
    let options = zip::write::SimpleFileOptions::default()
        .compression_method(zip::CompressionMethod::Deflated);

    // 1. Write profile manifest
    let manifest_data = serde_json::json!({
        "name": profile.name,
        "theme": profile.theme,
        "exported_at": chrono::Utc::now().timestamp_millis(),
        "version": "1.0"
    });
    zip.start_file("flux_profile_manifest.json", options)
        .map_err(|e| format!("Zip error: {}", e))?;
    zip.write_all(manifest_data.to_string().as_bytes())
        .map_err(|e| format!("Zip write error: {}", e))?;

    // 2. Recursively archive profile folder (excluding caches)
    fn add_dir_to_zip<W: Write + std::io::Seek>(
        zip: &mut zip::ZipWriter<W>,
        base_dir: &Path,
        current_dir: &Path,
        options: zip::write::SimpleFileOptions,
    ) -> Result<(), String> {
        if let Ok(entries) = fs::read_dir(current_dir) {
            for entry in entries.flatten() {
                let path = entry.path();
                let file_name = entry.file_name().to_string_lossy().to_string();

                // Exclude heavy temporary caches
                if file_name == "assets" || file_name == "libraries" || file_name == "temp" {
                    continue;
                }

                let rel_path = path.strip_prefix(base_dir)
                    .map_err(|e| e.to_string())?
                    .to_string_lossy()
                    .replace('\\', "/");

                if path.is_dir() {
                    zip.add_directory(&rel_path, options)
                        .map_err(|e| format!("Zip add_dir error: {}", e))?;
                    add_dir_to_zip(zip, base_dir, &path, options)?;
                } else if path.is_file() {
                    zip.start_file(&rel_path, options)
                        .map_err(|e| format!("Zip start_file error: {}", e))?;
                    if let Ok(mut f) = fs::File::open(&path) {
                        let mut buffer = Vec::new();
                        let _ = f.read_to_end(&mut buffer);
                        let _ = zip.write_all(&buffer);
                    }
                }
            }
        }
        Ok(())
    }

    add_dir_to_zip(&mut zip, &profile_dir, &profile_dir, options)?;
    zip.finish().map_err(|e| format!("Failed to finalize zip export: {}", e))?;

    Ok(format!("Profile successfully exported to {}", export_path))
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn import_profile(import_path: String) -> Result<ProfileMetadata, String> {
    let file = fs::File::open(&import_path)
        .map_err(|e| format!("Failed to open import file: {}", e))?;

    let mut archive = zip::ZipArchive::new(file)
        .map_err(|e| format!("Invalid profile archive (.fluxprofile): {}", e))?;

    // Read manifest
    let mut manifest_content = String::new();
    if let Ok(mut manifest_file) = archive.by_name("flux_profile_manifest.json") {
        let _ = manifest_file.read_to_string(&mut manifest_content);
    }

    let manifest_val: serde_json::Value = serde_json::from_str(&manifest_content)
        .unwrap_or(serde_json::json!({}));

    let raw_name = manifest_val.get("name").and_then(|v| v.as_str()).unwrap_or("Imported Profile");
    let theme = manifest_val.get("theme").and_then(|v| v.as_str()).unwrap_or("flux");

    let mut registry = read_registry()?;

    // Create unique name if collision
    let mut profile_name = raw_name.to_string();
    let mut counter = 1;
    while registry.profiles.iter().any(|p| p.name.eq_ignore_ascii_case(&profile_name)) {
        profile_name = format!("{} ({})", raw_name, counter);
        counter += 1;
    }

    let new_id = format!("prof_{}", &uuid::Uuid::new_v4().to_string()[..8]);
    let target_dir = FluxPaths::profiles_dir().join(&new_id);
    fs::create_dir_all(&target_dir)
        .map_err(|e| format!("Failed to create imported profile directory: {}", e))?;

    // Extract all archive entries (except manifest)
    for i in 0..archive.len() {
        let mut file = archive.by_index(i)
            .map_err(|e| format!("Zip entry read error: {}", e))?;

        let entry_name = file.name().to_string();
        if entry_name == "flux_profile_manifest.json" {
            continue;
        }

        let out_path = match crate::java::extractor::safe_join_relative(&target_dir, &entry_name) {
            Some(p) => p,
            None => continue,
        };
        if file.is_dir() {
            let _ = fs::create_dir_all(&out_path);
        } else {
            if let Some(parent) = out_path.parent() {
                let _ = fs::create_dir_all(parent);
            }
            if let Ok(mut out_file) = fs::File::create(&out_path) {
                let mut buffer = Vec::new();
                let _ = file.read_to_end(&mut buffer);
                let _ = out_file.write_all(&buffer);
            }
        }
    }

    let now = chrono::Utc::now().timestamp_millis();
    let stored = StoredProfile {
        id: new_id.clone(),
        name: profile_name.clone(),
        theme: theme.to_string(),
        created_at: now,
        updated_at: now,
    };

    registry.profiles.push(stored);
    save_registry(&registry)?;

    let count = count_instances(&new_id);
    Ok(ProfileMetadata {
        id: new_id,
        name: profile_name,
        theme: theme.to_string(),
        instance_count: count,
        created_at: now,
        updated_at: now,
    })
}
