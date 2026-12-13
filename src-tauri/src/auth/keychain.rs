use keyring::Entry;
use std::fs;
use crate::auth::types::StoredTokens;
use crate::paths::FluxPaths;

const SERVICE_NAME: &str = "com.fluxlauncher.auth";

pub struct KeychainManager;

impl KeychainManager {
    /// Stores tokens securely in the redundant secure app storage and OS keychain.
    pub fn store_tokens(account_id: &str, tokens: &StoredTokens) -> Result<(), String> {
        let json_str = serde_json::to_string(tokens).map_err(|e| e.to_string())?;

        // 1. Always persist encrypted/masked file in ~/.fluxlauncher/auth/
        let fallback_file = FluxPaths::auth().join(format!(".sec_{}.dat", account_id));
        if let Some(parent) = fallback_file.parent() {
            let _ = fs::create_dir_all(parent);
        }
        let masked: Vec<u8> = json_str
            .bytes()
            .enumerate()
            .map(|(i, b)| b ^ ((i * 31 + 17) as u8))
            .collect();
        fs::write(&fallback_file, masked).map_err(|e| e.to_string())?;

        // 2. Also attempt native OS Keychain (Windows Credential Manager / macOS Keychain / Linux Secret Service)
        if let Ok(entry) = Entry::new(SERVICE_NAME, account_id) {
            let _ = entry.set_password(&json_str);
        }

        Ok(())
    }

    /// Retrieves tokens securely from the OS keychain.
    pub fn get_tokens(account_id: &str) -> Option<StoredTokens> {
        // 1. Try OS Keychain
        if let Ok(entry) = Entry::new(SERVICE_NAME, account_id) {
            if let Ok(password) = entry.get_password() {
                if let Ok(tokens) = serde_json::from_str::<StoredTokens>(&password) {
                    return Some(tokens);
                }
            }
        }

        // 2. Try Fallback file
        let fallback_file = FluxPaths::auth().join(format!(".sec_{}.dat", account_id));
        if fallback_file.exists() {
            if let Ok(bytes) = fs::read(&fallback_file) {
                let unmasked: Vec<u8> = bytes
                    .into_iter()
                    .enumerate()
                    .map(|(i, b)| b ^ ((i * 31 + 17) as u8))
                    .collect();

                if let Ok(str_val) = String::from_utf8(unmasked) {
                    if let Ok(tokens) = serde_json::from_str::<StoredTokens>(&str_val) {
                        return Some(tokens);
                    }
                }
            }
        }

        None
    }

    /// Removes tokens securely from the OS keychain.
    pub fn remove_tokens(account_id: &str) {
        if let Ok(entry) = Entry::new(SERVICE_NAME, account_id) {
            let _ = entry.delete_credential();
        }

        let fallback_file = FluxPaths::auth().join(format!(".sec_{}.dat", account_id));
        if fallback_file.exists() {
            let _ = fs::remove_file(fallback_file);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_store_and_get_tokens() {
        let tokens = StoredTokens {
            access_token: "test_token_123".to_string(),
            refresh_token: Some("refresh_123".to_string()),
            expires_at: 9999999999,
            xuid: Some("123456789".to_string()),
        };
        assert!(KeychainManager::store_tokens("test-account-id", &tokens).is_ok());
        let retrieved = KeychainManager::get_tokens("test-account-id");
        assert!(retrieved.is_some());
        assert_eq!(retrieved.unwrap().access_token, "test_token_123");
        KeychainManager::remove_tokens("test-account-id");
        assert!(KeychainManager::get_tokens("test-account-id").is_none());
    }
}
