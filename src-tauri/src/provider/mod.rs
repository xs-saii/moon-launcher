pub mod types;
pub mod cache;
pub mod rate_limit;
pub mod modrinth;
pub mod modpack;

use std::collections::HashMap;
use lazy_static_or_once::get_default_provider;
use types::*;
pub use modrinth::ModrinthProvider;
pub use modpack::ModpackInstaller;
use crate::instance::InstanceConfig;
use crate::AppHandle;

pub trait ContentProvider: Send + Sync {
    fn search(&self, query: SearchQuery) -> impl std::future::Future<Output = Result<SearchResult, String>> + Send;
    fn get_project(&self, id_or_slug: &str) -> impl std::future::Future<Output = Result<ProjectDetails, String>> + Send;
    fn list_versions(&self, id_or_slug: &str, filters: VersionFilter) -> impl std::future::Future<Output = Result<Vec<ProjectVersion>, String>> + Send;
    fn get_version(&self, version_id: &str) -> impl std::future::Future<Output = Result<ProjectVersion, String>> + Send;
    fn get_versions_by_hashes(&self, hashes: &[String], algorithm: HashAlgo) -> impl std::future::Future<Output = Result<HashMap<String, ProjectVersion>, String>> + Send;
    fn resolve_dependencies(&self, version_id: &str, instance_env: &InstanceEnvironment) -> impl std::future::Future<Output = Result<DependencyResolutionResult, String>> + Send;
}

impl ContentProvider for ModrinthProvider {
    fn search(&self, query: SearchQuery) -> impl std::future::Future<Output = Result<SearchResult, String>> + Send {
        self.search(query)
    }

    fn get_project(&self, id_or_slug: &str) -> impl std::future::Future<Output = Result<ProjectDetails, String>> + Send {
        self.get_project(id_or_slug)
    }

    fn list_versions(&self, id_or_slug: &str, filters: VersionFilter) -> impl std::future::Future<Output = Result<Vec<ProjectVersion>, String>> + Send {
        self.list_versions(id_or_slug, filters)
    }

    fn get_version(&self, version_id: &str) -> impl std::future::Future<Output = Result<ProjectVersion, String>> + Send {
        self.get_version(version_id)
    }

    fn get_versions_by_hashes(&self, hashes: &[String], algorithm: HashAlgo) -> impl std::future::Future<Output = Result<HashMap<String, ProjectVersion>, String>> + Send {
        self.get_versions_by_hashes(hashes, algorithm)
    }

    fn resolve_dependencies(&self, version_id: &str, instance_env: &InstanceEnvironment) -> impl std::future::Future<Output = Result<DependencyResolutionResult, String>> + Send {
        self.resolve_dependencies(version_id, instance_env)
    }
}

mod lazy_static_or_once {
    use super::ModrinthProvider;
    use std::sync::OnceLock;

    static PROVIDER: OnceLock<ModrinthProvider> = OnceLock::new();

    pub fn get_default_provider() -> &'static ModrinthProvider {
        PROVIDER.get_or_init(ModrinthProvider::new)
    }
}

// ----------------- Tauri Commands -----------------

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_search(query: SearchQuery) -> Result<SearchResult, String> {
    let provider = get_default_provider();
    provider.search(query).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_get_project(id_or_slug: String) -> Result<ProjectDetails, String> {
    let provider = get_default_provider();
    provider.get_project(&id_or_slug).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_list_versions(
    id_or_slug: String,
    loaders: Option<Vec<String>>,
    game_versions: Option<Vec<String>>,
    featured: Option<bool>,
) -> Result<Vec<ProjectVersion>, String> {
    let provider = get_default_provider();
    let filters = VersionFilter {
        loaders,
        game_versions,
        featured,
    };
    provider.list_versions(&id_or_slug, filters).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_get_version(version_id: String) -> Result<ProjectVersion, String> {
    let provider = get_default_provider();
    provider.get_version(&version_id).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_resolve_dependencies(
    version_id: String,
    mc_version: String,
    loader: String,
) -> Result<DependencyResolutionResult, String> {
    let provider = get_default_provider();
    let env = InstanceEnvironment {
        game_version: mc_version,
        loader,
    };
    provider.resolve_dependencies(&version_id, &env).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_check_updates_by_hashes(
    hashes: Vec<String>,
    algorithm: Option<String>,
) -> Result<HashMap<String, ProjectVersion>, String> {
    let provider = get_default_provider();
    let algo = match algorithm.as_deref() {
        Some("sha512") => HashAlgo::Sha512,
        _ => HashAlgo::Sha1,
    };
    provider.get_versions_by_hashes(&hashes, algo).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_install_modpack(
    app: AppHandle,
    url: String,
    name: Option<String>,
) -> Result<InstanceConfig, String> {
    ModpackInstaller::install_from_url(&url, name.as_deref(), Some(app)).await
}

#[cfg_attr(feature = "tauri-app", tauri::command)]
pub async fn modrinth_import_mrpack(
    app: AppHandle,
    file_path: String,
    name: Option<String>,
) -> Result<InstanceConfig, String> {
    let path = std::path::PathBuf::from(file_path);
    ModpackInstaller::install(&path, name.as_deref(), Some(app)).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn test_modrinth_search_api() {
        let provider = ModrinthProvider::new();
        let query = SearchQuery {
            query: Some("fabric api".to_string()),
            limit: Some(3),
            ..Default::default()
        };
        let res = provider.search(query).await;
        assert!(res.is_ok(), "Search should succeed: {:?}", res.err());
        let hits = res.unwrap().hits;
        assert!(!hits.is_empty(), "Should return hits for 'fabric api'");
        assert!(hits.iter().any(|h| h.slug.contains("fabric-api") || h.title.to_lowercase().contains("fabric api")));
    }

    #[tokio::test]
    async fn test_modrinth_get_project_and_version() {
        let provider = ModrinthProvider::new();
        let project = provider.get_project("fabric-api").await;
        assert!(project.is_ok(), "Get project should succeed: {:?}", project.err());
        let proj = project.unwrap();
        assert_eq!(proj.slug, "fabric-api");
        assert!(!proj.versions.is_empty());

        let versions = provider.list_versions("fabric-api", VersionFilter {
            loaders: Some(vec!["fabric".to_string()]),
            game_versions: Some(vec!["1.21.1".to_string()]),
            featured: None,
        }).await;
        assert!(versions.is_ok());
        let vers = versions.unwrap();
        assert!(!vers.is_empty(), "Should have 1.21.1 fabric versions");
    }
}
