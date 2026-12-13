use std::collections::{HashMap, HashSet};
use reqwest::header::{HeaderMap, HeaderValue, USER_AGENT};
use reqwest::Client;

use crate::provider::cache::ResponseCache;
use crate::provider::rate_limit::RateLimiter;
use crate::provider::types::*;

const MODRINTH_BASE_URL: &str = "https://api.modrinth.com/v2";
const APP_USER_AGENT: &str = "FluxLauncher/0.1.0 (https://github.com/fluxlauncher/app)";

pub struct ModrinthProvider {
    client: Client,
    rate_limiter: RateLimiter,
}

impl ModrinthProvider {
    pub fn new() -> Self {
        let mut headers = HeaderMap::new();
        headers.insert(USER_AGENT, HeaderValue::from_static(APP_USER_AGENT));

        let client = Client::builder()
            .timeout(std::time::Duration::from_secs(20))
            .default_headers(headers)
            .build()
            .unwrap_or_else(|_| Client::new());

        Self {
            client,
            rate_limiter: RateLimiter::new(),
        }
    }

    async fn fetch_cached(&self, url: &str, ttl_secs: u64) -> Result<String, String> {
        // 1. Check disk cache
        if let Some(cached) = ResponseCache::get(url) {
            return Ok(cached);
        }

        // 2. Wait if rate limited
        self.rate_limiter.wait_if_needed().await;

        // 3. Perform HTTP GET with retry on 429
        let mut attempts = 0;
        loop {
            attempts += 1;
            let resp_result = self.client.get(url).send().await;

            match resp_result {
                Ok(resp) => {
                    let status = resp.status();
                    self.rate_limiter.update_from_headers(resp.headers());

                    if status.is_success() {
                        let text = resp.text().await
                            .map_err(|e| format!("Failed to read response body: {}", e))?;
                        let _ = ResponseCache::set(url, &text, ttl_secs);
                        return Ok(text);
                    } else if status == reqwest::StatusCode::TOO_MANY_REQUESTS {
                        if attempts >= 3 {
                            if let Some(stale) = ResponseCache::get_stale(url) {
                                return Ok(stale);
                            }
                            return Err("Rate limit exceeded (HTTP 429). Please wait a moment.".to_string());
                        }
                        self.rate_limiter.handle_429(Some(resp.headers())).await;
                        continue;
                    } else {
                        // On HTTP error, attempt offline fallback
                        if let Some(stale) = ResponseCache::get_stale(url) {
                            return Ok(stale);
                        }
                        return Err(format!("Modrinth API error HTTP {}: {}", status, url));
                    }
                }
                Err(e) => {
                    // Network failure: fallback to stale cache if available
                    if let Some(stale) = ResponseCache::get_stale(url) {
                        return Ok(stale);
                    }
                    return Err(format!("Network error connecting to Modrinth: {}", e));
                }
            }
        }
    }

    pub async fn search(&self, query: SearchQuery) -> Result<SearchResult, String> {
        let mut params = Vec::new();

        if let Some(q) = query.query {
            if !q.trim().is_empty() {
                params.push(format!("query={}", urlencoding(&q)));
            }
        }

        // Build facets
        let mut facets_groups: Vec<Vec<String>> = Vec::new();

        let is_resourcepack = query.project_type == Some(ProjectType::ResourcePack);
        let is_shader = query.project_type == Some(ProjectType::Shader);
        let is_loader_independent = is_resourcepack || is_shader;

        if let Some(pt) = query.project_type {
            facets_groups.push(vec![format!("project_type:{}", pt.as_str())]);
        }

        if let Some(v) = query.game_version {
            if !is_resourcepack && !v.trim().is_empty() {
                facets_groups.push(vec![format!("versions:{}", v)]);
            }
        }

        if let Some(loader) = query.loader {
            if !is_loader_independent && !loader.trim().is_empty() && loader != "vanilla" {
                facets_groups.push(vec![format!("categories:{}", loader.to_lowercase())]);
            }
        }

        if let Some(cats) = query.categories {
            for cat in cats {
                if !cat.trim().is_empty() {
                    facets_groups.push(vec![format!("categories:{}", cat.to_lowercase())]);
                }
            }
        }

        if !facets_groups.is_empty() {
            let facets_json = serde_json::to_string(&facets_groups).unwrap_or_default();
            params.push(format!("facets={}", urlencoding(&facets_json)));
        }

        let sort_order = query.sort.unwrap_or_default();
        params.push(format!("index={}", sort_order.as_str()));

        let limit = query.limit.unwrap_or(20).clamp(1, 100);
        params.push(format!("limit={}", limit));

        let offset = query.offset.unwrap_or(0);
        params.push(format!("offset={}", offset));

        let url = format!("{}/search?{}", MODRINTH_BASE_URL, params.join("&"));
        let json_text = self.fetch_cached(&url, 900).await?;

        serde_json::from_str::<SearchResult>(&json_text)
            .map_err(|e| format!("Failed to parse Modrinth search results: {}", e))
    }

