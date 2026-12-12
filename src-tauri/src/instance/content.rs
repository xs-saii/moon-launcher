use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};
use serde::{Deserialize, Serialize};
use sha1::{Digest, Sha1};

use crate::paths::FluxPaths;
use crate::downloader::engine::{DownloadEngine, DownloadTask};
use tauri::AppHandle;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ContentUpdateItem {
    pub current_filename: String,
    pub current_version: String,
    pub new_version: String,
    pub new_version_id: String,
    pub new_filename: String,
    pub download_url: String,
    pub sha1: Option<String>,
    pub changelog: Option<String>,
    pub project_name: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ContentMeta {
    pub project_id: Option<String>,
    pub project_name: Option<String>,
    pub version_id: Option<String>,
    pub version_number: Option<String>,
    pub icon_url: Option<String>,
    pub source: String, // "modrinth" or "manual"
    pub sha1: Option<String>,
    pub sha512: Option<String>,
    pub installed_at: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InstalledItem {
    pub id: String,
    pub filename: String,
    pub display_name: String,
    pub category: String, // "mods", "resourcepacks", "shaderpacks", "datapacks"
    pub enabled: bool,
    pub file_size: u64,
    pub sha1: String,
    pub source: String,
    pub version_number: Option<String>,
    pub project_id: Option<String>,
    pub icon_url: Option<String>,
    pub installed_at: u64,
}

pub struct ContentManager;

impl ContentManager {
    fn get_meta_map(instance_dir: &Path) -> HashMap<String, ContentMeta> {
        let meta_file = instance_dir.join(".flux_content.json");
        if meta_file.exists() {
            if let Ok(content) = fs::read_to_string(&meta_file) {
                if let Ok(map) = serde_json::from_str::<HashMap<String, ContentMeta>>(&content) {
                    return map;
                }
            }
        }
        HashMap::new()
    }

    fn save_meta_map(instance_dir: &Path, map: &HashMap<String, ContentMeta>) -> Result<(), String> {
        let meta_file = instance_dir.join(".flux_content.json");
        let content = serde_json::to_string_pretty(map)
            .map_err(|e| format!("Failed to serialize content metadata: {}", e))?;
        fs::write(&meta_file, content)
            .map_err(|e| format!("Failed to write content metadata: {}", e))?;
        Ok(())
    }

    pub fn resolve_destination(
        instance_id: &str,
        category_or_type: &str,
        world_name: Option<&str>,
    ) -> Result<PathBuf, String> {
        let instance_dir = FluxPaths::instances().join(instance_id);
        if !instance_dir.exists() {
            return Err(format!("Instance '{}' does not exist", instance_id));
        }

        let cat_lower = category_or_type.to_lowercase();
        let target_dir = match cat_lower.as_str() {
            "mod" | "mods" => instance_dir.join("mods"),
            "resourcepack" | "resourcepacks" => instance_dir.join("resourcepacks"),
            "shader" | "shaders" | "shaderpack" | "shaderpacks" => instance_dir.join("shaderpacks"),
            "datapack" | "datapacks" => {
                let world = world_name.unwrap_or("world");
                if world.contains("..") || world.contains('/') || world.contains('\\') || world.is_empty() {
                    return Err("Invalid world name for datapack destination".to_string());
                }
                instance_dir.join("saves").join(world).join("datapacks")
            }
            "modpack" | "modpacks" => {
                return Err("Modpacks cannot be installed into a mods folder; create or import a modpack instance instead.".to_string());
            }
            _ => instance_dir.join("mods"),
        };

        if !target_dir.exists() {
            fs::create_dir_all(&target_dir)
                .map_err(|e| format!("Failed to create destination directory: {}", e))?;
        }

        Ok(target_dir)
    }

    fn compute_file_sha1(path: &Path) -> Option<String> {
        let bytes = fs::read(path).ok()?;
        let mut hasher = Sha1::new();
        hasher.update(&bytes);
        Some(format!("{:x}", hasher.finalize()))
    }

    pub fn list_installed(instance_id: &str) -> Result<Vec<InstalledItem>, String> {
        let instance_dir = FluxPaths::instances().join(instance_id);
        if !instance_dir.exists() {
            return Err(format!("Instance '{}' not found", instance_id));
        }

        let meta_map = Self::get_meta_map(&instance_dir);
        let mut items = Vec::new();

        let categories = [
            ("mods", instance_dir.join("mods")),
            ("resourcepacks", instance_dir.join("resourcepacks")),
            ("shaderpacks", instance_dir.join("shaderpacks")),
        ];

        for (category, dir_path) in categories {
            if !dir_path.exists() {
                continue;
            }

            if let Ok(entries) = fs::read_dir(&dir_path) {
                for entry in entries.flatten() {
                    let path = entry.path();
                    if !path.is_file() {
                        continue;
                    }

                    let file_name = path.file_name().unwrap_or_default().to_string_lossy().to_string();
                    let lower_f = file_name.to_lowercase();
                    if lower_f.contains("fluxmod") || lower_f.contains("caxton") {
                        continue;
                    }
                    let enabled = !file_name.ends_with(".disabled");
                    let clean_name = if !enabled {
                        file_name.trim_end_matches(".disabled").to_string()
                    } else {
                        file_name.clone()
                    };

                    let meta_opt = meta_map.get(&clean_name).or_else(|| meta_map.get(&file_name));
                    let size = entry.metadata().map(|m| m.len()).unwrap_or(0);
                    let sha1 = Self::compute_file_sha1(&path).unwrap_or_default();

                    let (source, display_name, version_num, proj_id, icon, installed_at) = match meta_opt {
                        Some(m) => (
                            m.source.clone(),
                            m.project_name.clone().unwrap_or_else(|| clean_name.clone()),
                            m.version_number.clone(),
                            m.project_id.clone(),
                            m.icon_url.clone(),
                            m.installed_at,
                        ),
                        None => (
                            "manual".to_string(),
                            clean_name.clone(),
                            None,
                            None,
                            None,
                            0,
                        ),
                    };

                    items.push(InstalledItem {
                        id: file_name.clone(),
                        filename: file_name,
                        display_name,
                        category: category.to_string(),
                        enabled,
                        file_size: size,
                        sha1,
                        source,
                        version_number: version_num,
                        project_id: proj_id,
                        icon_url: icon,
                        installed_at,
                    });
                }
            }
        }

        // Also check saves/*/datapacks
        let saves_dir = instance_dir.join("saves");
        if saves_dir.exists() {
            if let Ok(worlds) = fs::read_dir(&saves_dir) {
                for world in worlds.flatten() {
                    let dp_dir = world.path().join("datapacks");
                    if dp_dir.exists() {
                        if let Ok(entries) = fs::read_dir(&dp_dir) {
                            for entry in entries.flatten() {
                                let path = entry.path();
                                let file_name = path.file_name().unwrap_or_default().to_string_lossy().to_string();
                                let enabled = !file_name.ends_with(".disabled");
                                let clean_name = if !enabled {
                                    file_name.trim_end_matches(".disabled").to_string()
                                } else {
                                    file_name.clone()
                                };
                                let size = entry.metadata().map(|m| m.len()).unwrap_or(0);
                                let sha1 = Self::compute_file_sha1(&path).unwrap_or_default();
                                let meta_opt = meta_map.get(&clean_name).or_else(|| meta_map.get(&file_name));

                                items.push(InstalledItem {
                                    id: format!("{}/{}", world.file_name().to_string_lossy(), file_name),
                                    filename: file_name.clone(),
                                    display_name: meta_opt.and_then(|m| m.project_name.clone()).unwrap_or(clean_name),
                                    category: "datapacks".to_string(),
                                    enabled,
                                    file_size: size,
                                    sha1,
                                    source: meta_opt.map(|m| m.source.clone()).unwrap_or_else(|| "manual".to_string()),
                                    version_number: meta_opt.and_then(|m| m.version_number.clone()),
                                    project_id: meta_opt.and_then(|m| m.project_id.clone()),
                                    icon_url: meta_opt.and_then(|m| m.icon_url.clone()),
                                    installed_at: meta_opt.map(|m| m.installed_at).unwrap_or(0),
                                });
                            }
                        }
                    }
                }
            }
        }

        items.sort_by(|a, b| a.display_name.to_lowercase().cmp(&b.display_name.to_lowercase()));
        Ok(items)
    }

    fn resolve_existing_item_path(
        instance_id: &str,
        category: &str,
        filename: &str,
    ) -> Result<PathBuf, String> {
        let dest_dir = Self::resolve_destination(instance_id, category, None)?;
        let direct = dest_dir.join(filename);
        if direct.exists() {
            return Ok(direct);
        }
        if category.eq_ignore_ascii_case("datapack") || category.eq_ignore_ascii_case("datapacks") {
            let saves_dir = FluxPaths::instances().join(instance_id).join("saves");
            if let Ok(worlds) = fs::read_dir(&saves_dir) {
                for world in worlds.flatten() {
                    let candidate = world.path().join("datapacks").join(filename);
                    if candidate.exists() {
                        return Ok(candidate);
                    }
                }
            }
        }
        Ok(direct)
    }

    pub fn toggle_item(
        instance_id: &str,
        category: &str,
        filename: &str,
        enable: bool,
    ) -> Result<(), String> {
        let current_path = Self::resolve_existing_item_path(instance_id, category, filename)?;
        let dest_dir = current_path.parent().map(|p| p.to_path_buf())
            .ok_or_else(|| "Invalid item path".to_string())?;
        let is_currently_disabled = filename.ends_with(".disabled");

        if !current_path.exists() {
            return Err(format!("File '{}' not found in {}", filename, category));
        }

        let new_filename = if enable && is_currently_disabled {
            filename.trim_end_matches(".disabled").to_string()
        } else if !enable && !is_currently_disabled {
            format!("{}.disabled", filename)
        } else {
            return Ok(()); // Already in desired state
        };

        let new_path = dest_dir.join(&new_filename);
        fs::rename(&current_path, &new_path).map_err(|e| {
            if e.raw_os_error() == Some(32) || e.kind() == std::io::ErrorKind::PermissionDenied {
                format!("Failed to rename '{}': close Minecraft if it is running and try again ({})", filename, e)
            } else {
                format!("Failed to rename file: {}", e)
            }
        })?;

        Ok(())
    }

    pub fn remove_item(
        instance_id: &str,
        category: &str,
        filename: &str,
    ) -> Result<(), String> {
        let file_path = Self::resolve_existing_item_path(instance_id, category, filename)?;

        if file_path.exists() {
            if file_path.is_dir() {
                fs::remove_dir_all(&file_path)
                    .map_err(|e| format!("Failed to delete folder: {}", e))?;
            } else {
                fs::remove_file(&file_path).map_err(|e| {
                    if e.raw_os_error() == Some(32) || e.kind() == std::io::ErrorKind::PermissionDenied {
                        format!("Failed to delete '{}': close Minecraft if it is running and try again ({})", filename, e)
                    } else {
                        format!("Failed to delete file: {}", e)
                    }
                })?;
            }
        }

        // Clean up metadata
        let instance_dir = FluxPaths::instances().join(instance_id);
        let mut meta_map = Self::get_meta_map(&instance_dir);
        let clean_name = filename.trim_end_matches(".disabled");
        meta_map.remove(clean_name);
        meta_map.remove(filename);
        let _ = Self::save_meta_map(&instance_dir, &meta_map);

        Ok(())
    }

    pub async fn install_file(
        instance_id: &str,
        category_or_type: &str,
        download_url: &str,
        filename: &str,
        sha1: Option<String>,
        world_name: Option<&str>,
        meta: Option<ContentMeta>,
        app_handle: Option<AppHandle>,
    ) -> Result<(), String> {
        let dest_dir = Self::resolve_destination(instance_id, category_or_type, world_name)?;
        let target_path = dest_dir.join(filename);

        // Download task via DownloadEngine
        let task = DownloadTask {
            url: download_url.to_string(),
            destination: target_path,
            sha1: sha1.clone(),
            sha256: None,
            size: None,
        };

        let engine = DownloadEngine::new(16);
        engine.download_batch(vec![task], app_handle).await
            .map_err(|e| format!("Failed to download content file: {}", e))?;

        // Save metadata sidecar & clean up older versions of the same mod/resourcepack
        if let Some(m) = meta {
            let instance_dir = FluxPaths::instances().join(instance_id);
            let mut meta_map = Self::get_meta_map(&instance_dir);

            // Clean up any older file belonging to the same project_id in this category
            if let Some(ref pid) = m.project_id {
                let mut old_files_to_remove = Vec::new();
                for (old_fname, old_meta) in meta_map.iter() {
                    if old_fname != filename && old_meta.project_id.as_ref() == Some(pid) {
                        old_files_to_remove.push(old_fname.clone());
                    }
                }

                for old_f in old_files_to_remove {
                    let old_path_enabled = dest_dir.join(&old_f);
                    let old_path_disabled = dest_dir.join(format!("{}.disabled", old_f));
                    let _ = fs::remove_file(old_path_enabled);
                    let _ = fs::remove_file(old_path_disabled);
                    meta_map.remove(&old_f);
                }
            }

            meta_map.insert(filename.to_string(), m);
            let _ = Self::save_meta_map(&instance_dir, &meta_map);
        }

        Ok(())
    }

    pub fn create_snapshot(instance_id: &str) -> Result<String, String> {
        let instance_dir = FluxPaths::instances().join(instance_id);
        let mods_dir = instance_dir.join("mods");
        if !mods_dir.exists() {
            return Ok("No mods to snapshot".to_string());
        }

        let snapshots_dir = instance_dir.join(".snapshots");
        fs::create_dir_all(&snapshots_dir).map_err(|e| e.to_string())?;

        let timestamp = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs();
        let snapshot_name = format!("snapshot_{}", timestamp);
        let dest_dir = snapshots_dir.join(&snapshot_name);
        fs::create_dir_all(&dest_dir).map_err(|e| e.to_string())?;

        for entry in fs::read_dir(&mods_dir).map_err(|e| e.to_string())?.flatten() {
            let path = entry.path();
            if path.is_file() {
                let target = dest_dir.join(entry.file_name());
                let _ = fs::copy(&path, &target);
            }
        }

        Ok(snapshot_name)
    }

    pub fn list_snapshots(instance_id: &str) -> Result<Vec<String>, String> {
        let snapshots_dir = FluxPaths::instances().join(instance_id).join(".snapshots");
        if !snapshots_dir.exists() {
            return Ok(Vec::new());
        }

        let mut list = Vec::new();
        for entry in fs::read_dir(&snapshots_dir).map_err(|e| e.to_string())?.flatten() {
            if entry.path().is_dir() {
                list.push(entry.file_name().to_string_lossy().to_string());
            }
        }
        list.sort();
        list.reverse();
        Ok(list)
    }

    pub fn rollback_snapshot(instance_id: &str, snapshot_name: &str) -> Result<(), String> {
        let instance_dir = FluxPaths::instances().join(instance_id);
        let snapshot_dir = instance_dir.join(".snapshots").join(snapshot_name);
        if !snapshot_dir.exists() {
            return Err("Snapshot not found".to_string());
        }

        let mods_dir = instance_dir.join("mods");
        if mods_dir.exists() {
            for entry in fs::read_dir(&mods_dir).map_err(|e| e.to_string())?.flatten() {
                let path = entry.path();
                if path.is_file() {
                    let _ = fs::remove_file(path);
                }
            }
        } else {
            fs::create_dir_all(&mods_dir).map_err(|e| e.to_string())?;
        }

        for entry in fs::read_dir(&snapshot_dir).map_err(|e| e.to_string())?.flatten() {
            let path = entry.path();
            if path.is_file() {
                let target = mods_dir.join(entry.file_name());
                let _ = fs::copy(&path, &target);
            }
        }

        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_destination_routing() {
        let dummy_id = "test-route-instance";
        let dummy_dir = FluxPaths::instances().join(dummy_id);
        let _ = fs::create_dir_all(&dummy_dir);

        let mod_dest = ContentManager::resolve_destination(dummy_id, "mod", None).unwrap();
        assert!(mod_dest.ends_with("mods"));

        let rp_dest = ContentManager::resolve_destination(dummy_id, "resourcepack", None).unwrap();
        assert!(rp_dest.ends_with("resourcepacks"));

        let shader_dest = ContentManager::resolve_destination(dummy_id, "shader", None).unwrap();
        assert!(shader_dest.ends_with("shaderpacks"));

        let dp_dest = ContentManager::resolve_destination(dummy_id, "datapack", Some("testworld")).unwrap();
        assert!(dp_dest.ends_with("datapacks"));

        let _ = fs::remove_dir_all(&dummy_dir);
    }

    #[test]
    fn test_toggle_and_remove() {
        let dummy_id = "test-toggle-instance";
        let dummy_dir = FluxPaths::instances().join(dummy_id);
        let mods_dir = dummy_dir.join("mods");
        let _ = fs::create_dir_all(&mods_dir);

        let test_file = mods_dir.join("testmod.jar");
        fs::write(&test_file, b"dummy mod content").unwrap();

        // Toggle disable
        let res = ContentManager::toggle_item(dummy_id, "mods", "testmod.jar", false);
        assert!(res.is_ok());
        assert!(!mods_dir.join("testmod.jar").exists());
        assert!(mods_dir.join("testmod.jar.disabled").exists());

        // Toggle enable
        let res2 = ContentManager::toggle_item(dummy_id, "mods", "testmod.jar.disabled", true);
        assert!(res2.is_ok());
        assert!(mods_dir.join("testmod.jar").exists());

        // Remove item
        let res3 = ContentManager::remove_item(dummy_id, "mods", "testmod.jar");
        assert!(res3.is_ok());
        assert!(!mods_dir.join("testmod.jar").exists());

        let _ = fs::remove_dir_all(&dummy_dir);
    }

    #[test]
    fn test_mods_snapshot_and_rollback() {
        let dummy_id = "test-snapshot-instance";
        let dummy_dir = FluxPaths::instances().join(dummy_id);
        let mods_dir = dummy_dir.join("mods");
        let _ = fs::create_dir_all(&mods_dir);

        let initial_mod = mods_dir.join("mod_v1.jar");
        fs::write(&initial_mod, b"version 1.0").unwrap();

        // 1. Create snapshot
        let snap_res = ContentManager::create_snapshot(dummy_id);
        assert!(snap_res.is_ok());
        let snap_name = snap_res.unwrap();

        // Verify list snapshots
        let list = ContentManager::list_snapshots(dummy_id).unwrap();
        assert!(list.contains(&snap_name));

        // 2. Change file in mods/
        fs::remove_file(&initial_mod).unwrap();
        let new_mod = mods_dir.join("mod_v2.jar");
        fs::write(&new_mod, b"version 2.0").unwrap();
        assert!(!initial_mod.exists());
        assert!(new_mod.exists());

        // 3. Rollback
        let roll_res = ContentManager::rollback_snapshot(dummy_id, &snap_name);
        assert!(roll_res.is_ok());
        assert!(initial_mod.exists(), "Initial mod should be restored after rollback");
        assert!(!new_mod.exists(), "New mod should not be in restored snapshot");

        let _ = fs::remove_dir_all(&dummy_dir);
    }
}
