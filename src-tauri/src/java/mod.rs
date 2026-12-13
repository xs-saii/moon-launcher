pub mod adoptium;
pub mod detector;
pub mod extractor;

pub use adoptium::AdoptiumManager;
pub use detector::{JavaDetector, JavaRuntime};

#[tauri::command]
pub fn detect_java_runtimes() -> Vec<JavaRuntime> {
    JavaDetector::detect_all()
}

#[tauri::command]
pub async fn install_adoptium_java(
    app: tauri::AppHandle,
    major_version: u32,
) -> Result<JavaRuntime, String> {
    AdoptiumManager::install_jre(major_version, Some(app)).await
}

#[tauri::command]
pub fn get_required_java(mc_version: String) -> u32 {
    AdoptiumManager::get_required_java_version(&mc_version)
}
