use std::fs::{self, File};
use std::io;
use std::path::{Component, Path, PathBuf};
use zip::ZipArchive;

/// Safely joins a relative archive/manifest path onto `base`, rejecting any traversal or absolute components.
pub fn safe_join_relative(base: &Path, rel: &str) -> Option<PathBuf> {
    let normalized = rel.replace('\\', "/");
    let mut out = base.to_path_buf();
    let mut has_component = false;
    for comp in Path::new(&normalized).components() {
        match comp {
            Component::Normal(part) => {
                out.push(part);
                has_component = true;
            }
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => return None,
        }
    }
    if has_component { Some(out) } else { None }
}

pub fn extract_zip(archive_path: &Path, destination: &Path) -> Result<(), String> {
    let file = File::open(archive_path).map_err(|e| format!("Failed to open archive: {}", e))?;
    let mut archive = ZipArchive::new(file).map_err(|e| format!("Failed to read zip: {}", e))?;

    fs::create_dir_all(destination).map_err(|e| format!("Failed to create destination dir: {}", e))?;

    // Determine if the archive has a top-level root folder (e.g. "jdk-21.0.4+7-jre/")
    let has_single_root = {
        let first_name = archive.by_index(0).map_err(|e| e.to_string())?.name().to_string();
        let root_dir = first_name.split('/').next().unwrap_or("").to_string();
        if !root_dir.is_empty() {
            (0..archive.len()).all(|i| {
                if let Ok(entry) = archive.by_index(i) {
                    entry.name().starts_with(&root_dir)
                } else {
                    false
                }
            })
        } else {
            false
        }
    };

    let root_prefix = if has_single_root {
        archive.by_index(0).map_err(|e| e.to_string())?.name().split('/').next().unwrap_or("").to_string() + "/"
    } else {
        String::new()
    };

    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
        let entry_name = entry.name().to_string();

        let relative_path = if !root_prefix.is_empty() && entry_name.starts_with(&root_prefix) {
            &entry_name[root_prefix.len()..]
        } else {
            &entry_name
        };

        if relative_path.is_empty() {
            continue;
        }

        let out_path = match safe_join_relative(destination, relative_path) {
            Some(p) => p,
            None => continue,
        };

        if entry.is_dir() {
            fs::create_dir_all(&out_path).map_err(|e| e.to_string())?;
        } else {
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent).map_err(|e| e.to_string())?;
            }
            let mut outfile = File::create(&out_path).map_err(|e| e.to_string())?;
            io::copy(&mut entry, &mut outfile).map_err(|e| e.to_string())?;
        }
    }

    Ok(())
}

pub fn extract_tar_gz(archive_path: &Path, destination: &Path) -> Result<(), String> {
    fs::create_dir_all(destination).map_err(|e| format!("Failed to create destination dir: {}", e))?;

    let status = std::process::Command::new("tar")
        .arg("-xzf")
        .arg(archive_path)
        .arg("--strip-components=1")
        .arg("-C")
        .arg(destination)
        .status()
        .map_err(|e| format!("Failed to execute tar: {}", e))?;

    if !status.success() {
        return Err(format!("tar extraction failed with exit code {:?}", status.code()));
    }

    Ok(())
}

#[cfg(test)]
mod tests {
    use super::safe_join_relative;
    use std::path::Path;

    #[test]
    fn test_safe_join_relative_blocks_traversal() {
        let base = Path::new("/tmp/instance");
        assert!(safe_join_relative(base, "../../etc/passwd").is_none());
        assert!(safe_join_relative(base, "overrides/../../../evil.exe").is_none());
        assert!(safe_join_relative(base, r"..\..\evil.exe").is_none());
        assert!(safe_join_relative(base, "/abs/path").is_none());
        assert!(safe_join_relative(base, "").is_none());
        let ok = safe_join_relative(base, "mods/fabric-api.jar").unwrap();
        assert_eq!(ok, base.join("mods").join("fabric-api.jar"));
    }
}
