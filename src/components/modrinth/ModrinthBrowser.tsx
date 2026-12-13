import React, { useState, useEffect, useRef } from "react";
import { motion } from "framer-motion";
import { useVirtualizer } from "@tanstack/react-virtual";
import {
  useModrinthStore,
  ProjectType,
  SortOrder,
  SearchResultHit,
  InstalledItem,
} from "../../stores/useModrinthStore";
import {
  IconSearch,
  IconModrinth,
  IconDownload,
  IconPackage,
  IconBolt,
  IconBox,
  IconPalette,
  IconShaders,
  IconCheck,
  IconTrash,
  IconInstall,
} from "../icons/NavIcons";
import { InstanceConfig } from "../instances/InstanceSettingsModal";
import { KineticLoader } from "../common/KineticLoader";
import { toast } from "../../stores/useToastStore";
import { open as openBrowser } from "@tauri-apps/plugin-shell";
import { FLUX_PERFORMANCE_MODS, isPerformanceEngineMod } from "../../constants/performanceEngine";

interface ModrinthBrowserProps {
  activeInstance: InstanceConfig | null;
  instances?: InstanceConfig[];
  onSelectInstance?: (id: string) => void;
  onSelectProject: (hit: SearchResultHit) => void;
}

type BrowserTab = "mod" | "modpack" | "resourcepack" | "shader" | "installed";

const TABS: { id: BrowserTab; label: string; icon: React.FC<{ size?: number; className?: string }> }[] = [
  { id: "mod", label: "Mods", icon: IconBolt },
  { id: "modpack", label: "Modpacks", icon: IconBox },
  { id: "resourcepack", label: "Resource Packs", icon: IconPalette },
  { id: "shader", label: "Shader Packs", icon: IconShaders },
  { id: "installed", label: "Installed", icon: IconPackage },
];

const LOADERS = ["fabric", "forge", "neoforge", "quilt"];

const ALL_MC_VERSIONS = [
  "26.3", "1.21.11", "1.21.10", "1.21.8", "1.21.5", "1.21.4", "1.21.3", "1.21.2", "1.21.1", "1.21",
  "1.20.6", "1.20.5", "1.20.4", "1.20.3", "1.20.2", "1.20.1", "1.20",
  "1.19.4", "1.19.3", "1.19.2", "1.19.1", "1.19",
  "1.18.2", "1.18.1", "1.18",
  "1.17.1", "1.17",
  "1.16.5", "1.16.4", "1.16.3", "1.16.2", "1.16.1", "1.16",
  "1.15.2", "1.14.4", "1.13.2", "1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9", "1.7.10",
];

const SORT_OPTIONS: { id: SortOrder; label: string }[] = [
  { id: "relevance", label: "Relevance" },
  { id: "downloads", label: "Most Downloaded" },
  { id: "follows", label: "Most Followed" },
  { id: "updated", label: "Recently Updated" },
  { id: "newest", label: "Newest" },
];

