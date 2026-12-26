pub mod verify;
pub mod cache;
pub mod engine;

use std::path::PathBuf;
pub use engine::{DownloadEngine, DownloadTask, DownloadProgress};
pub use verify::verify_file_hash;
pub use cache::CacheManager;

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn verify_file(path: String, hash: String) -> Result<bool, String> {
    let p = PathBuf::from(path);
    Ok(verify_file_hash(&p, &hash))
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn download_single_file(
    app: crate::AppHandle,
    url: String,
    destination: String,
    sha1: Option<String>,
    sha256: Option<String>,
) -> Result<(), String> {
    let engine = DownloadEngine::new(8);
    let task = DownloadTask {
        url,
        destination: PathBuf::from(destination),
        sha1,
        sha256,
        size: None,
    };

    engine.download_batch(vec![task], Some(app)).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn download_batch_files(
    app: crate::AppHandle,
    tasks: Vec<DownloadTask>,
) -> Result<(), String> {
    let engine = DownloadEngine::new(16);
    engine.download_batch(tasks, Some(app)).await
}
