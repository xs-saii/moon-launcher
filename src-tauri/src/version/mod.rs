use reqwest::Client;
use serde::{Deserialize, Serialize};
use std::fs;
use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VersionEntry {
    pub id: String,
    #[serde(rename = "type")]
    pub version_type: String,
    pub url: String,
    #[serde(rename = "releaseTime")]
    pub release_time: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LatestVersions {
    pub release: String,
    pub snapshot: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MojangManifest {
    pub latest: LatestVersions,
    pub versions: Vec<VersionEntry>,
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn fetch_version_manifest() -> Result<MojangManifest, String> {
    let cache_file = FluxPaths::cache().join("version_manifest_v2.json");

    let client = Client::builder()
        .timeout(std::time::Duration::from_secs(10))
        .build()
        .map_err(|e| e.to_string())?;

    let url = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    let mut manifest_opt = None;

    if let Ok(res) = client.get(url).send().await {
        if res.status().is_success() {
            if let Ok(manifest) = res.json::<MojangManifest>().await {
                // Cache to disk
                if let Ok(json_str) = serde_json::to_string(&manifest) {
                    let _ = fs::write(&cache_file, json_str);
                }
                manifest_opt = Some(manifest);
            }
        }
    }

    // Fallback to cached manifest if offline
    if manifest_opt.is_none() && cache_file.exists() {
        if let Ok(cached_str) = fs::read_to_string(&cache_file) {
            if let Ok(cached_manifest) = serde_json::from_str::<MojangManifest>(&cached_str) {
                manifest_opt = Some(cached_manifest);
            }
        }
    }

    let flagship = VersionEntry {
        id: "1.21.11".to_string(),
        version_type: "release".to_string(),
        url: "https://piston-meta.mojang.com/v1/packages/a2f0558bd140ae4f8f6a48d0ea6f1dbc16a84baa/29.json".to_string(),
        release_time: "2026-11-04T00:00:00+00:00".to_string(),
    };

    if let Some(mut manifest) = manifest_opt {
        if !manifest.versions.iter().any(|v| v.id == "1.21.11") {
            manifest.versions.insert(0, flagship);
        }
        return Ok(manifest);
    }

    // Hard fallback if completely offline with empty cache
    Ok(MojangManifest {
        latest: LatestVersions {
            release: "1.21.11".to_string(),
            snapshot: "1.21.2-pre3".to_string(),
        },
        versions: vec![
            flagship,
            VersionEntry {
                id: "1.21.1".to_string(),
                version_type: "release".to_string(),
                url: "".to_string(),
                release_time: "2024-08-08T00:00:00+00:00".to_string(),
            },
            VersionEntry {
                id: "1.20.4".to_string(),
                version_type: "release".to_string(),
                url: "".to_string(),
                release_time: "2023-12-07T00:00:00+00:00".to_string(),
            },
            VersionEntry {
                id: "1.16.5".to_string(),
                version_type: "release".to_string(),
                url: "".to_string(),
                release_time: "2021-01-15T00:00:00+00:00".to_string(),
            },
        ],
    })
}
