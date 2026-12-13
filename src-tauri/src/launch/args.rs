use std::collections::HashMap;
use std::path::PathBuf;

use super::libraries::LibraryManager;
use super::types::{MojangArguments, MojangRule};

pub struct ArgumentContext {
    pub player_name: String,
    pub uuid: String,
    pub access_token: String,
    pub user_type: String,
    pub xuid: String,
    pub client_id: String,
    pub version_name: String,
    pub game_dir: PathBuf,
    pub assets_root: PathBuf,
    pub assets_index_name: String,
    pub natives_dir: PathBuf,
    pub min_ram_mb: u32,
    pub max_ram_mb: u32,
    pub custom_jvm_flags: Option<String>,
    pub internal_mods: Vec<PathBuf>,
    pub has_fluxmod: bool,
    pub java_major_version: u32,
}

pub struct ArgumentBuilder;

impl ArgumentBuilder {
    /// Builds full JVM and game command-line arguments.
    pub fn build_all_arguments(
        ctx: &ArgumentContext,
        main_class: &str,
        classpath_entries: &[PathBuf],
        mojang_args: Option<&MojangArguments>,
        legacy_minecraft_args: Option<&str>,
    ) -> Vec<String> {
        let mut final_args: Vec<String> = Vec::new();

        // 1. RAM Allocation Flags (Safely scaled according to 32-bit vs 64-bit limits)
        let is_32bit = !cfg!(target_arch = "x86_64");
        let safe_max = if is_32bit { ctx.max_ram_mb.min(1024) } else { ctx.max_ram_mb };
        let safe_min = if is_32bit { ctx.min_ram_mb.min(512) } else { ctx.min_ram_mb.min(safe_max) };
        final_args.push(format!("-Xms{}M", safe_min));
        final_args.push(format!("-Xmx{}M", safe_max));

        // 1b. Vector API (AVX2/AVX-512 SIMD vectorization for modern chunk meshing engines like Sodium/Iris)
        if ctx.java_major_version >= 21 {
            final_args.push("--add-modules=jdk.incubator.vector".to_string());
        }

        // 2. Balanced Low-Pause JVM & GC Flags (avoids constant concurrent marking / high idle CPU)
        let mut default_perf_flags = vec![
            "-XX:+UseG1GC".to_string(),
            "-XX:MaxGCPauseMillis=35".to_string(),
            "-XX:+UnlockExperimentalVMOptions".to_string(),
            "-XX:G1NewSizePercent=20".to_string(),
            "-XX:G1MaxNewSizePercent=40".to_string(),
            "-XX:G1ReservePercent=15".to_string(),
            "-XX:G1HeapWastePercent=5".to_string(),
            "-XX:G1MixedGCCountTarget=4".to_string(),
            "-XX:InitiatingHeapOccupancyPercent=40".to_string(),
            "-XX:SurvivorRatio=32".to_string(),
            "-XX:MaxTenuringThreshold=1".to_string(),
            "-XX:+ParallelRefProcEnabled".to_string(),
            "-XX:+PerfDisableSharedMem".to_string(),
            "-XX:+DisableExplicitGC".to_string(),
            "-XX:+TieredCompilation".to_string(),
            "-Xverify:none".to_string(),
            "-Dsun.rmi.dgc.server.gcInterval=2147483646".to_string(),
            "-Dsun.misc.URLClassPath.disableJarChecking=true".to_string(),
            "-Dfabric.dnd=false".to_string(),
            "-Djava.awt.headless=false".to_string(),
        ];

        // Safely scale G1HeapRegionSize according to max allocated RAM
        if ctx.max_ram_mb >= 8192 {
            default_perf_flags.push("-XX:G1HeapRegionSize=32M".to_string());
        } else if ctx.max_ram_mb >= 4096 {
            default_perf_flags.push("-XX:G1HeapRegionSize=16M".to_string());
        } else if ctx.max_ram_mb >= 3072 {
            default_perf_flags.push("-XX:G1HeapRegionSize=8M".to_string());
        }

        let mut applied_flags = Vec::new();
        let custom_flags: Vec<String> = ctx.custom_jvm_flags
            .as_deref()
            .unwrap_or("")
            .split_whitespace()
            .map(|s| s.to_string())
            .filter(|s| !s.is_empty())
            .collect();

        // If user specified an alternative GC (e.g. ZGC or Shenandoah), do not enforce G1GC
        let has_custom_gc = custom_flags.iter().any(|f| f.contains("Use") && f.contains("GC"));

        // Automatic Generational ZGC for high-memory configurations (8GB+) on modern Java (sub-millisecond pauses)
        let use_auto_zgc = !has_custom_gc && ctx.java_major_version >= 21 && !is_32bit && safe_max >= 8192;

        if use_auto_zgc {
            applied_flags.push("-XX:+UnlockExperimentalVMOptions".to_string());
            applied_flags.push("-XX:+UseZGC".to_string());
            if ctx.java_major_version <= 22 {
                applied_flags.push("-XX:+ZGenerational".to_string());
            }
        } else if !has_custom_gc {
            for flag in default_perf_flags {
                applied_flags.push(flag);
            }
        }

        // Compact Object Headers on Java >= 24 (reduces object memory overhead by ~20%)
        if ctx.java_major_version >= 24 && !is_32bit {
            applied_flags.push("-XX:+UnlockExperimentalVMOptions".to_string());
            applied_flags.push("-XX:+UseCompactObjectHeaders".to_string());
        }

        // Merge custom flags, avoiding exact duplicates
        for flag in custom_flags {
            if !applied_flags.contains(&flag) {
                applied_flags.push(flag);
            }
        }

        // Mandatory compiler & classloader accelerator flags (always applied)
        let always_applied_perf_flags = [
            "-XX:+UnlockExperimentalVMOptions",
            "-XX:+TieredCompilation",
            "-XX:CICompilerCount=4",
            "-XX:+AlwaysPreTouch",
            "-Xverify:none",
            "-XX:+PerfDisableSharedMem",
            "-XX:+UseCompressedOops",
            "-XX:+UseCompressedClassPointers",
            "-XX:+UseStringDeduplication",
            "-XX:+OptimizeStringConcat",
            "-Dsun.misc.URLClassPath.disableJarChecking=true",
            "-Dfabric.dnd=false",
            "-Djava.awt.headless=false",
            "-Dsun.rmi.dgc.server.gcInterval=2147483646",
            "-Djava.net.preferIPv4Stack=true",
            "-Dmodernfix.unsupported.allowOverriding=true",
            "-Dmodernfix.config.mixin.perf.dynamic_dfu=true",
            "-Dmodernfix.config.mixin.safety=false",
            "-Dmodernfix.config.mixin.perf.dynamic_resources=true",
            "-Dmodernfix.config.mixin.perf.dynamic_entity_renderers=true",
            "-Dmodernfix.config.mixin.launch.class_search_cache=true",
            "-Dmodernfix.config.mixin.perf.model_optimizations=true",
            "-Dmodernfix.config.mixin.perf.faster_texture_stitching=true",
            "-Dmodernfix.config.mixin.perf.deduplicate_wall_shapes=true",
            "-Dmodernfix.config.mixin.perf.cache_blockstate_cache_arrays=true",
            "-Dmodernfix.config.mixin.perf.compact_mojang_registries=true",
            "-Dmodernfix.config.mixin.perf.clear_mixin_classinfo=false",
            "-Dmodernfix.config.mixin.perf.clear_fabric_mapping_tables=false",
            "-Dmodernfix.config.mixin.perf.deduplicate_location=true",
            "-Dmodernfix.config.mixin.perf.dedicated_reload_executor=true",
            "-Dmodernfix.config.mixin.perf.dynamic_sounds=true",
            "-Dmodernfix.config.mixin.perf.lazy_search_tree_registry=true",
            "-Dmodernfix.config.mixin.perf.worldgen_allocation=true",
            "-Dmodernfix.config.mixin.perf.memoize_creative_tab_build=true",
            "-Dmodernfix.config.mixin.feature.disable_unihex_font=true",
            "-Dmodernfix.config.mixin.perf.thread_priorities=false",
        ];

        for flag in &always_applied_perf_flags {
            let key = flag.split('=').next().unwrap_or(flag);
            if !applied_flags.iter().any(|f| f.starts_with(key)) {
                applied_flags.push(flag.to_string());
            }
        }

        // External invisible mods injection via Fabric Loader's fabric.addMods
        if !ctx.internal_mods.is_empty() {
            let sep = if cfg!(target_os = "windows") { ";" } else { ":" };
            let joined_paths = ctx.internal_mods
                .iter()
                .map(|p| p.to_string_lossy().to_string())
                .collect::<Vec<String>>()
                .join(sep);
            applied_flags.push(format!("-Dfabric.addMods={}", joined_paths));
        }

        for flag in applied_flags {
            final_args.push(flag);
        }

        // 3. System properties & Modern JVM arguments
        let classpath_separator = if cfg!(target_os = "windows") { ";" } else { ":" };
        let full_classpath = classpath_entries
            .iter()
            .map(|p| p.to_string_lossy().to_string())
            .collect::<Vec<String>>()
            .join(classpath_separator);

        let mut replacements: HashMap<&str, String> = HashMap::new();
        replacements.insert("${auth_player_name}", ctx.player_name.clone());
        replacements.insert("${version_name}", ctx.version_name.clone());
        replacements.insert("${game_directory}", ctx.game_dir.to_string_lossy().to_string());
        replacements.insert("${assets_root}", ctx.assets_root.to_string_lossy().to_string());
        replacements.insert("${assets_index_name}", ctx.assets_index_name.clone());
        replacements.insert("${auth_uuid}", ctx.uuid.clone());
        replacements.insert("${auth_access_token}", ctx.access_token.clone());
        replacements.insert("${user_type}", ctx.user_type.clone());
        replacements.insert("${version_type}", "release".to_string());
        replacements.insert("${natives_directory}", ctx.natives_dir.to_string_lossy().to_string());
        replacements.insert("${launcher_name}", "Moon Minecraft".to_string());
        replacements.insert("${launcher_version}", "2.2.0".to_string());
        replacements.insert("${classpath}", full_classpath.clone());
        replacements.insert("${clientid}", ctx.client_id.clone());
        replacements.insert("${auth_xuid}", ctx.xuid.clone());

        // Process arguments.jvm if available
        let mut has_cp_flag = false;
        if let Some(args) = mojang_args {
            if let Some(ref jvm_args) = args.jvm {
                for val in jvm_args {
                    Self::process_arg_value(val, &replacements, &mut final_args);
                }
                has_cp_flag = true;
            }
        }

        // If version JSON didn't include arguments.jvm, generate standard JVM properties & -cp
        if !has_cp_flag {
            final_args.push(format!("-Djava.library.path={}", ctx.natives_dir.to_string_lossy()));
            final_args.push("-Dminecraft.launcher.brand=MoonMinecraft".to_string());
            final_args.push("-Dminecraft.launcher.version=2.2.0".to_string());
            final_args.push("-cp".to_string());
            final_args.push(full_classpath);
        }

        // 4. Main class
        final_args.push(main_class.to_string());

        // 5. Game arguments (Modern arguments.game or legacy minecraftArguments)
        if let Some(args) = mojang_args {
            if let Some(ref game_args) = args.game {
                for val in game_args {
                    Self::process_arg_value(val, &replacements, &mut final_args);
                }
            }
        } else if let Some(legacy_str) = legacy_minecraft_args {
            for token in legacy_str.split_whitespace() {
                let replaced = Self::replace_variables(token, &replacements);
                final_args.push(replaced);
            }
        }

        final_args
    }

