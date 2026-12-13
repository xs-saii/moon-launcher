use std::path::{Path, PathBuf};
use std::fs;
use crate::downloader::verify::verify_file_hash;
use crate::paths::FluxPaths;

pub struct CacheManager;

impl CacheManager {
    /// Checks if a file is already present at destination with a valid hash.
    pub fn is_destination_valid(destination: &Path, expected_hash: Option<&str>) -> bool {
        if !destination.exists() {
            return false;
        }

        if let Some(hash) = expected_hash {
            verify_file_hash(destination, hash)
        } else {
            true
        }
    }

    /// Resolves the cache path for a given hash.
    pub fn get_cached_file(hash: &str) -> PathBuf {
        let clean_hash = hash.trim().to_lowercase();
        if clean_hash.len() >= 2 {
            let prefix = &clean_hash[0..2];
            FluxPaths::cache().join(prefix).join(&clean_hash)
        } else {
            FluxPaths::cache().join(&clean_hash)
        }
    }

    /// Attempts to restore a file from the global cache into destination.
    pub fn restore_from_cache(destination: &Path, expected_hash: &str) -> bool {
        let cached_path = Self::get_cached_file(expected_hash);
        if cached_path.exists() && verify_file_hash(&cached_path, expected_hash) {
            if let Some(parent) = destination.parent() {
                let _ = fs::create_dir_all(parent);
            }
            // Try hard link first for zero-copy, fallback to copy
            if fs::hard_link(&cached_path, destination).is_ok() {
                return true;
            }
            if fs::copy(&cached_path, destination).is_ok() {
                return true;
            }
        }
        false
    }

    /// Stores a downloaded verified file in the global cache.
    pub fn store_in_cache(source: &Path, hash: &str) -> bool {
        let cached_path = Self::get_cached_file(hash);
        if let Some(parent) = cached_path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        if !cached_path.exists() {
            let _ = fs::copy(source, &cached_path);
            return true;
        }
        true
    }
}
