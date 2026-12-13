use std::fs;
use crate::auth::keychain::KeychainManager;
use crate::auth::types::Account;
use crate::paths::FluxPaths;

pub struct AccountStorage;

impl AccountStorage {
    fn accounts_file() -> std::path::PathBuf {
        FluxPaths::auth().join("accounts.json")
    }

    pub fn load_accounts() -> Vec<Account> {
        let file = Self::accounts_file();
        if file.exists() {
            if let Ok(content) = fs::read_to_string(&file) {
                if let Ok(accounts) = serde_json::from_str::<Vec<Account>>(&content) {
                    return accounts;
                }
            }
        }

        // Return empty or default offline account
        Vec::new()
    }

    pub fn save_accounts(accounts: &[Account]) -> Result<(), String> {
        let file = Self::accounts_file();
        if let Some(parent) = file.parent() {
            let _ = fs::create_dir_all(parent);
        }

        let json = serde_json::to_string_pretty(accounts).map_err(|e| e.to_string())?;
        fs::write(file, json).map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn get_active_account() -> Option<Account> {
        let accounts = Self::load_accounts();
        accounts.into_iter().find(|a| a.is_active)
    }

    pub fn set_active_account(id: &str) -> Result<Account, String> {
        let mut accounts = Self::load_accounts();
        let mut target_account = None;

        for acc in &mut accounts {
            if acc.id == id {
                acc.is_active = true;
                target_account = Some(acc.clone());
            } else {
                acc.is_active = false;
            }
        }

        if let Some(target) = target_account {
            Self::save_accounts(&accounts)?;
            Ok(target)
        } else {
            Err("Account not found".to_string())
        }
    }

    pub fn add_or_update_account(new_acc: Account) -> Result<Account, String> {
        let mut accounts = Self::load_accounts();

        // If newly added account is active, deactivate others
        if new_acc.is_active {
            for a in &mut accounts {
                a.is_active = false;
            }
        }

        // Replace if id already exists
        if let Some(pos) = accounts.iter().position(|a| a.id == new_acc.id) {
            accounts[pos] = new_acc.clone();
        } else {
            accounts.push(new_acc.clone());
        }

        // If this is the only account, make sure it's marked active
        if accounts.len() == 1 {
            accounts[0].is_active = true;
        }

        Self::save_accounts(&accounts)?;
        Ok(new_acc)
    }

    pub fn remove_account(id: &str) -> Result<(), String> {
        let mut accounts = Self::load_accounts();
        let was_active = accounts.iter().any(|a| a.id == id && a.is_active);

        accounts.retain(|a| a.id != id);

        // Remove stored tokens from Keychain
        KeychainManager::remove_tokens(id);

        // If deleted account was active and other accounts remain, make first one active
        if was_active && !accounts.is_empty() {
            accounts[0].is_active = true;
        }

        Self::save_accounts(&accounts)?;
        Ok(())
    }
}
