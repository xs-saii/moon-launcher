use std::fs;
use std::path::{Path, PathBuf};
use tauri::AppHandle;

use crate::paths::FluxPaths;
use crate::downloader::engine::{DownloadEngine, DownloadTask};
use super::libraries::LibraryManager;
use super::types::FabricLoaderEntry;

pub struct FabricManager;

impl FabricManager {
    /// Detects if an NVIDIA GPU is installed in the system for hardware mesh shader support
    /// (Instantaneous check: checks for presence of NVIDIA driver runtime DLLs or specific 0000 key without /s)
    pub fn has_nvidia_gpu() -> bool {
        static HAS_NVIDIA: std::sync::OnceLock<bool> = std::sync::OnceLock::new();
        *HAS_NVIDIA.get_or_init(|| {
            #[cfg(target_os = "windows")]
            {
                // Instantaneous hardware check (<10 microseconds): nvapi64.dll and nvcuda.dll are installed exclusively by NVIDIA drivers
                let p1 = Path::new("C:\\Windows\\System32\\nvapi64.dll");
                let p2 = Path::new("C:\\Windows\\System32\\nvcuda.dll");
                if p1.exists() || p2.exists() {
                    return true;
                }

                // Fast non-recursive check without /s /f
                use std::os::windows::process::CommandExt;
                const CREATE_NO_WINDOW: u32 = 0x08000000;
                for idx in ["0000", "0001"] {
                    let key = format!("HKLM\\SYSTEM\\CurrentControlSet\\Control\\Class\\{{4d36e968-e325-11ce-bfc1-08002be10318}}\\{}", idx);
                    if let Ok(output) = std::process::Command::new("reg")
                        .args(["query", &key, "/v", "DriverDesc"])
                        .creation_flags(CREATE_NO_WINDOW)
                        .output()
                    {
                        let text = String::from_utf8_lossy(&output.stdout).to_lowercase();
                        if text.contains("nvidia") || text.contains("geforce") || text.contains("rtx") || text.contains("gtx") {
                            return true;
                        }
                    }
                }
            }
            false
        })
    }

