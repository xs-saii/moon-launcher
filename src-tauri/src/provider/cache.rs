use std::fs;
use std::path::PathBuf;
use std::time::{SystemTime, UNIX_EPOCH};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use crate::paths::FluxPaths;

#[derive(Serialize, Deserialize)]
struct CacheEntry {
    timestamp: u64,
    ttl_secs: u64,
    data: String,
}

pub struct ResponseCache;

impl ResponseCache {
    fn key_to_path(key: &str) -> PathBuf {
        let mut hasher = Sha256::new();
        hasher.update(key.as_bytes());
        let hash = format!("{:x}", hasher.finalize());
        FluxPaths::modrinth_cache().join(format!("{}.json", hash))
    }

    fn current_epoch() -> u64 {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0)
    }

    pub fn get(key: &str) -> Option<String> {
        let path = Self::key_to_path(key);
        if !path.exists() {
            return None;
        }

        let content = fs::read_to_string(&path).ok()?;
        let entry: CacheEntry = serde_json::from_str(&content).ok()?;
        let now = Self::current_epoch();

        if now.saturating_sub(entry.timestamp) < entry.ttl_secs {
            Some(entry.data)
        } else {
            None
        }
    }

    pub fn get_stale(key: &str) -> Option<String> {
        let path = Self::key_to_path(key);
        if !path.exists() {
            return None;
        }

        let content = fs::read_to_string(&path).ok()?;
        let entry: CacheEntry = serde_json::from_str(&content).ok()?;
        Some(entry.data)
    }

    pub fn set(key: &str, data: &str, ttl_secs: u64) -> Result<(), String> {
        let path = Self::key_to_path(key);
        let entry = CacheEntry {
            timestamp: Self::current_epoch(),
            ttl_secs,
            data: data.to_string(),
        };

        let content = serde_json::to_string(&entry)
            .map_err(|e| format!("Failed to serialize cache entry: {}", e))?;
        
        fs::write(&path, content)
            .map_err(|e| format!("Failed to write cache file: {}", e))?;

        Ok(())
    }
}
