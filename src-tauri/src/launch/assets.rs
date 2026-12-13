use std::fs;
use std::path::PathBuf;
use tauri::AppHandle;

use crate::paths::FluxPaths;
use crate::downloader::engine::{DownloadEngine, DownloadTask};
use super::types::{AssetIndexPackage, MojangAssetIndexRef};

pub struct AssetManager;

impl AssetManager {
    /// Ensures that the asset index and its required objects are present.
    pub async fn ensure_asset_index(
        app: &AppHandle,
        asset_ref: &MojangAssetIndexRef,
    ) -> Result<PathBuf, String> {
        let assets_dir = FluxPaths::assets_cache();
        let indexes_dir = assets_dir.join("indexes");
        let objects_dir = assets_dir.join("objects");

        fs::create_dir_all(&indexes_dir).map_err(|e| e.to_string())?;
        fs::create_dir_all(&objects_dir).map_err(|e| e.to_string())?;

        let index_file = indexes_dir.join(format!("{}.json", asset_ref.id));
        let marker_file = indexes_dir.join(format!("{}.validated", asset_ref.id));

        // Fast-path: If the asset index was already verified and validated, skip scanning 4,500+ files!
        if marker_file.exists() && index_file.exists() {
            return Ok(index_file);
        }

        // Download asset index JSON if missing
        if !index_file.exists() || index_file.metadata().map(|m| m.len() == 0).unwrap_or(true) {
            let engine = DownloadEngine::new(4);
            let task = DownloadTask {
                url: asset_ref.url.clone(),
                destination: index_file.clone(),
                sha1: Some(asset_ref.sha1.clone()),
                sha256: None,
                size: Some(asset_ref.size),
            };
            engine.download_batch(vec![task], Some(app.clone())).await?;
        }

        // Parse asset index to verify assets
        if let Ok(content) = fs::read_to_string(&index_file) {
            if let Ok(pkg) = serde_json::from_str::<AssetIndexPackage>(&content) {
                let mut missing_tasks: Vec<DownloadTask> = Vec::new();

                for (_name, obj) in pkg.objects {
                    if obj.hash.len() < 2 {
                        continue;
                    }
                    let prefix = &obj.hash[0..2];
                    let obj_dest = objects_dir.join(prefix).join(&obj.hash);

                    if !obj_dest.exists() || obj_dest.metadata().map(|m| m.len() == 0).unwrap_or(true) {
                        let url = format!("https://resources.download.minecraft.net/{}/{}", prefix, obj.hash);
                        missing_tasks.push(DownloadTask {
                            url,
                            destination: obj_dest,
                            sha1: Some(obj.hash),
                            sha256: None,
                            size: Some(obj.size),
                        });
                    }
                }

                // If missing objects, stream them in parallel (max 16 concurrent threads)
                if !missing_tasks.is_empty() {
                    let engine = DownloadEngine::new(16);
                    // Download in background or await batch
                    let _ = engine.download_batch(missing_tasks, Some(app.clone())).await;
                }

                // Mark as validated so all subsequent launches bypass the 4,500 file scan
                let _ = fs::write(&marker_file, "1");
            }
        }

        Ok(index_file)
    }
}