    /// Resolves Fabric Loader metadata and libraries for a specific Minecraft version.
    /// Returns (main_class, fabric_classpath_entries).
    pub async fn resolve_fabric(
        app: &AppHandle,
        mc_version: &str,
        instance_dir: &Path,
    ) -> Result<(String, Vec<PathBuf>), String> {
        let fabric_cache_file = instance_dir.join("fabric-loader.json");
        let fabric_meta: FabricLoaderEntry = if fabric_cache_file.exists() {
            let content = fs::read_to_string(&fabric_cache_file).map_err(|e| e.to_string())?;
            // Can be array or single object
            if let Ok(entries) = serde_json::from_str::<Vec<FabricLoaderEntry>>(&content) {
                entries.into_iter().next().ok_or("No fabric entries in cache")?
            } else {
                serde_json::from_str::<FabricLoaderEntry>(&content).map_err(|e| e.to_string())?
            }
        } else {
            // Fetch from Fabric Meta API
            let url = format!("https://meta.fabricmc.net/v2/versions/loader/{}", mc_version);
            let client = reqwest::Client::builder()
                .timeout(std::time::Duration::from_secs(15))
                .user_agent("FluxLauncher/0.1.0")
                .build()
                .unwrap_or_else(|_| reqwest::Client::new());

            let res = client.get(&url).send().await.map_err(|e| format!("Failed to fetch Fabric meta: {}", e))?;
            if !res.status().is_success() {
                return Err(format!("Fabric metadata service returned HTTP {}: version '{}' may not be supported by Fabric.", res.status(), mc_version));
            }
            let entries: Vec<FabricLoaderEntry> = res.json().await.map_err(|e| format!("Invalid Fabric meta JSON: {}", e))?;
            let entry = entries.into_iter().next().ok_or_else(|| format!("Fabric is not available for Minecraft {}", mc_version))?;
            
            // Cache locally
            let _ = fs::write(&fabric_cache_file, serde_json::to_string_pretty(&entry).unwrap_or_default());
            entry
        };

        let lib_cache_dir = FluxPaths::libraries_cache();
        fs::create_dir_all(&lib_cache_dir).map_err(|e| e.to_string())?;

        let mut classpath_entries: Vec<PathBuf> = Vec::new();
        let mut download_tasks: Vec<DownloadTask> = Vec::new();

        // 1. Add intermediary mapping
        let intermediary_path = LibraryManager::maven_to_path(&fabric_meta.intermediary.maven)?;
        let full_intermediary = lib_cache_dir.join(&intermediary_path);
        if !full_intermediary.exists() {
            let maven_url = format!("https://maven.fabricmc.net/{}", intermediary_path.to_string_lossy().replace('\\', "/"));
            download_tasks.push(DownloadTask {
                url: maven_url,
                destination: full_intermediary.clone(),
                sha1: None,
                sha256: None,
                size: None,
            });
        }
        classpath_entries.push(full_intermediary);

        // 2. Add fabric loader jar
        let loader_path = LibraryManager::maven_to_path(&fabric_meta.loader.maven)?;
        let full_loader = lib_cache_dir.join(&loader_path);
        if !full_loader.exists() {
            let maven_url = format!("https://maven.fabricmc.net/{}", loader_path.to_string_lossy().replace('\\', "/"));
            download_tasks.push(DownloadTask {
                url: maven_url,
                destination: full_loader.clone(),
                sha1: None,
                sha256: None,
                size: None,
            });
        }
        classpath_entries.push(full_loader);

        // 3. Add Fabric libraries (ASM, Mixin, etc.)
        if let Some(ref meta) = fabric_meta.launcher_meta {
            if let Some(ref libs) = meta.libraries {
                let mut all_libs = Vec::new();
                if let Some(ref common) = libs.common {
                    all_libs.extend(common.clone());
                }
                if let Some(ref client) = libs.client {
                    all_libs.extend(client.clone());
                }

                for lib in all_libs {
                    let rel_path = LibraryManager::maven_to_path(&lib.name)?;
                    let full_dest = lib_cache_dir.join(&rel_path);

                    if !full_dest.exists() {
                        let raw_url = lib.url.as_deref().unwrap_or("https://maven.fabricmc.net/");
                        let base_url = if raw_url.ends_with('/') { raw_url.to_string() } else { format!("{}/", raw_url) };
                        let file_url = format!("{}{}", base_url, rel_path.to_string_lossy().replace('\\', "/"));

                        download_tasks.push(DownloadTask {
                            url: file_url,
                            destination: full_dest.clone(),
                            sha1: lib.sha1.clone(),
                            sha256: None,
                            size: lib.size,
                        });
                    }
                    classpath_entries.push(full_dest);
                }
            }
        }

        // Download any missing fabric artifacts in parallel
        if !download_tasks.is_empty() {
            let engine = DownloadEngine::new(8);
            engine.download_batch(download_tasks, Some(app.clone())).await?;
        }

        let main_class = fabric_meta
            .launcher_meta
            .and_then(|m| m.main_class)
            .and_then(|c| c.get_client())
            .unwrap_or_else(|| "net.fabricmc.loader.impl.launch.knot.KnotClient".to_string());

        Ok((main_class, classpath_entries))
    }

