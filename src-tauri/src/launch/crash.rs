use serde::{Deserialize, Serialize};
use std::fs::{self, File};
use std::io::{BufRead, BufReader};
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub enum CrashCategory {
    OutOfMemory,
    IncompatibleJava,
    CorruptedArchive,
    GraphicsDriver,
    ModConflict,
    Unknown,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CrashDiagnosis {
    pub category: CrashCategory,
    pub title: String,
    pub remedy: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CrashReportInfo {
    pub filename: String,
    pub timestamp: u64,
    pub formatted_time: String,
    pub size_bytes: u64,
    pub title: String,
    pub summary: String,
    pub suspected_mod: Option<String>,
    pub is_recent: bool,
    pub is_latest_log: bool,
    #[serde(default)]
    pub diagnosis: Option<CrashDiagnosis>,
}

pub struct CrashManager;

impl CrashManager {
    /// Lists all crash reports found in <instance_dir>/crash-reports/, sorted newest first.
    pub fn list_crash_reports(instance_dir: &Path) -> Vec<CrashReportInfo> {
        let crash_dir = instance_dir.join("crash-reports");
        let mut reports: Vec<CrashReportInfo> = Vec::new();

        let now_sec = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0);

        if crash_dir.is_dir() {
            if let Ok(entries) = fs::read_dir(&crash_dir) {
                for entry in entries.flatten() {
                    let path = entry.path();
                    if !path.is_file() {
                        continue;
                    }

                    let file_name = path
                        .file_name()
                        .map(|n| n.to_string_lossy().to_string())
                        .unwrap_or_default();

                    if !file_name.starts_with("crash-") || !file_name.ends_with(".txt") {
                        continue;
                    }

                    let meta = entry.metadata().ok();
                    let size_bytes = meta.as_ref().map(|m| m.len()).unwrap_or(0);
                    let mtime = meta
                        .and_then(|m| m.modified().ok())
                        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                        .map(|d| d.as_secs())
                        .unwrap_or(0);

                    let is_recent = now_sec.saturating_sub(mtime) < 600; // within 10 minutes

                    // Parse crash report header details
                    let (time_str, title, summary, suspected_mod) = Self::parse_crash_file(&path);

                    let formatted_time = if !time_str.is_empty() {
                        time_str
                    } else {
                        Self::format_timestamp(mtime)
                    };

                    let diagnosis = Self::diagnose_crash(&summary, &title);
                    reports.push(CrashReportInfo {
                        filename: file_name,
                        timestamp: mtime,
                        formatted_time,
                        size_bytes,
                        title,
                        summary,
                        suspected_mod,
                        is_recent,
                        is_latest_log: false,
                        diagnosis,
                    });
                }
            }
        }

        // Sort descending by timestamp (newest first)
        reports.sort_by(|a, b| b.timestamp.cmp(&a.timestamp));

        // Also check if logs/latest.log exists and has crash/fatal errors
        let latest_log_path = instance_dir.join("logs").join("latest.log");
        if latest_log_path.is_file() {
            if let Ok(meta) = latest_log_path.metadata() {
                let size_bytes = meta.len();
                let mtime = meta
                    .modified()
                    .ok()
                    .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                    .map(|d| d.as_secs())
                    .unwrap_or(0);

                let is_recent = now_sec.saturating_sub(mtime) < 600;
                let (has_fatal, log_summary) = Self::check_latest_log_for_fatal(&latest_log_path);

                if has_fatal || reports.is_empty() {
                    let log_diag = if has_fatal { Self::diagnose_crash(&log_summary, "") } else { None };
                    reports.insert(
                        0,
                        CrashReportInfo {
                            filename: "latest.log".to_string(),
                            timestamp: mtime,
                            formatted_time: format!("Latest Log ({})", Self::format_timestamp(mtime)),
                            size_bytes,
                            title: if has_fatal {
                                "Game Crash / Fatal Error in latest.log".to_string()
                            } else {
                                "Latest Game Execution Log".to_string()
                            },
                            summary: log_summary,
                            suspected_mod: None,
                            is_recent,
                            is_latest_log: true,
                            diagnosis: log_diag,
                        },
                    );
                }
            }
        }

        reports
    }

    /// Reads the raw text of a crash report file.
    pub fn read_crash_report(instance_dir: &Path, filename: &str) -> Result<String, String> {
        // Prevent path traversal
        if filename.contains("..") || filename.contains('/') || filename.contains('\\') {
            return Err("Invalid filename".to_string());
        }

        let target_path = if filename == "latest.log" {
            instance_dir.join("logs").join("latest.log")
        } else {
            instance_dir.join("crash-reports").join(filename)
        };

        if !target_path.exists() {
            return Err(format!("Crash report '{}' not found", filename));
        }

        fs::read_to_string(&target_path)
            .map_err(|e| format!("Failed to read crash report: {}", e))
    }

    /// Returns the most recent crash report info, if any exists.
    pub fn get_latest_crash_report(instance_dir: &Path) -> Option<CrashReportInfo> {
        let reports = Self::list_crash_reports(instance_dir);
        reports.into_iter().next()
    }

    /// Opens the crash-reports directory in the system's native file explorer.
    pub fn open_crash_reports_dir(instance_dir: &Path) -> Result<(), String> {
        let crash_dir = instance_dir.join("crash-reports");
        if !crash_dir.exists() {
            let _ = fs::create_dir_all(&crash_dir);
        }

        #[cfg(target_os = "windows")]
        {
            std::process::Command::new("explorer")
                .arg(&crash_dir)
                .spawn()
                .map_err(|e| e.to_string())?;
        }

        #[cfg(target_os = "macos")]
        {
            std::process::Command::new("open")
                .arg(&crash_dir)
                .spawn()
                .map_err(|e| e.to_string())?;
        }

        #[cfg(target_os = "linux")]
        {
            std::process::Command::new("xdg-open")
                .arg(&crash_dir)
                .spawn()
                .map_err(|e| e.to_string())?;
        }

        Ok(())
    }

    fn parse_crash_file(path: &Path) -> (String, String, String, Option<String>) {
        let mut time_str = String::new();
        let mut description = "Minecraft Crash".to_string();
        let mut exception_summary = String::new();
        let mut suspected_mod: Option<String> = None;

        if let Ok(file) = File::open(path) {
            let reader = BufReader::new(file);
            let mut past_description = false;
            let mut line_count = 0;

            for line_res in reader.lines() {
                line_count += 1;
                if line_count > 60 {
                    break;
                }
                if let Ok(line) = line_res {
                    let trimmed = line.trim();

                    if trimmed.starts_with("Time:") {
                        time_str = trimmed.trim_start_matches("Time:").trim().to_string();
                    } else if trimmed.starts_with("Description:") {
                        description = trimmed.trim_start_matches("Description:").trim().to_string();
                        past_description = true;
                    } else if past_description && exception_summary.is_empty() && !trimmed.is_empty() && !trimmed.starts_with("//") && !trimmed.starts_with("--") {
                        exception_summary = trimmed.to_string();
                    }

                    if trimmed.starts_with("Suspected Mod:") || trimmed.starts_with("Suspected Mods:") {
                        let mod_part = trimmed.split(':').nth(1).unwrap_or("").trim();
                        if !mod_part.is_empty() {
                            suspected_mod = Some(mod_part.to_string());
                        }
                    } else if suspected_mod.is_none() && trimmed.contains("provided by '") {
                        if let Some(rest) = trimmed.split("provided by '").nth(1) {
                            if let Some(mod_id) = rest.split('\'').next() {
                                if !mod_id.is_empty() {
                                    suspected_mod = Some(mod_id.to_string());
                                }
                            }
                        }
                    } else if trimmed.starts_with("Caused by:") && !exception_summary.contains("Caused by:") {
                        if exception_summary.is_empty() {
                            exception_summary = trimmed.to_string();
                        } else {
                            exception_summary = format!("{} | {}", exception_summary, trimmed);
                        }
                    }
                }
            }
        }

        if exception_summary.is_empty() {
            exception_summary = description.clone();
        }

        (time_str, description, exception_summary, suspected_mod)
    }

    fn check_latest_log_for_fatal(path: &Path) -> (bool, String) {
        if let Ok(file) = File::open(path) {
            let reader = BufReader::new(file);
            let lines: Vec<String> = reader.lines().flatten().collect();

            // Check the last 100 lines for fatal errors
            let start = lines.len().saturating_sub(100);
            for line in lines[start..].iter().rev() {
                if line.contains("/FATAL") || line.contains("Minecraft has crashed!") || line.contains("A fatal error has been detected") {
                    return (true, line.clone());
                }
                if line.contains("Exception in thread") || line.contains("Caused by:") {
                    return (true, line.clone());
                }
            }
        }
        (false, "No fatal errors detected in log.".to_string())
    }

    /// Intelligent crash diagnostics and auto-remedy generator (OneLauncher Port)
    pub fn diagnose_crash(summary: &str, title: &str) -> Option<CrashDiagnosis> {
        let combined = format!("{}\n{}", summary, title).to_lowercase();

        if combined.contains("outofmemoryerror") || combined.contains("out of memory") || combined.contains("unable to allocate") {
            return Some(CrashDiagnosis {
                category: CrashCategory::OutOfMemory,
                title: "Minecraft ran out of memory".to_string(),
                remedy: "Increase Allocated RAM (e.g. 4096 MB or 6144 MB) in Instance Settings.".to_string(),
            });
        }

        if combined.contains("unsupportedclassversionerror") || combined.contains("has been compiled by a more recent version") {
            return Some(CrashDiagnosis {
                category: CrashCategory::IncompatibleJava,
                title: "Incompatible Java version".to_string(),
                remedy: "This Minecraft version requires a newer Java runtime (e.g. Java 21 for 1.20.5+).".to_string(),
            });
        }

        if combined.contains("zipexception") || combined.contains("invalid zip file") || combined.contains("error in opening zip file") {
            return Some(CrashDiagnosis {
                category: CrashCategory::CorruptedArchive,
                title: "Damaged or incomplete mod archive".to_string(),
                remedy: "A mod or library JAR is corrupt. Re-download or remove the damaged mod.".to_string(),
            });
        }

        if combined.contains("pixel format not accelerated") || combined.contains("wgl") || combined.contains("opengl") || combined.contains("ig4icd") {
            return Some(CrashDiagnosis {
                category: CrashCategory::GraphicsDriver,
                title: "Graphics display driver error".to_string(),
                remedy: "Update your GPU display drivers (NVIDIA / AMD) and verify Dedicated GPU is selected.".to_string(),
            });
        }

        if combined.contains("incompatible mod set") || combined.contains("mod resolution failed") || combined.contains("requires version") || combined.contains("mixinapplyerror") || combined.contains("invalidinjectionexception") || combined.contains("noclassdeffounderror") {
            return Some(CrashDiagnosis {
                category: CrashCategory::ModConflict,
                title: "Mod compatibility or missing class error".to_string(),
                remedy: "Check suspected mod version/dependencies in your mods folder or update the companion mod.".to_string(),
            });
        }

        None
    }

    fn format_timestamp(secs: u64) -> String {
        if secs == 0 {
            return "Unknown Time".to_string();
        }
        // Simple human-readable representation:
        let datetime = chrono::DateTime::from_timestamp(secs as i64, 0);
        if let Some(dt) = datetime {
            dt.format("%Y-%m-%d %H:%M:%S").to_string()
        } else {
            format!("Epoch {}", secs)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tempfile::tempdir;

    #[test]
    fn test_crash_report_parsing() {
        let dir = tempdir().unwrap();
        let crash_dir = dir.path().join("crash-reports");
        fs::create_dir_all(&crash_dir).unwrap();

        let sample_crash = r#"---- Minecraft Crash Report ----
// Why did you do that?

Time: 2026-10-24 11:38:57
Description: Unexpected error

java.lang.ClassCastException: class java.lang.Double cannot be cast to class java.lang.Integer
	at knot//net.minecraft.class_757.method_3196(class_757.java:367)
"#;
        let file_path = crash_dir.join("crash-2026-10-24_11.38.57-client.txt");
        fs::write(&file_path, sample_crash).unwrap();

        let reports = CrashManager::list_crash_reports(dir.path());
        assert_eq!(reports.len(), 1);
        let rep = &reports[0];
        assert_eq!(rep.filename, "crash-2026-10-24_11.38.57-client.txt");
        assert_eq!(rep.formatted_time, "2026-10-24 11:38:57");
        assert_eq!(rep.title, "Unexpected error");
        assert!(rep.summary.contains("java.lang.ClassCastException"));

        // Read report
        let content = CrashManager::read_crash_report(dir.path(), "crash-2026-10-24_11.38.57-client.txt").unwrap();
        assert!(content.contains("Minecraft Crash Report"));

        // Path traversal protection
        assert!(CrashManager::read_crash_report(dir.path(), "../secrets.txt").is_err());
    }
}