    pub async fn get_project(&self, id_or_slug: &str) -> Result<ProjectDetails, String> {
        let url = format!("{}/project/{}", MODRINTH_BASE_URL, id_or_slug);
        let json_text = self.fetch_cached(&url, 900).await?;

        serde_json::from_str::<ProjectDetails>(&json_text)
            .map_err(|e| format!("Failed to parse Modrinth project details: {}", e))
    }

    pub async fn list_versions(&self, id_or_slug: &str, filters: VersionFilter) -> Result<Vec<ProjectVersion>, String> {
        let mut query_parts = Vec::new();

        if let Some(loaders) = filters.loaders {
            if !loaders.is_empty() {
                let json = serde_json::to_string(&loaders).unwrap_or_default();
                query_parts.push(format!("loaders={}", urlencoding(&json)));
            }
        }

        if let Some(game_versions) = filters.game_versions {
            if !game_versions.is_empty() {
                let json = serde_json::to_string(&game_versions).unwrap_or_default();
                query_parts.push(format!("game_versions={}", urlencoding(&json)));
            }
        }

        if let Some(feat) = filters.featured {
            query_parts.push(format!("featured={}", feat));
        }

        let query_str = if query_parts.is_empty() {
            String::new()
        } else {
            format!("?{}", query_parts.join("&"))
        };

        let url = format!("{}/project/{}/version{}", MODRINTH_BASE_URL, id_or_slug, query_str);
        let json_text = self.fetch_cached(&url, 600).await?;

        serde_json::from_str::<Vec<ProjectVersion>>(&json_text)
            .map_err(|e| format!("Failed to parse Modrinth versions: {}", e))
    }

    pub async fn get_version(&self, version_id: &str) -> Result<ProjectVersion, String> {
        let url = format!("{}/version/{}", MODRINTH_BASE_URL, version_id);
        let json_text = self.fetch_cached(&url, 1800).await?;

        serde_json::from_str::<ProjectVersion>(&json_text)
            .map_err(|e| format!("Failed to parse Modrinth version: {}", e))
    }

    pub async fn get_versions_by_hashes(
        &self,
        hashes: &[String],
        algorithm: HashAlgo,
    ) -> Result<HashMap<String, ProjectVersion>, String> {
        if hashes.is_empty() {
            return Ok(HashMap::new());
        }

        let algo_str = match algorithm {
            HashAlgo::Sha1 => "sha1",
            HashAlgo::Sha512 => "sha512",
        };

        let payload = serde_json::json!({
            "hashes": hashes,
            "algorithm": algo_str
        });

        self.rate_limiter.wait_if_needed().await;

        let url = format!("{}/version_files", MODRINTH_BASE_URL);
        let resp = self.client.post(&url)
            .json(&payload)
            .send()
            .await
            .map_err(|e| format!("Network error querying version files: {}", e))?;

        self.rate_limiter.update_from_headers(resp.headers());

        if !resp.status().is_success() {
            return Err(format!("Modrinth hash lookup failed with HTTP {}", resp.status()));
        }

        let map = resp.json::<HashMap<String, ProjectVersion>>().await
            .map_err(|e| format!("Failed to parse version files response: {}", e))?;

        Ok(map)
    }