    /// Extracts a list of clean semver version strings (e.g. ["0.8.12", "0.8.11"]),
    /// explicitly excluding the Minecraft version itself (e.g. "1.21.11" or "26.3") to prevent
    /// false positive version matching.
    pub fn extract_semver_tokens(input: &str, mc_version: &str) -> Vec<String> {
        let mut tokens = Vec::new();
        let mc_clean = mc_version.trim();
        for part in input.split(|c: char| c.is_whitespace() || c == ',' || c == '"' || c == '\'' || c == '[' || c == ']' || c == '=' || c == '>' || c == '<' || c == '~' || c == '^') {
            let cleaned = part.trim_matches(|c: char| !c.is_numeric() && c != '.');
            let subparts: Vec<&str> = cleaned.split('.').collect();
            if subparts.len() >= 2 && subparts.iter().all(|p| !p.is_empty() && p.chars().all(|c| c.is_numeric())) {
                let s = cleaned.to_string();
                if s != mc_clean && !mc_clean.starts_with(&s) && !tokens.contains(&s) {
                    tokens.push(s);
                }
            }
        }
        for part in input.split(|c: char| !c.is_alphanumeric() && c != '.') {
            if part.starts_with("0.") {
                let subparts: Vec<&str> = part.split('.').collect();
                if subparts.len() >= 2 && subparts.iter().all(|p| !p.is_empty() && p.chars().all(|c| c.is_numeric())) {
                    let s = part.to_string();
                    if s != mc_clean && !mc_clean.starts_with(&s) && !tokens.contains(&s) {
                        tokens.push(s);
                    }
                }
            }
        }
        tokens.retain(|t| t != mc_clean && !mc_clean.starts_with(t) && !t.starts_with(mc_clean));
        // Sort in descending order so newest version (e.g. 0.8.12 before 0.8.11) is prioritized
        tokens.sort_by(|a, b| b.cmp(a));
        tokens
    }

