use std::collections::HashSet;
use std::fs;
use std::io::Cursor;
use std::path::{Path, PathBuf};
use serde::{Deserialize, Serialize};
use sha1::{Digest, Sha1};
use crate::AppHandle;

use crate::paths::FluxPaths;
use crate::instance::content::{ContentManager, ContentMeta};
use crate::provider::modrinth::ModrinthProvider;
use crate::provider::types::{HashAlgo, ProjectType, SearchQuery, VersionFilter};

const PERFORMANCE_MOD_KEYS: &[&str] = &[
    "sodium",
    "lithium",
    "ferritecore",
    "ferrite-core",
    "immediatelyfast",
    "immediately-fast",
    "modernfix",
    "krypton",
    "starlight",
];

pub fn is_performance_engine_mod(filename: &str, display_name: &str, mod_id: &str) -> bool {
    let lower_file = filename.to_lowercase();
    let lower_name = display_name.to_lowercase();
    let lower_id = mod_id.to_lowercase();
    PERFORMANCE_MOD_KEYS.iter().any(|&key| {
        lower_file.contains(key) || lower_name.contains(key) || lower_id == key
    })
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PortedModCandidate {
    pub source_filename: String,
    pub mod_id: String,
    pub display_name: String,
    pub source_version: Option<String>,
    pub is_performance_engine_mod: bool,
    pub status: String, // "ready", "already_installed", "skipped_performance_engine", "not_found"
    pub status_reason: String,
    pub target_version_id: Option<String>,
    pub target_version_number: Option<String>,
    pub target_filename: Option<String>,
    pub target_download_url: Option<String>,
    pub target_file_size: Option<u64>,
    pub icon_url: Option<String>,
    pub project_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PortScanResult {
    pub total_scanned: usize,
    pub ready_count: usize,
    pub skipped_performance_count: usize,
    pub already_installed_count: usize,
    pub unavailable_count: usize,
    pub mods: Vec<PortedModCandidate>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PortInstallTarget {
    pub project_id: String,
    pub project_name: String,
    pub version_id: String,
    pub version_number: String,
    pub download_url: String,
    pub filename: String,
    pub sha1: Option<String>,
    pub icon_url: Option<String>,
}

struct JarMetadata {
    mod_id: String,
    display_name: String,
    version: Option<String>,
    sha1: String,
}

fn compute_sha1(bytes: &[u8]) -> String {
    let mut hasher = Sha1::new();
    hasher.update(bytes);
    format!("{:x}", hasher.finalize())
}

fn parse_jar_metadata(path: &Path) -> Option<JarMetadata> {
    let bytes = fs::read(path).ok()?;
    let sha1 = compute_sha1(&bytes);
    let filename = path.file_name().unwrap_or_default().to_string_lossy().to_string();

    let mut mod_id = String::new();
    let mut display_name = String::new();
    let mut version = None;

    if let Ok(mut archive) = zip::ZipArchive::new(Cursor::new(&bytes)) {
        // 1. Try fabric.mod.json
        if let Ok(file) = archive.by_name("fabric.mod.json") {
            if let Ok(json) = serde_json::from_reader::<_, serde_json::Value>(file) {
                if let Some(id_str) = json.get("id").and_then(|v| v.as_str()) {
                    mod_id = id_str.to_string();
                }
                if let Some(name_str) = json.get("name").and_then(|v| v.as_str()) {
                    display_name = name_str.to_string();
                }
                if let Some(ver_str) = json.get("version").and_then(|v| v.as_str()) {
                    version = Some(ver_str.to_string());
                }
            }
        }

        // 2. Try quilt.mod.json if still empty
        if mod_id.is_empty() {
            if let Ok(file) = archive.by_name("quilt.mod.json") {
                if let Ok(json) = serde_json::from_reader::<_, serde_json::Value>(file) {
                    if let Some(id_str) = json.pointer("/quilt_loader/id").and_then(|v| v.as_str()) {
                        mod_id = id_str.to_string();
                    }
                    if let Some(name_str) = json.pointer("/quilt_loader/metadata/name").and_then(|v| v.as_str()) {
                        display_name = name_str.to_string();
                    }
                    if let Some(ver_str) = json.pointer("/quilt_loader/version").and_then(|v| v.as_str()) {
                        version = Some(ver_str.to_string());
                    }
                }
            }
        }

        // 3. Try META-INF/mods.toml (Forge/NeoForge)
        if mod_id.is_empty() {
            if let Ok(file) = archive.by_name("META-INF/mods.toml") {
                let text = std::io::read_to_string(file).unwrap_or_default();
                for line in text.lines() {
                    let trimmed = line.trim();
                    if trimmed.starts_with("modId") {
                        if let Some(val) = trimmed.split('=').nth(1) {
                            mod_id = val.trim().trim_matches('"').trim_matches('\'').to_string();
                        }
                    } else if trimmed.starts_with("displayName") && display_name.is_empty() {
                        if let Some(val) = trimmed.split('=').nth(1) {
                            display_name = val.trim().trim_matches('"').trim_matches('\'').to_string();
                        }
                    } else if trimmed.starts_with("version") && version.is_none() {
                        if let Some(val) = trimmed.split('=').nth(1) {
                            version = Some(val.trim().trim_matches('"').trim_matches('\'').to_string());
                        }
                    }
                }
            }
        }
    }

    // Fallback if metadata not present in zip
    if mod_id.is_empty() {
        let clean = filename
            .trim_end_matches(".jar")
            .trim_end_matches(".disabled");
        // Remove common version suffix
        let parts: Vec<&str> = clean.split(&['-', '_'][..]).collect();
        mod_id = parts.first().unwrap_or(&"unknown").to_lowercase();
        display_name = clean.to_string();
    } else if display_name.is_empty() {
        display_name = mod_id.clone();
    }

    Some(JarMetadata {
        mod_id,
        display_name,
        version,
        sha1,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn port_scan_mods(
    source_path: Option<String>,
    source_instance_id: Option<String>,
    target_instance_id: String,
) -> Result<PortScanResult, String> {
    // 1. Resolve source directory
    let source_dir: PathBuf = if let Some(inst_id) = source_instance_id {
        FluxPaths::instances().join(inst_id).join("mods")
    } else if let Some(p) = source_path {
        let pb = PathBuf::from(&p);
        if pb.is_file() {
            pb.parent().unwrap_or(&pb).to_path_buf()
        } else if pb.join("mods").exists() {
            pb.join("mods")
        } else {
            pb
        }
    } else {
        return Err("No source path or instance specified".to_string());
    };

    if !source_dir.exists() {
        return Err(format!("Source folder does not exist: {}", source_dir.display()));
    }

    // 2. Resolve target instance details
    let target_dir = FluxPaths::instances().join(&target_instance_id);
    if !target_dir.exists() {
        return Err(format!("Target instance '{}' not found", target_instance_id));
    }

    let config_path = target_dir.join("instance.json");
    let (target_version, target_loader) = if config_path.exists() {
        if let Ok(c) = fs::read_to_string(&config_path) {
            if let Ok(json) = serde_json::from_str::<serde_json::Value>(&c) {
                let v = json.get("version").and_then(|x| x.as_str()).unwrap_or("1.21.11").to_string();
                let l = json.get("loader").and_then(|x| x.as_str()).unwrap_or("fabric").to_string();
                (v, l)
            } else {
                ("1.21.11".to_string(), "fabric".to_string())
            }
        } else {
            ("1.21.11".to_string(), "fabric".to_string())
        }
    } else {
        ("1.21.11".to_string(), "fabric".to_string())
    };

    // 3. Scan all source jar files
    let mut jar_files = Vec::new();
    if let Ok(entries) = fs::read_dir(&source_dir) {
        for entry in entries.flatten() {
            let path = entry.path();
            if path.is_file() {
                let fname = path.file_name().unwrap_or_default().to_string_lossy().to_string();
                let lower = fname.to_lowercase();
                if (lower.ends_with(".jar") || lower.ends_with(".jar.disabled")) && !lower.contains("fluxmod") {
                    jar_files.push(path);
                }
            }
        }
    }

    // Read metadata from each jar
    let mut parsed_mods = Vec::new();
    for jar in &jar_files {
        let fname = jar.file_name().unwrap_or_default().to_string_lossy().to_string();
        if let Some(meta) = parse_jar_metadata(jar) {
            parsed_mods.push((fname, meta));
        }
    }

    // 4. Identify existing installed mods in target instance
    let target_mods_dir = target_dir.join("mods");
    let target_meta_map = ContentManager::list_installed(&target_instance_id).unwrap_or_default();
    let mut installed_project_ids = HashSet::new();
    let mut installed_filenames = HashSet::new();

    for itm in target_meta_map {
        if itm.category.to_lowercase() == "mods" {
            installed_filenames.insert(itm.filename.to_lowercase());
            if let Some(pid) = itm.project_id {
                installed_project_ids.insert(pid.to_lowercase());
            }
        }
    }

    if target_mods_dir.exists() {
        if let Ok(entries) = fs::read_dir(&target_mods_dir) {
            for entry in entries.flatten() {
                let fname = entry.file_name().to_string_lossy().to_lowercase();
                installed_filenames.insert(fname);
            }
        }
    }

    // 5. Query Modrinth API
    let provider = ModrinthProvider::new();

    // Batch query hashes to identify Modrinth project_ids instantly
    let hashes: Vec<String> = parsed_mods.iter().map(|(_, m)| m.sha1.clone()).collect();
    let hash_map = provider.get_versions_by_hashes(&hashes, HashAlgo::Sha1).await.unwrap_or_default();

    let mut candidates = Vec::new();

    for (source_filename, meta) in parsed_mods {
        let is_perf = is_performance_engine_mod(&source_filename, &meta.display_name, &meta.mod_id);

        // CASE 1: 7 Performance Mods on 1.21.11 -> Skip cleanly
        if is_perf && target_version == "1.21.11" {
            candidates.push(PortedModCandidate {
                source_filename,
                mod_id: meta.mod_id,
                display_name: meta.display_name,
                source_version: meta.version,
                is_performance_engine_mod: true,
                status: "skipped_performance_engine".to_string(),
                status_reason: "Managed natively by Flux Performance Engine for 1.21.11".to_string(),
                target_version_id: None,
                target_version_number: None,
                target_filename: None,
                target_download_url: None,
                target_file_size: None,
                icon_url: None,
                project_id: None,
            });
            continue;
        }

        // CASE 2: Identify Modrinth Project ID
        let mut project_id = None;
        let mut icon_url = None;

        if let Some(ver) = hash_map.get(&meta.sha1) {
            project_id = Some(ver.project_id.clone());
        }

        if project_id.is_none() {
            // Fallback: search by mod_id or display_name
            let query_str = if !meta.mod_id.is_empty() { &meta.mod_id } else { &meta.display_name };
            if let Ok(search_res) = provider.search(SearchQuery {
                query: Some(query_str.to_string()),
                project_type: Some(ProjectType::Mod),
                limit: Some(1),
                ..Default::default()
            }).await {
                if let Some(first_hit) = search_res.hits.into_iter().next() {
                    project_id = Some(first_hit.project_id);
                    icon_url = first_hit.icon_url;
                }
            }
        }

        // CASE 3: Check if Project ID is resolved
        let pid = match project_id {
            Some(p) => p,
            None => {
                candidates.push(PortedModCandidate {
                    source_filename,
                    mod_id: meta.mod_id,
                    display_name: meta.display_name,
                    source_version: meta.version,
                    is_performance_engine_mod: is_perf,
                    status: "not_found".to_string(),
                    status_reason: "Not found on Modrinth (Cannot auto-port)".to_string(),
                    target_version_id: None,
                    target_version_number: None,
                    target_filename: None,
                    target_download_url: None,
                    target_file_size: None,
                    icon_url: None,
                    project_id: None,
                });
                continue;
            }
        };

        // Query available versions for target version & loader
        let versions_res = provider.list_versions(&pid, VersionFilter {
            game_versions: Some(vec![target_version.clone()]),
            loaders: Some(vec![target_loader.to_lowercase()]),
            featured: None,
        }).await;

        match versions_res {
            Ok(versions) if !versions.is_empty() => {
                let best_version = versions.into_iter().next().unwrap();
                let primary_file = best_version.files.iter().find(|f| f.primary).or_else(|| best_version.files.first());

                if let Some(file) = primary_file {
                    let is_already_installed = installed_project_ids.contains(&pid.to_lowercase())
                        || installed_filenames.contains(&file.filename.to_lowercase());

                    let (status, reason) = if is_already_installed {
                        ("already_installed".to_string(), "Already installed in target instance".to_string())
                    } else {
                        ("ready".to_string(), format!("Compatible {} release found", target_version))
                    };

                    candidates.push(PortedModCandidate {
                        source_filename,
                        mod_id: meta.mod_id,
                        display_name: meta.display_name,
                        source_version: meta.version,
                        is_performance_engine_mod: is_perf,
                        status,
                        status_reason: reason,
                        target_version_id: Some(best_version.id),
                        target_version_number: Some(best_version.version_number),
                        target_filename: Some(file.filename.clone()),
                        target_download_url: Some(file.url.clone()),
                        target_file_size: Some(file.size),
                        icon_url,
                        project_id: Some(pid),
                    });
                } else {
                    candidates.push(PortedModCandidate {
                        source_filename,
                        mod_id: meta.mod_id,
                        display_name: meta.display_name,
                        source_version: meta.version,
                        is_performance_engine_mod: is_perf,
                        status: "not_found".to_string(),
                        status_reason: format!("No primary file for {}", target_version),
                        target_version_id: None,
                        target_version_number: None,
                        target_filename: None,
                        target_download_url: None,
                        target_file_size: None,
                        icon_url,
                        project_id: Some(pid),
                    });
                }
            }
            _ => {
                candidates.push(PortedModCandidate {
                    source_filename,
                    mod_id: meta.mod_id,
                    display_name: meta.display_name,
                    source_version: meta.version,
                    is_performance_engine_mod: is_perf,
                    status: "not_found".to_string(),
                    status_reason: format!("No {} {} release available on Modrinth", target_version, target_loader),
                    target_version_id: None,
                    target_version_number: None,
                    target_filename: None,
                    target_download_url: None,
                    target_file_size: None,
                    icon_url,
                    project_id: Some(pid),
                });
            }
        }
    }

    let total_scanned = candidates.len();
    let ready_count = candidates.iter().filter(|c| c.status == "ready").count();
    let skipped_performance_count = candidates.iter().filter(|c| c.status == "skipped_performance_engine").count();
    let already_installed_count = candidates.iter().filter(|c| c.status == "already_installed").count();
    let unavailable_count = candidates.iter().filter(|c| c.status == "not_found").count();

    Ok(PortScanResult {
        total_scanned,
        ready_count,
        skipped_performance_count,
        already_installed_count,
        unavailable_count,
        mods: candidates,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn port_install_mods(
    target_instance_id: String,
    targets: Vec<PortInstallTarget>,
    app_handle: AppHandle,
) -> Result<usize, String> {
    let mut installed_count = 0;

    for t in targets {
        let meta = ContentMeta {
            project_id: Some(t.project_id),
            project_name: Some(t.project_name),
            version_id: Some(t.version_id),
            version_number: Some(t.version_number),
            icon_url: t.icon_url,
            source: "modrinth".to_string(),
            sha1: t.sha1.clone(),
            sha512: None,
            installed_at: std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap_or_default()
                .as_secs(),
        };

        if let Ok(_) = ContentManager::install_file(
            &target_instance_id,
            "mods",
            &t.download_url,
            &t.filename,
            t.sha1,
            None,
            Some(meta),
            Some(app_handle.clone()),
        ).await {
            installed_count += 1;
        }
    }

    Ok(installed_count)
}
