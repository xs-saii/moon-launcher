import { create } from "zustand";
import { invoke } from "@tauri-apps/api/core";

export type ProjectType = "mod" | "modpack" | "resourcepack" | "shader" | "datapack";
export type SortOrder = "relevance" | "downloads" | "follows" | "newest" | "updated";

export interface SearchResultHit {
  project_id: string;
  project_type: string;
  slug: string;
  author: string;
  title: string;
  description: string;
  categories: string[];
  display_categories?: string[];
  versions: string[];
  downloads: number;
  follows: number;
  icon_url?: string;
  date_created: string;
  date_modified: string;
  latest_version?: string;
  license?: string;
  gallery?: string[];
}

export interface SearchResult {
  hits: SearchResultHit[];
  offset: number;
  limit: number;
  total_hits: number;
}

export interface ProjectLicense {
  id?: string;
  name?: string;
  url?: string;
}

export interface ProjectGalleryItem {
  url: string;
  featured: boolean;
  title?: string;
  description?: string;
  created?: string;
}

export interface ProjectDetails {
  id: string;
  slug: string;
  project_type: string;
  team?: string;
  title: string;
  description: string;
  body: string;
  published: string;
  updated: string;
  status?: string;
  license?: ProjectLicense;
  client_side?: string;
  server_side?: string;
  downloads: number;
  followers: number;
  categories: string[];
  game_versions: string[];
  loaders: string[];
  versions: string[];
  icon_url?: string;
  issues_url?: string;
  source_url?: string;
  wiki_url?: string;
  discord_url?: string;
  gallery?: ProjectGalleryItem[];
}

export interface ProjectVersionFile {
  hashes: Record<string, string>;
  url: string;
  filename: string;
  primary: boolean;
  size: number;
  file_type?: string;
}

export interface ProjectDependency {
  version_id?: string;
  project_id?: string;
  file_name?: string;
  dependency_type: "required" | "optional" | "incompatible" | "embedded";
}

export interface ProjectVersion {
  id: string;
  project_id: string;
  author_id?: string;
  featured?: boolean;
  name: string;
  version_number: string;
  changelog?: string;
  date_published: string;
  downloads: number;
  version_type: "release" | "beta" | "alpha";
  files: ProjectVersionFile[];
  dependencies: ProjectDependency[];
  game_versions: string[];
  loaders: string[];
}

export interface ResolvedDependencyItem {
  project_id: string;
  project_name: string;
  version_id: string;
  version_number: string;
  file_name: string;
  download_url: string;
  file_size: number;
  sha1?: string;
  sha512?: string;
  is_required: boolean;
}

export interface DependencyResolutionResult {
  root_project_name: string;
  root_version: ProjectVersion;
  required: ResolvedDependencyItem[];
  optional: ResolvedDependencyItem[];
  conflicts: string[];
  total_download_size: number;
}

export interface InstalledItem {
  id: string;
  filename: string;
  display_name: string;
  category: string;
  enabled: boolean;
  file_size: number;
  sha1: string;
  source: string;
  version_number?: string;
  project_id?: string;
  icon_url?: string;
  installed_at: number;
}

interface ModrinthState {
  // Search parameters
  searchQuery: string;
  projectType: ProjectType;
  gameVersion: string;
  loader: string;
  sortOrder: SortOrder;
  selectedCategories: string[];
  
  // Search state
  results: SearchResultHit[];
  totalHits: number;
  offset: number;
  isLoading: boolean;
  searchError: string | null;

  // Selected project modal
  selectedProject: ProjectDetails | null;
  projectVersions: ProjectVersion[];
  isLoadingProject: boolean;

  // Dependency Resolution & Install Modal
  resolutionResult: DependencyResolutionResult | null;
  targetInstanceId: string | null;
  isResolving: boolean;
  isInstalling: boolean;

  // Installed items cache per instance
  installedItems: Record<string, InstalledItem[]>;
  isLoadingInstalled: boolean;

  // Actions
  setSearchQuery: (query: string) => void;
  setProjectType: (pt: ProjectType) => void;
  setGameVersion: (gv: string) => void;
  setLoader: (loader: string) => void;
  setSortOrder: (sort: SortOrder) => void;
  toggleCategory: (cat: string) => void;
  clearFilters: () => void;
  searchProjects: (resetOffset?: boolean) => Promise<void>;
  
  openProjectDetails: (idOrSlug: string, targetLoader?: string, targetVersion?: string) => Promise<void>;
  closeProjectDetails: () => void;
  