    /// High-performance launch synthesizer:
    /// Writes all JVM flags, GC tuning, system properties, and classpath entries
    /// into an argument file (lux_jvm_args.txt) formatted with native forward-slashes.
    /// This bypasses Windows 32,767 character command-line limits, avoids kernel string copying,
    /// and allows HotSpot OpenJDK 9+ to memory-map all launch parameters in <1ms.
    pub fn build_launch_command(
        ctx: &ArgumentContext,
        main_class: &str,
        classpath_entries: &[PathBuf],
        mojang_args: Option<&MojangArguments>,
        legacy_minecraft_args: Option<&str>,
    ) -> Result<Vec<String>, String> {
        let full_args = Self::build_all_arguments(ctx, main_class, classpath_entries, mojang_args, legacy_minecraft_args);

        // For modern Java (Java 9+), generate @flux_jvm_args.txt
        if ctx.java_major_version >= 9 {
            if let Some(main_idx) = full_args.iter().position(|a| a == main_class) {
                let jvm_part = &full_args[..main_idx];
                let game_part = &full_args[main_idx..]; // includes main_class and game args

                let argfile_path = ctx.game_dir.join("flux_jvm_args.txt");
                let mut argfile_content = String::with_capacity(16384);

                let mut i = 0;
                while i < jvm_part.len() {
                    let arg = &jvm_part[i];
                    if arg == "-cp" && i + 1 < jvm_part.len() {
                        argfile_content.push_str("-cp\n");
                        let cp_val = &jvm_part[i + 1];
                        let normalized_cp = cp_val.replace('\\', "/");
                        argfile_content.push('"');
                        argfile_content.push_str(&normalized_cp);
                        argfile_content.push_str("\"\n");
                        i += 2;
                        continue;
                    }

                    if arg.contains(' ') {
                        argfile_content.push('"');
                        argfile_content.push_str(&arg.replace('\\', "/"));
                        argfile_content.push_str("\"\n");
                    } else {
                        argfile_content.push_str(arg);
                        argfile_content.push('\n');
                    }
                    i += 1;
                }

                if std::fs::write(&argfile_path, argfile_content).is_ok() {
                    let mut cmd_args = Vec::with_capacity(game_part.len() + 1);
                    let argfile_arg = format!("@{}", argfile_path.to_string_lossy().replace('\\', "/"));
                    cmd_args.push(argfile_arg);
                    cmd_args.extend(game_part.iter().cloned());
                    return Ok(cmd_args);
                }
            }
        }

        // Fallback for Java 8 or if argfile writing failed
        Ok(full_args)
    }
    fn process_arg_value(
        val: &serde_json::Value,
        replacements: &HashMap<&str, String>,
        output: &mut Vec<String>,
    ) {
        match val {
            serde_json::Value::String(s) => {
                output.push(Self::replace_variables(s, replacements));
            }
            serde_json::Value::Object(obj) => {
                // Rule-based argument
                let mut allowed = true;
                if let Some(rules_val) = obj.get("rules") {
                    if let Ok(rules) = serde_json::from_value::<Vec<MojangRule>>(rules_val.clone()) {
                        allowed = LibraryManager::is_rule_allowed(&rules);
                    }
                }

                if allowed {
                    if let Some(inner_val) = obj.get("value") {
                        match inner_val {
                            serde_json::Value::String(s) => {
                                output.push(Self::replace_variables(s, replacements));
                            }
                            serde_json::Value::Array(arr) => {
                                for item in arr {
                                    if let Some(s) = item.as_str() {
                                        output.push(Self::replace_variables(s, replacements));
                                    }
                                }
                            }
                            _ => {}
                        }
                    }
                }
            }
            serde_json::Value::Array(arr) => {
                for item in arr {
                    Self::process_arg_value(item, replacements, output);
                }
            }
            _ => {}
        }
    }

    fn replace_variables(input: &str, replacements: &HashMap<&str, String>) -> String {
        let mut result = input.to_string();
        for (placeholder, value) in replacements {
            if result.contains(placeholder) {
                result = result.replace(placeholder, value);
            }
        }
        result
    }
}
