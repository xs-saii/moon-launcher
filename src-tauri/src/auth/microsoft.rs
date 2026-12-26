use reqwest::Client;
use serde::Deserialize;
use std::collections::HashMap;
use std::time::{SystemTime, UNIX_EPOCH};

use crate::auth::keychain::KeychainManager;
use crate::auth::types::{Account, AccountType, DeviceCodeResponse, MinecraftProfile, StoredTokens};

const CLIENT_ID: &str = "834110b8-25bd-477f-96b8-55a65005252a";
const SCOPE: &str = "XboxLive.signin offline_access";

#[derive(Debug, Deserialize)]
#[allow(dead_code)]
struct MsTokenResponse {
    access_token: Option<String>,
    refresh_token: Option<String>,
    expires_in: Option<u64>,
    error: Option<String>,
    error_description: Option<String>,
}

#[derive(Debug, Deserialize)]
struct XblDisplayClaims {
    xui: Vec<HashMap<String, String>>,
}

#[derive(Debug, Deserialize)]
struct XblResponse {
    #[serde(rename = "Token")]
    token: String,
    #[serde(rename = "DisplayClaims")]
    display_claims: Option<XblDisplayClaims>,
}

#[derive(Debug, Deserialize)]
struct MinecraftAuthResponse {
    access_token: String,
    expires_in: u64,
}

pub struct MicrosoftAuth;

impl MicrosoftAuth {
    fn create_client() -> Client {
        Client::builder()
            .timeout(std::time::Duration::from_secs(20))
            .local_address(std::net::IpAddr::V4(std::net::Ipv4Addr::new(0, 0, 0, 0)))
            .user_agent(concat!("MoonLauncher/", env!("CARGO_PKG_VERSION")))
            .build()
            .unwrap_or_else(|_| {
                Client::builder()
                    .timeout(std::time::Duration::from_secs(20))
                    .user_agent(concat!("MoonLauncher/", env!("CARGO_PKG_VERSION")))
                    .build()
                    .unwrap_or_else(|_| Client::new())
            })
    }

    /// Step 1: Initiates Device Code OAuth flow with Microsoft.
    pub async fn start_device_code_login() -> Result<DeviceCodeResponse, String> {
        let client = Self::create_client();
        let mut params = HashMap::new();
        params.insert("client_id", CLIENT_ID);
        params.insert("scope", SCOPE);

        let mut last_err = String::new();
        for attempt in 0..2 {
            if attempt > 0 {
                tokio::time::sleep(std::time::Duration::from_millis(500)).await;
            }

            let res = client
                .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
                .form(&params)
                .send()
                .await;

            match res {
                Ok(response) => {
                    if !response.status().is_success() {
                        let body = response.text().await.unwrap_or_default();
                        return Err(format!("Microsoft device code error: {}", body));
                    }

                    let data: DeviceCodeResponse = response
                        .json()
                        .await
                        .map_err(|e| format!("Failed to parse Microsoft device code response: {}", e))?;

                    return Ok(data);
                }
                Err(e) => {
                    last_err = format!("Network error connecting to Microsoft: {}", e);
                }
            }
        }

        Err(last_err)
    }

