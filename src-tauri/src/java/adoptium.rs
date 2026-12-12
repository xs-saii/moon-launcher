use reqwest::Client;
use serde::Deserialize;
use tauri::AppHandle;
use std::net::SocketAddr;

use crate::downloader::engine::{DownloadEngine, DownloadTask};
use crate::java::detector::{JavaDetector, JavaRuntime};
use crate::java::extractor::{extract_tar_gz, extract_zip};
use crate::paths::FluxPaths;

#[derive(Debug, Deserialize)]
struct AdoptiumRelease {
    binaries: Vec<AdoptiumBinary>,
}

#[derive(Debug, Deserialize)]
struct AdoptiumBinary {
    package: Option<AdoptiumPackage>,
}

#[derive(Debug, Deserialize)]
struct AdoptiumPackage {
    link: String,
    name: String,
    checksum: Option<String>,
    size: Option<u64>,
}

pub struct AdoptiumManager;

impl AdoptiumManager {
    /// Determines the correct Java major version for a given Minecraft release.
    pub fn get_required_java_version(mc_version: &str) -> u32 {
        let clean = mc_version.trim();
        let parts: Vec<&str> = clean.split('.').collect();
        if parts.len() >= 2 {
            if let Ok(minor) = parts[1].parse::<u32>() {
                if minor < 17 {
                    return 8;
                } else if minor < 20 {
                    return 17;
                } else if minor == 20 {
                    // 1.20.5+ requires Java 21
                    if parts.len() >= 3 {
                        if let Ok(patch) = parts[2].parse::<u32>() {
                            if patch >= 5 {
                                return 21;
                            }
                        }
                    }
                    return 17;
                } else {
                    // 1.21+ requires Java 21
                    return 21;
                }
            }
        }
        21 // Default to 21 for modern releases
    }

    fn create_client() -> Client {
        let mut builder = Client::builder()
            .timeout(std::time::Duration::from_secs(30))
            .user_agent("FluxLauncher/0.1.0");

        // Resolve api.adoptium.net using fallback Cloudflare IPs if system DNS fails
        if let Ok(addr) = "104.18.21.66:443".parse::<SocketAddr>() {
            builder = builder.resolve("api.adoptium.net", addr);
        }

        builder.build().unwrap_or_else(|_| Client::new())
    }

    /// Fetches and installs Adoptium Temurin JRE for the given major version (8, 17, 21).
    pub async fn install_jre(
        major_version: u32,
        app_handle: Option<AppHandle>,
    ) -> Result<JavaRuntime, String> {
        let os = if cfg!(target_os = "windows") {
            "windows"
        } else if cfg!(target_os = "macos") {
            "mac"
        } else {
            "linux"
        };

        let arch = if cfg!(target_arch = "aarch64") {
            "aarch64"
        } else {
            "x64"
        };

        let api_url = format!(
            "https://api.adoptium.net/v3/assets/feature_releases/{}/ga?architecture={}&image_type=jre&os={}&vendor=eclipse",
            major_version, arch, os
        );

        let client = Self::create_client();
        let res = client
            .get(&api_url)
            .send()
            .await
            .map_err(|e| format!("Failed to query Adoptium API: {}", e))?;

        if !res.status().is_success() {
            return Err(format!("Adoptium API returned error: {}", res.status()));
        }

        let releases: Vec<AdoptiumRelease> = res
            .json()
            .await
            .map_err(|e| format!("Failed to parse Adoptium response: {}", e))?;

        let package = releases
            .into_iter()
            .flat_map(|r| r.binaries)
            .find_map(|b| b.package)
            .ok_or_else(|| format!("No JRE package found for Java {} ({}/{})", major_version, os, arch))?;

        // Target directories
        let temp_dir = FluxPaths::runtimes().join("temp");
        let archive_dest = temp_dir.join(&package.name);
        let target_runtime_dir = FluxPaths::runtimes().join(format!("java-{}", major_version));

        let download_task = DownloadTask {
            url: package.link,
            destination: archive_dest.clone(),
            sha1: None,
            sha256: package.checksum.clone(),
            size: package.size,
        };

        let engine = DownloadEngine::new(4);
        engine.download_batch(vec![download_task], app_handle).await?;

        // Extract archive
        let archive_name = archive_dest.file_name().and_then(|n| n.to_str()).unwrap_or("");
        if archive_name.ends_with(".zip") {
            extract_zip(&archive_dest, &target_runtime_dir)?;
        } else if archive_name.ends_with(".tar.gz") || archive_name.ends_with(".tgz") {
            extract_tar_gz(&archive_dest, &target_runtime_dir)?;
        } else {
            return Err(format!("Unsupported archive format for {}", archive_dest.display()));
        }

        // Clean up temp archive
        let _ = tokio::fs::remove_file(&archive_dest).await;

        // Detect newly installed runtime
        let all_runtimes = JavaDetector::detect_all();
        all_runtimes
            .into_iter()
            .find(|r| r.major_version == major_version && r.is_managed)
            .ok_or_else(|| format!("Java {} was extracted but executable could not be resolved", major_version))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_java_version_resolution() {
        assert_eq!(AdoptiumManager::get_required_java_version("1.12.2"), 8);
        assert_eq!(AdoptiumManager::get_required_java_version("1.16.5"), 8);
        assert_eq!(AdoptiumManager::get_required_java_version("1.17.1"), 17);
        assert_eq!(AdoptiumManager::get_required_java_version("1.20.1"), 17);
        assert_eq!(AdoptiumManager::get_required_java_version("1.20.4"), 17);
        assert_eq!(AdoptiumManager::get_required_java_version("1.20.5"), 21);
        assert_eq!(AdoptiumManager::get_required_java_version("1.21.1"), 21);
    }
}
