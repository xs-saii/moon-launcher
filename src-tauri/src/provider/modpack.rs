use std::collections::HashMap;
use std::fs::{self, File};
use std::io::Read;
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};
use serde::{Deserialize, Serialize};
use tauri::AppHandle;
use zip::ZipArchive;

use crate::downloader::engine::{DownloadEngine, DownloadTask};
use crate::instance::InstanceConfig;
use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MrpackFileEnv {
    pub client: Option<String>,
    pub server: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MrpackFile {
    pub path: String,
    pub hashes: HashMap<String, String>,
    pub env: Option<MrpackFileEnv>,
    pub downloads: Vec<String>,
    #[serde(rename = "fileSize")]
    pub file_size: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MrpackIndex {
    #[serde(rename = "formatVersion")]
    pub format_version: u32,
    pub game: String,
    #[serde(rename = "versionId")]
    pub version_id: String,
    pub name: String,
    pub summary: Option<String>,
    pub files: Vec<MrpackFile>,
    pub dependencies: HashMap<String, String>,
}

pub struct ModpackInstaller;

impl ModpackInstaller {
    pub fn parse_mrpack_index(archive_path: &Path) -> Result<MrpackIndex, String> {
        let file = File::open(archive_path)
            .map_err(|e| format!("Failed to open .mrpack file: {}", e))?;
        let mut archive = ZipArchive::new(file)
            .map_err(|e| format!("Invalid zip archive: {}", e))?;

        let mut index_file = archive.by_name("modrinth.index.json")
            .map_err(|_| "modrinth.index.json not found in modpack archive".to_string())?;

        let mut content = String::new();
        index_file.read_to_string(&mut content)
            .map_err(|e| format!("Failed to read modrinth.index.json: {}", e))?;

        serde_json::from_str::<MrpackIndex>(&content)
            .map_err(|e| format!("Failed to parse modrinth.index.json: {}", e))
    }

    pub fn extract_overrides(archive_path: &Path, destination: &Path) -> Result<(), String> {
        let file = File::open(archive_path)
            .map_err(|e| format!("Failed to open .mrpack file: {}", e))?;
        let mut archive = ZipArchive::new(file)
            .map_err(|e| format!("Invalid zip archive: {}", e))?;

        for i in 0..archive.len() {
            let mut item = archive.by_index(i)
                .map_err(|e| format!("Failed to read archive item {}: {}", i, e))?;

            let name = item.name().to_string();
            let relative_path_opt = if let Some(stripped) = name.strip_prefix("overrides/") {
                Some(stripped)
            } else if let Some(stripped) = name.strip_prefix("client-overrides/") {
                Some(stripped)
            } else {
                None
            };

            if let Some(rel) = relative_path_opt {
                if rel.is_empty() {
                    continue;
                }
                let target_path = match crate::java::extractor::safe_join_relative(destination, rel) {
                    Some(p) => p,
                    None => continue,
                };

                if item.is_dir() {
                    fs::create_dir_all(&target_path)
                        .map_err(|e| format!("Failed to create folder: {}", e))?;
                } else {
                    if let Some(parent) = target_path.parent() {
                        let _ = fs::create_dir_all(parent);
                    }
                    let mut outfile = File::create(&target_path)
                        .map_err(|e| format!("Failed to create override file: {}", e))?;
                    std::io::copy(&mut item, &mut outfile)
                        .map_err(|e| format!("Failed to write override file: {}", e))?;
                }
            }
        }

        Ok(())
    }

    pub async fn install(
        archive_path: &Path,
        name_override: Option<&str>,
        app_handle: Option<AppHandle>,
    ) -> Result<InstanceConfig, String> {
        let index = Self::parse_mrpack_index(archive_path)?;

        let mc_version = index.dependencies.get("minecraft")
            .cloned()
            .unwrap_or_else(|| "1.21.1".to_string());

        let loader = if index.dependencies.contains_key("fabric-loader") {
            "fabric"
        } else if index.dependencies.contains_key("quilt-loader") {
            "quilt"
        } else if index.dependencies.contains_key("neoforge") {
            "neoforge"
        } else if index.dependencies.contains_key("forge") {
            "forge"
        } else {
            "vanilla"
        };

        let display_name = name_override
            .map(|s| s.to_string())
            .unwrap_or_else(|| index.name.clone());

        let id = format!(
            "pack-{}-{}",
            display_name.to_lowercase().replace(' ', "-").replace(|c: char| !c.is_alphanumeric() && c != '-', ""),
            SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs() % 10000
        );

        let instance_dir = FluxPaths::instances().join(&id);
        fs::create_dir_all(&instance_dir).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_dir.join("mods")).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_dir.join("saves")).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_dir.join("resourcepacks")).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_dir.join("shaderpacks")).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_dir.join("config")).map_err(|e| e.to_string())?;

        // 1. Extract overrides from the zip
        Self::extract_overrides(archive_path, &instance_dir)?;

        // 2. Prepare download tasks for modpack files
        let mut tasks = Vec::new();
        for file in &index.files {
            // Check if file is unsupported on client
            if let Some(env) = &file.env {
                if env.client.as_deref() == Some("unsupported") {
                    continue;
                }
            }

            if let Some(primary_url) = file.downloads.first() {
                let target_path = crate::java::extractor::safe_join_relative(&instance_dir, &file.path)
                    .ok_or_else(|| format!("Unsafe file path in modpack manifest: {}", file.path))?;
                if let Some(parent) = target_path.parent() {
                    let _ = fs::create_dir_all(parent);
                }

                let sha1 = file.hashes.get("sha1").cloned();
                tasks.push(DownloadTask {
                    url: primary_url.clone(),
                    destination: target_path,
                    sha1,
                    sha256: None,
                    size: Some(file.file_size),
                });
            }
        }

        // 3. Download files in parallel
        if !tasks.is_empty() {
            let engine = DownloadEngine::new(16);
            engine.download_batch(tasks, app_handle).await
                .map_err(|e| format!("Failed to download modpack files: {}", e))?;
        }

        // 4. Save instance configuration
        let config = InstanceConfig {
            id: id.clone(),
            name: display_name,
            version: mc_version,
            loader: loader.to_string(),
            min_ram_mb: 4096,
            max_ram_mb: 6144,
            java_path: None,
            jvm_flags: None,
            created_at: SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs(),
            enable_flux_mod: Some(true),
            last_played: None,
        };

        let config_json = serde_json::to_string_pretty(&config).map_err(|e| e.to_string())?;
        fs::write(instance_dir.join("instance.json"), config_json).map_err(|e| e.to_string())?;

        Ok(config)
    }

    pub async fn install_from_url(
        url: &str,
        name_override: Option<&str>,
        app_handle: Option<AppHandle>,
    ) -> Result<InstanceConfig, String> {
        let temp_dir = std::env::temp_dir();
        let temp_file = temp_dir.join(format!("flux_modpack_{}.mrpack", SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs()));

        let task = DownloadTask {
            url: url.to_string(),
            destination: temp_file.clone(),
            sha1: None,
            sha256: None,
            size: None,
        };

        let engine = DownloadEngine::new(16);
        engine.download_batch(vec![task], app_handle.clone()).await
            .map_err(|e| format!("Failed to download .mrpack from URL: {}", e))?;

        let res = Self::install(&temp_file, name_override, app_handle).await;
        let _ = fs::remove_file(&temp_file);
        res
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_mrpack_json_deserialization() {
        let json_data = r#"{
            "formatVersion": 1,
            "game": "minecraft",
            "versionId": "1.0.0",
            "name": "Test Pack",
            "summary": "A test pack",
            "files": [
                {
                    "path": "mods/test-mod.jar",
                    "hashes": {
                        "sha1": "2aae6c35c94fcfb415dbe95f408b9ce91ee846ed"
                    },
                    "env": {
                        "client": "required",
                        "server": "optional"
                    },
                    "downloads": [
                        "https://cdn.modrinth.com/data/test.jar"
                    ],
                    "fileSize": 123456
                }
            ],
            "dependencies": {
                "minecraft": "1.21.1",
                "fabric-loader": "0.16.5"
            }
        }"#;

        let parsed: MrpackIndex = serde_json::from_str(json_data).unwrap();
        assert_eq!(parsed.name, "Test Pack");
        assert_eq!(parsed.dependencies.get("minecraft").unwrap(), "1.21.1");
        assert_eq!(parsed.files.len(), 1);
        assert_eq!(parsed.files[0].path, "mods/test-mod.jar");
    }
}