    /// Step 2: Polls Microsoft token endpoint until user approves code or timeout occurs.
    pub async fn poll_device_code_login(device_code: &str) -> Result<Account, String> {
        let client = Self::create_client();
        let mut params = HashMap::new();
        params.insert("client_id", CLIENT_ID);
        params.insert("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
        params.insert("device_code", device_code);

        let res = client
            .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
            .form(&params)
            .send()
            .await
            .map_err(|e| format!("Network error querying token status: {}", e))?;

        let token_data: MsTokenResponse = res
            .json()
            .await
            .map_err(|e| format!("Failed to parse token response: {}", e))?;

        if let Some(err) = token_data.error {
            return match err.as_str() {
                "authorization_pending" | "slow_down" => Err("PENDING: Waiting for authorization in browser".to_string()),
                "authorization_declined" => Err("Authorization was declined by the user".to_string()),
                "expired_token" => Err("Device code has expired. Please try again.".to_string()),
                _ => Err(token_data.error_description.unwrap_or(err)),
            };
        }

        let ms_access = token_data.access_token.ok_or("No Microsoft access token in response")?;
        let ms_refresh = token_data.refresh_token;

        // Exchange Microsoft Token through the full chain:
        // Xbox Live -> XSTS -> Minecraft Services -> Profile
        Self::complete_full_login(&client, &ms_access, ms_refresh).await
    }

    /// Exchanges Microsoft access token through Xbox Live, XSTS, and Minecraft Services.
    async fn complete_full_login(
        client: &Client,
        ms_access_token: &str,
        refresh_token: Option<String>,
    ) -> Result<Account, String> {
        // 1. Xbox Live (XBL) Authentication
        let xbl_payload = serde_json::json!({
            "Properties": {
                "AuthMethod": "RPS",
                "SiteName": "user.auth.xboxlive.com",
                "RpsTicket": format!("d={}", ms_access_token)
            },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        });

        let xbl_res = client
            .post("https://user.auth.xboxlive.com/user/authenticate")
            .header("Accept", "application/json")
            .json(&xbl_payload)
            .send()
            .await
            .map_err(|e| format!("Xbox Live connection error: {}", e))?;

        if !xbl_res.status().is_success() {
            let status = xbl_res.status();
            let body = xbl_res.text().await.unwrap_or_default();
            return Err(format!("Xbox Live authentication failed (HTTP {}): {}", status, body));
        }

        let xbl_data: XblResponse = xbl_res
            .json()
            .await
            .map_err(|e| format!("Failed to parse Xbox Live response: {}", e))?;

        let first_claim = xbl_data
            .display_claims
            .and_then(|c| c.xui.into_iter().next());

        let user_hash = first_claim
            .as_ref()
            .and_then(|m| m.get("uhs").cloned())
            .ok_or("No user hash found in Xbox Live claims")?;

        let xuid = first_claim
            .as_ref()
            .and_then(|m| m.get("xid").cloned());

        let xbl_token = xbl_data.token;

        // 2. XSTS Authorization
        let xsts_payload = serde_json::json!({
            "Properties": {
                "SandboxId": "RETAIL",
                "UserTokens": [xbl_token]
            },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        });

        let xsts_res = client
            .post("https://xsts.auth.xboxlive.com/xsts/authorize")
            .header("Accept", "application/json")
            .json(&xsts_payload)
            .send()
            .await
            .map_err(|e| format!("XSTS connection error: {}", e))?;

        if !xsts_res.status().is_success() {
            let status = xsts_res.status();
            let body = xsts_res.text().await.unwrap_or_default();
            if body.contains("2148916238") {
                return Err("This Microsoft account is a child account. An adult must add it to a Microsoft Family to allow multiplayer.".to_string());
            } else if body.contains("2148916233") {
                return Err("This Microsoft account has no Xbox profile. Log in at xbox.com first to create your gamer tag.".to_string());
            }
            return Err(format!("XSTS authorization failed (HTTP {}). Ensure your Microsoft account has an active Xbox profile.", status));
        }

        let xsts_data: XblResponse = xsts_res
            .json()
            .await
            .map_err(|e| format!("Failed to parse XSTS response: {}", e))?;

        let xsts_user_hash = xsts_data
            .display_claims
            .and_then(|c| c.xui.into_iter().next())
            .and_then(|m| m.get("uhs").cloned())
            .unwrap_or(user_hash);

        let xsts_token = xsts_data.token;

        // 3. Minecraft Services Login
        let mc_payload = serde_json::json!({
            "identityToken": format!("XBL3.0 x={};{}", xsts_user_hash, xsts_token)
        });

        let mc_res = client
            .post("https://api.minecraftservices.com/authentication/login_with_xbox")
            .header("Accept", "application/json")
            .json(&mc_payload)
            .send()
            .await
            .map_err(|e| format!("Minecraft Services connection error: {}", e))?;

        if !mc_res.status().is_success() {
            let status = mc_res.status();
            let body = mc_res.text().await.unwrap_or_default();
            if let Ok(err_json) = serde_json::from_str::<serde_json::Value>(&body) {
                if let Some(msg) = err_json.get("errorMessage").and_then(|v| v.as_str()) {
                    return Err(format!("Minecraft Services error: {}", msg));
                }
            }
            return Err(format!("Minecraft Services rejected Xbox token (HTTP {}): {}", status, body));
        }

        let mc_data: MinecraftAuthResponse = mc_res
            .json()
            .await
            .map_err(|e| format!("Failed to parse Minecraft authentication response: {}", e))?;

        let mc_token = mc_data.access_token;
        let expires_at = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs()
            + mc_data.expires_in;

        // 4. Fetch Minecraft Profile
        let profile_res = client
            .get("https://api.minecraftservices.com/minecraft/profile")
            .bearer_auth(&mc_token)
            .send()
            .await
            .map_err(|e| format!("Failed to fetch Minecraft player profile: {}", e))?;

        if profile_res.status() == reqwest::StatusCode::NOT_FOUND {
            return Err("This Microsoft account does not own a copy of Minecraft Java Edition.".to_string());
        } else if !profile_res.status().is_success() {
            return Err(format!("Failed to retrieve player profile: {}", profile_res.status()));
        }

        let profile: MinecraftProfile = profile_res
            .json()
            .await
            .map_err(|e| format!("Failed to parse Minecraft profile: {}", e))?;

        let skin_url = profile
            .skins
            .iter()
            .find(|s| s.state == "ACTIVE")
            .map(|s| s.url.clone())
            .or_else(|| profile.skins.first().map(|s| s.url.clone()));

        let skin_variant = profile
            .skins
            .iter()
            .find(|s| s.state == "ACTIVE")
            .and_then(|s| s.variant.clone())
            .or_else(|| profile.skins.first().and_then(|s| s.variant.clone()));

        // Format formatted UUID (insert hyphens if 32 hex chars)
        let formatted_uuid = if profile.id.len() == 32 && !profile.id.contains('-') {
            format!(
                "{}-{}-{}-{}-{}",
                &profile.id[0..8],
                &profile.id[8..12],
                &profile.id[12..16],
                &profile.id[16..20],
                &profile.id[20..32]
            )
        } else {
            profile.id
        };

        // 5. Store Tokens securely in Keychain
        let stored_tokens = StoredTokens {
            access_token: mc_token,
            refresh_token,
            expires_at,
            xuid,
        };
        let _ = KeychainManager::store_tokens(&formatted_uuid, &stored_tokens);

        let now = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs();
        Ok(Account {
            id: formatted_uuid,
            username: profile.name,
            account_type: AccountType::Microsoft,
            skin_url,
            skin_variant,
            is_active: true,
            created_at: now,
        })
    }

    /// Silent Token Refresh: Refreshes access token if expired.
    pub async fn refresh_account_token(account: &Account) -> Result<String, String> {
        if account.account_type != AccountType::Microsoft {
            return Err("Cannot refresh offline accounts".to_string());
        }

        let tokens = KeychainManager::get_tokens(&account.id)
            .ok_or("No stored tokens found for this account in keychain")?;

        let now = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs();
        // If token is still valid for >5 minutes, return existing access token
        if tokens.expires_at > now + 300 {
            return Ok(tokens.access_token);
        }

        let refresh_token = tokens.refresh_token
            .ok_or("No refresh token available to renew Minecraft session")?;

        let client = Self::create_client();
        let mut params = HashMap::new();
        params.insert("client_id", CLIENT_ID);
        params.insert("grant_type", "refresh_token");
        params.insert("refresh_token", &refresh_token);

        let res = client
            .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
            .form(&params)
            .send()
            .await
            .map_err(|e| format!("Failed to refresh Microsoft token: {}", e))?;

        if !res.status().is_success() {
            return Err("Session expired. Please log in with your Microsoft account again.".to_string());
        }

        let token_data: MsTokenResponse = res.json().await.map_err(|e| e.to_string())?;
        let new_ms_access = token_data.access_token.ok_or("No access token in refresh response")?;
        let new_refresh = token_data.refresh_token.or(Some(refresh_token));

        let updated_account = Self::complete_full_login(&client, &new_ms_access, new_refresh).await?;
        let new_tokens = KeychainManager::get_tokens(&updated_account.id)
            .ok_or("Failed to retrieve refreshed tokens")?;

        Ok(new_tokens.access_token)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn test_start_device_code_live_connection() {
        let res = MicrosoftAuth::start_device_code_login().await;
        if let Ok(data) = res {
            assert!(!data.user_code.is_empty());
            assert!(!data.device_code.is_empty());
            assert_eq!(data.verification_uri, "https://www.microsoft.com/link");
        } else {
            eprintln!("Microsoft auth live endpoint skipped in offline/restricted environment: {:?}", res.err());
        }
    }
}