    pub async fn resolve_dependencies(
        &self,
        version_id: &str,
        env: &InstanceEnvironment,
    ) -> Result<DependencyResolutionResult, String> {
        let root_version = self.get_version(version_id).await?;
        let root_project = self.get_project(&root_version.project_id).await
            .unwrap_or_else(|_| ProjectDetails {
                id: root_version.project_id.clone(),
                slug: root_version.project_id.clone(),
                project_type: "mod".to_string(),
                team: None,
                title: root_version.name.clone(),
                description: String::new(),
                body: String::new(),
                published: String::new(),
                updated: String::new(),
                status: None,
                license: None,
                client_side: None,
                server_side: None,
                downloads: 0,
                followers: 0,
                categories: vec![],
                game_versions: vec![],
                loaders: vec![],
                versions: vec![],
                icon_url: None,
                issues_url: None,
                source_url: None,
                wiki_url: None,
                discord_url: None,
                gallery: None,
            });

        let mut required_items = Vec::new();
        let mut optional_items = Vec::new();
        let mut conflicts = Vec::new();
        let mut visited_projects = HashSet::new();
        visited_projects.insert(root_version.project_id.clone());

        // Queue of dependency nodes to resolve: (ProjectDependency, is_required)
        let mut queue: Vec<(ProjectDependency, bool)> = root_version
            .dependencies
            .iter()
            .map(|d| (d.clone(), d.dependency_type == "required"))
            .collect();

        while let Some((dep, parent_is_required)) = queue.pop() {
            if dep.dependency_type == "incompatible" {
                if let Some(pid) = dep.project_id {
                    conflicts.push(format!("Incompatible with project: {}", pid));
                }
                continue;
            }

            if dep.dependency_type == "embedded" {
                continue; // Embedded dependencies are already packaged in the jar
            }

            // Target version resolution
            let resolved_version_opt = if let Some(vid) = dep.version_id {
                self.get_version(&vid).await.ok()
            } else if let Some(pid) = dep.project_id.clone() {
                if visited_projects.contains(&pid) {
                    continue; // Skip duplicate / cyclic dependencies
                }
                visited_projects.insert(pid.clone());

                // Find newest compatible release version
                let filter = VersionFilter {
                    loaders: Some(vec![env.loader.to_lowercase()]),
                    game_versions: Some(vec![env.game_version.clone()]),
                    featured: None,
                };

                let versions = self.list_versions(&pid, filter).await.unwrap_or_default();
                // Select first release version, or first compatible version
                versions.iter()
                    .find(|v| v.version_type == "release")
                    .cloned()
                    .or_else(|| versions.first().cloned())
            } else {
                None
            };

            if let Some(target_ver) = resolved_version_opt {
                // Determine primary or first jar file
                let primary_file = target_ver.files.iter()
                    .find(|f| f.primary)
                    .or_else(|| target_ver.files.first());

                if let Some(file) = primary_file {
                    let dep_project_name = self.get_project(&target_ver.project_id).await
                        .map(|p| p.title)
                        .unwrap_or_else(|_| target_ver.name.clone());

                    let is_req = parent_is_required && (dep.dependency_type == "required");

                    let item = ResolvedDependencyItem {
                        project_id: target_ver.project_id.clone(),
                        project_name: dep_project_name,
                        version_id: target_ver.id.clone(),
                        version_number: target_ver.version_number.clone(),
                        file_name: file.filename.clone(),
                        download_url: file.url.clone(),
                        file_size: file.size,
                        sha1: file.hashes.get("sha1").cloned(),
                        sha512: file.hashes.get("sha512").cloned(),
                        is_required: is_req,
                    };

                    if is_req {
                        // If required, enqueue nested dependencies
                        for sub_dep in &target_ver.dependencies {
                            queue.push((sub_dep.clone(), true));
                        }
                        required_items.push(item);
                    } else {
                        optional_items.push(item);
                    }
                }
            } else if dep.dependency_type == "required" {
                if let Some(pid) = dep.project_id {
                    conflicts.push(format!("Required dependency '{}' has no compatible version for Minecraft {} ({})", pid, env.game_version, env.loader));
                }
            }
        }

        // Calculate total size: root file + all required dependencies
        let root_size = root_version.files.iter()
            .find(|f| f.primary)
            .or_else(|| root_version.files.first())
            .map(|f| f.size)
            .unwrap_or(0);

        let req_size: u64 = required_items.iter().map(|item| item.file_size).sum();

        Ok(DependencyResolutionResult {
            root_project_name: root_project.title,
            root_version,
            required: required_items,
            optional: optional_items,
            conflicts,
            total_download_size: root_size + req_size,
        })
    }
}

fn urlencoding(input: &str) -> String {
    let mut encoded = String::new();
    for byte in input.bytes() {
        match byte {
            b'a'..=b'z' | b'A'..=b'Z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                encoded.push(byte as char);
            }
            _ => {
                encoded.push_str(&format!("%{:02X}", byte));
            }
        }
    }
    encoded
}
