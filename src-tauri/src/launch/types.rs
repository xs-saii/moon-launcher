use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LaunchProgressEvent {
    pub instance_id: String,
    pub step: String,
    pub message: String,
    pub progress: Option<f32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GameLogEvent {
    pub instance_id: String,
    pub line: String,
    pub stream: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GameExitEvent {
    pub instance_id: String,
    pub exit_code: i32,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangVersionPackage {
    pub id: String,
    #[serde(rename = "mainClass")]
    pub main_class: String,
    #[serde(rename = "javaVersion")]
    pub java_version: Option<MojangJavaVersion>,
    pub downloads: Option<MojangDownloads>,
    pub libraries: Vec<MojangLibrary>,
    pub arguments: Option<MojangArguments>,
    #[serde(rename = "minecraftArguments")]
    pub minecraft_arguments: Option<String>,
    #[serde(rename = "assetIndex")]
    pub asset_index: Option<MojangAssetIndexRef>,
    pub assets: Option<String>,
    #[serde(rename = "type")]
    pub version_type: Option<String>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangJavaVersion {
    pub component: Option<String>,
    #[serde(rename = "majorVersion")]
    pub major_version: u32,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangDownloads {
    pub client: Option<MojangArtifact>,
    pub server: Option<MojangArtifact>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangArtifact {
    pub path: Option<String>,
    pub sha1: String,
    pub size: u64,
    pub url: String,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangLibrary {
    pub name: String,
    pub downloads: Option<MojangLibraryDownloads>,
    pub rules: Option<Vec<MojangRule>>,
    pub natives: Option<HashMap<String, String>>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangLibraryDownloads {
    pub artifact: Option<MojangArtifact>,
    pub classifiers: Option<HashMap<String, MojangArtifact>>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangRule {
    pub action: String, // "allow" or "disallow"
    pub os: Option<MojangOsRule>,
    pub features: Option<HashMap<String, bool>>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangOsRule {
    pub name: Option<String>,
    pub version: Option<String>,
    pub arch: Option<String>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangArguments {
    pub game: Option<Vec<serde_json::Value>>,
    pub jvm: Option<Vec<serde_json::Value>>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct MojangAssetIndexRef {
    pub id: String,
    pub sha1: String,
    pub size: u64,
    pub url: String,
    #[serde(rename = "totalSize")]
    pub total_size: Option<u64>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct AssetIndexPackage {
    pub objects: HashMap<String, AssetObject>,
}

#[derive(Debug, Deserialize, Clone)]
pub struct AssetObject {
    pub hash: String,
    pub size: u64,
}

// Fabric meta types
#[derive(Debug, Serialize, Deserialize, Clone)]
pub struct FabricLoaderEntry {
    pub loader: FabricComponent,
    pub intermediary: FabricComponent,
    #[serde(rename = "launcherMeta")]
    pub launcher_meta: Option<FabricLauncherMeta>,
}

#[derive(Debug, Serialize, Deserialize, Clone)]
pub struct FabricComponent {
    pub maven: String,
    pub version: String,
}

#[derive(Debug, Serialize, Deserialize, Clone)]
pub struct FabricLauncherMeta {
    #[serde(rename = "mainClass")]
    pub main_class: Option<FabricMainClass>,
    pub libraries: Option<FabricLibraries>,
}

#[derive(Debug, Serialize, Deserialize, Clone)]
#[serde(untagged)]
pub enum FabricMainClass {
    Object {
        client: Option<String>,
        server: Option<String>,
    },
    String(String),
}

impl FabricMainClass {
    pub fn get_client(&self) -> Option<String> {
        match self {
            FabricMainClass::Object { client, .. } => client.clone(),
            FabricMainClass::String(s) => Some(s.clone()),
        }
    }
}

#[derive(Debug, Serialize, Deserialize, Clone)]
pub struct FabricLibraries {
    pub client: Option<Vec<FabricLibraryArtifact>>,
    pub common: Option<Vec<FabricLibraryArtifact>>,
    pub development: Option<Vec<FabricLibraryArtifact>>,
}

#[derive(Debug, Serialize, Deserialize, Clone)]
pub struct FabricLibraryArtifact {
    pub name: String,
    pub url: Option<String>,
    pub sha1: Option<String>,
    pub size: Option<u64>,
}