    /// Extracts all allowed Sodium versions from an installed Nvidium jar's fabric.mod.json
    pub fn get_nvidium_required_sodium_from_disk(mods_dir: &Path, mc_version: &str) -> Vec<String> {
        if let Ok(entries) = fs::read_dir(mods_dir) {
            for entry in entries.flatten() {
                let fname = entry.file_name().to_string_lossy().to_lowercase();
                if fname.starts_with("nvidium") && fname.ends_with(".jar") {
                    if let Ok(file) = fs::File::open(entry.path()) {
                        if let Ok(mut archive) = zip::ZipArchive::new(file) {
                            if let Ok(mut mod_json) = archive.by_name("fabric.mod.json") {
                                let mut s = String::new();
                                if std::io::Read::read_to_string(&mut mod_json, &mut s).is_ok() {
                                    if let Ok(val) = serde_json::from_str::<serde_json::Value>(&s) {
                                        if let Some(sodium_req) = val.get("depends").and_then(|d| d.get("sodium")) {
                                            let raw_str = sodium_req.to_string();
                                            let tokens = Self::extract_semver_tokens(&raw_str, mc_version);
                                            if !tokens.is_empty() {
                                                return tokens;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Vec::new()
    }

    /// Fetches the required Sodium version(s) for Nvidium on the target Minecraft version from Modrinth.
    pub async fn fetch_nvidium_required_sodium_modrinth(
        client: &reqwest::Client,
        mc_version: &str,
    ) -> Vec<String> {
        let url = "https://api.modrinth.com/v2/project/nvidium/version";
        let game_versions_json = format!(r#"["{}"]"#, mc_version);
        let res = match client
            .get(url)
            .query(&[("game_versions", game_versions_json.as_str()), ("loaders", r#"["fabric"]"#)])
            .send()
            .await
        {
            Ok(r) if r.status().is_success() => r,
            _ => return Vec::new(),
        };
        let arr: Vec<serde_json::Value> = match res.json().await {
            Ok(a) => a,
            Err(_) => return Vec::new(),
        };
        let first = match arr.first() {
            Some(f) => f,
            None => return Vec::new(),
        };
        let deps = match first.get("dependencies").and_then(|d| d.as_array()) {
            Some(d) => d,
            None => return Vec::new(),
        };
        for dep in deps {
            let pid = dep.get("project_id").and_then(|p| p.as_str()).unwrap_or("");
            let is_req = dep.get("dependency_type").and_then(|t| t.as_str()).unwrap_or("") == "required";
            if (pid == "AANobbMI" || pid == "sodium") && is_req {
                if let Some(vid) = dep.get("version_id").and_then(|v| v.as_str()) {
                    let vurl = format!("https://api.modrinth.com/v2/version/{}", vid);
                    if let Ok(vres) = client.get(&vurl).send().await {
                        if let Ok(vval) = vres.json::<serde_json::Value>().await {
                            let mut full_s = vval.get("version_number").and_then(|v| v.as_str()).unwrap_or("").to_string();
                            if let Some(files) = vval.get("files").and_then(|f| f.as_array()) {
                                for f in files {
                                    if let Some(fnm) = f.get("filename").and_then(|fnm| fnm.as_str()) {
                                        full_s.push(' ');
                                        full_s.push_str(fnm);
                                    }
                                }
                            }
                            let tokens = Self::extract_semver_tokens(&full_s, mc_version);
                            if !tokens.is_empty() {
                                return tokens;
                            }
                        }
                    }
                }
            }
        }
        Vec::new()
    }

    /// Automatically ensures all official open-source performance mods and dependencies are installed.
    pub async fn ensure_essential_mods(
        app: &AppHandle,
        mc_version: &str,
        mods_dir: &Path,
    ) -> Result<Vec<PathBuf>, String> {
        Self::ensure_performance_pack(app, mc_version, mods_dir).await
    }

    /// Automatically installs and updates all official open-source performance mods:
    /// Fabric API, Cloth Config, Sodium, Lithium, FerriteCore, ImmediatelyFast, Krypton, ModernFix, Mod Menu, Entity Culling, More Culling, Nvidium.
    /// - Checks Modrinth for compatible versions matching `mc_version`
    /// - Resolves hard dependencies (e.g. Cloth Config for More Culling, matched Sodium for Nvidium)
    /// - Cleans up incompatible or outdated jars automatically
    pub async fn ensure_performance_pack(
        app: &AppHandle,
        mc_version: &str,
        mods_dir: &Path,
    ) -> Result<Vec<PathBuf>, String> {
        let _ = fs::create_dir_all(mods_dir);
        let mut installed_paths: Vec<PathBuf> = Vec::new();

        let is_nvidia = Self::has_nvidia_gpu();

        // If non-NVIDIA, ensure no Nvidium mod is present to avoid driver crashes
        if !is_nvidia {
            if let Ok(entries) = fs::read_dir(mods_dir) {
                for entry in entries.flatten() {
                    let fname = entry.file_name().to_string_lossy().to_lowercase();
                    if fname.starts_with("nvidium") && fname.ends_with(".jar") {
                        let _ = fs::remove_file(entry.path());
                    }
                }
            }
        }

        let client = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(15))
            .user_agent("FluxLauncher/0.1.3")
            .build()
            .unwrap_or_else(|_| reqwest::Client::new());

        // Check if Nvidium dictates specific Sodium version(s)
        let req_sodium_versions = if is_nvidia {
            let local_reqs = Self::get_nvidium_required_sodium_from_disk(mods_dir, mc_version);
            if !local_reqs.is_empty() {
                local_reqs
            } else {
                Self::fetch_nvidium_required_sodium_modrinth(&client, mc_version).await
            }
        } else {
            Vec::new()
        };

        // If Nvidium requires specific Sodium version(s), remove any conflicting Sodium jar
        if !req_sodium_versions.is_empty() {
            if let Ok(entries) = fs::read_dir(mods_dir) {
                for entry in entries.flatten() {
                    let fname = entry.file_name().to_string_lossy().to_lowercase();
                    if fname.starts_with("sodium") && fname.ends_with(".jar") {
                        let is_compatible = req_sodium_versions.iter().any(|req_ver| fname.contains(req_ver));
                        if !is_compatible {
                            let _ = fs::remove_file(entry.path());
                        }
                    }
                }
            }
        }

        // Part 1.3: Fast-path local verification - check what mods are ALREADY installed locally
        let mut missing_specs: Vec<&'static AutoModSpec> = Vec::new();

        for spec in PERFORMANCE_MODS {
            if spec.slug == "nvidium" && !is_nvidia {
                continue;
            }
            let mut found_local: Option<PathBuf> = None;
            let mut found_disabled = false;
            if let Ok(entries) = fs::read_dir(mods_dir) {
                for entry in entries.flatten() {
                    let fname = entry.file_name().to_string_lossy().to_lowercase();
                    let is_jar = fname.ends_with(".jar");
                    let is_disabled_jar = fname.ends_with(".jar.disabled");
                    if (is_jar || is_disabled_jar) && spec.file_prefixes.iter().any(|prefix| fname.starts_with(prefix)) {
                        // On NVIDIA, verify Sodium matches Nvidium's requirement if known
                        if is_jar && spec.slug == "sodium" && is_nvidia && !req_sodium_versions.is_empty() {
                            let is_compatible = req_sodium_versions.iter().any(|req_ver| fname.contains(req_ver));
                            if !is_compatible {
                                continue;
                            }
                        }
                        if entry.metadata().map(|m| m.len() > 1000).unwrap_or(false) {
                            if is_disabled_jar {
                                found_disabled = true;
                            } else {
                                found_local = Some(entry.path());
                            }
                            break;
                        }
                    }
                }
            }

            if let Some(p) = found_local {
                installed_paths.push(p);
            } else if !found_disabled {
                missing_specs.push(spec);
            }
        }

        // If all essential performance mods are already present locally, resolve any jar conflicts and return!
        if missing_specs.is_empty() {
            Self::resolve_jar_conflicts(mods_dir, &mut installed_paths);
            return Ok(installed_paths);
        }

        for spec in missing_specs {
            if spec.slug == "nvidium" && !is_nvidia {
                continue;
            }
            let url = format!("https://api.modrinth.com/v2/project/{}/version", spec.slug);
            let game_versions_json = format!(r#"["{}"]"#, mc_version);
            let loaders_json = r#"["fabric"]"#;

            let res = match client
                .get(&url)
                .query(&[("game_versions", game_versions_json.as_str()), ("loaders", loaders_json)])
                .send()
                .await
            {
                Ok(r) if r.status().is_success() => r,
                _ => continue, // Skip if project has no compatible build for this specific MC version
            };

            let versions: serde_json::Value = match res.json().await {
                Ok(v) => v,
                Err(_) => continue,
            };

            let arr = match versions.as_array() {
                Some(a) if !a.is_empty() => a,
                _ => continue,
            };

            let latest_version = if spec.slug == "sodium" && is_nvidia && !req_sodium_versions.is_empty() {
                req_sodium_versions.iter().find_map(|req_ver| {
                    arr.iter().find(|v| {
                        let vnum = v.get("version_number").and_then(|vn| vn.as_str()).unwrap_or("");
                        let files = v.get("files").and_then(|f| f.as_array());
                        let matches_file = files.map(|fl| fl.iter().any(|f| f.get("filename").and_then(|fnm| fnm.as_str()).unwrap_or("").contains(req_ver))).unwrap_or(false);
                        vnum.contains(req_ver) || matches_file
                    })
                }).unwrap_or(&arr[0])
            } else {
                arr.iter()
                    .find(|v| !Self::modrinth_version_incompatible_with_installed(v, &installed_paths))
                    .unwrap_or(&arr[0])
            };
            let files = match latest_version.get("files").and_then(|f| f.as_array()) {
                Some(f) if !f.is_empty() => f,
                _ => continue,
            };

            let file_obj = files
                .iter()
                .find(|f| f.get("primary").and_then(|p| p.as_bool()).unwrap_or(false))
                .unwrap_or(&files[0]);

            let dl_url = match file_obj.get("url").and_then(|u| u.as_str()) {
                Some(u) => u,
                None => continue,
            };
            let latest_filename = match file_obj.get("filename").and_then(|f| f.as_str()) {
                Some(f) => f,
                None => continue,
            };

            let target_path = mods_dir.join(latest_filename);

            // Check existing files matching any of spec.file_prefixes
            let mut older_files_to_remove: Vec<PathBuf> = Vec::new();
            let mut already_installed = false;

            if let Ok(entries) = fs::read_dir(mods_dir) {
                for entry in entries.flatten() {
                    let fname = entry.file_name().to_string_lossy().to_string();
                    let fname_lower = fname.to_lowercase();
                    
                    let matches_prefix = spec.file_prefixes.iter().any(|prefix| {
                        fname_lower.starts_with(prefix)
                    });

                    if matches_prefix && fname_lower.ends_with(".jar") {
                        if fname == latest_filename && entry.metadata().map(|m| m.len() > 0).unwrap_or(false) {
                            already_installed = true;
                        } else {
                            // Outdated or mismatched version - queue for removal
                            older_files_to_remove.push(entry.path());
                        }
                    }
                }
            }

            if already_installed {
                installed_paths.push(target_path);
                continue;
            }

            // Remove older versions before downloading the replacement
            for old_file in older_files_to_remove {
                let _ = fs::remove_file(old_file);
            }

            // Download the latest release
            let size = file_obj.get("size").and_then(|s| s.as_u64());
            let sha1 = file_obj
                .get("hashes")
                .and_then(|h| h.get("sha1"))
                .and_then(|s| s.as_str())
                .map(|s| s.to_string());

            let task = DownloadTask {
                url: dl_url.to_string(),
                destination: target_path.clone(),
                sha1,
                sha256: None,
                size,
            };

            let engine = DownloadEngine::new(2);
            let _ = engine.download_batch(vec![task], Some(app.clone())).await;

            if target_path.exists() {
                installed_paths.push(target_path);
            }
        }

        Self::resolve_jar_conflicts(mods_dir, &mut installed_paths);
        Ok(installed_paths)
    }

    fn modrinth_version_incompatible_with_installed(version: &serde_json::Value, installed_paths: &[PathBuf]) -> bool {
        let Some(deps) = version.get("dependencies").and_then(|d| d.as_array()) else {
            return false;
        };
        let installed_names: Vec<String> = installed_paths
            .iter()
            .filter_map(|p| p.file_name().and_then(|n| n.to_str()).map(|s| s.to_lowercase()))
            .collect();
        deps.iter().any(|dep| {
            let is_incompat = dep.get("dependency_type").and_then(|t| t.as_str()) == Some("incompatible");
            if !is_incompat {
                return false;
            }
            let pid = dep.get("project_id").and_then(|p| p.as_str()).unwrap_or("").to_lowercase();
            // Known core Modrinth project IDs (Sodium: AANobbMI, Lithium: gvQqBUqZ, Fabric API: P7dR8mSH)
            (pid == "aanobbmi" && installed_names.iter().any(|n| n.starts_with("sodium")))
                || (pid == "gvqqbuqz" && installed_names.iter().any(|n| n.starts_with("lithium")))
                || (pid == "p7dr8msh" && installed_names.iter().any(|n| n.starts_with("fabric-api") || n.starts_with("fabric_api")))
        })
    }

    fn read_fabric_mod_meta(jar_path: &Path) -> Option<(String, String, serde_json::Value)> {
        let file = fs::File::open(jar_path).ok()?;
        let mut archive = zip::ZipArchive::new(file).ok()?;
        let mut mod_json = archive.by_name("fabric.mod.json").ok()?;
        let mut s = String::new();
        std::io::Read::read_to_string(&mut mod_json, &mut s).ok()?;
        let val = serde_json::from_str::<serde_json::Value>(&s).ok()?;
        let id = val.get("id")?.as_str()?.to_string();
        let ver = val.get("version")?.as_str()?.to_string();
        Some((id, ver, val))
    }

    fn parse_numeric_ver(v: &str) -> Vec<u64> {
        let clean = v.split('+').next().unwrap_or(v);
        let clean = clean.split('-').next().unwrap_or(clean);
        let clean = clean.trim_start_matches(|c: char| !c.is_ascii_digit());
        clean
            .split('.')
            .filter_map(|part| {
                let digits: String = part.chars().take_while(|c| c.is_ascii_digit()).collect();
                if digits.is_empty() { None } else { digits.parse::<u64>().ok() }
            })
            .collect()
    }

    fn cmp_ver(a: &[u64], b: &[u64]) -> std::cmp::Ordering {
        let max_len = a.len().max(b.len());
        for i in 0..max_len {
            let av = *a.get(i).unwrap_or(&0);
            let bv = *b.get(i).unwrap_or(&0);
            match av.cmp(&bv) {
                std::cmp::Ordering::Equal => continue,
                ord => return ord,
            }
        }
        std::cmp::Ordering::Equal
    }

    fn matches_single_constraint(installed: &str, constraint: &str) -> bool {
        let c = constraint.trim();
        if c.is_empty() || c == "*" {
            return true;
        }
        // Space-separated AND clauses (e.g. ">=0.6.0 <0.9.0")
        for part in c.split_whitespace() {
            let inst_v = Self::parse_numeric_ver(installed);
            if inst_v.is_empty() {
                continue;
            }
            let ok = if let Some(rest) = part.strip_prefix(">=") {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(rest)) != std::cmp::Ordering::Less
            } else if let Some(rest) = part.strip_prefix("<=") {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(rest)) != std::cmp::Ordering::Greater
            } else if let Some(rest) = part.strip_prefix('>') {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(rest)) == std::cmp::Ordering::Greater
            } else if let Some(rest) = part.strip_prefix('<') {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(rest)) == std::cmp::Ordering::Less
            } else if let Some(rest) = part.strip_prefix('=') {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(rest)) == std::cmp::Ordering::Equal
            } else if let Some(rest) = part.strip_prefix('^') {
                let target = Self::parse_numeric_ver(rest);
                !target.is_empty()
                    && Self::cmp_ver(&inst_v, &target) != std::cmp::Ordering::Less
                    && inst_v.first() == target.first()
            } else if let Some(rest) = part.strip_prefix('~') {
                let target = Self::parse_numeric_ver(rest);
                target.len() >= 2
                    && Self::cmp_ver(&inst_v, &target) != std::cmp::Ordering::Less
                    && inst_v.get(0) == target.get(0)
                    && inst_v.get(1) == target.get(1)
            } else {
                Self::cmp_ver(&inst_v, &Self::parse_numeric_ver(part)) == std::cmp::Ordering::Equal
            };
            if !ok {
                return false;
            }
        }
        true
    }

    fn matches_fabric_constraint(installed: &str, constraint: &serde_json::Value) -> bool {
        if let Some(s) = constraint.as_str() {
            return s.split("||").any(|alt| Self::matches_single_constraint(installed, alt));
        }
        if let Some(arr) = constraint.as_array() {
            return arr.iter().any(|item| {
                item.as_str()
                    .map(|s| Self::matches_single_constraint(installed, s))
                    .unwrap_or(false)
            });
        }
        true
    }

    /// Inspects `fabric.mod.json` across installed jars and removes optional optimization mods
    /// that break or have unsatisfied dependencies against core installed mods (e.g. MoreCulling vs Sodium).
    pub fn resolve_jar_conflicts(mods_dir: &Path, installed_paths: &mut Vec<PathBuf>) {
        let mut jar_metas: Vec<(PathBuf, String, String, serde_json::Value)> = Vec::new();
        if let Ok(entries) = fs::read_dir(mods_dir) {
            for entry in entries.flatten() {
                let p = entry.path();
                let fname = entry.file_name().to_string_lossy().to_lowercase();
                if fname.ends_with(".jar") {
                    if let Some((id, ver, val)) = Self::read_fabric_mod_meta(&p) {
                        jar_metas.push((p, id, ver, val));
                    }
                }
            }
        }

        let installed_versions: std::collections::HashMap<String, String> = jar_metas
            .iter()
            .map(|(_, id, ver, _)| (id.clone(), ver.clone()))
            .collect();

        let removable_ids = ["moreculling", "nvidium", "entityculling", "immediatelyfast", "krypton", "modernfix"];
        let mut to_remove: Vec<PathBuf> = Vec::new();

        for (path, id, _ver, val) in &jar_metas {
            if !removable_ids.contains(&id.as_str()) {
                continue;
            }
            let mut conflict = false;
            if let Some(breaks) = val.get("breaks").and_then(|b| b.as_object()) {
                for (target_id, range) in breaks {
                    if let Some(inst_ver) = installed_versions.get(target_id) {
                        if Self::matches_fabric_constraint(inst_ver, range) {
                            conflict = true;
                            break;
                        }
                    }
                }
            }
            if !conflict {
                if let Some(depends) = val.get("depends").and_then(|d| d.as_object()) {
                    for (target_id, range) in depends {
                        if let Some(inst_ver) = installed_versions.get(target_id) {
                            if !Self::matches_fabric_constraint(inst_ver, range) {
                                conflict = true;
                                break;
                            }
                        }
                    }
                }
            }
            if conflict {
                println!("[FabricManager] Removing incompatible optimization mod '{}' at {:?}", id, path);
                to_remove.push(path.clone());
            }
        }

        for p in &to_remove {
            let _ = fs::remove_file(p);
            installed_paths.retain(|x| x != p);
        }
    }

    /// Automatically ensures Mod Menu is installed in the instance mods directory so users see loaded mods
    pub async fn ensure_mod_menu(
        app: &AppHandle,
        mc_version: &str,
        mods_dir: &Path,
    ) -> Result<Option<PathBuf>, String> {
        let paths = Self::ensure_performance_pack(app, mc_version, mods_dir).await.unwrap_or_default();
        Ok(paths.into_iter().find(|p| p.to_string_lossy().to_lowercase().contains("modmenu")))
    }

    /// Ensures that the official Fabric API mod is present in the specified directory.
    pub async fn ensure_fabric_api(
        app: &AppHandle,
        mc_version: &str,
        mods_dir: &Path,
    ) -> Result<Option<PathBuf>, String> {
        let paths = Self::ensure_performance_pack(app, mc_version, mods_dir).await.unwrap_or_default();
        Ok(paths.into_iter().find(|p| p.to_string_lossy().to_lowercase().contains("fabric-api") || p.to_string_lossy().to_lowercase().contains("fabric_api")))
    }
}

pub struct AutoModSpec {
    pub slug: &'static str,
    pub file_prefixes: &'static [&'static str],
    pub friendly_name: &'static str,
}

pub const PERFORMANCE_MODS: &[AutoModSpec] = &[
    AutoModSpec {
        slug: "fabric-api",
        file_prefixes: &["fabric-api", "fabric_api"],
        friendly_name: "Fabric API",
    },
    AutoModSpec {
        slug: "cloth-config",
        file_prefixes: &["cloth-config", "cloth_config"],
        friendly_name: "Cloth Config v2",
    },
    AutoModSpec {
        slug: "sodium",
        file_prefixes: &["sodium"],
        friendly_name: "Sodium",
    },
    AutoModSpec {
        slug: "lithium",
        file_prefixes: &["lithium"],
        friendly_name: "Lithium",
    },
    AutoModSpec {
        slug: "ferrite-core",
        file_prefixes: &["ferrite-core", "ferritecore"],
        friendly_name: "FerriteCore",
    },
    AutoModSpec {
        slug: "immediatelyfast",
        file_prefixes: &["immediatelyfast"],
        friendly_name: "ImmediatelyFast",
    },
    AutoModSpec {
        slug: "krypton",
        file_prefixes: &["krypton"],
        friendly_name: "Krypton",
    },
    AutoModSpec {
        slug: "modernfix",
        file_prefixes: &["modernfix"],
        friendly_name: "ModernFix",
    },
    AutoModSpec {
        slug: "modmenu",
        file_prefixes: &["modmenu", "mod-menu"],
        friendly_name: "Mod Menu",
    },
    AutoModSpec {
        slug: "entityculling",
        file_prefixes: &["entityculling"],
        friendly_name: "Entity Culling",
    },
    AutoModSpec {
        slug: "moreculling",
        file_prefixes: &["moreculling"],
        friendly_name: "More Culling",
    },
    AutoModSpec {
        slug: "nvidium",
        file_prefixes: &["nvidium"],
        friendly_name: "Nvidium (Mesh Shader Accelerator)",
    },
];
