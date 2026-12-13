use std::sync::atomic::{AtomicU32, AtomicU64, Ordering};
use std::time::{Duration, SystemTime, UNIX_EPOCH};
use reqwest::header::HeaderMap;

pub struct RateLimiter {
    remaining: AtomicU32,
    reset_epoch: AtomicU64,
}

impl RateLimiter {
    pub fn new() -> Self {
        Self {
            remaining: AtomicU32::new(300),
            reset_epoch: AtomicU64::new(0),
        }
    }

    fn current_epoch() -> u64 {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0)
    }

    pub async fn wait_if_needed(&self) {
        let remaining = self.remaining.load(Ordering::Relaxed);
        let reset = self.reset_epoch.load(Ordering::Relaxed);
        let now = Self::current_epoch();

        if remaining == 0 && now < reset {
            let wait_secs = reset.saturating_sub(now);
            if wait_secs > 0 && wait_secs <= 60 {
                tokio::time::sleep(Duration::from_secs(wait_secs + 1)).await;
            }
        }
    }

    pub fn update_from_headers(&self, headers: &HeaderMap) {
        if let Some(rem_val) = headers.get("X-Ratelimit-Remaining") {
            if let Ok(rem_str) = rem_val.to_str() {
                if let Ok(rem_num) = rem_str.parse::<u32>() {
                    self.remaining.store(rem_num, Ordering::Relaxed);
                }
            }
        }

        if let Some(reset_val) = headers.get("X-Ratelimit-Reset") {
            if let Ok(reset_str) = reset_val.to_str() {
                if let Ok(reset_secs) = reset_str.parse::<u64>() {
                    let now = Self::current_epoch();
                    self.reset_epoch.store(now + reset_secs, Ordering::Relaxed);
                }
            }
        }
    }

    pub async fn handle_429(&self, headers: Option<&HeaderMap>) {
        let mut wait_secs = 5;
        if let Some(h) = headers {
            if let Some(reset_val) = h.get("X-Ratelimit-Reset").or_else(|| h.get("Retry-After")) {
                if let Ok(reset_str) = reset_val.to_str() {
                    if let Ok(parsed) = reset_str.parse::<u64>() {
                        wait_secs = parsed.clamp(1, 60);
                    }
                }
            }
        }

        let now = Self::current_epoch();
        self.remaining.store(0, Ordering::Relaxed);
        self.reset_epoch.store(now + wait_secs, Ordering::Relaxed);
        tokio::time::sleep(Duration::from_secs(wait_secs)).await;
    }
}
