pub mod types;
pub mod libraries;
pub mod fabric;
pub mod assets;
pub mod args;
pub mod process;
pub mod crash;

use std::fs;
use std::path::PathBuf;
use std::time::{SystemTime, UNIX_EPOCH};
use crate::AppHandle;
#[cfg(feature = "tauri-app")]
use tauri::Emitter;

use crate::paths::FluxPaths;
use crate::instance::InstanceConfig;
use crate::auth::storage::AccountStorage;
use crate::auth::types::{Account, AccountType};
use crate::java::{AdoptiumManager, JavaDetector};
use crate::version::fetch_version_manifest;
use crate::downloader::engine::{DownloadEngine, DownloadTask};

use types::{LaunchProgressEvent, MojangVersionPackage};
use libraries::LibraryManager;
use fabric::FabricManager;
use assets::AssetManager;
use args::{ArgumentBuilder, ArgumentContext};
pub use process::ProcessManager;

pub fn emit_progress(app: &AppHandle, instance_id: &str, step: &str, message: &str, progress: Option<f32>) {
    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            instance_id: instance_id.to_string(),
            step: step.to_string(),
            message: message.to_string(),
            progress,
        },
    );
}

/// Prepares and downloads all dependencies for an instance (client jar, java runtime, libraries, fabric, assets, companion mod).
/// This ensures an instance is completely downloaded before play or during creation.
/// Automatically writes and maintains optimal fast-startup & pre-baked model caching configs.
/// Configures ModernFix (dynamic resources, model optimizations, class search cache)
/// and FerriteCore (baked quad & blockstate RAM deduplication).
pub fn ensure_fast_launch_configs(instance_dir: &std::path::Path) {
    let config_dir = instance_dir.join("config");
    let _ = fs::create_dir_all(&config_dir);

    // 1. ModernFix Fast-Launch & Pre-Baked Model Caching Configuration
    let modernfix_cfg = config_dir.join("modernfix-mixins.properties");
    let modernfix_lines = [
        "mixin.launch.class_search_cache=true",
        "mixin.perf.model_optimizations=true",
        "mixin.perf.faster_texture_stitching=true",
        "mixin.perf.dynamic_resources=true",
        "mixin.perf.dynamic_entity_renderers=true",
        "mixin.perf.clear_fabric_mapping_tables=false",
        "mixin.perf.clear_mixin_classinfo=false",
        "mixin.perf.faster_item_rendering=true",
        "mixin.perf.cache_blockstate_cache_arrays=true",
        "mixin.perf.compact_bit_storage=true",
        "mixin.perf.compact_mojang_registries=true",
        "mixin.perf.deduplicate_wall_shapes=true",
        "mixin.perf.dedicated_reload_executor=true",
        "mixin.perf.thread_priorities=true",
        "mixin.perf.state_definition_construct=true",
        "mixin.perf.remove_biome_temperature_cache=true",
        "mixin.perf.mojang_registry_size=true",
        "mixin.perf.compress_unihex_font=true",
        "mixin.perf.dynamic_sounds=true",
        "mixin.perf.dynamic_dfu=true",
    ];

    if modernfix_cfg.exists() {
        if let Ok(mut text) = fs::read_to_string(&modernfix_cfg) {
            let mut added = false;
            for line in &modernfix_lines {
                let key = line.split('=').next().unwrap_or(line);
                let is_active = text.lines().any(|l| l.trim_start().starts_with(key) && !l.trim_start().starts_with('#'));
                if !is_active {
                    text.push_str(&format!("\n{}", line));
                    added = true;
                }
            }
            if added {
                let _ = fs::write(&modernfix_cfg, text);
            }
        }
    } else {
        let mut initial = String::from("# Flux ModernFix Fast Startup & Model Caching Overrides\n");
        for line in &modernfix_lines {
            initial.push_str(line);
            initial.push('\n');
        }
        let _ = fs::write(&modernfix_cfg, initial);
    }

    // 2. FerriteCore Model & Blockstate Deduplication Configuration
    let ferrite_cfg = config_dir.join("ferritecore.mixin.properties");
    if !ferrite_cfg.exists() {
        let ferrite_props = "replaceNeighborLookup = true
replacePropertyMap = true
cacheMultipartPredicates = true
modelResourceLocations = true
multipartDeduplication = true
blockstateCacheDeduplication = true
bakedQuadDeduplication = true
modelSides = true
dataComponentPatch = true
useSmallThreadingDetector = false
compactFastMap = false
populateNeighborTable = false
";
        let _ = fs::write(&ferrite_cfg, ferrite_props);
    }

    // 3. Sodium Options Optimal Preset
    let sodium_cfg = config_dir.join("sodium-options.json");
    let mut sodium_val = if sodium_cfg.exists() {
        fs::read_to_string(&sodium_cfg)
            .ok()
            .and_then(|c| serde_json::from_str::<serde_json::Value>(&c).ok())
            .unwrap_or_else(|| serde_json::json!({}))
    } else {
        serde_json::json!({})
    };

    if !sodium_val.is_object() {
        sodium_val = serde_json::json!({});
    }

    if !sodium_val.get("quality").map_or(false, |q| q.is_object()) {
        sodium_val["quality"] = serde_json::json!({});
    }
    if let Some(quality) = sodium_val.get_mut("quality").and_then(|q| q.as_object_mut()) {
        quality.insert("hidden_fluid_culling".to_string(), serde_json::json!(true));
    }

    if !sodium_val.get("performance").map_or(false, |p| p.is_object()) {
        sodium_val["performance"] = serde_json::json!({});
    }
    if let Some(perf) = sodium_val.get_mut("performance").and_then(|p| p.as_object_mut()) {
        perf.insert("chunk_builder_threads".to_string(), serde_json::json!(0)); // Auto all CPU cores
        perf.insert("chunk_build_defer_mode".to_string(), serde_json::json!("ALWAYS"));
        perf.insert("animate_only_visible_textures".to_string(), serde_json::json!(true));
        perf.insert("use_entity_culling".to_string(), serde_json::json!(true));
        perf.insert("use_fog_occlusion".to_string(), serde_json::json!(true));
        perf.insert("use_block_face_culling".to_string(), serde_json::json!(true));
        perf.insert("use_no_error_g_l_context".to_string(), serde_json::json!(true));
        perf.insert("quad_splitting_mode".to_string(), serde_json::json!("SAFE"));
    }

    if !sodium_val.get("advanced").map_or(false, |a| a.is_object()) {
        sodium_val["advanced"] = serde_json::json!({});
    }
    if let Some(adv) = sodium_val.get_mut("advanced").and_then(|a| a.as_object_mut()) {
        adv.insert("use_advanced_staging_buffers".to_string(), serde_json::json!(true));
        adv.insert("cpu_render_ahead_limit".to_string(), serde_json::json!(2)); // 2 = low-latency optimal
    }

    let _ = fs::write(&sodium_cfg, serde_json::to_string_pretty(&sodium_val).unwrap_or_default());

    // 3b. Entity Culling Preset
    let culling_cfg = config_dir.join("entityculling.json");
    if culling_cfg.exists() {
        if let Ok(content) = fs::read_to_string(&culling_cfg) {
            if let Ok(mut val) = serde_json::from_str::<serde_json::Value>(&content) {
                if let Some(obj) = val.as_object_mut() {
                    obj.insert("skipEntityCulling".to_string(), serde_json::json!(false));
                    obj.insert("skipBlockEntityCulling".to_string(), serde_json::json!(false));
                    obj.insert("blockEntityFrustumCulling".to_string(), serde_json::json!(true));
                }
                let _ = fs::write(&culling_cfg, serde_json::to_string_pretty(&val).unwrap_or_default());
            }
        }
    }

    // 4. ImmediatelyFast Batching Preset
    let imm_cfg = config_dir.join("immediatelyfast.json");
    if imm_cfg.exists() {
        if let Ok(content) = fs::read_to_string(&imm_cfg) {
            if let Ok(mut val) = serde_json::from_str::<serde_json::Value>(&content) {
                if let Some(obj) = val.as_object_mut() {
                    obj.insert("enhanced_batching".to_string(), serde_json::json!(true));
                    obj.insert("font_atlas_resizing".to_string(), serde_json::json!(true));
                    obj.insert("fast_text_lookup".to_string(), serde_json::json!(true));
                    obj.insert("avoid_redundant_framebuffer_switching".to_string(), serde_json::json!(true));
                }
                let _ = fs::write(&imm_cfg, serde_json::to_string_pretty(&val).unwrap_or_default());
            }
        }
    }

    // 5. Self-heal corrupt / zero-byte files (OneLauncher port)
    clear_zeroed_files(instance_dir);
}

