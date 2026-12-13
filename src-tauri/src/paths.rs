use std::path::PathBuf;
use std::fs;
use std::sync::RwLock;

static CACHED_ACTIVE_PROFILE_ID: RwLock<Option<String>> = RwLock::new(None);

pub struct FluxPaths;

impl FluxPaths {
    pub fn is_test_environment() -> bool {
        let exe = std::env::current_exe().unwrap_or_default();
        let exe_str = exe.to_string_lossy().to_lowercase();
        exe_str.contains("test") 
            || exe_str.contains("test ui") 
            || std::env::var("FLUX_TEST_MODE").is_ok()
    }

    pub fn root() -> PathBuf {
        let home = dirs::home_dir().unwrap_or_else(|| PathBuf::from("."));
        let is_test = Self::is_test_environment();
        let folder = if is_test {
            ".moonlauncher-test"
        } else {
            ".moonlauncher"
        };
        let target = home.join(folder);
        static MIGRATE_ONCE: std::sync::Once = std::sync::Once::new();
        MIGRATE_ONCE.call_once(|| {
            let legacy_folder = if is_test { ".fluxlauncher-test" } else { ".fluxlauncher" };
            let legacy = home.join(legacy_folder);
            if legacy.exists() && !target.exists() {
                let _ = fs::rename(&legacy, &target);
            }
        });
        target
    }

    pub fn cache() -> PathBuf {
        Self::root().join("cache")
    }

    pub fn assets_cache() -> PathBuf {
        Self::cache().join("assets")
    }

    pub fn libraries_cache() -> PathBuf {
        Self::cache().join("libraries")
    }

    pub fn runtimes() -> PathBuf {
        Self::root().join("runtimes")
    }

    pub fn auth() -> PathBuf {
        Self::root().join("auth")
    }

    pub fn skins() -> PathBuf {
        Self::root().join("skins")
    }

    pub fn modrinth_cache() -> PathBuf {
        Self::cache().join("modrinth")
    }

    pub fn profiles_dir() -> PathBuf {
        Self::root().join("profiles")
    }

    pub fn profiles_registry() -> PathBuf {
        Self::profiles_dir().join("profiles.json")
    }

    pub fn set_active_profile_id(id: &str) {
        if let Ok(mut lock) = CACHED_ACTIVE_PROFILE_ID.write() {
            *lock = Some(id.to_string());
        }
    }

    pub fn active_profile_id() -> String {
        if let Ok(lock) = CACHED_ACTIVE_PROFILE_ID.read() {
            if let Some(ref id) = *lock {
                return id.clone();
            }
        }

        // Try reading from profiles.json
        let registry_path = Self::profiles_registry();
        if registry_path.exists() {
            if let Ok(content) = fs::read_to_string(&registry_path) {
                if let Ok(val) = serde_json::from_str::<serde_json::Value>(&content) {
                    if let Some(active) = val.get("active_profile_id").and_then(|v| v.as_str()) {
                        let active_str = active.to_string();
                        if let Ok(mut lock) = CACHED_ACTIVE_PROFILE_ID.write() {
                            *lock = Some(active_str.clone());
                        }
                        return active_str;
                    }
                }
            }
        }

        let default_id = "default".to_string();
        if let Ok(mut lock) = CACHED_ACTIVE_PROFILE_ID.write() {
            *lock = Some(default_id.clone());
        }
        default_id
    }

    pub fn active_profile_dir() -> PathBuf {
        Self::profiles_dir().join(Self::active_profile_id())
    }

    pub fn instances() -> PathBuf {
        Self::active_profile_dir().join("instances")
    }

    pub fn settings() -> PathBuf {
        Self::active_profile_dir().join("settings.json")
    }

    pub fn ensure_all_dirs() -> std::io::Result<()> {
        fs::create_dir_all(Self::root())?;
        fs::create_dir_all(Self::cache())?;
        fs::create_dir_all(Self::assets_cache())?;
        fs::create_dir_all(Self::libraries_cache())?;
        fs::create_dir_all(Self::runtimes())?;
        fs::create_dir_all(Self::auth())?;
        fs::create_dir_all(Self::skins())?;
        fs::create_dir_all(Self::modrinth_cache())?;
        fs::create_dir_all(Self::profiles_dir())?;

        // Initialize default profile and migrate legacy instances if needed
        Self::init_profiles_if_needed()?;

        fs::create_dir_all(Self::active_profile_dir())?;
        fs::create_dir_all(Self::instances())?;

        Ok(())
    }

    fn init_profiles_if_needed() -> std::io::Result<()> {
        let registry_path = Self::profiles_registry();
        if !registry_path.exists() {
            let default_profile_dir = Self::profiles_dir().join("default");
            let default_instances_dir = default_profile_dir.join("instances");
            fs::create_dir_all(&default_instances_dir)?;

            // Migrate legacy instances from ~/.fluxlauncher/instances if present
            let legacy_instances = Self::root().join("instances");
            if legacy_instances.exists() && legacy_instances.is_dir() {
                if let Ok(entries) = fs::read_dir(&legacy_instances) {
                    for entry in entries.flatten() {
                        let path = entry.path();
                        if path.is_dir() {
                            let dest = default_instances_dir.join(entry.file_name());
                            if !dest.exists() {
                                let _ = fs::rename(&path, &dest);
                            }
                        }
                    }
                }
            }

            // Copy root settings.json to default profile if present
            let legacy_settings = Self::root().join("settings.json");
            let default_settings = default_profile_dir.join("settings.json");
            if legacy_settings.exists() && !default_settings.exists() {
                let _ = fs::copy(&legacy_settings, &default_settings);
            }

            // Initial profiles.json
            let now = chrono::Utc::now().timestamp_millis();
            let initial_json = serde_json::json!({
                "active_profile_id": "default",
                "profiles": [
                    {
                        "id": "default",
                        "name": "Default",
                        "theme": "flux",
                        "created_at": now,
                        "updated_at": now
                    }
                ]
            });
            fs::write(&registry_path, serde_json::to_string_pretty(&initial_json).unwrap_or_default())?;
        }
        Ok(())
    }
}
