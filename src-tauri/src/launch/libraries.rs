use std::fs;
use std::path::{Path, PathBuf};
use tauri::AppHandle;

use crate::paths::FluxPaths;
use crate::downloader::engine::{DownloadEngine, DownloadTask};
use super::types::{MojangLibrary, MojangRule};

pub struct LibraryManager;

impl LibraryManager {
    /// Evaluates Mojang rules for an operating system.
    pub fn is_rule_allowed(rules: &[MojangRule]) -> bool {
        let current_os = if cfg!(target_os = "windows") {
            "windows"
        } else if cfg!(target_os = "macos") {
            "osx"
        } else {
            "linux"
        };

        let mut allowed = false;

        for rule in rules {
            let mut matches_rule = true;

            if let Some(ref os) = rule.os {
                if let Some(ref name) = os.name {
                    if name != current_os {
                        matches_rule = false;
                    }
                }
                if let Some(ref arch) = os.arch {
                    let current_arch = if cfg!(target_pointer_width = "64") { "x64" } else { "x86" };
                    if arch != current_arch {
                        matches_rule = false;
                    }
                }
            }

            if let Some(ref features) = rule.features {
                // Feature rules (e.g. is_demo_user, has_custom_resolution, is_quick_play_*, etc.)
                // should only match if explicitly enabled. In default launch mode, we do not enable any.
                if !features.is_empty() {
                    matches_rule = false;
                }
            }

            if matches_rule {
                allowed = rule.action == "allow";
            }
        }

        allowed
    }

    /// Determines whether a library should be included for the current system.
    pub fn is_library_allowed(lib: &MojangLibrary) -> bool {
        match &lib.rules {
            None => true,
            Some(rules) => Self::is_rule_allowed(rules),
        }
    }

    /// Resolves all required libraries, downloading any missing ones.
    /// Returns the vector of absolute PathBufs for the classpath.
    pub async fn resolve_and_download_libraries(
        app: &AppHandle,
        libraries: &[MojangLibrary],
        instance_natives_dir: &Path,
    ) -> Result<Vec<PathBuf>, String> {
        let lib_cache_dir = FluxPaths::libraries_cache();
        fs::create_dir_all(&lib_cache_dir).map_err(|e| e.to_string())?;
        fs::create_dir_all(instance_natives_dir).map_err(|e| e.to_string())?;

        let mut classpath_entries: Vec<PathBuf> = Vec::new();
        let mut download_tasks: Vec<DownloadTask> = Vec::new();
        let mut natives_tasks: Vec<(PathBuf, PathBuf)> = Vec::new(); // (jar_path, dest_dir)

        let current_os_key = if cfg!(target_os = "windows") {
            "windows"
        } else if cfg!(target_os = "macos") {
            "osx"
        } else {
            "linux"
        };

        for lib in libraries {
            if !Self::is_library_allowed(lib) {
                continue;
            }

            // Standard artifact
            if let Some(ref downloads) = lib.downloads {
                if let Some(ref art) = downloads.artifact {
                    let rel_path = match &art.path {
                        Some(p) => PathBuf::from(p),
                        None => Self::maven_to_path(&lib.name)?,
                    };

                    let full_dest = lib_cache_dir.join(&rel_path);
                    if !full_dest.exists() || full_dest.metadata().map(|m| m.len() == 0).unwrap_or(true) {
                        download_tasks.push(DownloadTask {
                            url: art.url.clone(),
                            destination: full_dest.clone(),
                            sha1: Some(art.sha1.clone()),
                            sha256: None,
                            size: Some(art.size),
                        });
                    }
                    classpath_entries.push(full_dest);
                }

                // Check for natives classifiers (for older MC versions)
                if let Some(ref classifiers) = downloads.classifiers {
                    if let Some(ref natives_map) = lib.natives {
                        if let Some(native_key) = natives_map.get(current_os_key) {
                            // Replace ${arch} placeholder if present
                            let arch = if cfg!(target_pointer_width = "64") { "64" } else { "32" };
                            let resolved_key = native_key.replace("${arch}", arch);

                            if let Some(classifier_art) = classifiers.get(&resolved_key) {
                                let rel_path = match &classifier_art.path {
                                    Some(p) => PathBuf::from(p),
                                    None => PathBuf::from(format!("{}-{}.jar", lib.name, resolved_key)),
                                };
                                let full_dest = lib_cache_dir.join(&rel_path);

                                if !full_dest.exists() || full_dest.metadata().map(|m| m.len() == 0).unwrap_or(true) {
                                    download_tasks.push(DownloadTask {
                                        url: classifier_art.url.clone(),
                                        destination: full_dest.clone(),
                                        sha1: Some(classifier_art.sha1.clone()),
                                        sha256: None,
                                        size: Some(classifier_art.size),
                                    });
                                }

                                natives_tasks.push((full_dest, instance_natives_dir.to_path_buf()));
                            }
                        }
                    }
                }
            } else {
                // If downloads artifact not explicitly structured, derive from maven coordinate
                let rel_path = Self::maven_to_path(&lib.name)?;
                let full_dest = lib_cache_dir.join(&rel_path);
                classpath_entries.push(full_dest);
            }
        }

        // Run batch download if any libraries are missing
        if !download_tasks.is_empty() {
            let engine = DownloadEngine::new(12);
            engine.download_batch(download_tasks, Some(app.clone())).await?;
        }

        // Extract natives if any were queued
        for (native_jar, dest_dir) in natives_tasks {
            let _ = Self::extract_natives(&native_jar, &dest_dir);
        }

        // Ensure classpath entries are deduplicated
        classpath_entries.sort();
        classpath_entries.dedup();

        Ok(classpath_entries)
    }

    /// Converts Maven coordinate like "group:artifact:version" to "group/artifact/version/artifact-version.jar"
    pub fn maven_to_path(name: &str) -> Result<PathBuf, String> {
        let parts: Vec<&str> = name.split(':').collect();
        if parts.len() < 3 {
            return Err(format!("Invalid maven coordinate: {}", name));
        }

        let group = parts[0].replace('.', "/");
        let artifact = parts[1];
        let version = parts[2];
        let classifier = if parts.len() > 3 { format!("-{}", parts[3]) } else { "".to_string() };

        let file_name = format!("{}{}-{}.jar", artifact, classifier, version);
        let path = PathBuf::from(group).join(artifact).join(version).join(file_name);
        Ok(path)
    }

    /// Extracts .dll, .so, or .dylib files from a native library jar into the target natives directory.
    pub fn extract_natives(jar_path: &Path, target_dir: &Path) -> Result<(), String> {
        if !jar_path.exists() {
            return Ok(());
        }

        let file = fs::File::open(jar_path).map_err(|e| e.to_string())?;
        let mut archive = zip::ZipArchive::new(file).map_err(|e| e.to_string())?;

        for i in 0..archive.len() {
            let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
            let name = entry.name().to_string();

            // Skip META-INF and non-native binaries
            if name.starts_with("META-INF") || entry.is_dir() {
                continue;
            }

            if name.ends_with(".dll") || name.ends_with(".so") || name.ends_with(".dylib") {
                let Some(file_name) = Path::new(&name).file_name() else { continue; };
                let dest = target_dir.join(file_name);

                let mut out = fs::File::create(&dest).map_err(|e| e.to_string())?;
                std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
            }
        }

        Ok(())
    }
}