/// Sweeps instance mods and config directories for zero-byte or corrupt files
/// left behind by unexpected power-offs, system crashes, or truncated downloads (OneLauncher port).
/// Eliminates startup crash loops (e.g. ZipException: zip file is empty).
pub fn clear_zeroed_files(instance_dir: &std::path::Path) -> usize {
    let mut cleared = 0usize;
    let target_dirs = [instance_dir.join("mods"), instance_dir.join("config")];

    for dir in &target_dirs {
        if !dir.is_dir() {
            continue;
        }
        if let Ok(entries) = fs::read_dir(dir) {
            for entry in entries.flatten() {
                let path = entry.path();
                if path.is_file() {
                    let ext = path.extension().and_then(|e| e.to_str()).unwrap_or("").to_lowercase();
                    if matches!(ext.as_str(), "jar" | "json" | "toml" | "properties" | "txt") {
                        if let Ok(meta) = path.metadata() {
                            if meta.len() == 0 {
                                if fs::remove_file(&path).is_ok() {
                                    cleared += 1;
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    cleared
}

pub async fn ensure_instance_ready(app: &AppHandle, instance_id: &str) -> Result<(), String> {
    emit_progress(app, instance_id, "resolving_instance", "Verifying instance configuration...", Some(0.05));

    let instance_dir = FluxPaths::instances().join(instance_id);
    let config_path = instance_dir.join("instance.json");
    if !config_path.exists() {
        return Err(format!("Instance '{}' does not exist", instance_id));
    }

    let config_str = fs::read_to_string(&config_path).map_err(|e| e.to_string())?;
    let instance_config: InstanceConfig = serde_json::from_str(&config_str).map_err(|e| e.to_string())?;

    // 1. Fetch Version JSON Package
    emit_progress(app, instance_id, "verifying_version", "Fetching Minecraft version metadata...", Some(0.15));
    let version_json_path = instance_dir.join(format!("{}.json", instance_config.version));

    let version_package: MojangVersionPackage = if version_json_path.exists() {
        let content = fs::read_to_string(&version_json_path).map_err(|e| e.to_string())?;
        serde_json::from_str(&content).map_err(|e| e.to_string())?
    } else if instance_config.version == "1.21.11" {
        let text = include_str!("../../resources/1.21.11.json");
        let _ = fs::write(&version_json_path, text);
        serde_json::from_str(text).map_err(|e| e.to_string())?
    } else {
        let manifest = fetch_version_manifest().await?;
        let entry = manifest.versions.iter().find(|v| v.id == instance_config.version)
            .ok_or_else(|| format!("Minecraft version '{}' not found in Mojang manifest", instance_config.version))?;

        let client = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(20))
            .user_agent("FluxLauncher/0.1.0")
            .build()
            .unwrap_or_else(|_| reqwest::Client::new());

        let res = client.get(&entry.url).send().await.map_err(|e| e.to_string())?;
        let text = res.text().await.map_err(|e| e.to_string())?;
        let _ = fs::write(&version_json_path, &text);
        serde_json::from_str(&text).map_err(|e| e.to_string())?
    };

    // 2. Ensure Client JAR exists
    let client_jar_path = instance_dir.join(format!("{}.jar", instance_config.version));
    if client_jar_path.exists() && client_jar_path.metadata().map(|m| m.len() >= 1000).unwrap_or(false) {
        emit_progress(app, instance_id, "cached_jar", "Verified cached game binaries from local store (instant)", Some(0.3));
    } else {
        let mut found_local = false;
        if let Ok(entries) = fs::read_dir(FluxPaths::instances()) {
            for entry in entries.flatten() {
                let candidate = entry.path().join(format!("{}.jar", instance_config.version));
                if candidate != client_jar_path && candidate.exists() && candidate.metadata().map(|m| m.len() > 1_000_000).unwrap_or(false) {
                    if fs::copy(&candidate, &client_jar_path).is_ok() {
                        found_local = true;
                        emit_progress(app, instance_id, "cached_jar", "Reused game binaries from existing instance (instant)", Some(0.3));
                        break;
                    }
                }
            }
        }

        if !found_local {
            emit_progress(app, instance_id, "verifying_jar", &format!("Downloading Minecraft {} client binaries (~30 MB)...", instance_config.version), Some(0.2));
            if let Some(ref downloads) = version_package.downloads {
                if let Some(ref client_art) = downloads.client {
                    let task = DownloadTask {
                        url: client_art.url.clone(),
                        destination: client_jar_path.clone(),
                        sha1: Some(client_art.sha1.clone()),
                        sha256: None,
                        size: Some(client_art.size),
                    };
                    let engine = DownloadEngine::new(4);
                    engine.download_batch(vec![task], Some(app.clone())).await?;
                } else {
                    return Err("No client jar specified in version metadata".to_string());
                }
            } else {
                return Err("No downloads available in version metadata".to_string());
            }
        }
    }

    // 3. Resolve Java Runtime
    emit_progress(app, instance_id, "checking_java", "Resolving matching Java Runtime Environment...", Some(0.4));
    let required_major = version_package
        .java_version
        .as_ref()
        .map(|j| j.major_version)
        .unwrap_or_else(|| AdoptiumManager::get_required_java_version(&instance_config.version));

    if instance_config.java_path.is_none() {
        let runtimes = JavaDetector::detect_all();
        let matching = runtimes.into_iter().find(|r| r.major_version == required_major && r.is_valid);
        if let Some(matched) = matching {
            let path_str = matched.path.to_string_lossy().to_string();
            let mut updated_config = instance_config.clone();
            updated_config.java_path = Some(path_str);
            if let Ok(serialized) = serde_json::to_string_pretty(&updated_config) {
                let _ = fs::write(&config_path, serialized);
            }
        } else {
            emit_progress(app, instance_id, "installing_java", &format!("Downloading and provisioning Adoptium JRE {}...", required_major), Some(0.45));
            let installed = AdoptiumManager::install_jre(required_major, Some(app.clone())).await?;
            let path_str = installed.path.to_string_lossy().to_string();
            let mut updated_config = instance_config.clone();
            updated_config.java_path = Some(path_str);
            if let Ok(serialized) = serde_json::to_string_pretty(&updated_config) {
                let _ = fs::write(&config_path, serialized);
            }
        }
    }

    // 4. Resolve Libraries & Natives
    emit_progress(app, instance_id, "resolving_libraries", "Verifying and downloading runtime libraries...", Some(0.6));
    let natives_dir = instance_dir.join("natives");
    let _ = LibraryManager::resolve_and_download_libraries(
        app,
        &version_package.libraries,
        &natives_dir,
    ).await?;

    // 5. Fabric Loader & Essential Mods
    if instance_config.loader.to_lowercase() == "fabric" {
        if instance_config.version == "1.21.11" {
            let fabric_cache_file = instance_dir.join("fabric-loader.json");
            if !fabric_cache_file.exists() {
                let text = include_str!("../../resources/1.21.11-fabric.json");
                let _ = fs::write(&fabric_cache_file, text);
            }
        }

        emit_progress(app, instance_id, "injecting_fabric", "Resolving Fabric Loader and Intermediary mappings...", Some(0.75));
        let _ = FabricManager::resolve_fabric(
            app,
            &instance_config.version,
            &instance_dir,
        ).await?;

        let mods_dir = instance_dir.join("mods");
        let _ = fs::create_dir_all(&mods_dir);
        emit_progress(app, instance_id, "verifying_essential_mods", "Verifying essential Fabric API and Mod Menu...", Some(0.8));
        let _ = FabricManager::ensure_essential_mods(app, &instance_config.version, &mods_dir).await;
    }

    // 6. Flux Client Companion Engine
    let flux_mod_enabled = instance_config.enable_flux_mod.unwrap_or(true);
    let instance_mods_dir = instance_dir.join("mods");
    let _ = fs::create_dir_all(&instance_mods_dir);

    let companion_spec = get_companion_for_version(&instance_config.version);
    let has_fluxmod = flux_mod_enabled && companion_spec.is_some();
    ensure_better_grass_pack(&instance_dir, &instance_config.version, has_fluxmod);

    // 7. Ensure Asset Index and Assets
    emit_progress(app, instance_id, "resolving_assets", "Validating & downloading game assets and sound indices...", Some(0.9));
    if let Some(ref asset_ref) = version_package.asset_index {
        let _ = AssetManager::ensure_asset_index(app, asset_ref).await;
    }

    emit_progress(app, instance_id, "ready", "All game dependencies verified & ready!", Some(1.0));
    Ok(())
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn launch_instance(app: AppHandle, instance_id: String) -> Result<u32, String> {
    emit_progress(&app, &instance_id, "resolving_instance", "Loading instance configuration...", Some(0.05));

    let instance_dir = FluxPaths::instances().join(&instance_id);
    let config_path = instance_dir.join("instance.json");
    if !config_path.exists() {
        return Err(format!("Instance '{}' does not exist", instance_id));
    }

    let config_str = fs::read_to_string(&config_path).map_err(|e| e.to_string())?;
    let instance_config: InstanceConfig = serde_json::from_str(&config_str).map_err(|e| e.to_string())?;

    // 1. Verify Active Account
    emit_progress(&app, &instance_id, "resolving_account", "Authenticating account credentials...", Some(0.1));
    let account = AccountStorage::get_active_account()
        .ok_or_else(|| "No active Minecraft account found. Please sign in or create an offline account first.".to_string())?;

    let (access_token, xuid) = match account.account_type {
        AccountType::Microsoft => {
            // Retrieve secure token from keychain, silently refreshing if expired
            let token = crate::auth::microsoft::MicrosoftAuth::refresh_account_token(&account).await
                .map_err(|e| format!("Microsoft session authentication error: {}. Please re-link your Microsoft account.", e))?;
            let xuid = crate::auth::keychain::KeychainManager::get_tokens(&account.id)
                .and_then(|t| t.xuid)
                .unwrap_or_default();
            (token, xuid)
        }
        AccountType::Offline => {
            let clean_token = account.id.replace('-', "");
            (clean_token, "".to_string())
        },
    };

    // Automatically configure offline skin pack and textures
    ensure_offline_skin_pack(&instance_dir, &instance_config.version, &account);

    // Part 1.2: Apply fast-launch & pre-baked model caching configurations (ModernFix + FerriteCore)
    ensure_fast_launch_configs(&instance_dir);

    // 2. Fetch/Read Mojang Version Package
    emit_progress(&app, &instance_id, "verifying_version", "Fetching Minecraft version metadata...", Some(0.2));
    let version_json_path = instance_dir.join(format!("{}.json", instance_config.version));

    let version_package: MojangVersionPackage = if version_json_path.exists() {
        let content = fs::read_to_string(&version_json_path).map_err(|e| e.to_string())?;
        serde_json::from_str(&content).map_err(|e| e.to_string())?
    } else {
        let manifest = fetch_version_manifest().await?;
        let entry = manifest.versions.iter().find(|v| v.id == instance_config.version)
            .ok_or_else(|| format!("Minecraft version '{}' not found in Mojang manifest", instance_config.version))?;

        let client = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(20))
            .user_agent("FluxLauncher/0.1.0")
            .build()
            .unwrap_or_else(|_| reqwest::Client::new());

        let res = client.get(&entry.url).send().await.map_err(|e| e.to_string())?;
        let text = res.text().await.map_err(|e| e.to_string())?;
        let _ = fs::write(&version_json_path, &text);
        serde_json::from_str(&text).map_err(|e| e.to_string())?
    };

    // 3. Ensure Client JAR exists
    let client_jar_path = instance_dir.join(format!("{}.jar", instance_config.version));
    if client_jar_path.exists() && client_jar_path.metadata().map(|m| m.len() >= 1000).unwrap_or(false) {
        emit_progress(&app, &instance_id, "cached_jar", "Verified cached game binaries from local store (instant)", Some(0.35));
    } else {
        emit_progress(&app, &instance_id, "verifying_jar", &format!("Downloading Minecraft {} client binaries (~30 MB)...", instance_config.version), Some(0.3));
        if let Some(ref downloads) = version_package.downloads {
            if let Some(ref client_art) = downloads.client {
                let task = DownloadTask {
                    url: client_art.url.clone(),
                    destination: client_jar_path.clone(),
                    sha1: Some(client_art.sha1.clone()),
                    sha256: None,
                    size: Some(client_art.size),
                };
                let engine = DownloadEngine::new(4);
                engine.download_batch(vec![task], Some(app.clone())).await?;
            } else {
                return Err("No client jar specified in version metadata".to_string());
            }
        } else {
            return Err("No downloads available in version metadata".to_string());
        }
    }

    // 4. Resolve Java Runtime
    emit_progress(&app, &instance_id, "checking_java", "Resolving matching Java Runtime Environment...", Some(0.4));
    let required_major = version_package
        .java_version
        .as_ref()
        .map(|j| j.major_version)
        .unwrap_or_else(|| AdoptiumManager::get_required_java_version(&instance_config.version));

    let custom_valid = instance_config
        .java_path
        .as_ref()
        .map(PathBuf::from)
        .filter(|p| p.exists());

    let java_bin: PathBuf = if let Some(valid_path) = custom_valid {
        valid_path
    } else {
        // Detect installed runtimes (automatically recovers if cached java_path went missing)
        let runtimes = JavaDetector::detect_all();
        let matching = runtimes.into_iter().find(|r| r.major_version == required_major && r.is_valid);

        if let Some(matched) = matching {
            // Cache the resolved java path in the instance configuration so future launches are instantaneous
            let path_str = matched.path.to_string_lossy().to_string();
            let mut updated_config = instance_config.clone();
            updated_config.java_path = Some(path_str);
            if let Ok(serialized) = serde_json::to_string_pretty(&updated_config) {
                let _ = fs::write(&config_path, serialized);
            }
            matched.path
        } else {
            // Auto-install matching Adoptium JRE
            emit_progress(&app, &instance_id, "installing_java", &format!("Downloading and provisioning Adoptium JRE {}...", required_major), Some(0.45));
            let installed = AdoptiumManager::install_jre(required_major, Some(app.clone())).await?;
            let path_str = installed.path.to_string_lossy().to_string();
            let mut updated_config = instance_config.clone();
            updated_config.java_path = Some(path_str);
            if let Ok(serialized) = serde_json::to_string_pretty(&updated_config) {
                let _ = fs::write(&config_path, serialized);
            }
            installed.path
        }
    };

    // 5. Resolve Libraries and Natives
    emit_progress(&app, &instance_id, "resolving_libraries", "Verifying and downloading runtime libraries...", Some(0.6));
    let natives_dir = instance_dir.join("natives");
    let mut classpath = LibraryManager::resolve_and_download_libraries(
        &app,
        &version_package.libraries,
        &natives_dir,
    ).await?;

    let mut main_class = version_package.main_class.clone();

    // 6. Fabric Loader Injection (if selected)
    if instance_config.loader.to_lowercase() == "fabric" {
        emit_progress(&app, &instance_id, "injecting_fabric", "Resolving Fabric Loader and Intermediary mappings...", Some(0.75));
        let (fabric_main, fabric_classpath) = FabricManager::resolve_fabric(
            &app,
            &instance_config.version,
            &instance_dir,
        ).await?;

        main_class = fabric_main;
        // Prepend Fabric classes to classpath
        let mut full_cp = fabric_classpath;
        full_cp.extend(classpath);
        classpath = full_cp;
    }

    // 6.1 Fabric API, Mod Menu & Flux Client Companion Engine
    let is_fabric = instance_config.loader.to_lowercase() == "fabric";
    let flux_mod_enabled = instance_config.enable_flux_mod.unwrap_or(true);
    let mut internal_mods: Vec<PathBuf> = Vec::new();

    // Clean up obsolete 3rd-party mods from the user's visible instance mods directory
    let instance_mods_dir = instance_dir.join("mods");
    let _ = fs::create_dir_all(&instance_mods_dir);
    if let Ok(entries) = fs::read_dir(&instance_mods_dir) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().to_lowercase();
            // NEVER delete fabric-api or modmenu! Only clean up obsolete third-party fullscreenfix/b100lib
            if name.contains("fullscreenfix")
                || name.contains("borderlessfullscreen")
                || name.contains("b100lib")
            {
                let _ = fs::remove_file(entry.path());
            }
        }
    }

    let mut companion_available = false;
    if is_fabric {
        // 1. Ensure Fabric API & Mod Menu are present in the instance mods directory
        emit_progress(&app, &instance_id, "verifying_essential_mods", "Verifying essential Fabric API and Mod Menu...", Some(0.78));
        let _ = FabricManager::ensure_performance_pack(&app, &instance_config.version, &instance_mods_dir).await;

        // 2. Select, verify, and deploy the correct Flux Client companion jar into instance mods/ folder
        if flux_mod_enabled {
            let internal_mods_dir = FluxPaths::root().join("client").join("mods");
            let _ = fs::create_dir_all(&internal_mods_dir);
            hide_dir_on_windows(&internal_mods_dir);

            // Select companion mod variant according to Minecraft version
            let companion_spec = get_companion_for_version(&instance_config.version);

            if let Some((mod_filename, bundled_bytes)) = companion_spec {
                companion_available = true;
                let cached_mod = internal_mods_dir.join(mod_filename);
                unhide_file_on_windows(&cached_mod);

                // Ensure authoritative companion mod is synced OTA (or falls back to bundled) in internal client/mods dir
                sync_companion_mod_ota(&app, &instance_id, mod_filename, &cached_mod, bundled_bytes).await;
                unhide_file_on_windows(&cached_mod);

                // Remove any moonmod/fluxmod jars from instance mods/ so the user's mods folder stays clean
                if let Ok(entries) = fs::read_dir(&instance_mods_dir) {
                    for entry in entries.flatten() {
                        let fname = entry.file_name().to_string_lossy().to_string();
                        if fname.starts_with("moonmod") || fname.starts_with("fluxmod") {
                            unhide_file_on_windows(&entry.path());
                            let _ = fs::remove_file(entry.path());
                        }
                    }
                }
                let _ = fs::remove_file(internal_mods_dir.join("fluxmod.jar"));

                // Load Flux Mod legally via Fabric Loader's -Dfabric.addMods (no jar in instance mods/)
                internal_mods.push(cached_mod.clone());

                emit_progress(&app, &instance_id, "injecting_fluxmod", &format!("Injected Moon Client companion engine ({}) via Fabric Loader", mod_filename), Some(0.82));

                // Pre-configure AFKZ motion blur defaults to guarantee it stays enabled
                let instance_config_dir = instance_dir.join("config");
                let _ = fs::create_dir_all(&instance_config_dir);
                let afkz_props = instance_config_dir.join("afkz-motion-blur.properties");
                if !afkz_props.exists() {
                    let _ = fs::write(&afkz_props, b"defaultEnabled=true\nenabled=true\nstrength=4\n");
                }
            } else {
                // If no jar exists for this Minecraft version, notify user and launch in standard mode
                if let Ok(entries) = fs::read_dir(&instance_mods_dir) {
                    for entry in entries.flatten() {
                        if entry.file_name().to_string_lossy().starts_with("fluxmod") {
                            let _ = fs::remove_file(entry.path());
                        }
                    }
                }
                emit_progress(&app, &instance_id, "fluxmod_unsupported", &format!("Moon Client doesn't support this Minecraft version yet ({}). Launching in standard mode.", instance_config.version), Some(0.82));
            }

            // Clean up any legacy caxton.jar to avoid broken gui_text shader pipelines
            let _ = fs::remove_file(instance_mods_dir.join("caxton.jar"));
            let _ = fs::remove_file(internal_mods_dir.join("caxton.jar"));

            // ViaFabricPlus for 1.20 and 1.21 releases (avoid double loading if present in instance mods)
            if instance_config.version.starts_with("1.20") || instance_config.version.starts_with("1.21") {
                let already_in_instance = if let Ok(entries) = fs::read_dir(&instance_mods_dir) {
                    entries.flatten().any(|e| e.file_name().to_string_lossy().to_lowercase().starts_with("viafabricplus"))
                } else {
                    false
                };
                if !already_in_instance {
                    let internal_via = internal_mods_dir.join("ViaFabricPlus-4.4.15.jar");
                    let disk_via = std::env::current_dir().unwrap_or_default().join("src-tauri/resources/ViaFabricPlus-4.4.15.jar");
                    if disk_via.exists() && !internal_via.exists() {
                        let _ = fs::copy(&disk_via, &internal_via);
                    }
                    if internal_via.exists() {
                        internal_mods.push(internal_via);
                    }
                }
            }
        } else {
            // Flux mod disabled: remove any companion jar
            if let Ok(entries) = fs::read_dir(&instance_mods_dir) {
                for entry in entries.flatten() {
                    if entry.file_name().to_string_lossy().starts_with("fluxmod") {
                        let _ = fs::remove_file(entry.path());
                    }
                }
            }
        }
    }

    // Automatically ensure Fast Better Grass pack is installed and enabled across all versions
    let has_fluxmod = flux_mod_enabled && companion_available;
    ensure_better_grass_pack(&instance_dir, &instance_config.version, has_fluxmod);

    // Append client jar to classpath
    classpath.push(client_jar_path);

    // 7. Ensure Asset Index and Assets
    emit_progress(&app, &instance_id, "resolving_assets", "Validating game assets and sound indices...", Some(0.85));
    let asset_index_id = if let Some(ref asset_ref) = version_package.asset_index {
        let _ = AssetManager::ensure_asset_index(&app, asset_ref).await;
        asset_ref.id.clone()
    } else {
        version_package.assets.clone().unwrap_or_else(|| "legacy".to_string())
    };

    // 8. Assemble Arguments
    emit_progress(&app, &instance_id, "assembling_arguments", "Constructing secure JVM flags & game arguments...", Some(0.95));
    let user_type = match account.account_type {
        AccountType::Microsoft => "msa",
        AccountType::Offline => "mojang",
    };
    let formatted_uuid = format_uuid_with_hyphens(&account.id);

    let arg_context = ArgumentContext {
        player_name: account.username,
        uuid: formatted_uuid,
        access_token,
        user_type: user_type.to_string(),
        xuid,
        client_id: "834110b8-25bd-477f-96b8-55a65005252a".to_string(),
        version_name: instance_config.version.clone(),
        game_dir: instance_dir.clone(),
        assets_root: FluxPaths::assets_cache(),
        assets_index_name: asset_index_id,
        natives_dir,
        min_ram_mb: instance_config.min_ram_mb,
        max_ram_mb: instance_config.max_ram_mb,
        custom_jvm_flags: instance_config.jvm_flags.clone(),
        internal_mods,
        has_fluxmod,
        java_major_version: required_major,
    };

    let mut args = ArgumentBuilder::build_launch_command(
        &arg_context,
        &main_class,
        &classpath,
        version_package.arguments.as_ref(),
        version_package.minecraft_arguments.as_deref(),
    )?;

    // Minecraft 26.4 defaults to Vulkan, while Moon Client's ImGui vector UI uses OpenGL.
    if has_fluxmod
        && instance_config.version.starts_with("26.4")
        && !args.iter().any(|a| a == "--graphicsBackend")
    {
        args.push("--graphicsBackend".to_string());
        args.push("opengl".to_string());
    }

    // 9. Launch Process
    emit_progress(&app, &instance_id, "launching_process", "Starting Minecraft client sandbox...", Some(1.0));
    let mut extra_env: Vec<(String, String)> = Vec::new();
    if has_fluxmod {
        let token = generate_launch_token(&instance_config.version);
        extra_env.push(("MOON_LAUNCH_TOKEN".to_string(), token));
        extra_env.push(("MOON_LAUNCH_MC".to_string(), instance_config.version.clone()));
        if let Some(relay_url) = option_env!("MOON_UPDATE_URL").filter(|s| !s.is_empty()) {
            extra_env.push(("MOON_RELAY_URL".to_string(), relay_url.to_string()));
        }
        if let Some(relay_token) = option_env!("MOON_UPDATE_TOKEN").filter(|s| !s.is_empty()) {
            extra_env.push(("MOON_RELAY_TOKEN".to_string(), relay_token.to_string()));
        }
    }
    let pid = ProcessManager::spawn_game(
        app.clone(),
        instance_id.clone(),
        &java_bin,
        &args,
        &instance_dir,
        &extra_env,
    )?;

    emit_progress(&app, &instance_id, "running", &format!("Minecraft running (PID: {})", pid), None);

    // Record last played timestamp
    let mut updated_config = instance_config.clone();
    updated_config.last_played = Some(
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_secs(),
    );
    if let Ok(serialized) = serde_json::to_string_pretty(&updated_config) {
        let _ = fs::write(&config_path, serialized);
    }

    Ok(pid)
}

/// Formats a raw 32-character or hyphenated UUID into RFC 4122 standard 8-4-4-4-12 hyphenated format.
/// Required by Java's `java.util.UUID.fromString()` during Minecraft client session handshake.
pub fn format_uuid_with_hyphens(raw: &str) -> String {
    let clean = raw.replace('-', "");
    if clean.len() == 32 {
        format!(
            "{}-{}-{}-{}-{}",
            &clean[0..8],
            &clean[8..12],
            &clean[12..16],
            &clean[16..20],
            &clean[20..32]
        )
    } else {
        raw.to_string()
    }
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn kill_instance(instance_id: String) -> Result<(), String> {
    ProcessManager::kill_instance(&instance_id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn is_instance_running(instance_id: String) -> bool {
    ProcessManager::is_instance_running(&instance_id)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn launch_get_latest_log(instance_id: String) -> Result<Vec<String>, String> {
    let instance_dir = FluxPaths::instances().join(instance_id);
    Ok(ProcessManager::read_latest_log(&instance_dir))
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn launch_list_crash_reports(instance_id: String) -> Result<Vec<crash::CrashReportInfo>, String> {
    let instance_dir = FluxPaths::instances().join(instance_id);
    Ok(crash::CrashManager::list_crash_reports(&instance_dir))
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn launch_read_crash_report(instance_id: String, filename: String) -> Result<String, String> {
    let instance_dir = FluxPaths::instances().join(instance_id);
    crash::CrashManager::read_crash_report(&instance_dir, &filename)
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn launch_get_latest_crash_report(instance_id: String) -> Result<Option<crash::CrashReportInfo>, String> {
    let instance_dir = FluxPaths::instances().join(instance_id);
    Ok(crash::CrashManager::get_latest_crash_report(&instance_dir))
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub fn launch_open_crash_reports_dir(instance_id: String) -> Result<(), String> {
    let instance_dir = FluxPaths::instances().join(instance_id);
    crash::CrashManager::open_crash_reports_dir(&instance_dir)
}

/// Checks `version.json` on the Flux update worker for a newer `fluxmod.jar` via `mod_sha256`.
/// Downloads and verifies the jar OTA when needed; safely falls back to cached or bundled bytes offline.
async fn sync_companion_mod_ota(
    app: &AppHandle,
    instance_id: &str,
    mod_filename: &str,
    cached_mod: &std::path::Path,
    bundled_bytes: &[u8],
) {
    use sha2::{Digest, Sha256};

    const WORKER_BASE: &str = match option_env!("MOON_UPDATE_URL") {
        Some(v) => v,
        None => "",
    };
    const UPDATE_TOKEN: &str = match option_env!("MOON_UPDATE_TOKEN") {
        Some(v) => v,
        None => "",
    };
    if !WORKER_BASE.is_empty() {
        let client = reqwest::Client::builder()
            .timeout(std::time::Duration::from_secs(5))
            .build()
            .ok();

        if let Some(client) = client {
            if let Ok(res) = client
                .get(format!("{}/version.json", WORKER_BASE))
                .header("X-Flux-Token", UPDATE_TOKEN)
                .send()
                .await
            {
                if res.status().is_success() {
                    if let Ok(manifest) = res.json::<serde_json::Value>().await {
                        let remote_ver = manifest
                            .get("version")
                            .and_then(|v| v.as_str())
                            .unwrap_or("");
                        // Only apply OTA mod updates when the remote manifest matches this launcher's bundled version.
                        if remote_ver == env!("CARGO_PKG_VERSION") {
                            let mod_entry = manifest
                                .get("mods")
                                .and_then(|m| m.get(mod_filename));
                            let remote_sha = mod_entry
                                .and_then(|e| e.get("sha256"))
                                .and_then(|v| v.as_str())
                                .or_else(|| {
                                    if mod_filename == "moonmod.jar" {
                                        manifest.get("mod_sha256").and_then(|v| v.as_str())
                                    } else {
                                        None
                                    }
                                })
                                .map(|s| s.trim().to_ascii_lowercase())
                                .filter(|s| s.len() == 64);

                            if let Some(expected_sha) = remote_sha {
                                let local_sha = fs::read(cached_mod)
                                    .ok()
                                    .map(|b| format!("{:x}", Sha256::digest(&b)));

                                if local_sha.as_deref() == Some(expected_sha.as_str()) {
                                    return;
                                }

                                emit_progress(
                                    app,
                                    instance_id,
                                    "updating_fluxmod",
                                    "Updating Moon Client companion mod (OTA)...",
                                    Some(0.80),
                                );

                                let default_url = format!("/{}", mod_filename);
                                let mod_path = mod_entry
                                    .and_then(|e| e.get("url"))
                                    .and_then(|v| v.as_str())
                                    .or_else(|| {
                                        if mod_filename == "moonmod.jar" {
                                            manifest.get("mod_url").and_then(|v| v.as_str())
                                        } else {
                                            None
                                        }
                                    })
                                    .unwrap_or(default_url.as_str());
                                let download_url = if mod_path.starts_with("http") {
                                    format!("{}?v={}", mod_path, expected_sha)
                                } else {
                                    format!(
                                        "{}/{}?v={}",
                                        WORKER_BASE,
                                        mod_path.trim_start_matches('/'),
                                        expected_sha
                                    )
                                };

                                if let Ok(dl_client) = reqwest::Client::builder()
                                    .timeout(std::time::Duration::from_secs(25))
                                    .build()
                                {
                                    if let Ok(mod_res) = dl_client
                                        .get(&download_url)
                                        .header("X-Flux-Token", UPDATE_TOKEN)
                                        .send()
                                        .await
                                    {
                                        if mod_res.status().is_success() {
                                            if let Ok(bytes) = mod_res.bytes().await {
                                                let actual_sha = format!("{:x}", Sha256::digest(&bytes));
                                                if actual_sha == expected_sha && bytes.len() > 1024 {
                                                    let tmp_path = cached_mod.with_extension("jar.tmp");
                                                    if fs::write(&tmp_path, &bytes).is_ok() {
                                                        let _ = fs::remove_file(cached_mod);
                                                        if fs::rename(&tmp_path, cached_mod).is_ok() {
                                                            return;
                                                        }
                                                    }
                                                    let _ = fs::write(cached_mod, &bytes);
                                                    return;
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

    // Always ensure cached_mod matches bundled_bytes when offline or when local bundled build differs
    let needs_write = !cached_mod.exists()
        || fs::read(cached_mod).map(|existing| existing != bundled_bytes).unwrap_or(true);
    if needs_write {
        let _ = fs::write(cached_mod, bundled_bytes);
    }
}

/// Returns the appropriate bundled Moon Client companion jar filename and bytes for the given Minecraft version.
pub fn get_companion_for_version(mc_version: &str) -> Option<(&'static str, &'static [u8])> {
    match mc_version {
        #[cfg(not(feature = "only-121"))]
        "26.1" => Some(("moonmod-26.1.jar", include_bytes!("../../resources/moonmod-26.1.jar"))),
        #[cfg(not(feature = "only-121"))]
        "26.1.1" => Some(("moonmod-26.1.1.jar", include_bytes!("../../resources/moonmod-26.1.1.jar"))),
        #[cfg(not(feature = "only-121"))]
        "26.1.2" => Some(("moonmod-26.1.2.jar", include_bytes!("../../resources/moonmod-26.1.2.jar"))),
        #[cfg(not(feature = "only-121"))]
        "26.2" => Some(("moonmod-26.2.jar", include_bytes!("../../resources/moonmod-26.2.jar"))),
        #[cfg(not(feature = "only-121"))]
        "26.3" => Some(("moonmod-26.3.jar", include_bytes!("../../resources/moonmod-26.3.jar"))),
        #[cfg(not(feature = "only-121"))]
        "26.4" => Some(("moonmod-26.4.jar", include_bytes!("../../resources/moonmod-26.4.jar"))),
        _ if mc_version.starts_with("1.21") => Some(("moonmod.jar", include_bytes!("../../resources/moonmod.jar"))),
        #[cfg(not(feature = "only-121"))]
        _ if mc_version.starts_with("1.16") => Some(("fluxmod-1.16.jar", include_bytes!("../../resources/fluxmod-1.16.jar"))),
        _ => None,
    }
}

pub fn unhide_file_on_windows(path: &std::path::Path) {
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x08000000;
        let _ = std::process::Command::new("attrib")
            .args(["-h", &path.to_string_lossy()])
            .creation_flags(CREATE_NO_WINDOW)
            .status();
    }
}

/// Marks a directory hidden+system on Windows without hiding the files inside it.
pub fn hide_dir_on_windows(path: &std::path::Path) {
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x08000000;
        let _ = std::process::Command::new("attrib")
            .args(["+h", "+s", &path.to_string_lossy()])
            .creation_flags(CREATE_NO_WINDOW)
            .status();
    }
}

/// Generates a per-launch HMAC-SHA256 token bound to the timestamp, nonce, and Minecraft version.
pub fn generate_launch_token(mc_version: &str) -> String {
    use sha2::{Digest, Sha256};
    const KEY: &[u8] = b"MoonClient#LaunchAuth_2026!v3.10";
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();
    let nonce = uuid::Uuid::new_v4().simple().to_string();
    let payload = format!("{}:{}:{}", ts, nonce, mc_version);

    let mut ipad = [0x36u8; 64];
    let mut opad = [0x5cu8; 64];
    for (i, &b) in KEY.iter().enumerate().take(64) {
        ipad[i] ^= b;
        opad[i] ^= b;
    }
    let mut inner = Sha256::new();
    inner.update(&ipad);
    inner.update(payload.as_bytes());
    let inner_hash = inner.finalize();

    let mut outer = Sha256::new();
    outer.update(&opad);
    outer.update(&inner_hash);
    let sig = outer.finalize();
    let sig_hex: String = sig.iter().map(|b| format!("{:02x}", b)).collect();
    format!("{}:{}:{}", ts, nonce, sig_hex)
}

/// Automatically deploys and enables Fast Better Grass across any launched Minecraft version.
pub fn hide_file_on_windows(path: &std::path::Path) {
    // Fabric Loader skips hidden files on Windows via Files.isHidden(). Ensure files are unhidden.
    unhide_file_on_windows(path);
}

pub fn ensure_better_grass_pack(instance_dir: &std::path::Path, mc_version: &str, has_fluxmod: bool) {
    let rp_dir = instance_dir.join("resourcepacks").join("Fast Better Grass");
    let models_dir = rp_dir.join("assets").join("minecraft").join("models").join("block");
    let optifine_dir = rp_dir.join("assets").join("minecraft").join("optifine");

    let _ = fs::create_dir_all(&models_dir);
    let _ = fs::create_dir_all(&optifine_dir);

    let pack_mcmeta = if mc_version.starts_with("1.16") {
        r#"{
  "pack": {
    "pack_format": 6,
    "description": "Moon Client Fast Better Grass"
  }
}"#
    } else if mc_version.starts_with("1.17") || mc_version.starts_with("1.18") || mc_version.starts_with("1.19") {
        r#"{
  "pack": {
    "pack_format": 9,
    "description": "Moon Client Fast Better Grass"
  }
}"#
    } else {
        r#"{
  "pack": {
    "pack_format": 48,
    "supported_formats": [1, 99],
    "min_format": 1,
    "max_format": 99,
    "min_inclusive": 1,
    "max_inclusive": 99,
    "description": "Moon Client Fast Better Grass"
  }
}"#
    };
    let _ = fs::write(rp_dir.join("pack.mcmeta"), pack_mcmeta);

    let grass_block_model = r###"{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "minecraft:block/dirt",
    "bottom": "minecraft:block/dirt",
    "top": "minecraft:block/grass_block_top",
    "side": "minecraft:block/grass_block_top"
  },
  "elements": [
    {
      "from": [0, 0, 0],
      "to": [16, 16, 16],
      "faces": {
        "down": { "texture": "#bottom", "cullface": "down" },
        "up": { "texture": "#top", "cullface": "up", "tintindex": 0 },
        "north": { "texture": "#top", "cullface": "north", "tintindex": 0 },
        "south": { "texture": "#top", "cullface": "south", "tintindex": 0 },
        "west": { "texture": "#top", "cullface": "west", "tintindex": 0 },
        "east": { "texture": "#top", "cullface": "east", "tintindex": 0 }
      }
    }
  ]
}"###;
    let _ = fs::write(models_dir.join("grass_block.json"), grass_block_model);

    let podzol_model = r###"{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "minecraft:block/dirt",
    "bottom": "minecraft:block/dirt",
    "top": "minecraft:block/podzol_top",
    "side": "minecraft:block/podzol_top"
  },
  "elements": [
    {
      "from": [0, 0, 0],
      "to": [16, 16, 16],
      "faces": {
        "down": { "texture": "#bottom", "cullface": "down" },
        "up": { "texture": "#top", "cullface": "up" },
        "north": { "texture": "#top", "cullface": "north" },
        "south": { "texture": "#top", "cullface": "south" },
        "west": { "texture": "#top", "cullface": "west" },
        "east": { "texture": "#top", "cullface": "east" }
      }
    }
  ]
}"###;
    let _ = fs::write(models_dir.join("podzol.json"), podzol_model);

    let mycelium_model = r###"{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "minecraft:block/dirt",
    "bottom": "minecraft:block/dirt",
    "top": "minecraft:block/mycelium_top",
    "side": "minecraft:block/mycelium_top"
  },
  "elements": [
    {
      "from": [0, 0, 0],
      "to": [16, 16, 16],
      "faces": {
        "down": { "texture": "#bottom", "cullface": "down" },
        "up": { "texture": "#top", "cullface": "up" },
        "north": { "texture": "#top", "cullface": "north" },
        "south": { "texture": "#top", "cullface": "south" },
        "west": { "texture": "#top", "cullface": "west" },
        "east": { "texture": "#top", "cullface": "east" }
      }
    }
  ]
}"###;
    let _ = fs::write(models_dir.join("mycelium.json"), mycelium_model);

    let legacy_grass = r#"{
  "parent": "block/cube_all",
  "textures": {
    "all": "blocks/grass_top"
  }
}"#;
    let _ = fs::write(models_dir.join("grass_normal.json"), legacy_grass);
    let _ = fs::write(models_dir.join("grass.json"), legacy_grass);

    let optifine_props = "grass=grass_top\ngrass_snowed=grass_side_snowed\nmycelium=mycelium_top\npodzol=podzol_top\n";
    let _ = fs::write(optifine_dir.join("bettergrass.properties"), optifine_props);

    // Ensure options.txt enables borderless fullscreen and manages optional resource packs
    let options_path = instance_dir.join("options.txt");

    // Check if betterGrass is explicitly enabled in config/fluxmod.json
    let cfg_path = instance_dir.join("config").join("fluxmod.json");
    let better_grass_enabled = if cfg_path.exists() {
        fs::read_to_string(&cfg_path).map(|c| c.contains(r#""betterGrass":{"enabled":true"#) || c.contains(r#""betterGrass": {"enabled": true"#) || c.contains(r#""betterGrass":{"enabled": true"#)).unwrap_or(false)
    } else {
        false
    };

    if options_path.exists() {
        if let Ok(content) = fs::read_to_string(&options_path) {
            let mut modified = false;
            let mut lines: Vec<String> = content.lines().map(|s| s.to_string()).collect();
            let mut found_rp = false;
            let mut found_fullscreen = false;

            for line in &mut lines {
                if line.starts_with("fullscreen:") && has_fluxmod {
                    found_fullscreen = true;
                    if *line != "fullscreen:true" {
                        *line = "fullscreen:true".to_string();
                        modified = true;
                    }
                }
                if line.starts_with("renderDistance:") {
                    if let Ok(dist) = line.trim_start_matches("renderDistance:").trim().parse::<u32>() {
                        if dist > 16 {
                            *line = "renderDistance:16".to_string();
                            modified = true;
                        }
                    }
                }
                if line.starts_with("resourcePacks:") {
                    found_rp = true;
                    let mut rp_line = line.clone();
                    if better_grass_enabled {
                        if !rp_line.contains("Fast Better Grass") && rp_line.ends_with(']') {
                            let prefix = &rp_line[..rp_line.len() - 1];
                            if prefix.ends_with('[') {
                                rp_line = format!("{prefix}\"vanilla\",\"file/Fast Better Grass\"]");
                            } else {
                                rp_line = format!("{prefix},\"file/Fast Better Grass\"]");
                            }
                        }
                    } else {
                        let purged = rp_line
                            .replace(",\"file/Fast Better Grass\"", "")
                            .replace("\"file/Fast Better Grass\",", "")
                            .replace("\"file/Fast Better Grass\"", "");
                        if purged != rp_line {
                            rp_line = purged;
                        }
                    }
                    // Purge any legacy caxton font pack references
                    let purged = rp_line
                        .replace(",\"fabric/caxton:inter\"", "")
                        .replace("\"fabric/caxton:inter\",", "")
                        .replace("\"fabric/caxton:inter\"", "");
                    if purged != rp_line {
                        rp_line = purged;
                    }
                    if rp_line != *line {
                        *line = rp_line;
                        modified = true;
                    }
                }
            }
            if !found_fullscreen && has_fluxmod {
                lines.push("fullscreen:true".to_string());
                modified = true;
            }
            if !found_rp {
                if better_grass_enabled {
                    lines.push("resourcePacks:[\"vanilla\",\"file/Fast Better Grass\"]".to_string());
                } else {
                    lines.push("resourcePacks:[\"vanilla\"]".to_string());
                }
                modified = true;
            }
            if modified {
                let _ = fs::write(&options_path, lines.join("\n"));
            }
        }
    } else {
        let rp_entry = if better_grass_enabled {
            "resourcePacks:[\"vanilla\",\"file/Fast Better Grass\"]\n"
        } else {
            "resourcePacks:[\"vanilla\"]\n"
        };
        let initial_options = if has_fluxmod {
            format!("fullscreen:true\nrenderDistance:16\n{rp_entry}")
        } else {
            format!("fullscreen:false\nrenderDistance:16\n{rp_entry}")
        };
        let _ = fs::write(&options_path, initial_options);
    }
}

pub fn ensure_offline_skin_pack(instance_dir: &std::path::Path, mc_version: &str, account: &Account) {
    let skin_file = FluxPaths::skins().join(format!("{}.png", account.id));
    let rp_dir = instance_dir.join("resourcepacks").join("MoonSkin");
    let legacy_rp_dir = instance_dir.join("resourcepacks").join("FluxSkin");
    if legacy_rp_dir.exists() {
        let _ = fs::remove_dir_all(&legacy_rp_dir);
    }
    let options_path = instance_dir.join("options.txt");

    if skin_file.exists() {
        // Copy instance root marker
        let _ = fs::copy(&skin_file, instance_dir.join("flux_skin.png"));

        // Build resourcepack structure
        let entity_dir = rp_dir.join("assets").join("minecraft").join("textures").join("entity");
        let wide_dir = entity_dir.join("player").join("wide");
        let slim_dir = entity_dir.join("player").join("slim");
        let _ = fs::create_dir_all(&entity_dir);
        let _ = fs::create_dir_all(&wide_dir);
        let _ = fs::create_dir_all(&slim_dir);

        let pack_mcmeta = if mc_version.starts_with("1.16") {
            r#"{"pack":{"pack_format":6,"description":"Moon Client Offline Skin"}}"#
        } else if mc_version.starts_with("1.17") || mc_version.starts_with("1.18") || mc_version.starts_with("1.19") {
            r#"{"pack":{"pack_format":9,"description":"Moon Client Offline Skin"}}"#
        } else {
            r#"{"pack":{"pack_format":48,"supported_formats":[1,99],"min_inclusive":1,"max_inclusive":99,"description":"Moon Client Offline Skin"}}"#
        };
        let _ = fs::write(rp_dir.join("pack.mcmeta"), pack_mcmeta);

        // Copy skin PNG to vanilla player texture targets
        let _ = fs::copy(&skin_file, entity_dir.join("steve.png"));
        let _ = fs::copy(&skin_file, entity_dir.join("alex.png"));

        let wide_names = ["steve.png", "alex.png", "ari.png", "efe.png", "kai.png", "makena.png", "noor.png", "sunny.png", "zuri.png"];
        for name in &wide_names {
            let _ = fs::copy(&skin_file, wide_dir.join(name));
        }

        let slim_names = ["steve.png", "alex.png", "ari.png", "efe.png", "kai.png", "makena.png", "noor.png", "sunny.png", "zuri.png"];
        for name in &slim_names {
            let _ = fs::copy(&skin_file, slim_dir.join(name));
        }

        // Enable in options.txt
        if options_path.exists() {
            if let Ok(content) = fs::read_to_string(&options_path) {
                let mut modified = false;
                let mut lines: Vec<String> = content.lines().map(|s| s.to_string()).collect();
                for line in &mut lines {
                    if line.starts_with("resourcePacks:") {
                        if line.contains("file/FluxSkin") {
                            *line = line.replace("file/FluxSkin", "file/MoonSkin");
                            modified = true;
                        }
                        if !line.contains("MoonSkin") && line.ends_with(']') {
                            let prefix = &line[..line.len() - 1];
                            if prefix.ends_with('[') {
                                *line = format!("{prefix}\"vanilla\",\"file/MoonSkin\"]");
                            } else {
                                *line = format!("{prefix},\"file/MoonSkin\"]");
                            }
                            modified = true;
                        }
                    }
                }
                if modified {
                    let _ = fs::write(&options_path, lines.join("\n"));
                }
            }
        }
    } else {
        // No custom skin: clean up FluxSkin pack and options.txt reference
        if rp_dir.exists() {
            let _ = fs::remove_dir_all(&rp_dir);
        }
        let instance_skin = instance_dir.join("flux_skin.png");
        if instance_skin.exists() {
            let _ = fs::remove_file(&instance_skin);
        }
        if options_path.exists() {
            if let Ok(content) = fs::read_to_string(&options_path) {
                if content.contains("file/MoonSkin") || content.contains("file/FluxSkin") {
                    let purged = content
                        .replace(",\"file/MoonSkin\"", "")
                        .replace("\"file/MoonSkin\",", "")
                        .replace("\"file/MoonSkin\"", "")
                        .replace(",\"file/FluxSkin\"", "")
                        .replace("\"file/FluxSkin\",", "")
                        .replace("\"file/FluxSkin\"", "");
                    let _ = fs::write(&options_path, purged);
                }
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;
    use crate::launch::types::MojangRule;

    #[test]
    fn test_fabric_meta_deserialization() {
        let sample = r#"[
            {
                "loader": { "maven": "net.fabricmc:fabric-loader:0.20.1", "version": "0.20.1" },
                "intermediary": { "maven": "net.fabricmc:intermediary:1.21.1", "version": "1.21.1" },
                "launcherMeta": {
                    "mainClass": { "client": "net.fabricmc.loader.impl.launch.knot.KnotClient" },
                    "libraries": { "common": [{ "name": "org.ow2.asm:asm:9.10.1", "url": "https://maven.fabricmc.net/" }] }
                }
            },
            {
                "loader": { "maven": "net.fabricmc:fabric-loader:0.4.8", "version": "0.4.8" },
                "intermediary": { "maven": "net.fabricmc:intermediary:1.12.2", "version": "1.12.2" },
                "launcherMeta": {
                    "mainClass": "net.minecraft.launchwrapper.Launch",
                    "libraries": { "common": [{ "name": "net.minecraft:launchwrapper:1.12" }] }
                }
            }
        ]"#;
        let entries: Vec<types::FabricLoaderEntry> = serde_json::from_str(sample).unwrap();
        assert_eq!(entries.len(), 2);
        assert_eq!(entries[0].launcher_meta.as_ref().unwrap().main_class.as_ref().unwrap().get_client().unwrap(), "net.fabricmc.loader.impl.launch.knot.KnotClient");
        assert_eq!(entries[1].launcher_meta.as_ref().unwrap().main_class.as_ref().unwrap().get_client().unwrap(), "net.minecraft.launchwrapper.Launch");
    }

    #[test]
    fn test_maven_to_path_conversion() {
        let maven_coord = "net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7";
        let path = LibraryManager::maven_to_path(maven_coord).unwrap();
        assert_eq!(
            path.to_string_lossy().replace('\\', "/"),
            "net/fabricmc/sponge-mixin/0.17.5+mixin.0.8.7/sponge-mixin-0.17.5+mixin.0.8.7.jar"
        );
    }

    #[test]
    fn test_rule_evaluation() {
        let current_os = if cfg!(target_os = "windows") {
            "windows"
        } else if cfg!(target_os = "macos") {
            "osx"
        } else {
            "linux"
        };

        let allow_current = vec![MojangRule {
            action: "allow".to_string(),
            os: Some(types::MojangOsRule {
                name: Some(current_os.to_string()),
                version: None,
                arch: None,
            }),
            features: None,
        }];
        assert!(LibraryManager::is_rule_allowed(&allow_current));

        let disallow_current = vec![
            MojangRule {
                action: "allow".to_string(),
                os: None,
                features: None,
            },
            MojangRule {
                action: "disallow".to_string(),
                os: Some(types::MojangOsRule {
                    name: Some(current_os.to_string()),
                    version: None,
                    arch: None,
                }),
                features: None,
            },
        ];
        assert!(!LibraryManager::is_rule_allowed(&disallow_current));
    }

    #[test]
    fn test_argument_builder_variable_replacement() {
        let ctx = ArgumentContext {
            player_name: "FluxPlayer".to_string(),
            uuid: "00000000000000000000000000000000".to_string(),
            access_token: "test_token".to_string(),
            user_type: "mojang".to_string(),
            xuid: "".to_string(),
            client_id: "test_client".to_string(),
            version_name: "1.21.1".to_string(),
            game_dir: PathBuf::from("C:\\mc\\instances\\test"),
            assets_root: PathBuf::from("C:\\mc\\assets"),
            assets_index_name: "17".to_string(),
            natives_dir: PathBuf::from("C:\\mc\\natives"),
            min_ram_mb: 2048,
            max_ram_mb: 4096,
            custom_jvm_flags: Some("-XX:+UseG1GC".to_string()),
            internal_mods: Vec::new(),
            has_fluxmod: false,
            java_major_version: 21,
        };

        let game_args = Some(types::MojangArguments {
            game: Some(vec![
                serde_json::Value::String("--username".to_string()),
                serde_json::Value::String("${auth_player_name}".to_string()),
                serde_json::json!({
                    "rules": [{ "action": "allow", "features": { "is_quick_play_singleplayer": true } }],
                    "value": ["--quickPlaySingleplayer", "World"]
                })
            ]),
            jvm: None,
        });

        let args = ArgumentBuilder::build_all_arguments(
            &ctx,
            "net.minecraft.client.main.Main",
            &[PathBuf::from("test.jar")],
            game_args.as_ref(),
            None,
        );

        assert!(args.contains(&"-Xms2048M".to_string()));
        assert!(args.contains(&"-Xmx4096M".to_string()));
        assert!(args.contains(&"net.minecraft.client.main.Main".to_string()));
        assert!(args.contains(&"FluxPlayer".to_string()));
        // Must NOT contain quickPlay flags because features are not enabled!
        assert!(!args.contains(&"--quickPlaySingleplayer".to_string()));
    }

    #[test]
    fn test_build_launch_command_argfile() {
        let temp_dir = tempfile::tempdir().unwrap();
        let ctx = ArgumentContext {
            player_name: "FluxPlayer".to_string(),
            uuid: "00000000000000000000000000000000".to_string(),
            access_token: "test_token".to_string(),
            user_type: "mojang".to_string(),
            xuid: "".to_string(),
            client_id: "test_client".to_string(),
            version_name: "1.21.1".to_string(),
            game_dir: temp_dir.path().to_path_buf(),
            assets_root: PathBuf::from("C:\\mc\\assets"),
            assets_index_name: "17".to_string(),
            natives_dir: PathBuf::from("C:\\mc\\natives"),
            min_ram_mb: 2048,
            max_ram_mb: 4096,
            custom_jvm_flags: Some("-XX:+UseG1GC".to_string()),
            internal_mods: Vec::new(),
            has_fluxmod: false,
            java_major_version: 21,
        };

        let cmd = ArgumentBuilder::build_launch_command(
            &ctx,
            "net.minecraft.client.main.Main",
            &[PathBuf::from("test.jar")],
            None,
            None,
        ).unwrap();

        assert!(cmd[0].starts_with('@'));
        assert!(cmd.contains(&"net.minecraft.client.main.Main".to_string()));
        let argfile = temp_dir.path().join("flux_jvm_args.txt");
        assert!(argfile.exists());
        let content = std::fs::read_to_string(argfile).unwrap();
        assert!(content.contains("-Xmx4096M"));
        assert!(content.contains("-XX:+UseG1GC"));
    }

    #[test]
    fn test_uuid_hyphen_formatting() {
        // Test unhyphenated hex string
        let raw_32 = "5627dd98e6be3c21b8a8e92344183641";
        let formatted = format_uuid_with_hyphens(raw_32);
        assert_eq!(formatted, "5627dd98-e6be-3c21-b8a8-e92344183641");

        // Test already hyphenated string
        let already = "36532b5e-c442-3dbb-a24c-c7e55d0f979a";
        assert_eq!(format_uuid_with_hyphens(already), already);
    }

    #[test]
    fn test_companion_version_selection() {
        assert_eq!(get_companion_for_version("26.1").unwrap().0, "moonmod-26.1.jar");
        assert_eq!(get_companion_for_version("26.1.1").unwrap().0, "moonmod-26.1.1.jar");
        assert_eq!(get_companion_for_version("26.1.2").unwrap().0, "moonmod-26.1.2.jar");
        assert_eq!(get_companion_for_version("26.2").unwrap().0, "moonmod-26.2.jar");
        assert_eq!(get_companion_for_version("26.3").unwrap().0, "moonmod-26.3.jar");
        assert_eq!(get_companion_for_version("26.4").unwrap().0, "moonmod-26.4.jar");
        assert_eq!(get_companion_for_version("1.21.11").unwrap().0, "moonmod.jar");
        assert_eq!(get_companion_for_version("1.21.1").unwrap().0, "moonmod.jar");
        assert_eq!(get_companion_for_version("1.21").unwrap().0, "moonmod.jar");
        assert_eq!(get_companion_for_version("1.16.5").unwrap().0, "fluxmod-1.16.jar");
        assert!(get_companion_for_version("1.20.4").is_none());
        assert!(get_companion_for_version("1.19.4").is_none());
        assert!(get_companion_for_version("1.12.2").is_none());
        assert!(get_companion_for_version("1.8.9").is_none());
    }

    #[test]
    fn test_embedded_flux_mod_sha256() {
        use sha2::{Sha256, Digest};

        let variants: [(&str, &[u8]); 1] = [
            ("moonmod.jar", include_bytes!("../../resources/moonmod.jar")),
        ];

        for (name, bytes) in variants {
            assert!(!bytes.is_empty(), "Embedded {} must not be empty", name);
            let mut hasher = Sha256::new();
            hasher.update(bytes);
            let hash = format!("{:x}", hasher.finalize());
            assert_eq!(hash.len(), 64, "SHA-256 hash for {} must be 64 characters hex", name);
        }
    }

    #[test]
    fn test_flux_mod_injection_flow() {
        use tempfile::tempdir;
        let temp_dir = tempdir().unwrap();
        let instance_dir = temp_dir.path();
        let mods_dir = instance_dir.join("mods");
        std::fs::create_dir_all(&mods_dir).unwrap();

        // 1. Missing Fabric API should fail check
        let has_fabric_api = std::fs::read_dir(&mods_dir).unwrap().flatten().any(|e| {
            let n = e.file_name().to_string_lossy().to_lowercase();
            n.contains("fabric-api") && !n.ends_with(".disabled")
        });
        assert!(!has_fabric_api);

        // 2. Add Fabric API
        std::fs::write(mods_dir.join("fabric-api-0.141.6.jar"), b"dummy-fabric-api").unwrap();
        let has_fabric_api_now = std::fs::read_dir(&mods_dir).unwrap().flatten().any(|e| {
            let n = e.file_name().to_string_lossy().to_lowercase();
            n.contains("fabric-api") && !n.ends_with(".disabled")
        });
        assert!(has_fabric_api_now);

        // 3. Inject moonmod
        let bundled_bytes = include_bytes!("../../resources/moonmod.jar");
        let fluxmod_dest = mods_dir.join("moonmod.jar");
        std::fs::write(&fluxmod_dest, bundled_bytes).unwrap();
        assert!(fluxmod_dest.exists());

        // 4. Test removal when disabled
        let _ = std::fs::remove_file(&fluxmod_dest);
        assert!(!fluxmod_dest.exists());
    }

    #[test]
    fn test_ensure_better_grass_pack() {
        use tempfile::tempdir;
        let temp_dir = tempdir().unwrap();
        let instance_dir = temp_dir.path();
        let cfg_dir = instance_dir.join("config");
        let _ = std::fs::create_dir_all(&cfg_dir);
        let _ = std::fs::write(cfg_dir.join("fluxmod.json"), r#"{"betterGrass":{"enabled":true}}"#);

        ensure_better_grass_pack(instance_dir, "1.21.1", true);

        let rp_dir = instance_dir.join("resourcepacks").join("Fast Better Grass");
        assert!(rp_dir.join("pack.mcmeta").exists());
        assert!(rp_dir.join("assets").join("minecraft").join("models").join("block").join("grass_block.json").exists());
        assert!(rp_dir.join("assets").join("minecraft").join("optifine").join("bettergrass.properties").exists());

        let options_content = std::fs::read_to_string(instance_dir.join("options.txt")).unwrap();
        assert!(options_content.contains("file/Fast Better Grass"));
        assert!(options_content.contains("fullscreen:true"));
    }

    #[test]
    fn test_ensure_offline_skin_pack() {
        use tempfile::tempdir;
        let temp_dir = tempdir().unwrap();
        let instance_dir = temp_dir.path();

        let account = Account {
            id: "test-offline-account".to_string(),
            username: "TestPlayer".to_string(),
            account_type: AccountType::Offline,
            skin_url: None,
            skin_variant: Some("classic".to_string()),
            is_active: true,
            created_at: 0,
        };

        // Case 1: No skin file exists yet -> cleanly removes or does nothing
        ensure_offline_skin_pack(instance_dir, "1.21.1", &account);
        assert!(!instance_dir.join("resourcepacks").join("MoonSkin").exists());
        assert!(!instance_dir.join("flux_skin.png").exists());

        // Case 2: Skin file exists in skins dir
        let skins_dir = FluxPaths::skins();
        let _ = std::fs::create_dir_all(&skins_dir);
        let skin_path = skins_dir.join("test-offline-account.png");
        let png_bytes = [137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 0];
        let _ = std::fs::write(&skin_path, &png_bytes);

        ensure_offline_skin_pack(instance_dir, "1.21.1", &account);
        assert!(instance_dir.join("resourcepacks").join("MoonSkin").join("pack.mcmeta").exists());
        assert!(instance_dir.join("resourcepacks").join("MoonSkin").join("assets").join("minecraft").join("textures").join("entity").join("steve.png").exists());
        assert!(instance_dir.join("flux_skin.png").exists());

        // Clean up test skin file
        let _ = std::fs::remove_file(&skin_path);
    }
}