export const ModrinthBrowser: React.FC<ModrinthBrowserProps> = ({
  activeInstance,
  instances = [],
  onSelectInstance,
  onSelectProject,
}) => {
  const {
    searchQuery,
    projectType,
    gameVersion,
    loader,
    sortOrder,
    results,
    totalHits,
    isLoading,
    searchError,
    installedItems,
    isLoadingInstalled,
    setSearchQuery,
    setProjectType,
    setGameVersion,
    setLoader,
    setSortOrder,
    searchProjects,
    fetchInstalledItems,
    toggleInstalledItem,
    removeInstalledItem,
    quickInstallProject,
  } = useModrinthStore();

  const [currentTab, setCurrentTab] = useState<BrowserTab>("mod");
  const [inputVal, setInputVal] = useState(searchQuery);

  // Dropdown visibility states
  const [isVersionDropdownOpen, setIsVersionDropdownOpen] = useState(false);
  const [isLoaderDropdownOpen, setIsLoaderDropdownOpen] = useState(false);
  const [isSortDropdownOpen, setIsSortDropdownOpen] = useState(false);
  const [isTargetDropdownOpen, setIsTargetDropdownOpen] = useState(false);

  const [versionSearch, setVersionSearch] = useState("");
  const [installedSearch, setInstalledSearch] = useState("");
  const [installedCategoryFilter, setInstalledCategoryFilter] = useState<string>("all");
  const [quickInstallingId, setQuickInstallingId] = useState<string | null>(null);
  const [isEngineCreditsOpen, setIsEngineCreditsOpen] = useState(false);

  const parentRef = useRef<HTMLDivElement>(null);
  const versionDropdownRef = useRef<HTMLDivElement>(null);
  const loaderDropdownRef = useRef<HTMLDivElement>(null);
  const sortDropdownRef = useRef<HTMLDivElement>(null);

  // Synchronized dropdown togglers
  const toggleVersionDropdown = () => {
    setIsLoaderDropdownOpen(false);
    setIsSortDropdownOpen(false);
    setIsVersionDropdownOpen((prev) => !prev);
  };

  const toggleLoaderDropdown = () => {
    setIsVersionDropdownOpen(false);
    setIsSortDropdownOpen(false);
    setIsLoaderDropdownOpen((prev) => !prev);
  };

  const toggleSortDropdown = () => {
    setIsVersionDropdownOpen(false);
    setIsLoaderDropdownOpen(false);
    setIsSortDropdownOpen((prev) => !prev);
  };

  // Close dropdowns on outside click
  useEffect(() => {
    const handleOutsideClick = (e: MouseEvent) => {
      const target = e.target as Node;
      if (
        versionDropdownRef.current &&
        !versionDropdownRef.current.contains(target)
      ) {
        setIsVersionDropdownOpen(false);
      }
      if (
        loaderDropdownRef.current &&
        !loaderDropdownRef.current.contains(target)
      ) {
        setIsLoaderDropdownOpen(false);
      }
      if (
        sortDropdownRef.current &&
        !sortDropdownRef.current.contains(target)
      ) {
        setIsSortDropdownOpen(false);
      }
    };
    document.addEventListener("mousedown", handleOutsideClick);
    return () => document.removeEventListener("mousedown", handleOutsideClick);
  }, []);

  // Sync instance installed items when active instance changes
  useEffect(() => {
    if (activeInstance) {
      fetchInstalledItems(activeInstance.id);
    }
  }, [activeInstance?.id]);

  // Pre-select instance filters if available
  useEffect(() => {
    if (activeInstance) {
      if (!gameVersion && activeInstance.version) {
        setGameVersion(activeInstance.version);
      }
      if (!loader && activeInstance.loader && activeInstance.loader !== "vanilla") {
        setLoader(activeInstance.loader);
      }
    }
  }, [activeInstance]);

  // Debounce search text input for browse mode (only on inputVal change)
  useEffect(() => {
    if (currentTab === "installed") return;
    const timer = setTimeout(() => {
      setSearchQuery(inputVal);
      searchProjects(true);
    }, 350);
    return () => clearTimeout(timer);
  }, [inputVal]);

  // Re-search when filters change
  useEffect(() => {
    if (currentTab === "installed") return;
    searchProjects(true);
  }, [projectType, gameVersion, loader, sortOrder]);

  const handleTabChange = (tab: BrowserTab) => {
    setIsVersionDropdownOpen(false);
    setIsLoaderDropdownOpen(false);
    setIsSortDropdownOpen(false);
    setCurrentTab(tab);
    if (tab !== "installed") {
      setProjectType(tab as ProjectType);
    }
  };

  const currentInstanceInstalled: InstalledItem[] =
    activeInstance && installedItems[activeInstance.id]
      ? installedItems[activeInstance.id]
      : [];

  const isItemInstalled = (hit: SearchResultHit) => {
    return currentInstanceInstalled.some(
      (item) =>
        item.project_id === hit.project_id ||
        item.display_name.toLowerCase() === hit.title.toLowerCase() ||
        (hit.slug && item.filename.toLowerCase().includes(hit.slug.toLowerCase()))
    );
  };

  // Quick 1-click install without opening the project modal
  const handleQuickInstall = async (hit: SearchResultHit) => {
    if (!activeInstance) {
      toast.error("Please create or select an instance first!");
      return;
    }

    setQuickInstallingId(hit.project_id);
    try {
      await quickInstallProject(hit, {
        id: activeInstance.id,
        version: activeInstance.version,
        loader: activeInstance.loader,
      });
      toast.success(`Installed "${hit.title}" to ${activeInstance.name}!`);
    } catch (err: any) {
      toast.error(`Install failed: ${err.message || err}`);
    } finally {
      setQuickInstallingId(null);
    }
  };

  // Filter installed items
  const filteredInstalledItems = currentInstanceInstalled.filter((item) => {
    const matchesCat =
      installedCategoryFilter === "all" ||
      item.category.toLowerCase().includes(installedCategoryFilter.toLowerCase());
    const matchesText =
      !installedSearch ||
      item.display_name.toLowerCase().includes(installedSearch.toLowerCase()) ||
      item.filename.toLowerCase().includes(installedSearch.toLowerCase());
    return matchesCat && matchesText;
  });

  // Partition engine mods vs user mods
  const engineMods = currentInstanceInstalled.filter((item) =>
    item.category.toLowerCase() === "mods" && isPerformanceEngineMod(item.filename, item.display_name)
  );
  const isEngineActive = engineMods.length > 0 ? engineMods.every((m) => m.enabled) : true;

  const handleToggleEngine = async () => {
    if (!activeInstance || engineMods.length === 0) return;
    const targetState = !isEngineActive;
    for (const m of engineMods) {
      if (m.enabled !== targetState) {
        await toggleInstalledItem(activeInstance.id, m.category, m.filename, targetState);
      }
    }
    toast.success(targetState ? "Moon Performance Engine active" : "Moon Performance Engine paused");
  };

  const handleOpenExternalUrl = async (url: string) => {
    try {
      await openBrowser(url);
    } catch {
      window.open(url, "_blank");
    }
  };

  // Filter regular user installed items (excluding grouped engine mods)
  const regularInstalledItems = filteredInstalledItems.filter(
    (item) => !(item.category.toLowerCase() === "mods" && isPerformanceEngineMod(item.filename, item.display_name))
  );

  // Filter MC versions
  const filteredVersions = ALL_MC_VERSIONS.filter((v) =>
    v.toLowerCase().includes(versionSearch.trim().toLowerCase())
  );

  // Virtualizer for search results
  const columnsCount = 3;
  const rowsCount = Math.ceil(results.length / columnsCount);

  const rowVirtualizer = useVirtualizer({
    count: rowsCount,
    getScrollElement: () => parentRef.current,
    estimateSize: () => 180,
    overscan: 3,
  });

  const formatNumber = (num: number) => {
    if (num >= 1_000_000) return `${(num / 1_000_000).toFixed(1)}M`;
    if (num >= 1_000) return `${(num / 1_000).toFixed(1)}k`;
    return num.toString();
  };

  const formatRelativeTime = (isoString: string) => {
    try {
      const diff = Date.now() - new Date(isoString).getTime();
      const days = Math.floor(diff / (1000 * 60 * 60 * 24));
      if (days === 0) return "Today";
      if (days === 1) return "Yesterday";
      if (days < 30) return `${days}d ago`;
      if (days < 365) return `${Math.floor(days / 30)}mo ago`;
      return `${Math.floor(days / 365)}y ago`;
    } catch {
      return "";
    }
  };

  const formatFileSize = (bytes: number) => {
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.round(bytes / 1024)} KB`;
  };

  const handleToggleInstalled = async (item: InstalledItem) => {
    if (!activeInstance) return;
    try {
      await toggleInstalledItem(
        activeInstance.id,
        item.category,
        item.filename,
        !item.enabled
      );
      toast.success(`${item.display_name} ${item.enabled ? "disabled" : "enabled"}`);
    } catch (e) {
      toast.error(`Toggle failed: ${e}`);
    }
  };

  const handleRemoveInstalled = async (item: InstalledItem) => {
    if (!activeInstance) return;
    try {
      await removeInstalledItem(activeInstance.id, item.category, item.filename);
      toast.info(`Removed ${item.display_name}`);
    } catch (e) {
      toast.error(`Remove failed: ${e}`);
    }
  };

  return (
    <div className="flex flex-col h-full w-full overflow-hidden select-none">
      {/* Top Header & Search Bar (relative z-30 guarantees dropdowns float ON TOP of cards) */}
      <div className="relative z-30 px-8 pt-5 pb-4 border-b border-white/[0.07] bg-[#0e1015] shrink-0">
        <div className="flex items-center justify-between gap-4 mb-4">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-lg bg-[#161820] border border-white/[0.08] flex items-center justify-center text-white">
              <IconModrinth size={22} />
            </div>
            <div>
              <h1 className="text-lg font-bold text-zinc-100">Modrinth</h1>
              <p className="text-xs text-zinc-400">
                Browse, install, and manage mods, resource packs, and shaders
              </p>
            </div>
          </div>

          {/* Target instance selector dropdown */}
          {activeInstance && (
            <div className="relative">
              <button
                type="button"
                onClick={() => {
                  if (instances.length > 1 && onSelectInstance) {
                    setIsTargetDropdownOpen((v) => !v);
                  }
                }}
                className={`flex items-center gap-2 px-3 py-1.5 rounded-lg bg-[#161820] border border-white/[0.08] text-xs transition-colors ${
                  instances.length > 1 && onSelectInstance
                    ? "hover:border-white/20 cursor-pointer"
                    : "cursor-default"
                }`}
                title={instances.length > 1 ? "Click to change target instance" : undefined}
              >
                <span className="text-zinc-400">Target:</span>
                <span className="font-semibold text-zinc-200">{activeInstance.name}</span>
                <span className="px-1.5 py-0.5 rounded bg-white/[0.06] text-zinc-300 text-[11px]">
                  {activeInstance.loader === "vanilla" ? "Vanilla" : "Fabric"} {activeInstance.version}
                </span>
                {instances.length > 1 && onSelectInstance && (
                  <span className="text-zinc-400 text-[10px] ml-0.5">▾</span>
                )}
              </button>

              {isTargetDropdownOpen && instances.length > 1 && onSelectInstance && (
                <div className="absolute right-0 mt-1.5 w-64 rounded-xl bg-[#141418] border border-white/15 shadow-2xl p-1.5 z-50 space-y-1">
                  <div className="px-2.5 py-1 text-[10px] font-mono uppercase tracking-wider text-zinc-500">
                    Install Target Instance
                  </div>
                  {instances.map((inst) => {
                    const isCurrent = inst.id === activeInstance.id;
                    return (
                      <button
                        key={inst.id}
                        type="button"
                        onClick={() => {
                          onSelectInstance(inst.id);
                          if (inst.version) setGameVersion(inst.version);
                          if (inst.loader && inst.loader !== "vanilla") {
                            setLoader(inst.loader);
                          }
                          setIsTargetDropdownOpen(false);
                        }}
                        className={`w-full flex items-center justify-between px-2.5 py-2 rounded-lg text-xs text-left transition-colors cursor-pointer ${
                          isCurrent
                            ? "bg-white/[0.12] text-white font-semibold"
                            : "text-zinc-300 hover:bg-white/[0.06] hover:text-white"
                        }`}
                      >
                        <span className="truncate pr-2">{inst.name}</span>
                        <span className="text-[10px] font-mono text-zinc-400 shrink-0">
                          {inst.loader} {inst.version}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Content Type Tabs (Zero Emojis - Hand-Drawn Custom Vector Icons) */}
        <div className="flex items-center gap-2 mb-4">
          {TABS.map((tab) => {
            const isSelected = currentTab === tab.id;
            const TabIcon = tab.icon;
            const count =
              tab.id === "installed" ? currentInstanceInstalled.length : undefined;

            return (
              <button
                key={tab.id}
                onClick={() => handleTabChange(tab.id)}
                className={`relative flex items-center gap-2 px-3.5 py-2 rounded-lg text-xs font-bold tracking-tight transition-colors active:scale-[0.98] ${
                  isSelected
                    ? "text-white"
                    : "text-zinc-400 hover:text-zinc-100 hover:bg-white/[0.04]"
                }`}
              >
                {isSelected && (
                  <motion.div
                    layoutId="modrinthActiveTabPill"
                    transition={{ type: "spring", stiffness: 420, damping: 34 }}
                    className="absolute inset-0 rounded-lg bg-white/[0.09] border border-white/25 shadow-[0_0_16px_rgba(255,255,255,0.07)]"
                  />
                )}
                <TabIcon size={16} className={`relative z-10 ${isSelected ? "text-white" : "text-zinc-400"}`} />
                <span className="relative z-10">{tab.label}</span>
                {count !== undefined && (
                  <span
                    className={`relative z-10 ml-1 px-1.5 py-0.2 rounded-full text-[10px] font-mono font-semibold ${
                      isSelected
                        ? "bg-white/15 text-white border border-white/25"
                        : "bg-white/[0.04] text-zinc-400 border border-white/10"
                    }`}
                  >
                    {count}
                  </span>
                )}
              </button>
            );
          })}

          <div className="ml-auto text-xs text-zinc-500">
            {currentTab === "installed" ? (
              <span>{regularInstalledItems.length} user mods • Performance Engine</span>
            ) : isLoading ? (
              <span className="flex items-center gap-1.5 text-white">
                <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
                Loading...
              </span>
            ) : (
              <span>{formatNumber(totalHits)} results available</span>
            )}
          </div>
        </div>

        {/* Controls Bar for Browse vs Installed */}
        {currentTab !== "installed" ? (
          <div className="grid grid-cols-1 md:grid-cols-12 gap-3 items-center">
            {/* Search text input */}
            <div className="md:col-span-5 relative">
              <IconSearch size={18} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-zinc-400" />
              <input
                type="text"
                value={inputVal}
                onChange={(e) => setInputVal(e.target.value)}
                placeholder="Search by mod name, author, or keyword..."
                className="w-full pl-10 pr-10 py-2 rounded-lg bg-[#0b0b0f]/95 border border-white/10 text-white font-medium text-sm placeholder-zinc-500 focus:outline-none focus:border-white/35 focus:ring-2 focus:ring-white/10 transition-all"
              />
              {inputVal && (
                <button
                  onClick={() => setInputVal("")}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-zinc-500 hover:text-zinc-300 text-sm"
                >
                  ✕
                </button>
              )}
            </div>

            {/* Custom Cyber-Glass Minecraft Version Selector */}
            <div className="md:col-span-3 relative" ref={versionDropdownRef}>
              <button
                type="button"
                onClick={toggleVersionDropdown}
                className={`w-full flex items-center justify-between px-3.5 py-2 rounded-lg bg-zinc-900/80 border text-xs text-zinc-200 transition-all ${
                  isVersionDropdownOpen
                    ? "border-white/30 shadow-md ring-0"
                    : "border-white/10 hover:border-white/20"
                }`}
              >
                <span className="truncate">
                  {gameVersion ? `MC ${gameVersion}` : "All MC Versions"}
                </span>
                <span className={`text-[10px] text-zinc-400 ml-2 transition-transform duration-200 ${isVersionDropdownOpen ? "rotate-180 text-white" : ""}`}>
                  ▼
                </span>
              </button>

              {/* Version Popover Menu */}
              {isVersionDropdownOpen && (
                <div className="absolute left-0 top-full mt-2 w-72 max-h-80 rounded-lg bg-[#111114] border border-white/15 shadow-2xl backdrop-blur-2xl z-50 flex flex-col p-2">
                  <div className="p-1 mb-2">
                    <input
                      type="text"
                      autoFocus
                      placeholder="Filter version (e.g. 1.20)..."
                      value={versionSearch}
                      onChange={(e) => setVersionSearch(e.target.value)}
                      className="w-full px-3 py-1.5 rounded-lg bg-zinc-900 border border-white/10 text-xs text-zinc-200 placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
                    />
                  </div>

                  <div className="flex-1 overflow-y-auto space-y-1 custom-scrollbar max-h-56 pr-1">
                    <button
                      onClick={() => {
                        setGameVersion("");
                        setIsVersionDropdownOpen(false);
                      }}
                      className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-medium transition-all ${
                        !gameVersion
                          ? "bg-white/[0.08] text-white font-bold border border-white/20"
                          : "text-zinc-300 hover:bg-white/[0.06]"
                      }`}
                    >
                      All Minecraft Versions
                    </button>

                    {activeInstance && activeInstance.version && (
                      <button
                        onClick={() => {
                          setGameVersion(activeInstance.version);
                          setIsVersionDropdownOpen(false);
                        }}
                        className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-semibold transition-all flex items-center justify-between ${
                          gameVersion === activeInstance.version
                            ? "bg-white/[0.1] text-white font-bold border border-white/30"
                            : "bg-emerald-500/10 text-emerald-400 hover:bg-emerald-500/20 border border-emerald-500/20"
                        }`}
                      >
                        <span>★ Target: {activeInstance.version}</span>
                        <span className="text-[10px] uppercase font-mono">{activeInstance.name}</span>
                      </button>
                    )}

                    <div className="pt-1 border-t border-white/[0.06]">
                      {filteredVersions.length === 0 ? (
                        <div className="text-center py-3 text-xs text-zinc-500">
                          No matching version
                        </div>
                      ) : (
                        filteredVersions.map((v) => (
                          <button
                            key={v}
                            onClick={() => {
                              setGameVersion(v);
                              setIsVersionDropdownOpen(false);
                            }}
                            className={`w-full text-left px-3 py-1.5 rounded-lg text-xs transition-all ${
                              gameVersion === v
                                ? "bg-white/[0.1] text-white font-semibold border border-white/20"
                                : "text-zinc-300 hover:bg-white/[0.06]"
                            }`}
                          >
                            Minecraft {v}
                          </button>
                        ))
                      )}
                    </div>
                  </div>
                </div>
              )}
            </div>

            {/* Custom Cyber-Glass Loader Selector (or Universal Badge for Resource Packs / Shaders) */}
            {currentTab === "resourcepack" || currentTab === "shader" ? (
              <div className="md:col-span-2 flex items-center justify-center px-3.5 py-2 rounded-lg bg-zinc-900/50 border border-white/5 text-xs text-zinc-300 gap-2 select-none">
                <span className="w-1.5 h-1.5 rounded-full bg-white" />
                <span className="font-mono text-[11px]">
                  {currentTab === "shader" ? "Universal • Iris / Oculus / Any" : "Universal • Any Loader"}
                </span>
              </div>
            ) : (
            <div className="md:col-span-2 relative" ref={loaderDropdownRef}>
              <button
                type="button"
                onClick={toggleLoaderDropdown}
                className={`w-full flex items-center justify-between px-3.5 py-2 rounded-lg bg-zinc-900/80 border text-xs text-zinc-200 transition-all capitalize ${
                  isLoaderDropdownOpen
                    ? "border-white/30 shadow-md ring-0"
                    : "border-white/10 hover:border-white/20"
                }`}
              >
                <span className="truncate">
                  {loader ? loader : "All Loaders"}
                </span>
                <span className={`text-[10px] text-zinc-400 ml-2 transition-transform duration-200 ${isLoaderDropdownOpen ? "rotate-180 text-white" : ""}`}>
                  ▼
                </span>
              </button>

              {/* Loader Popover Menu */}
              {isLoaderDropdownOpen && (
                <div className="absolute left-0 top-full mt-2 w-56 rounded-lg bg-[#111114] border border-white/15 shadow-2xl backdrop-blur-2xl z-50 flex flex-col p-2 space-y-1">
                  <button
                    onClick={() => {
                      setLoader("");
                      setIsLoaderDropdownOpen(false);
                    }}
                    className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-medium transition-all ${
                      !loader
                        ? "bg-white/[0.08] text-white font-bold border border-white/20"
                        : "text-zinc-300 hover:bg-white/[0.06]"
                    }`}
                  >
                    All Loaders
                  </button>

                  {activeInstance && activeInstance.loader && activeInstance.loader !== "vanilla" && (
                    <button
                      onClick={() => {
                        setLoader(activeInstance.loader);
                        setIsLoaderDropdownOpen(false);
                      }}
                      className={`w-full text-left px-3 py-1.5 rounded-lg text-xs font-semibold transition-all flex items-center justify-between capitalize ${
                        loader.toLowerCase() === activeInstance.loader.toLowerCase()
                          ? "bg-white/[0.1] text-white font-bold border border-white/30"
                          : "bg-emerald-500/10 text-emerald-400 hover:bg-emerald-500/20 border border-emerald-500/20"
                      }`}
                    >
                      <span>★ Target: {activeInstance.loader}</span>
                    </button>
                  )}

                  <div className="pt-1 border-t border-white/[0.06] space-y-1">
                    {LOADERS.map((l) => (
                      <button
                        key={l}
                        onClick={() => {
                          setLoader(l);
                          setIsLoaderDropdownOpen(false);
                        }}
                        className={`w-full text-left px-3 py-1.5 rounded-lg text-xs transition-all capitalize ${
                          loader.toLowerCase() === l.toLowerCase()
                            ? "bg-white/[0.1] text-white font-semibold border border-white/20"
                            : "text-zinc-300 hover:bg-white/[0.06]"
                        }`}
                      >
                        {l}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
            )}

            {/* Custom Cyber-Glass Relevance (Sort) Selector */}
            <div className="md:col-span-2 relative" ref={sortDropdownRef}>
              <button
                type="button"
                onClick={toggleSortDropdown}
                className={`w-full flex items-center justify-between px-3.5 py-2 rounded-lg bg-zinc-900/80 border text-xs text-zinc-200 transition-all ${
                  isSortDropdownOpen
                    ? "border-white/30 shadow-md ring-0"
                    : "border-white/10 hover:border-white/20"
                }`}
              >
                <span className="truncate">
                  Sort: {SORT_OPTIONS.find((o) => o.id === sortOrder)?.label || "Relevance"}
                </span>
                <span className={`text-[10px] text-zinc-400 ml-2 transition-transform duration-200 ${isSortDropdownOpen ? "rotate-180 text-white" : ""}`}>
                  ▼
                </span>
              </button>

              {/* Sort Popover Menu */}
              {isSortDropdownOpen && (
                <div className="absolute right-0 top-full mt-2 w-56 rounded-lg bg-[#111114] border border-white/15 shadow-2xl backdrop-blur-2xl z-50 flex flex-col p-2 space-y-1">
                  {SORT_OPTIONS.map((opt) => (
                    <button
                      key={opt.id}
                      onClick={() => {
                        setSortOrder(opt.id);
                        setIsSortDropdownOpen(false);
                      }}
                      className={`w-full text-left px-3 py-1.5 rounded-lg text-xs transition-all ${
                        sortOrder === opt.id
                          ? "bg-white/[0.1] text-white font-semibold border border-white/20"
                          : "text-zinc-300 hover:bg-white/[0.06]"
                      }`}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>
        ) : (
          /* Controls Bar for Installed Content Tab */
          <div className="flex flex-col sm:flex-row items-center justify-between gap-3">
            <div className="flex items-center gap-1.5 p-1 rounded-lg bg-zinc-900/80 border border-white/10 text-white text-xs">
              {[
                { id: "all", label: "All Items" },
                { id: "mods", label: "Mods" },
                { id: "resourcepacks", label: "Resource Packs" },
                { id: "shaderpacks", label: "Shaders" },
                { id: "datapacks", label: "Data Packs" },
              ].map((cat) => (
                <button
                  key={cat.id}
                  onClick={() => setInstalledCategoryFilter(cat.id)}
                  className={`px-3 py-1 rounded-lg font-medium transition-all ${
                    installedCategoryFilter === cat.id
                      ? "bg-white/[0.08] text-white font-semibold border border-white/20 shadow-sm"
                      : "text-zinc-400 hover:text-zinc-200"
                  }`}
                >
                  {cat.label}
                </button>
              ))}
            </div>

            <div className="relative w-full sm:w-72">
              <IconSearch size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-zinc-500" />
              <input
                type="text"
                placeholder="Filter installed content..."
                value={installedSearch}
                onChange={(e) => setInstalledSearch(e.target.value)}
                className="w-full pl-9 pr-8 py-1.5 rounded-lg bg-zinc-900/80 border border-white/10 text-white text-xs text-zinc-200 placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
              />
              {installedSearch && (
                <button
                  onClick={() => setInstalledSearch("")}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 text-zinc-500 hover:text-zinc-300 text-xs"
                >
                  ✕
                </button>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Main Content Area (relative z-0 so header dropdowns overlay it without clipping) */}
      <div
        ref={parentRef}
        className="flex-1 w-full min-h-0 overflow-y-auto px-8 py-6 custom-scrollbar relative z-0"
      >
        {/* Browse Mode */}
        {currentTab !== "installed" ? (
          <>
            {searchError && (
              <div className="p-4 rounded-lg bg-rose-500/10 border border-rose-500/20 text-rose-400 text-sm mb-4">
                {searchError}
              </div>
            )}

            {isLoading && results.length === 0 ? (
              <div className="h-96 flex flex-col items-center justify-center text-center animate-fade-in">
                <KineticLoader
                  size={48}
                  label={`Loading ${
                    currentTab === "mod"
                      ? "Mods"
                      : currentTab === "modpack"
                      ? "Modpacks"
                      : currentTab === "resourcepack"
                      ? "Resource Packs"
                      : "Shader Packs"
                  }...`}
                  sublabel="Querying Modrinth repository & assets"
                />
              </div>
            ) : results.length === 0 && !isLoading ? (
              <div className="h-64 flex flex-col items-center justify-center text-center">
                <div className="w-16 h-16 rounded-lg bg-white/[0.04] border border-white/10 flex items-center justify-center text-zinc-500 mb-3">
                  <IconPackage size={32} />
                </div>
                <h3 className="text-sm font-semibold text-zinc-300">No content matches your filters</h3>
                <p className="text-xs text-zinc-500 mt-1 max-w-sm">
                  Try searching with fewer filters or checking for a different Minecraft version.
                </p>
              </div>
            ) : (
              <div
                style={{
                  height: `${rowVirtualizer.getTotalSize()}px`,
                  width: "100%",
                  position: "relative",
                }}
              >
                {rowVirtualizer.getVirtualItems().map((virtualRow) => {
                  const startIndex = virtualRow.index * columnsCount;
                  const rowHits = results.slice(startIndex, startIndex + columnsCount);

                  return (
                    <div
                      key={virtualRow.key}
                      data-index={virtualRow.index}
                      ref={rowVirtualizer.measureElement}
                      style={{
                        position: "absolute",
                        top: 0,
                        left: 0,
                        width: "100%",
                        transform: `translateY(${virtualRow.start}px)`,
                      }}
                      className="grid grid-cols-1 md:grid-cols-3 gap-4 pb-4"
                    >
                      {rowHits.map((hit, hitIdx) => {
                        const installed = isItemInstalled(hit);
                        const isThisInstalling = quickInstallingId === hit.project_id;

                        return (
                          <motion.div
                            key={hit.project_id}
                            initial={{ opacity: 0, y: 10 }}
                            animate={{ opacity: 1, y: 0 }}
                            transition={{
                              duration: 0.22,
                              delay: Math.min(hitIdx * 0.04, 0.14),
                              ease: [0.22, 1, 0.36, 1],
                            }}
                            whileHover={{ y: -2 }}
                            onClick={() => onSelectProject(hit)}
                            className={`group relative flex flex-col justify-between p-4 rounded-xl bg-[#0b0b0f]/95 hover:bg-[#121218] border transition-all duration-200 cursor-pointer shadow-md active:scale-[0.99] ${
                              installed
                                ? "border-white/25 hover:border-white/45 hover:shadow-[0_10px_24px_rgba(255,255,255,0.08)]"
                                : "border-white/[0.09] hover:border-white/25 hover:shadow-[0_10px_26px_rgba(0,0,0,0.55),0_0_16px_rgba(255,255,255,0.06)]"
                            }`}
                          >
                            {/* Top: Icon + Title + Author + 1-Click Custom Icon Install Button */}
                            <div>
                              <div className="flex items-start gap-3 mb-2.5">
                                {hit.icon_url ? (
                                  <img
                                    src={hit.icon_url}
                                    alt={hit.title}
                                    loading="lazy"
                                    className="w-11 h-11 rounded-lg object-cover bg-zinc-950 border border-white/10 shrink-0"
                                  />
                                ) : (
                                  <div className="w-11 h-11 rounded-lg bg-zinc-800 border border-white/10 flex items-center justify-center text-white font-bold text-base shrink-0">
                                    {hit.title.charAt(0)}
                                  </div>
                                )}

                                <div className="min-w-0 flex-1">
                                  <div className="flex items-center gap-1.5">
                                    <h4 className="text-sm font-extrabold tracking-tight text-white transition-colors truncate">
                                      {hit.title}
                                    </h4>
                                    {installed && (
                                      <span className="shrink-0 flex items-center gap-1 px-1.5 py-0.5 rounded-full text-[9px] font-bold bg-white/15 text-white border border-white/30">
                                        <IconCheck size={10} />
                                        Installed
                                      </span>
                                    )}
                                  </div>
                                  <p className="text-xs text-zinc-400 truncate">
                                    by <span className="text-zinc-200 font-semibold">{hit.author}</span>
                                  </p>
                                  <span className="text-[10px] font-medium text-zinc-500">
                                    Updated {formatRelativeTime(hit.date_modified)}
                                  </span>
                                </div>

                                {/* Custom 1-Click Install Button (No "Install" text - Pure Custom Icon) */}
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    handleQuickInstall(hit);
                                  }}
                                  disabled={isThisInstalling}
                                  title={
                                    installed
                                      ? "Reinstall / Update to Active Instance"
                                      : "1-Click Install to Active Instance"
                                  }
                                  className={`shrink-0 w-8 h-8 rounded-lg flex items-center justify-center transition-all shadow-md active:scale-90 ${
                                    isThisInstalling
                                      ? "bg-zinc-800 text-zinc-400 border border-white/20 cursor-wait"
                                      : installed
                                      ? "bg-white/15 hover:bg-white/25 text-white border border-white/30 hover:border-white/50"
                                      : "bg-white hover:bg-zinc-200 text-zinc-950 font-bold shadow-md shadow-white/15"
                                  }`}
                                >
                                  {isThisInstalling ? (
                                    <span className="w-3.5 h-3.5 rounded-full border-2 border-white border-t-transparent animate-spin inline-block" />
                                  ) : installed ? (
                                    <IconCheck size={15} />
                                  ) : (
                                    <IconInstall size={16} />
                                  )}
                                </button>
                              </div>

                              {/* Short Description */}
                              <p className="text-xs text-zinc-300/80 line-clamp-2 leading-relaxed mb-3">
                                {hit.description}
                              </p>
                            </div>

                            {/* Bottom Badges */}
                            <div className="pt-2.5 border-t border-white/[0.06] flex items-center justify-between text-[11px] text-zinc-400 font-medium">
                              {/* Downloads & Follows */}
                              <div className="flex items-center gap-3">
                                <span className="flex items-center gap-1 text-zinc-300">
                                  <IconDownload size={13} className="text-zinc-300" />
                                  {formatNumber(hit.downloads)}
                                </span>
                                <span className="flex items-center gap-1 text-zinc-300">
                                  <span className="text-zinc-200">★</span> {formatNumber(hit.follows)}
                                </span>
                              </div>

                              {/* Category / Loader pill */}
                              <div className="flex items-center gap-1">
                                {hit.categories.slice(0, 2).map((cat) => (
                                  <span
                                    key={cat}
                                    className="px-2 py-0.5 rounded bg-white/[0.06] border border-white/[0.10] text-[10px] font-semibold text-zinc-200 capitalize"
                                  >
                                    {cat}
                                  </span>
                                ))}
                              </div>
                            </div>
                          </motion.div>
                        );
                      })}
                    </div>
                  );
                })}
              </div>
            )}

            {/* Pagination / Load More Footer */}
            {results.length > 0 && (
              <div className="mt-8 pt-4 pb-8 border-t border-white/[0.08] flex flex-col items-center justify-center gap-3">
                <span className="text-xs text-zinc-400 font-medium">
                  Showing {results.length} of {formatNumber(totalHits)} available projects
                </span>

                {results.length < totalHits ? (
                  <button
                    onClick={() => searchProjects(false)}
                    disabled={isLoading}
                    className="flex items-center gap-2 px-6 py-2.5 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] border border-white/20 text-white font-semibold text-xs transition-all active:scale-[0.98] disabled:opacity-50"
                  >
                    {isLoading ? (
                      <>
                        <span className="w-2 h-2 rounded-full bg-emerald-400" />
                        <span>Loading more projects...</span>
                      </>
                    ) : (
                      <>
                        <IconDownload size={14} />
                        <span>Load More Results (+20)</span>
                      </>
                    )}
                  </button>
                ) : (
                  <span className="text-xs text-zinc-500 italic">
                    ✓ All matching projects loaded
                  </span>
                )}
              </div>
            )}
          </>
        ) : (
          /* Installed Content Tab View */
          <div>
            {!activeInstance ? (
              <div className="h-64 flex flex-col items-center justify-center text-center">
                <div className="w-16 h-16 rounded-lg bg-white/[0.04] border border-white/10 flex items-center justify-center text-zinc-500 mb-3">
                  <IconPackage size={32} />
                </div>
                <h3 className="text-sm font-semibold text-zinc-300">No active instance selected</h3>
                <p className="text-xs text-zinc-500 mt-1 max-w-sm">
                  Select or launch an instance from the Instances tab to view and manage its installed content.
                </p>
              </div>
            ) : (
              <div className="space-y-3">
                {/* Unified Flux Performance Engine Presentation */}
                {(installedCategoryFilter === "all" || installedCategoryFilter === "mods") && (
                  <div className="p-4 rounded-lg border border-white/10 bg-[#0e0e12] transition-all">
                    <div className="flex items-center justify-between gap-4">
                      <div className="flex items-center gap-3.5 min-w-0">
                        <div className="w-10 h-10 rounded-lg bg-white/[0.06] border border-white/10 flex items-center justify-center text-white shrink-0">
                          <IconBolt size={22} className={isEngineActive ? "text-white" : "text-zinc-500"} />
                        </div>
                        <div className="min-w-0">
                          <div className="flex items-center gap-2.5">
                            <h3 className="text-sm font-semibold text-white">Moon Performance Engine</h3>
                            <span className={`px-2 py-0.5 rounded-md text-[11px] font-medium border ${
                              isEngineActive
                                ? "bg-emerald-500/10 text-emerald-400 border-emerald-500/25"
                                : "bg-white/[0.05] text-zinc-400 border-white/10"
                            }`}>
                              {isEngineActive ? "Active" : "Paused"}
                            </span>
                          </div>
                          <p className="text-xs text-zinc-400 mt-0.5">
                            Rendering, lighting, memory, and network optimizations.
                          </p>
                        </div>
                      </div>

                      <div className="flex items-center gap-3 shrink-0">
                        <button
                          type="button"
                          onClick={handleToggleEngine}
                          className={`px-3 py-1.5 rounded-lg font-medium text-xs border transition-all ${
                            isEngineActive
                              ? "bg-white text-zinc-950 hover:bg-zinc-200"
                              : "bg-zinc-800/80 text-zinc-400 border-white/10 hover:border-white/20 hover:text-white"
                          }`}
                        >
                          {isEngineActive ? "Enabled" : "Disabled"}
                        </button>
                      </div>
                    </div>

                    {/* Expandable Powered By / Credits Row (Required Attribution) */}
                    <div className="mt-3.5 pt-3 border-t border-white/[0.08]">
                      <button
                        type="button"
                        onClick={() => setIsEngineCreditsOpen(!isEngineCreditsOpen)}
                        className="flex items-center gap-2 text-xs text-white/90 hover:text-white transition-colors w-full text-left font-medium"
                      >
                        <span className={`text-[9px] transition-transform duration-200 ${isEngineCreditsOpen ? "rotate-90" : ""}`}>▶</span>
                        <span>Powered by {FLUX_PERFORMANCE_MODS.length} Open Source Projects (Credits & Licenses)</span>
                      </button>

                      {isEngineCreditsOpen && (
                        <div className="mt-3 space-y-2 pl-3 border-l-2 border-white/20">
                          {FLUX_PERFORMANCE_MODS.map((mod) => (
                            <div key={mod.id} className="flex items-center justify-between gap-3 text-xs py-1.5 hover:bg-white/[0.02] rounded px-2">
                              <div className="min-w-0">
                                <div className="flex items-center gap-2">
                                  <span className="font-semibold text-zinc-200">{mod.name}</span>
                                  <span className="text-[10px] text-zinc-400">by {mod.author}</span>
                                  <span className={`px-1.5 py-0.2 rounded text-[9px] font-mono uppercase ${
                                    mod.license === "MIT"
                                      ? "bg-emerald-500/10 text-emerald-300 border border-emerald-500/20"
                                      : "bg-zinc-800 text-zinc-300 border border-white/10"
                                  }`}>
                                    {mod.license}
                                  </span>
                                </div>
                                <div className="text-[11px] text-zinc-400 truncate mt-0.5">{mod.description}</div>
                              </div>

                              <button
                                type="button"
                                onClick={() => handleOpenExternalUrl(mod.url)}
                                className="text-[11px] text-white hover:text-white underline font-mono shrink-0 ml-2"
                                title={`View ${mod.name} repository and license`}
                              >
                                Project ↗
                              </button>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>
                  </div>
                )}

                {/* Regular User Installed Items */}
                {isLoadingInstalled ? (
                  <div className="h-64 flex flex-col items-center justify-center text-center animate-fade-in">
                    <KineticLoader size={40} label="Reading installed files..." sublabel="Scanning instance folder" />
                  </div>
                ) : regularInstalledItems.length === 0 ? (
                  <div className="p-8 rounded-lg border border-white/[0.06] bg-white/[0.01] text-center">
                    <p className="text-xs text-zinc-400">
                      No additional user mods installed. All core optimizations are managed by Moon Performance Engine above.
                    </p>
                  </div>
                ) : (
                  <div className="space-y-2.5">
                    {regularInstalledItems.map((item) => (
                  <div
                    key={`${item.category}-${item.filename}`}
                    className={`p-3.5 rounded-lg border transition-all flex items-center justify-between gap-4 ${
                      item.enabled
                        ? "bg-zinc-900/60 border-white/[0.08] hover:border-white/20"
                        : "bg-zinc-950/40 border-white/[0.04] opacity-60"
                    }`}
                  >
                    <div className="flex items-center gap-3.5 min-w-0">
                      <div
                        className={`w-9 h-9 rounded-lg flex items-center justify-center shrink-0 border ${
                          item.enabled
                            ? "bg-white/[0.06] border border-white/10 text-white"
                            : "bg-zinc-800 border-white/10 text-zinc-500"
                        }`}
                      >
                        <IconPackage size={18} />
                      </div>

                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <h4 className="text-sm font-semibold text-zinc-200 truncate">
                            {item.display_name}
                          </h4>
                          {item.version_number && (
                            <span className="px-1.5 py-0.5 rounded text-[10px] font-mono bg-white/[0.06] text-white border border-white/10">
                              v{item.version_number}
                            </span>
                          )}
                          <span className="px-1.5 py-0.5 rounded text-[10px] uppercase font-mono bg-white/[0.06] text-zinc-400">
                            {item.category}
                          </span>
                        </div>

                        <div className="flex items-center gap-3 text-xs text-zinc-400 mt-0.5">
                          <span className="font-mono text-[11px] truncate max-w-xs">{item.filename}</span>
                          <span>•</span>
                          <span>{formatFileSize(item.file_size)}</span>
                          <span>•</span>
                          <span className="capitalize">{item.source}</span>
                        </div>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      {/* Toggle button */}
                      <button
                        onClick={() => handleToggleInstalled(item)}
                        className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                          item.enabled
                            ? "bg-emerald-500/20 text-emerald-300 border border-emerald-500/30 hover:bg-emerald-500/30"
                            : "bg-zinc-800 text-zinc-400 border border-white/10 hover:bg-zinc-700"
                        }`}
                      >
                        {item.enabled ? "Enabled" : "Disabled"}
                      </button>

                      {/* Remove button */}
                      <button
                        onClick={() => handleRemoveInstalled(item)}
                        className="p-2 rounded-lg text-zinc-400 hover:text-red-400 hover:bg-red-500/10 border border-transparent hover:border-red-500/20 transition-all"
                        title="Delete file"
                      >
                        <IconTrash size={16} />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    )}
  </div>
</div>
);
};