  openDependencyResolver: (versionId: string, instanceId: string, mcVersion: string, loader: string) => Promise<void>;
  closeDependencyResolver: () => void;
  confirmInstallation: (selectedOptionalIds: string[]) => Promise<void>;

  fetchInstalledItems: (instanceId: string) => Promise<void>;
  toggleInstalledItem: (instanceId: string, category: string, filename: string, enable: boolean) => Promise<void>;
  removeInstalledItem: (instanceId: string, category: string, filename: string) => Promise<void>;
  quickInstallProject: (hit: SearchResultHit, targetInstance: { id: string; version: string; loader: string }) => Promise<void>;
}

let searchSequenceId = 0;

export const useModrinthStore = create<ModrinthState>((set, get) => ({
  searchQuery: "",
  projectType: "mod",
  gameVersion: "",
  loader: "",
  sortOrder: "relevance",
  selectedCategories: [],
  
  results: [],
  totalHits: 0,
  offset: 0,
  isLoading: false,
  searchError: null,

  selectedProject: null,
  projectVersions: [],
  isLoadingProject: false,

  resolutionResult: null,
  targetInstanceId: null,
  isResolving: false,
  isInstalling: false,

  installedItems: {},
  isLoadingInstalled: false,

  setSearchQuery: (searchQuery) => set({ searchQuery }),
  setProjectType: (projectType) => set({ projectType, results: [], totalHits: 0, isLoading: true }),
  setGameVersion: (gameVersion) => set({ gameVersion }),
  setLoader: (loader) => set({ loader }),
  setSortOrder: (sortOrder) => set({ sortOrder }),
  toggleCategory: (cat) => {
    const { selectedCategories } = get();
    if (selectedCategories.includes(cat)) {
      set({ selectedCategories: selectedCategories.filter((c) => c !== cat) });
    } else {
      set({ selectedCategories: [...selectedCategories, cat] });
    }
  },
  clearFilters: () => set({
    searchQuery: "",
    selectedCategories: [],
    sortOrder: "relevance",
  }),

  searchProjects: async (resetOffset = true) => {
    const { searchQuery, projectType, gameVersion, loader, sortOrder, selectedCategories, offset, results } = get();
    const currentOffset = resetOffset ? 0 : offset;
    const thisReqId = ++searchSequenceId;
    
    // Resource packs and Shader packs have NO loader limit
    const isResourcePack = projectType === "resourcepack";
    const isShader = projectType === "shader";
    const isLoaderIndependent = isResourcePack || isShader;
    const effectiveLoader = isLoaderIndependent ? null : (loader || null);
    const effectiveVersion = isResourcePack ? null : (gameVersion || null);

    set({
      isLoading: true,
      searchError: null,
      results: resetOffset ? [] : results,
      offset: currentOffset,
    });

    try {
      const res = await invoke<SearchResult>("modrinth_search", {
        query: {
          query: searchQuery.trim() || null,
          project_type: projectType,
          game_version: effectiveVersion,
          loader: effectiveLoader,
          categories: selectedCategories.length > 0 ? selectedCategories : null,
          sort: sortOrder,
          limit: 20,
          offset: currentOffset,
        },
      });

      // Discard stale responses from older tab/filter clicks
      if (thisReqId !== searchSequenceId) return;

      set({
        results: resetOffset ? res.hits : [...results, ...res.hits],
        totalHits: res.total_hits,
        offset: currentOffset + res.hits.length,
        isLoading: false,
      });
    } catch (e: any) {
      if (thisReqId !== searchSequenceId) return;
      set({ searchError: String(e), isLoading: false });
    }
  },

  openProjectDetails: async (idOrSlug: string, targetLoader?: string, targetVersion?: string) => {
    set({ isLoadingProject: true, selectedProject: null, projectVersions: [] });
    try {
      const proj = await invoke<ProjectDetails>("modrinth_get_project", { idOrSlug });
      const isLoaderIndependent = proj.project_type === "resourcepack" || proj.project_type === "shader";

      let versions = await invoke<ProjectVersion[]>("modrinth_list_versions", {
        idOrSlug,
        loaders: isLoaderIndependent ? null : (targetLoader ? [targetLoader.toLowerCase()] : null),
        gameVersions: isLoaderIndependent ? null : (targetVersion ? [targetVersion] : null),
      });

      // If filtered versions returned empty, fallback to fetching all versions for this project
      if (!versions || versions.length === 0) {
        versions = await invoke<ProjectVersion[]>("modrinth_list_versions", {
          idOrSlug,
        });
      }

      set({
        selectedProject: proj,
        projectVersions: versions,
        isLoadingProject: false,
      });
    } catch (e) {
      set({ isLoadingProject: false });
      throw e;
    }
  },

  closeProjectDetails: () => set({ selectedProject: null, projectVersions: [] }),

  openDependencyResolver: async (versionId: string, instanceId: string, mcVersion: string, loader: string) => {
    set({ isResolving: true, resolutionResult: null, targetInstanceId: instanceId });
    try {
      const result = await invoke<DependencyResolutionResult>("modrinth_resolve_dependencies", {
        versionId,
        mcVersion,
        loader,
      });
      set({ resolutionResult: result, isResolving: false });
    } catch (e) {
      set({ isResolving: false });
      throw e;
    }
  },

  closeDependencyResolver: () => set({ resolutionResult: null, targetInstanceId: null }),

  confirmInstallation: async (selectedOptionalIds: string[]) => {
    const { resolutionResult, targetInstanceId, projectType } = get();
    if (!resolutionResult || !targetInstanceId) return;

    set({ isInstalling: true });

    try {
      // 1. Install root version
      const rootVer = resolutionResult.root_version;
      const rootFile = rootVer.files.find((f) => f.primary) || rootVer.files[0];
      if (rootFile) {
        await invoke("content_install_item", {
          instanceId: targetInstanceId,
          category: projectType,
          downloadUrl: rootFile.url,
          filename: rootFile.filename,
          sha1: rootFile.hashes["sha1"] || null,
          sha512: rootFile.hashes["sha512"] || null,
          meta: {
            project_id: rootVer.project_id,
            project_name: resolutionResult.root_project_name,
            version_id: rootVer.id,
            version_number: rootVer.version_number,
            icon_url: undefined,
            source: "modrinth",
            sha1: rootFile.hashes["sha1"] || null,
            sha512: rootFile.hashes["sha512"] || null,
            installed_at: Math.floor(Date.now() / 1000),
          },
        });
      }

      // 2. Install all required dependencies
      for (const item of resolutionResult.required) {
        await invoke("content_install_item", {
          instanceId: targetInstanceId,
          category: projectType,
          downloadUrl: item.download_url,
          filename: item.file_name,
          sha1: item.sha1 || null,
          sha512: item.sha512 || null,
          meta: {
            project_id: item.project_id,
            project_name: item.project_name,
            version_id: item.version_id,
            version_number: item.version_number,
            icon_url: undefined,
            source: "modrinth",
            sha1: item.sha1 || null,
            sha512: item.sha512 || null,
            installed_at: Math.floor(Date.now() / 1000),
          },
        });
      }

      // 3. Install chosen optional dependencies
      for (const item of resolutionResult.optional) {
        if (selectedOptionalIds.includes(item.version_id)) {
          await invoke("content_install_item", {
            instanceId: targetInstanceId,
            category: projectType,
            downloadUrl: item.download_url,
            filename: item.file_name,
            sha1: item.sha1 || null,
            sha512: item.sha512 || null,
            meta: {
              project_id: item.project_id,
              project_name: item.project_name,
              version_id: item.version_id,
              version_number: item.version_number,
              icon_url: undefined,
              source: "modrinth",
              sha1: item.sha1 || null,
              sha512: item.sha512 || null,
              installed_at: Math.floor(Date.now() / 1000),
            },
          });
        }
      }

      // Refresh installed items
      await get().fetchInstalledItems(targetInstanceId);
      set({ isInstalling: false, resolutionResult: null });
    } catch (e) {
      set({ isInstalling: false });
      throw e;
    }
  },

  fetchInstalledItems: async (instanceId: string) => {
    set({ isLoadingInstalled: true });
    try {
      const items = await invoke<InstalledItem[]>("content_list_installed", { instanceId });
      // Exclude internal client companion mods (fluxmod.jar, caxton.jar) from user-facing views
      const visibleItems = items.filter((item) => {
        const lowerF = item.filename.toLowerCase();
        const lowerD = item.display_name.toLowerCase();
        return !lowerF.includes("fluxmod") && !lowerD.includes("fluxmod") && !lowerF.includes("caxton") && !lowerD.includes("caxton");
      });

      set((state) => ({
        installedItems: {
          ...state.installedItems,
          [instanceId]: visibleItems,
        },
        isLoadingInstalled: false,
      }));
    } catch {
      set({ isLoadingInstalled: false });
    }
  },

  toggleInstalledItem: async (instanceId: string, category: string, filename: string, enabled: boolean) => {
    await invoke("content_toggle_item", {
      instanceId,
      category,
      filename,
      enabled,
    });
    await get().fetchInstalledItems(instanceId);
  },

  removeInstalledItem: async (instanceId: string, category: string, filename: string) => {
    await invoke("content_remove_item", {
      instanceId,
      category,
      filename,
    });
    await get().fetchInstalledItems(instanceId);
  },

  quickInstallProject: async (
    hit: SearchResultHit,
    targetInstance: { id: string; version: string; loader: string }
  ) => {
    if (hit.project_type === "modpack") {
      throw new Error("Open the modpack to install it as its own instance.");
    }

    const isLoaderIndependent = hit.project_type === "resourcepack" || hit.project_type === "shader";
    const loaderFilter =
      !isLoaderIndependent && targetInstance.loader && targetInstance.loader.toLowerCase() !== "vanilla"
        ? [targetInstance.loader.toLowerCase()]
        : null;

    let versions: ProjectVersion[] = [];
    try {
      versions = await invoke<ProjectVersion[]>("modrinth_list_versions", {
        idOrSlug: hit.project_id,
        loaders: loaderFilter,
        gameVersions: isLoaderIndependent ? null : [targetInstance.version],
      });
    } catch {
      // ignore
    }

    if (!versions || versions.length === 0) {
      const allVers = await invoke<ProjectVersion[]>("modrinth_list_versions", {
        idOrSlug: hit.project_id,
      });
      versions = allVers.filter(
        (v) =>
          (isLoaderIndependent || v.game_versions.length === 0 || v.game_versions.includes(targetInstance.version)) &&
          (!loaderFilter || v.loaders.length === 0 || v.loaders.some((l) => loaderFilter.includes(l.toLowerCase())))
      );
    }

    if (!versions || versions.length === 0) {
      throw new Error(`No compatible ${targetInstance.loader || "game"} build found for Minecraft ${targetInstance.version}.`);
    }

    const recommended =
      versions.find((v) => v.version_type === "release") || versions[0];

    const result = await invoke<DependencyResolutionResult>(
      "modrinth_resolve_dependencies",
      {
        versionId: recommended.id,
        mcVersion: targetInstance.version,
        loader: targetInstance.loader,
      }
    );

    if (
      (result.optional && result.optional.length > 0) ||
      (result.conflicts && result.conflicts.length > 0)
    ) {
      set({
        resolutionResult: result,
        targetInstanceId: targetInstance.id,
        projectType: (hit.project_type || "mod") as ProjectType,
      });
      return;
    }

    set({ isInstalling: true, targetInstanceId: targetInstance.id });
    const category = hit.project_type || "mod";

    try {
      const rootVer = result.root_version;
      const rootFile = rootVer.files.find((f) => f.primary) || rootVer.files[0];
      if (rootFile) {
        await invoke("content_install_item", {
          instanceId: targetInstance.id,
          category,
          downloadUrl: rootFile.url,
          filename: rootFile.filename,
          sha1: rootFile.hashes["sha1"] || null,
          sha512: rootFile.hashes["sha512"] || null,
          meta: {
            project_id: rootVer.project_id,
            project_name: result.root_project_name,
            version_id: rootVer.id,
            version_number: rootVer.version_number,
            icon_url: hit.icon_url || undefined,
            source: "modrinth",
            sha1: rootFile.hashes["sha1"] || null,
            sha512: rootFile.hashes["sha512"] || null,
            installed_at: Math.floor(Date.now() / 1000),
          },
        });
      }

      for (const item of result.required) {
        await invoke("content_install_item", {
          instanceId: targetInstance.id,
          category,
          downloadUrl: item.download_url,
          filename: item.file_name,
          sha1: item.sha1 || null,
          sha512: item.sha512 || null,
          meta: {
            project_id: item.project_id,
            project_name: item.project_name,
            version_id: item.version_id,
            version_number: item.version_number,
            icon_url: undefined,
            source: "modrinth",
            sha1: item.sha1 || null,
            sha512: item.sha512 || null,
            installed_at: Math.floor(Date.now() / 1000),
          },
        });
      }

      await get().fetchInstalledItems(targetInstance.id);
      set({ isInstalling: false });
    } catch (err) {
      set({ isInstalling: false });
      throw err;
    }
  },
}));
