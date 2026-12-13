use std::fs;
use std::path::{Path, PathBuf};
use serde::{Deserialize, Serialize};
use crate::paths::FluxPaths;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct JavaRuntime {
    pub name: String,
    pub major_version: u32,
    pub path: PathBuf,
    pub is_managed: bool,
    pub is_valid: bool,
}

pub struct JavaDetector;

impl JavaDetector {
    /// Detects all installed and managed Java runtimes.
    pub fn detect_all() -> Vec<JavaRuntime> {
        let mut runtimes = Vec::new();

        // 1. Scan managed runtimes in ~/.fluxlauncher/runtimes/
        Self::scan_managed_runtimes(&mut runtimes);

        // 2. Scan JAVA_HOME
        if let Ok(java_home) = std::env::var("JAVA_HOME") {
            Self::check_and_add_jre(Path::new(&java_home), false, &mut runtimes);
        }

        // 3. Scan Windows common Java installation directories
        #[cfg(target_os = "windows")]
        {
            let mut search_roots = vec![
                PathBuf::from("C:\\Program Files\\Java"),
                PathBuf::from("C:\\Program Files\\Eclipse Adoptium"),
                PathBuf::from("C:\\Program Files\\Microsoft"),
                PathBuf::from("C:\\Program Files\\BellSoft"),
                PathBuf::from("C:\\Program Files\\Amazon Corretto"),
            ];

            // Only inspect 32-bit directory if running on a 32-bit architecture
            if !cfg!(target_arch = "x86_64") {
                search_roots.push(PathBuf::from("C:\\Program Files (x86)\\Java"));
            }

            for root in &search_roots {
                if root.exists() {
                    if let Ok(entries) = fs::read_dir(root) {
                        for entry in entries.flatten() {
                            let path = entry.path();
                            if path.is_dir() {
                                Self::check_and_add_jre(&path, false, &mut runtimes);
                            }
                        }
                    }
                }
            }
        }

        // 4. Scan Linux common Java installation directories
        #[cfg(target_os = "linux")]
        {
            let mut search_roots = vec![
                PathBuf::from("/usr/lib/jvm"),
                PathBuf::from("/usr/lib64/jvm"),
            ];
            if let Some(home) = dirs::home_dir() {
                search_roots.push(home.join(".jdks"));
                search_roots.push(home.join(".sdkman").join("candidates").join("java"));
            }
            for root in &search_roots {
                if root.exists() {
                    if let Ok(entries) = fs::read_dir(root) {
                        for entry in entries.flatten() {
                            let path = entry.path();
                            if path.is_dir() {
                                Self::check_and_add_jre(&path, false, &mut runtimes);
                            }
                        }
                    }
                }
            }
        }

        // Deduplicate runtimes by binary path
        runtimes.sort_by(|a, b| b.major_version.cmp(&a.major_version));
        runtimes.dedup_by(|a, b| a.path == b.path);

        runtimes
    }

    fn scan_managed_runtimes(runtimes: &mut Vec<JavaRuntime>) {
        let runtimes_dir = FluxPaths::runtimes();
        if runtimes_dir.exists() {
            if let Ok(entries) = fs::read_dir(&runtimes_dir) {
                for entry in entries.flatten() {
                    let path = entry.path();
                    if path.is_dir() {
                        Self::check_and_add_jre(&path, true, runtimes);
                    }
                }
            }
        }

        // If in test environment and local runtimes is empty, also scan main ~/.fluxlauncher/runtimes read-only
        if FluxPaths::is_test_environment() && runtimes.is_empty() {
            if let Some(home) = dirs::home_dir() {
                let main_runtimes = home.join(".moonlauncher").join("runtimes");
                if main_runtimes.exists() && main_runtimes != runtimes_dir {
                    if let Ok(entries) = fs::read_dir(main_runtimes) {
                        for entry in entries.flatten() {
                            let path = entry.path();
                            if path.is_dir() {
                                Self::check_and_add_jre(&path, true, runtimes);
                            }
                        }
                    }
                }
            }
        }
    }

    fn check_and_add_jre(dir: &Path, is_managed: bool, list: &mut Vec<JavaRuntime>) {
        let primary_name = if cfg!(target_os = "windows") { "javaw.exe" } else { "java" };
        let primary_path = dir.join("bin").join(primary_name);

        let fallback_name = if cfg!(target_os = "windows") { "java.exe" } else { "java" };
        let fallback_path = dir.join("bin").join(fallback_name);

        let executable = if primary_path.exists() {
            primary_path
        } else if fallback_path.exists() {
            fallback_path
        } else {
            return;
        };

        // Determine Java major version from 'release' metadata file
        let release_file = dir.join("release");
        let mut major_version = 0;
        let mut vendor_name = String::new();
        let mut is_32bit = dir.to_string_lossy().to_lowercase().contains("program files (x86)");

        if release_file.exists() {
            if let Ok(content) = fs::read_to_string(release_file) {
                for line in content.lines() {
                    if line.starts_with("JAVA_VERSION=") {
                        let ver_str = line.trim_start_matches("JAVA_VERSION=").trim_matches('"');
                        major_version = Self::parse_major_version(ver_str);
                    } else if line.starts_with("IMPLEMENTOR=") {
                        vendor_name = line.trim_start_matches("IMPLEMENTOR=").trim_matches('"').to_string();
                    } else if line.starts_with("OS_ARCH=") {
                        let arch_str = line.trim_start_matches("OS_ARCH=").trim_matches('"').to_lowercase();
                        if arch_str == "i386" || arch_str == "i586" || arch_str == "x86" {
                            is_32bit = true;
                        }
                    }
                }
            }
        }

        // On a 64-bit OS, 32-bit JREs cannot address >= 2GB memory for modern Minecraft and must be marked invalid
        let is_valid = if cfg!(target_arch = "x86_64") && is_32bit {
            false
        } else {
            true
        };

        // If version couldn't be parsed from release file, infer from directory name
        if major_version == 0 {
            let dir_name = dir.file_name().unwrap_or_default().to_string_lossy();
            if dir_name.contains("21") {
                major_version = 21;
            } else if dir_name.contains("17") {
                major_version = 17;
            } else if dir_name.contains("8") || dir_name.contains("1.8") {
                major_version = 8;
            }
        }

        let name = if !vendor_name.is_empty() && major_version > 0 {
            format!("{} Java {}", vendor_name, major_version)
        } else if major_version > 0 {
            format!("Java {}", major_version)
        } else {
            dir.file_name().unwrap_or_default().to_string_lossy().to_string()
        };

        list.push(JavaRuntime {
            name,
            major_version,
            path: executable,
            is_managed,
            is_valid,
        });
    }

    pub fn parse_major_version(ver: &str) -> u32 {
        if ver.starts_with("1.8") {
            8
        } else {
            let first_part = ver.split('.').next().unwrap_or("");
            first_part.parse::<u32>().unwrap_or(0)
        }
    }
}
