use serde::{Deserialize, Serialize};
use std::path::PathBuf;
use std::process::Command;
use crate::AppHandle;
#[cfg(feature = "tauri-app")]
use tauri::Emitter;

const CURRENT_VERSION: &str = env!("CARGO_PKG_VERSION");
const R2_UPDATE_URL: &str = match option_env!("MOON_UPDATE_URL") {
    Some(v) => v,
    None => "",
};
const UPDATE_AUTH_TOKEN: &str = match option_env!("MOON_UPDATE_TOKEN") {
    Some(v) => v,
    None => "",
};
const GITHUB_REPO: &str = "xs-saii/moon-launcher";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct UpdateInfo {
    pub available: bool,
    pub current_version: String,
    pub latest_version: String,
    pub release_notes: String,
    pub download_url: Option<String>,
    pub published_at: Option<String>,
}

#[derive(Debug, Deserialize)]
struct R2Manifest {
    version: String,
    download_url: String,
    #[serde(default)]
    binary_url: Option<String>,
    release_notes: Option<String>,
    published_at: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct UpdateProgress {
    pub percent: f64,
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
}

#[derive(Debug, Deserialize)]
struct GitHubRelease {
    tag_name: String,
    body: Option<String>,
    published_at: Option<String>,
    assets: Vec<GitHubAsset>,
}

#[derive(Debug, Deserialize)]
struct GitHubAsset {
    name: String,
    browser_download_url: String,
    #[allow(dead_code)]
    size: u64,
}

fn parse_semver(v: &str) -> (u32, u32, u32) {
    let clean = v.trim().trim_start_matches('v').trim_start_matches('V');
    let parts: Vec<&str> = clean.split('.').collect();
    let major = parts.get(0).and_then(|s| s.parse().ok()).unwrap_or(0);
    let minor = parts.get(1).and_then(|s| s.parse().ok()).unwrap_or(0);
    let patch = parts.get(2).and_then(|s| s.split('-').next().unwrap_or("0").parse().ok()).unwrap_or(0);
    (major, minor, patch)
}

fn is_newer_version(latest: &str, current: &str) -> bool {
    let l = parse_semver(latest);
    let c = parse_semver(current);
    l > c
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn check_for_launcher_updates() -> Result<UpdateInfo, String> {
    if option_env!("MOON_OFFLINE_BUILD") == Some("1") {
        return Ok(UpdateInfo {
            available: false,
            current_version: CURRENT_VERSION.to_string(),
            latest_version: CURRENT_VERSION.to_string(),
            release_notes: String::new(),
            download_url: None,
            published_at: None,
        });
    }

    let client = reqwest::Client::builder()
        .user_agent("FluxLauncher-Updater")
        .timeout(std::time::Duration::from_secs(10))
        .build()
        .map_err(|e| e.to_string())?;

    // 1. Check Cloudflare R2 Distribution Endpoint First (Windows binary/zip updates)
    if !cfg!(target_os = "linux") && !R2_UPDATE_URL.is_empty() {
        let manifest_url = if R2_UPDATE_URL.ends_with(".json") {
            R2_UPDATE_URL.to_string()
        } else {
            format!("{}/version.json", R2_UPDATE_URL.trim_end_matches('/'))
        };
        let mut r2_req = client.get(&manifest_url);
        if !UPDATE_AUTH_TOKEN.is_empty() {
            r2_req = r2_req
                .header("X-Flux-Token", UPDATE_AUTH_TOKEN)
                .header("Authorization", format!("Bearer {}", UPDATE_AUTH_TOKEN));
        }

        if let Ok(response) = r2_req.send().await {
            if response.status().is_success() {
                if let Ok(manifest) = response.json::<R2Manifest>().await {
                    let is_newer = is_newer_version(&manifest.version, CURRENT_VERSION);
                    // Prefer binary_url for seamless zero-installer updates
                    let target_url = manifest.binary_url.unwrap_or(manifest.download_url);
                    let resolved_url = if target_url.starts_with('/') {
                        if let Ok(base) = reqwest::Url::parse(&manifest_url) {
                            base.join(&target_url).map(|u| u.to_string()).unwrap_or(target_url)
                        } else {
                            target_url
                        }
                    } else {
                        target_url
                    };

                    return Ok(UpdateInfo {
                        available: is_newer,
                        current_version: CURRENT_VERSION.to_string(),
                        latest_version: manifest.version,
                        release_notes: manifest.release_notes.unwrap_or_else(|| "Performance improvements and bug fixes.".to_string()),
                        download_url: Some(resolved_url),
                        published_at: manifest.published_at,
                    });
                }
            }
        }
    }

    // 2. Fallback to GitHub Releases API if R2 endpoint is unreachable
    let api_url = format!("https://api.github.com/repos/{}/releases/latest", GITHUB_REPO);
    let res = client.get(&api_url).send().await;

    match res {
        Ok(response) if response.status().is_success() => {
            if let Ok(release) = response.json::<GitHubRelease>().await {
                let latest_ver = release.tag_name.trim_start_matches('v').to_string();
                let is_newer = is_newer_version(&latest_ver, CURRENT_VERSION);

                // Find platform-appropriate asset in release assets
                let matched_asset = if cfg!(target_os = "linux") {
                    release.assets.iter().find(|a| a.name.to_lowercase().ends_with(".appimage"))
                        .or_else(|| release.assets.iter().find(|a| a.name.to_lowercase().ends_with(".deb")))
                } else {
                    release.assets.iter().find(|a| {
                        let n = a.name.to_lowercase();
                        n.ends_with(".exe") && (n.contains("setup") || n.contains("installer") || n.contains("moon") || n.contains("flux"))
                    })
                };

                let download_url = matched_asset.map(|a| a.browser_download_url.clone());

                return Ok(UpdateInfo {
                    available: is_newer && download_url.is_some(),
                    current_version: CURRENT_VERSION.to_string(),
                    latest_version: latest_ver,
                    release_notes: release.body.unwrap_or_else(|| "General bug fixes and performance improvements.".to_string()),
                    download_url,
                    published_at: release.published_at,
                });
            }
        }
        _ => {}
    }

    // Default response when no newer release is found or network is unreachable
    Ok(UpdateInfo {
        available: false,
        current_version: CURRENT_VERSION.to_string(),
        latest_version: CURRENT_VERSION.to_string(),
        release_notes: "You are running the latest version of Moon Launcher.".to_string(),
        download_url: None,
        published_at: None,
    })
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn download_and_install_nsis_update(
    app: AppHandle,
    download_url: String,
    _silent: bool,
) -> Result<(), String> {
    let temp_dir = std::env::temp_dir();
    let lower_url = download_url.to_lowercase();
    let is_zip = lower_url.ends_with(".zip");
    let is_appimage = lower_url.ends_with(".appimage");
    let is_deb = lower_url.ends_with(".deb");
    let is_installer = lower_url.contains("setup") || lower_url.contains("installer");

    let download_target: PathBuf = if is_zip {
        temp_dir.join("moon-launcher-update.zip")
    } else if is_appimage {
        temp_dir.join("moon-launcher-new.AppImage")
    } else if is_deb {
        temp_dir.join("moon-launcher-update.deb")
    } else if is_installer {
        temp_dir.join("MoonLauncher-Update-Setup.exe")
    } else {
        temp_dir.join("moon-launcher-new.exe")
    };

    let client = reqwest::Client::builder()
        .user_agent("FluxLauncher-Updater")
        .timeout(std::time::Duration::from_secs(120))
        .build()
        .map_err(|e| e.to_string())?;

    let mut req = client.get(&download_url);
    if !UPDATE_AUTH_TOKEN.is_empty() {
        req = req
            .header("X-Flux-Token", UPDATE_AUTH_TOKEN)
            .header("Authorization", format!("Bearer {}", UPDATE_AUTH_TOKEN));
    }

    let response = req
        .send()
        .await
        .map_err(|e| format!("Failed to initiate download: {}", e))?;

    if !response.status().is_success() {
        return Err(format!("Server returned HTTP {}", response.status()));
    }

    let total_bytes = response.content_length().unwrap_or(0);
    let mut downloaded_bytes: u64 = 0;

    use futures_util::StreamExt;
    let mut stream = response.bytes_stream();
    let mut file = tokio::fs::File::create(&download_target)
        .await
        .map_err(|e| format!("Failed to create temporary file: {}", e))?;

    let file_display_name = if is_zip {
        "moon-launcher.zip"
    } else if is_appimage {
        "Moon-Launcher.AppImage"
    } else if is_deb {
        "Moon-Launcher.deb"
    } else if is_installer {
        "Moon-Launcher-Setup.exe"
    } else {
        "moon-launcher.exe"
    };

    while let Some(chunk_result) = stream.next().await {
        let chunk = chunk_result.map_err(|e| format!("Error downloading chunk: {}", e))?;
        use tokio::io::AsyncWriteExt;
        file.write_all(&chunk)
            .await
            .map_err(|e| format!("Failed to write chunk: {}", e))?;

        downloaded_bytes += chunk.len() as u64;
        let percent = if total_bytes > 0 {
            (downloaded_bytes as f64 / total_bytes as f64) * 100.0
        } else {
            0.0
        };

        let _ = app.emit(
            "update-download-progress",
            UpdateProgress {
                percent,
                downloaded_bytes,
                total_bytes,
            },
        );

        let _ = app.emit(
            "download://progress",
            crate::downloader::DownloadProgress {
                total_files: 1,
                completed_files: 0,
                total_bytes,
                downloaded_bytes,
                current_file: file_display_name.to_string(),
                speed_bps: 0,
                percent: percent as f32,
                status: "Downloading Update".to_string(),
            },
        );
    }

    use tokio::io::AsyncWriteExt;
    file.flush()
        .await
        .map_err(|e| format!("Failed to flush file: {}", e))?;
    drop(file);

    let _ = app.emit(
        "download://progress",
        crate::downloader::DownloadProgress {
            total_files: 1,
            completed_files: 1,
            total_bytes,
            downloaded_bytes: total_bytes,
            current_file: file_display_name.to_string(),
            speed_bps: 0,
            percent: 100.0,
            status: "Completed".to_string(),
        },
    );

    // If zip archive, unpack the executable
    let final_exe_path: PathBuf = if is_zip {
        let zip_file = std::fs::File::open(&download_target)
            .map_err(|e| format!("Failed to open update archive: {}", e))?;
        let mut archive = zip::ZipArchive::new(zip_file)
            .map_err(|e| format!("Failed to read update archive: {}", e))?;

        let extracted_path = temp_dir.join("moon-launcher-new.exe");
        let mut extracted = false;
        for i in 0..archive.len() {
            let mut entry = archive.by_index(i)
                .map_err(|e| format!("Failed to read entry from archive: {}", e))?;
            let name = entry.name().to_string();
            if name.ends_with(".exe") {
                let mut out = std::fs::File::create(&extracted_path)
                    .map_err(|e| format!("Failed to create extracted file: {}", e))?;
                std::io::copy(&mut entry, &mut out)
                    .map_err(|e| format!("Failed to unpack executable: {}", e))?;
                extracted = true;
                break;
            }
        }

        if !extracted {
            return Err("No executable found inside downloaded update archive".to_string());
        }
        extracted_path
    } else {
        download_target
    };

    // Launch the downloaded update (in-place seamless binary replacement or installer fallback)
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x08000000;

        let current_exe = std::env::current_exe().unwrap_or_else(|_| PathBuf::from("moon-launcher.exe"));
        let current_exe_str = current_exe.to_string_lossy().to_string();
        let target_exe = if current_exe_str.to_lowercase().contains("flux") {
            if let Some(parent) = current_exe.parent() {
                let parent_name = parent.file_name().and_then(|n| n.to_str()).unwrap_or("");
                if parent_name.eq_ignore_ascii_case("Flux Launcher") {
                    if let Some(grand) = parent.parent() {
                        grand.join("Moon Launcher").join("moon-launcher.exe")
                    } else {
                        parent.join("moon-launcher.exe")
                    }
                } else {
                    parent.join("moon-launcher.exe")
                }
            } else {
                current_exe.clone()
            }
        } else {
            current_exe.clone()
        };
        let target_exe_str = target_exe.to_string_lossy().to_string();
        let current_pid = std::process::id();

        let ps_script = if is_installer {
            // Traditional installer fallback (e.g. for major first-time upgrades)
            format!(
                "Wait-Process -Id {} -ErrorAction SilentlyContinue; Start-Process -FilePath '{}' -Wait; Start-Process -FilePath '{}'",
                current_pid,
                final_exe_path.to_string_lossy().replace('\'', "''"),
                target_exe_str.replace('\'', "''")
            )
        } else {
            // Seamless In-Place Hot Update + Automatic Flux -> Moon Folder/Exe/Shortcut Migration
            format!(
                "$pidToWait = {}; $src = '{}'; $oldDst = '{}'; $dst = '{}'; \
                Wait-Process -Id $pidToWait -Timeout 5 -ErrorAction SilentlyContinue; \
                Stop-Process -Id $pidToWait -Force -ErrorAction SilentlyContinue; \
                $dstDir = Split-Path -Parent $dst; \
                if (-not (Test-Path $dstDir)) {{ New-Item -ItemType Directory -Path $dstDir -Force | Out-Null }}; \
                $retries = 60; \
                $swapped = $false; \
                while ($retries -gt 0) {{ \
                    try {{ \
                        Start-Sleep -Milliseconds 200; \
                        Copy-Item -Path $src -Destination $dst -Force -ErrorAction Stop; \
                        Remove-Item -Path $src -Force -ErrorAction SilentlyContinue; \
                        $swapped = $true; \
                        break; \
                    }} catch {{ \
                        $retries--; \
                    }} \
                }}; \
                if (-not $swapped) {{ \
                    Start-Process -FilePath 'powershell.exe' -Verb RunAs -Wait -ArgumentList @('-NoProfile','-Command',\"Copy-Item -Path '$src' -Destination '$dst' -Force\") -ErrorAction SilentlyContinue; \
                }}; \
                if ($oldDst -ne $dst -and (Test-Path $oldDst)) {{ \
                    Remove-Item -Path $oldDst -Force -ErrorAction SilentlyContinue; \
                    $oldDir = Split-Path -Parent $oldDst; \
                    if ((Get-ChildItem $oldDir -ErrorAction SilentlyContinue | Measure-Object).Count -eq 0) {{ Remove-Item $oldDir -Force -ErrorAction SilentlyContinue }}; \
                }}; \
                $sh = New-Object -ComObject WScript.Shell; \
                @(\"$env:USERPROFILE\\Desktop\", \"$env:PUBLIC\\Desktop\", \"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\", \"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\\Flux Launcher\") | ForEach-Object {{ \
                    $oldLnk = Join-Path $_ 'Flux Launcher.lnk'; \
                    if (Test-Path $oldLnk) {{ \
                        $newDir = if ($_ -like '*Flux Launcher') {{ Join-Path (Split-Path -Parent $_) 'Moon Launcher' }} else {{ $_ }}; \
                        if (-not (Test-Path $newDir)) {{ New-Item -ItemType Directory -Path $newDir -Force | Out-Null }}; \
                        $newLnk = Join-Path $newDir 'Moon Launcher.lnk'; \
                        $sc = $sh.CreateShortcut($newLnk); $sc.TargetPath = $dst; $sc.WorkingDirectory = $dstDir; $sc.Save(); \
                        Remove-Item $oldLnk -Force -ErrorAction SilentlyContinue; \
                    }} \
                }}; \
                Start-Process -FilePath $dst",
                current_pid,
                final_exe_path.to_string_lossy().replace('\'', "''"),
                current_exe_str.replace('\'', "''"),
                target_exe_str.replace('\'', "''")
            )
        };

        let _ = Command::new("powershell.exe")
            .args(["-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", &ps_script])
            .creation_flags(CREATE_NO_WINDOW)
            .spawn()
            .map_err(|e| format!("Failed to spawn update handler: {}", e))?;

        // Exit current launcher process immediately so in-place swap can proceed
        std::thread::sleep(std::time::Duration::from_millis(300));
        std::process::exit(0);
    }

    #[cfg(not(target_os = "windows"))]
    {
        use std::os::unix::fs::PermissionsExt;
        let _ = std::fs::set_permissions(&final_exe_path, std::fs::Permissions::from_mode(0o755));

        if final_exe_path.to_string_lossy().to_lowercase().ends_with(".deb") {
            let deb_str = final_exe_path.to_string_lossy().to_string();
            let _ = Command::new("sh")
                .args(["-c", "if command -v pkexec >/dev/null 2>&1; then pkexec dpkg -i \"$1\"; else xdg-open \"$1\"; fi", "_", &deb_str])
                .spawn();
            return Ok(());
        }

        let target_appimage = std::env::var("APPIMAGE")
            .ok()
            .filter(|s| !s.is_empty())
            .map(PathBuf::from)
            .or_else(|| std::env::current_exe().ok())
            .unwrap_or_else(|| PathBuf::from("moon-launcher.AppImage"));

        let src_str = final_exe_path.to_string_lossy().to_string();
        let dst_str = target_appimage.to_string_lossy().to_string();

        let _ = Command::new("sh")
            .args([
                "-c",
                "sleep 0.4; mv -f \"$1\" \"$2\" && chmod +x \"$2\" && nohup \"$2\" >/dev/null 2>&1 &",
                "_",
                &src_str,
                &dst_str,
            ])
            .spawn()
            .map_err(|e| format!("Failed to spawn Linux update handler: {}", e))?;

        std::thread::sleep(std::time::Duration::from_millis(300));
        std::process::exit(0);
    }
}
