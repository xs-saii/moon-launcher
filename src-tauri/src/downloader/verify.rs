use std::fs::File;
use std::io::{self, Read};
use std::path::Path;
use sha1::Sha1;
use sha2::Sha256;
use sha2::Digest;

pub fn compute_sha1(path: &Path) -> io::Result<String> {
    let mut file = File::open(path)?;
    let mut hasher = Sha1::new();
    let mut buffer = [0u8; 64 * 1024]; // 64 KB buffer

    loop {
        let bytes_read = file.read(&mut buffer)?;
        if bytes_read == 0 {
            break;
        }
        hasher.update(&buffer[..bytes_read]);
    }

    Ok(format!("{:x}", hasher.finalize()))
}

pub fn compute_sha256(path: &Path) -> io::Result<String> {
    let mut file = File::open(path)?;
    let mut hasher = Sha256::new();
    let mut buffer = [0u8; 64 * 1024];

    loop {
        let bytes_read = file.read(&mut buffer)?;
        if bytes_read == 0 {
            break;
        }
        hasher.update(&buffer[..bytes_read]);
    }

    Ok(format!("{:x}", hasher.finalize()))
}

pub fn verify_file_hash(path: &Path, expected_hash: &str) -> bool {
    let expected = expected_hash.trim().to_lowercase();
    if expected.len() == 40 {
        // SHA-1
        match compute_sha1(path) {
            Ok(actual) => actual.to_lowercase() == expected,
            Err(_) => false,
        }
    } else if expected.len() == 64 {
        // SHA-256
        match compute_sha256(path) {
            Ok(actual) => actual.to_lowercase() == expected,
            Err(_) => false,
        }
    } else {
        false
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;
    use tempfile::NamedTempFile;

    #[test]
    fn test_sha1_and_sha256() {
        let mut temp_file = NamedTempFile::new().unwrap();
        temp_file.write_all(b"Flux Launcher high-velocity Minecraft engine").unwrap();
        let path = temp_file.path();

        let sha1_result = compute_sha1(path).unwrap();
        assert_eq!(sha1_result.len(), 40);

        let sha256_result = compute_sha256(path).unwrap();
        assert_eq!(sha256_result.len(), 64);

        assert!(verify_file_hash(path, &sha1_result));
        assert!(verify_file_hash(path, &sha256_result));
        assert!(!verify_file_hash(path, "0000000000000000000000000000000000000000"));
    }
}
