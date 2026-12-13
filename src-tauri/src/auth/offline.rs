use md5::{Digest, Md5};
use crate::auth::types::{Account, AccountType};

/// Generates a standard Minecraft offline mode Version 3 UUID.
/// According to vanilla Minecraft specifications:
/// UUID is the MD5 hash of "OfflinePlayer:<username>" formatted as an RFC 4122 Version 3 UUID.
pub fn generate_offline_uuid(username: &str) -> String {
    let mut hasher = Md5::new();
    hasher.update(format!("OfflinePlayer:{}", username).as_bytes());
    let mut hash = hasher.finalize();

    // Set version 3 (bits 12-15 of time_hi_and_version to 0011 -> 0x30)
    hash[6] = (hash[6] & 0x0f) | 0x30;
    // Set variant 2 (bits 6-7 of clock_seq_hi_and_reserved to 10 -> 0x80)
    hash[8] = (hash[8] & 0x3f) | 0x80;

    format!(
        "{:02x}{:02x}{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}{:02x}{:02x}{:02x}{:02x}",
        hash[0], hash[1], hash[2], hash[3],
        hash[4], hash[5],
        hash[6], hash[7],
        hash[8], hash[9],
        hash[10], hash[11], hash[12], hash[13], hash[14], hash[15]
    )
}

/// Creates a new offline account after validating the username.
pub fn create_offline_account(username: &str) -> Result<Account, String> {
    let trimmed = username.trim();
    if trimmed.is_empty() {
        return Err("Username cannot be empty".to_string());
    }
    if trimmed.len() > 16 {
        return Err("Username cannot exceed 16 characters".to_string());
    }
    if !trimmed.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err("Username can only contain letters, numbers, and underscores".to_string());
    }

    let uuid = generate_offline_uuid(trimmed);
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();

    Ok(Account {
        id: uuid,
        username: trimmed.to_string(),
        account_type: AccountType::Offline,
        skin_url: None,
        skin_variant: Some("classic".to_string()),
        is_active: true,
        created_at: now,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_offline_uuid_steve() {
        // Vanilla Minecraft MD5("OfflinePlayer:Steve") formatted as Version 3 UUID
        let uuid = generate_offline_uuid("Steve");
        assert_eq!(uuid, "5627dd98-e6be-3c21-b8a8-e92344183641");
    }

    #[test]
    fn test_offline_uuid_alex() {
        // Vanilla Minecraft MD5("OfflinePlayer:Alex") formatted as Version 3 UUID
        let uuid = generate_offline_uuid("Alex");
        assert_eq!(uuid, "36532b5e-c442-3dbb-a24c-c7e55d0f979a");
    }

    #[test]
    fn test_offline_username_validation() {
        assert!(create_offline_account("Player_123").is_ok());
        assert!(create_offline_account("").is_err());
        assert!(create_offline_account("TooLongUsernameExceeding16Chars").is_err());
        assert!(create_offline_account("Invalid Spaces").is_err());
    }
}
