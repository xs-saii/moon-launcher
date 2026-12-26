use std::path::PathBuf;
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::time::Instant;
use futures_util::StreamExt;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use tokio::fs::{File, OpenOptions};
use tokio::io::AsyncWriteExt;
use tokio::sync::{Mutex, Semaphore};
use crate::AppHandle;
#[cfg(feature = "tauri-app")]
use tauri::Emitter;

use crate::downloader::cache::CacheManager;
use crate::downloader::verify::verify_file_hash;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadTask {
    pub url: String,
    pub destination: PathBuf,
    pub sha1: Option<String>,
    pub sha256: Option<String>,
    pub size: Option<u64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadProgress {
    pub total_files: usize,
    pub completed_files: usize,
    pub total_bytes: u64,
    pub downloaded_bytes: u64,
    pub current_file: String,
    pub speed_bps: u64,
    pub percent: f32,
    pub status: String,
}

pub struct DownloadEngine {
    client: Client,
    max_concurrent: usize,
}

impl DownloadEngine {
    pub fn new(max_concurrent: usize) -> Self {
        let client = Client::builder()
            .timeout(std::time::Duration::from_secs(45))
            .pool_max_idle_per_host(max_concurrent)
            .user_agent("FluxLauncher/0.1.3")
            .build()
            .unwrap_or_else(|_| Client::new());

        Self {
            client,
            max_concurrent,
        }
    }

    pub async fn download_batch(
        &self,
        tasks: Vec<DownloadTask>,
        app_handle: Option<AppHandle>,
    ) -> Result<(), String> {
        let total_files = tasks.len();
        if total_files == 0 {
            return Ok(());
        }

        let total_bytes_est: u64 = tasks.iter().filter_map(|t| t.size).sum();
        let total_bytes = Arc::new(AtomicU64::new(total_bytes_est));
        let downloaded_bytes = Arc::new(AtomicU64::new(0));
        let completed_files = Arc::new(AtomicUsize::new(0));
        let start_time = Instant::now();
        let last_emit = Arc::new(Mutex::new(Instant::now()));

        let semaphore = Arc::new(Semaphore::new(self.max_concurrent));
        let mut join_handles = Vec::new();

        for task in tasks {
            let permit = semaphore.clone().acquire_owned().await.map_err(|e| e.to_string())?;
            let client = self.client.clone();
            let downloaded_bytes = downloaded_bytes.clone();
            let completed_files = completed_files.clone();
            let total_bytes = total_bytes.clone();
            let app_handle = app_handle.clone();
            let last_emit = last_emit.clone();

            let handle = tokio::spawn(async move {
                let _permit = permit;
                let file_name = task.destination.file_name()
                    .map(|n| n.to_string_lossy().to_string())
                    .unwrap_or_default();

                let result = Self::download_single_with_retry(
                    &client,
                    &task,
                    3,
                    &downloaded_bytes,
                    &total_bytes,
                    &completed_files,
                    total_files,
                    start_time,
                    &last_emit,
                    app_handle.as_ref(),
                ).await;

                let completed = completed_files.fetch_add(1, Ordering::SeqCst) + 1;
                let current_bytes = downloaded_bytes.load(Ordering::SeqCst);
                let tot_bytes = total_bytes.load(Ordering::SeqCst).max(current_bytes).max(1);

                let elapsed_secs = start_time.elapsed().as_secs_f64().max(0.001);
                let speed_bps = (current_bytes as f64 / elapsed_secs) as u64;
                let percent = if completed == total_files {
                    100.0
                } else if tot_bytes > 0 {
                    ((current_bytes as f32 / tot_bytes as f32) * 100.0).clamp(1.0, 99.9)
                } else {
                    ((completed as f32 / total_files as f32) * 100.0).clamp(1.0, 99.9)
                };

                if let Some(app) = &app_handle {
                    let progress = DownloadProgress {
                        total_files,
                        completed_files: completed,
                        total_bytes: tot_bytes,
                        downloaded_bytes: current_bytes,
                        current_file: file_name,
                        speed_bps,
                        percent,
                        status: if completed == total_files { "Completed".to_string() } else { "Downloading".to_string() },
                    };

                    let _ = app.emit("download://progress", progress);
                }

                result
            });

            join_handles.push(handle);
        }

        // Wait for all downloads to finish
        for handle in join_handles {
            match handle.await {
                Ok(Ok(())) => {},
                Ok(Err(e)) => return Err(e),
                Err(join_err) => return Err(join_err.to_string()),
            }
        }

        if let Some(app) = &app_handle {
            let final_bytes = downloaded_bytes.load(Ordering::SeqCst);
            let tot_bytes = total_bytes.load(Ordering::SeqCst).max(final_bytes);
            let progress = DownloadProgress {
                total_files,
                completed_files: total_files,
                total_bytes: tot_bytes,
                downloaded_bytes: tot_bytes,
                current_file: "All downloads ready".to_string(),
                speed_bps: 0,
                percent: 100.0,
                status: "Completed".to_string(),
            };
            let _ = app.emit("download://progress", progress);
            let _ = app.emit("download://completed", ());
        }

        Ok(())
    }

    #[allow(clippy::too_many_arguments)]
    async fn download_single_with_retry(
        client: &Client,
        task: &DownloadTask,
        max_retries: usize,
        downloaded_bytes_counter: &AtomicU64,
        total_bytes: &AtomicU64,
        completed_files: &AtomicUsize,
        total_files: usize,
        start_time: Instant,
        last_emit: &Mutex<Instant>,
        app_handle: Option<&AppHandle>,
    ) -> Result<(), String> {
        let expected_hash = task.sha1.as_deref().or(task.sha256.as_deref());

        // 1. Check destination directly
        if CacheManager::is_destination_valid(&task.destination, expected_hash) {
            if let Some(sz) = task.size {
                downloaded_bytes_counter.fetch_add(sz, Ordering::SeqCst);
            }
            return Ok(());
        }

        // 2. Check global deduplication cache
        if let Some(hash) = expected_hash {
            if CacheManager::restore_from_cache(&task.destination, hash) {
                let sz = task.size.unwrap_or(0);
                if sz > 0 {
                    downloaded_bytes_counter.fetch_add(sz, Ordering::SeqCst);
                }
                if let Some(app) = app_handle {
                    let file_name = task.destination.file_name()
                        .map(|n| n.to_string_lossy().to_string())
                        .unwrap_or_default();
                    let current_bytes = downloaded_bytes_counter.load(Ordering::SeqCst);
                    let tot_bytes = total_bytes.load(Ordering::SeqCst).max(current_bytes).max(1);
                    let progress = DownloadProgress {
                        total_files,
                        completed_files: completed_files.load(Ordering::SeqCst),
                        total_bytes: tot_bytes,
                        downloaded_bytes: current_bytes,
                        current_file: format!("{} (from local cache)", file_name),
                        speed_bps: 0,
                        percent: ((current_bytes as f32 / tot_bytes as f32) * 100.0).clamp(1.0, 99.9),
                        status: "Restored from local cache (Instant)".to_string(),
                    };
                    let _ = app.emit("download://progress", progress);
                }
                return Ok(());
            }
        }

        // 3. Download fresh with retry
        for attempt in 1..=max_retries {
            match Self::download_single(
                client,
                task,
                downloaded_bytes_counter,
                total_bytes,
                completed_files,
                total_files,
                start_time,
                last_emit,
                app_handle,
            ).await {
                Ok(()) => {
                    // Verify hash if provided
                    if let Some(hash) = expected_hash {
                        if !verify_file_hash(&task.destination, hash) {
                            let _ = tokio::fs::remove_file(&task.destination).await;
                            if attempt == max_retries {
                                return Err(format!(
                                    "Checksum mismatch for {}: expected {}",
                                    task.destination.display(),
                                    hash
                                ));
                            }
                            continue; // Retry
                        }

                        // Store verified file in global cache
                        CacheManager::store_in_cache(&task.destination, hash);
                    }
                    return Ok(());
                }
                Err(e) => {
                    if attempt == max_retries {
                        return Err(format!("Download failed for {}: {}", task.url, e));
                    }
                    tokio::time::sleep(tokio::time::Duration::from_millis(500 * attempt as u64)).await;
                }
            }
        }

        Err(format!("Download failed after {} retries: {}", max_retries, task.url))
    }

    #[allow(clippy::too_many_arguments)]
    async fn download_single(
        client: &Client,
        task: &DownloadTask,
        downloaded_bytes_counter: &AtomicU64,
        total_bytes: &AtomicU64,
        completed_files: &AtomicUsize,
        total_files: usize,
        start_time: Instant,
        last_emit: &Mutex<Instant>,
        app_handle: Option<&AppHandle>,
    ) -> Result<(), String> {
        if let Some(parent) = task.destination.parent() {
            tokio::fs::create_dir_all(parent).await.map_err(|e| e.to_string())?;
        }

        let temp_dest = task.destination.with_extension("flux_part");
        let mut existing_bytes = 0u64;

        if temp_dest.exists() {
            if let Ok(meta) = tokio::fs::metadata(&temp_dest).await {
                existing_bytes = meta.len();
            }
        }

        let mut req = client.get(&task.url);
        if existing_bytes > 0 {
            req = req.header("Range", format!("bytes={}-", existing_bytes));
        }

        let res = req.send().await.map_err(|e| e.to_string())?;
        let status = res.status();

        let (mut file, _is_resuming) = if status == reqwest::StatusCode::PARTIAL_CONTENT {
            let f = OpenOptions::new()
                .create(true)
                .append(true)
                .open(&temp_dest)
                .await
                .map_err(|e| e.to_string())?;
            (f, true)
        } else if status.is_success() {
            let f = File::create(&temp_dest).await.map_err(|e| e.to_string())?;
            (f, false)
        } else {
            return Err(format!("HTTP error status: {}", status));
        };

        // If size wasn't known in advance, add Content-Length to total_bytes
        if task.size.is_none() {
            if let Some(cl) = res.content_length() {
                total_bytes.fetch_add(cl, Ordering::SeqCst);
            }
        }

        let file_name = task.destination.file_name()
            .map(|n| n.to_string_lossy().to_string())
            .unwrap_or_default();

        let mut stream = res.bytes_stream();
        while let Some(chunk_res) = stream.next().await {
            let chunk = chunk_res.map_err(|e| e.to_string())?;
            let chunk_len = chunk.len() as u64;
            file.write_all(&chunk).await.map_err(|e| e.to_string())?;
            let cur_dl = downloaded_bytes_counter.fetch_add(chunk_len, Ordering::SeqCst) + chunk_len;

            // Emit live progress every ~80ms
            if let Some(app) = app_handle {
                let mut last = last_emit.lock().await;
                if last.elapsed().as_millis() >= 80 {
                    *last = Instant::now();
                    let mut tot = total_bytes.load(Ordering::SeqCst);
                    let completed = completed_files.load(Ordering::SeqCst);
                    let elapsed = start_time.elapsed().as_secs_f64().max(0.001);
                    let speed = (cur_dl as f64 / elapsed) as u64;

                    // If total size was unknown, ensure tot is non-zero so percent advances smoothly and never stays at 0.0
                    if tot == 0 && cur_dl > 0 {
                        tot = cur_dl.max(1024 * 1024);
                    }

                    let pct = if tot > 0 {
                        ((cur_dl as f32 / tot as f32) * 100.0).clamp(1.0, 99.0)
                    } else if total_files > 0 {
                        ((completed as f32 / total_files as f32) * 100.0).clamp(1.0, 99.0)
                    } else {
                        5.0
                    };

                    let progress = DownloadProgress {
                        total_files,
                        completed_files: completed,
                        total_bytes: if tot > 0 { tot } else { cur_dl },
                        downloaded_bytes: cur_dl,
                        current_file: file_name.clone(),
                        speed_bps: speed,
                        percent: pct,
                        status: "Downloading".to_string(),
                    };

                    let _ = app.emit("download://progress", progress);
                }
            }
        }

        file.flush().await.map_err(|e| e.to_string())?;
        drop(file);

        // Ensure target destination is clear before renaming on Windows
        if task.destination.exists() {
            let _ = tokio::fs::remove_file(&task.destination).await;
        }

        // Rename temp part file to final destination
        tokio::fs::rename(&temp_dest, &task.destination).await.map_err(|e| e.to_string())?;

        Ok(())
    }
}
