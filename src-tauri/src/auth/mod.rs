pub mod types;
pub mod offline;
pub mod keychain;
pub mod microsoft;
pub mod storage;

use types::{Account, DeviceCodeResponse};
use storage::AccountStorage;
use offline::create_offline_account;
use microsoft::MicrosoftAuth;
use base64::prelude::*;
use crate::paths::FluxPaths;

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_list_accounts() -> Vec<Account> {
    AccountStorage::load_accounts()
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_get_active_account() -> Option<Account> {
    AccountStorage::get_active_account()
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_set_active_account(id: String) -> Result<Account, String> {
    AccountStorage::set_active_account(&id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_add_offline_account(username: String) -> Result<Account, String> {
    let new_account = create_offline_account(&username)?;
    AccountStorage::add_or_update_account(new_account)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_remove_account(id: String) -> Result<(), String> {
    AccountStorage::remove_account(&id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn auth_start_microsoft_login() -> Result<DeviceCodeResponse, String> {
    MicrosoftAuth::start_device_code_login().await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn auth_poll_microsoft_login(device_code: String) -> Result<Account, String> {
    let account = MicrosoftAuth::poll_device_code_login(&device_code).await?;
    AccountStorage::add_or_update_account(account)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_set_offline_skin(
    account_id: String,
    skin_data: String,
    variant: Option<String>,
) -> Result<Account, String> {
    let mut accounts = AccountStorage::load_accounts();
    let account = accounts
        .iter_mut()
        .find(|a| a.id == account_id)
        .ok_or_else(|| "Account not found".to_string())?;

    // Parse base64 string (strip data:image/png;base64, prefix if present)
    let raw_b64 = if let Some(idx) = skin_data.find(',') {
        &skin_data[idx + 1..]
    } else {
        &skin_data
    };

    let bytes = BASE64_STANDARD
        .decode(raw_b64.trim())
        .map_err(|e| format!("Invalid base64 skin data: {}", e))?;

    // Validate PNG magic bytes: 0x89 'P' 'N' 'G' 0x0D 0x0A 0x1A 0x0A
    if bytes.len() < 8 || &bytes[0..8] != &[137, 80, 78, 71, 13, 10, 26, 10] {
        return Err("Uploaded file is not a valid PNG image".to_string());
    }

    if bytes.len() > 2 * 1024 * 1024 {
        return Err("Skin file exceeds 2MB limit".to_string());
    }

    // Save to disk in .fluxlauncher/skins/<account_id>.png
    let skins_dir = FluxPaths::skins();
    let _ = std::fs::create_dir_all(&skins_dir);
    let skin_file = skins_dir.join(format!("{}.png", account_id));
    std::fs::write(&skin_file, &bytes).map_err(|e| format!("Failed to write skin file: {}", e))?;

    // Format normalized data URL so the frontend can load it without CORS
    let normalized_url = format!("data:image/png;base64,{}", BASE64_STANDARD.encode(&bytes));
    account.skin_url = Some(normalized_url);
    account.skin_variant = Some(variant.unwrap_or_else(|| "classic".to_string()));

    let updated = account.clone();
    AccountStorage::save_accounts(&accounts)?;
    Ok(updated)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn auth_fetch_skin_by_username(
    account_id: String,
    username: String,
) -> Result<Account, String> {
    let clean_user = username.trim();
    if clean_user.is_empty() {
        return Err("Username cannot be empty".to_string());
    }

    let client = reqwest::Client::builder()
        .timeout(std::time::Duration::from_secs(12))
        .user_agent("FluxLauncher/0.1.7")
        .build()
        .unwrap_or_else(|_| reqwest::Client::new());

    // 1. Try Mojang Official API
    let mut skin_bytes: Option<(Vec<u8>, Option<String>)> = None;

    let mojang_user_url = format!("https://api.mojang.com/users/profiles/minecraft/{}", clean_user);
    if let Ok(res) = client.get(&mojang_user_url).send().await {
        if res.status().is_success() {
            if let Ok(val) = res.json::<serde_json::Value>().await {
                if let Some(uuid_str) = val.get("id").and_then(|v| v.as_str()) {
                    let session_url = format!("https://sessionserver.mojang.com/session/minecraft/profile/{}", uuid_str);
                    if let Ok(sres) = client.get(&session_url).send().await {
                        if sres.status().is_success() {
                            if let Ok(sval) = sres.json::<serde_json::Value>().await {
                                if let Some(props) = sval.get("properties").and_then(|p| p.as_array()) {
                                    for prop in props {
                                        if prop.get("name").and_then(|n| n.as_str()) == Some("textures") {
                                            if let Some(b64_val) = prop.get("value").and_then(|v| v.as_str()) {
                                                if let Ok(decoded_json_bytes) = BASE64_STANDARD.decode(b64_val) {
                                                    if let Ok(tex_val) = serde_json::from_slice::<serde_json::Value>(&decoded_json_bytes) {
                                                        if let Some(skin_url) = tex_val.get("textures")
                                                            .and_then(|t| t.get("SKIN"))
                                                            .and_then(|s| s.get("url"))
                                                            .and_then(|u| u.as_str()) {
                                                            let variant = tex_val.get("textures")
                                                                .and_then(|t| t.get("SKIN"))
                                                                .and_then(|s| s.get("metadata"))
                                                                .and_then(|m| m.get("model"))
                                                                .and_then(|mod_val| mod_val.as_str())
                                                                .map(|s| s.to_string());
                                                            
                                                            if let Ok(png_res) = client.get(skin_url).send().await {
                                                                if png_res.status().is_success() {
                                                                    if let Ok(bytes) = png_res.bytes().await {
                                                                        skin_bytes = Some((bytes.to_vec(), variant));
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Fallback to Minotar skin CDN if Mojang profile lookup didn't succeed
    if skin_bytes.is_none() {
        let minotar_url = format!("https://minotar.net/skin/{}", clean_user);
        if let Ok(res) = client.get(&minotar_url).send().await {
            if res.status().is_success() {
                if let Ok(bytes) = res.bytes().await {
                    if bytes.len() >= 8 && &bytes[0..8] == &[137, 80, 78, 71, 13, 10, 26, 10] {
                        skin_bytes = Some((bytes.to_vec(), Some("classic".to_string())));
                    }
                }
            }
        }
    }

    let (bytes, model_variant) = skin_bytes.ok_or_else(|| {
        format!("Could not find a skin for Minecraft player '{}'", clean_user)
    })?;

    // Save and update account
    let mut accounts = AccountStorage::load_accounts();
    let account = accounts
        .iter_mut()
        .find(|a| a.id == account_id)
        .ok_or_else(|| "Account not found".to_string())?;

    let skins_dir = FluxPaths::skins();
    let _ = std::fs::create_dir_all(&skins_dir);
    let skin_file = skins_dir.join(format!("{}.png", account_id));
    std::fs::write(&skin_file, &bytes).map_err(|e| format!("Failed to write skin file: {}", e))?;

    let normalized_url = format!("data:image/png;base64,{}", BASE64_STANDARD.encode(&bytes));
    account.skin_url = Some(normalized_url);
    account.skin_variant = Some(model_variant.unwrap_or_else(|| "classic".to_string()));

    let updated = account.clone();
    AccountStorage::save_accounts(&accounts)?;
    Ok(updated)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn auth_remove_offline_skin(account_id: String) -> Result<Account, String> {
    let mut accounts = AccountStorage::load_accounts();
    let account = accounts
        .iter_mut()
        .find(|a| a.id == account_id)
        .ok_or_else(|| "Account not found".to_string())?;

    let skin_file = FluxPaths::skins().join(format!("{}.png", account_id));
    if skin_file.exists() {
        let _ = std::fs::remove_file(skin_file);
    }

    account.skin_url = None;
    account.skin_variant = None;

    let updated = account.clone();
    AccountStorage::save_accounts(&accounts)?;
    Ok(updated)
}
