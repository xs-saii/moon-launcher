import React, { useState, useMemo } from "react";
import { open as openBrowser } from "@tauri-apps/plugin-shell";
import {
  ProjectDetails,
  ProjectVersion,
  useModrinthStore,
} from "../../stores/useModrinthStore";
import {
  IconDownload,
  IconExternalLink,
  IconModrinth,
  IconCheck,
  IconTrash,
} from "../icons/NavIcons";
import { InstanceConfig } from "../instances/InstanceSettingsModal";
import { toast } from "../../stores/useToastStore";

interface ProjectDetailsModalProps {
  project: ProjectDetails;
  versions: ProjectVersion[];
  activeInstance: InstanceConfig | null;
  onClose: () => void;
  onInstallVersion: (version: ProjectVersion) => void;
}

export const ProjectDetailsModal: React.FC<ProjectDetailsModalProps> = ({
  project,
  versions,
  activeInstance,
  onClose,
  onInstallVersion,
}) => {
  const [activeTab, setActiveTab] = useState<"overview" | "versions" | "gallery">("overview");
  const [showAllVersions, setShowAllVersions] = useState(false);
  const [selectedGalleryIdx, setSelectedGalleryIdx] = useState(0);

  const { installedItems, removeInstalledItem } = useModrinthStore();
  const currentInstanceInstalled = activeInstance ? (installedItems[activeInstance.id] || []) : [];
  const installedItem = currentInstanceInstalled.find(
    (item) =>
      item.project_id === project.id ||
      item.display_name.toLowerCase() === project.title.toLowerCase() ||
      (project.slug && item.filename.toLowerCase().includes(project.slug.toLowerCase()))
  );

  const handleUninstall = async () => {
    if (!activeInstance || !installedItem) return;
    try {
      await removeInstalledItem(activeInstance.id, installedItem.category, installedItem.filename);
      toast.info(`Uninstalled ${installedItem.display_name}`);
    } catch (e) {
      toast.error(`Failed to uninstall: ${e}`);
    }
  };

  // Filter versions by active instance compatibility
  const { compatibleVersions, recommendedVersion } = useMemo(() => {
    if (!activeInstance) {
      return {
        compatibleVersions: versions,
        recommendedVersion: versions[0] || null,
      };
    }

    const isLoaderIndependent = project.project_type === "shader" || project.project_type === "resourcepack";
    const instMcVer = activeInstance.version;
    const instLoader = activeInstance.loader.toLowerCase();

    const compatible = versions.filter((v) => {
      const matchMc = isLoaderIndependent || v.game_versions.length === 0 || v.game_versions.includes(instMcVer);
      const matchLoader = isLoaderIndependent || instLoader === "vanilla" || v.loaders.includes(instLoader);
      return matchMc && matchLoader;
    });

    const finalCompatible = compatible.length > 0 ? compatible : versions;

    // Recommend: prefer 'release', then newest date
    const recommended =
      finalCompatible.find((v) => v.version_type === "release") ||
      finalCompatible[0] ||
      null;

    return { compatibleVersions: finalCompatible, recommendedVersion: recommended };
  }, [versions, activeInstance, project.project_type]);

  const displayedVersions = showAllVersions ? versions : compatibleVersions;

  const handleOpenExternal = async (url?: string) => {
    if (!url) return;
    try {
      await openBrowser(url);
    } catch {
      window.open(url, "_blank");
    }
  };

  const formatFileSize = (bytes: number) => {
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.round(bytes / 1024)} KB`;
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-6 bg-black/80 backdrop-blur-md animate-fade-in">
      <div className="relative w-full max-w-4xl max-h-[88vh] flex flex-col rounded-3xl bg-zinc-950/95 border border-white/10 shadow-2xl overflow-hidden text-zinc-100">
        {/* Modal Header */}
        <div className="px-8 pt-6 pb-4 border-b border-white/[0.06] bg-zinc-900/50">
          <div className="flex items-start justify-between gap-4">
            <div className="flex items-start gap-4">
              {project.icon_url ? (
                <img
                  src={project.icon_url}
                  alt={project.title}
                  className="w-16 h-16 rounded-lg object-cover bg-zinc-900 border border-white/10 shrink-0 shadow-lg"
                />
              ) : (
                <div className="w-14 h-14 rounded-lg bg-white/[0.06] border border-white/10 flex items-center justify-center text-white font-bold text-xl shrink-0">
                  {project.title.charAt(0)}
                </div>
              )}

              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-xl font-bold text-zinc-100 tracking-tight">{project.title}</h2>
                  <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold uppercase bg-white/[0.08] text-white border border-white/20">
                    {project.project_type}
                  </span>
                  {installedItem && (
                    <span className="flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-semibold bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                      <IconCheck size={11} />
                      Installed {installedItem.version_number ? `v${installedItem.version_number}` : ""}
                    </span>
                  )}
                </div>

                <p className="text-xs text-zinc-400 mt-0.5 max-w-xl">
                  {project.description}
                </p>

                {/* External links */}
                <div className="flex items-center gap-3 mt-2 text-xs text-zinc-400">
                  <button
                    onClick={() => handleOpenExternal(`https://modrinth.com/${project.project_type}/${project.slug}`)}
                    className="flex items-center gap-1 hover:text-emerald-400 transition-colors"
                  >
                    <IconModrinth size={13} />
                    <span>View on Modrinth</span>
                    <IconExternalLink size={11} />
                  </button>

                  {project.source_url && (
                    <button
                      onClick={() => handleOpenExternal(project.source_url)}
                      className="flex items-center gap-1 hover:text-white transition-colors"
                    >
                      <span>Source</span>
                      <IconExternalLink size={11} />
                    </button>
                  )}

                  {project.issues_url && (
                    <button
                      onClick={() => handleOpenExternal(project.issues_url)}
                      className="flex items-center gap-1 hover:text-white transition-colors"
                    >
                      <span>Issues</span>
                      <IconExternalLink size={11} />
                    </button>
                  )}

                  {project.license && (
                    <span className="text-zinc-500">
                      License: <span className="text-zinc-300">{project.license.name || project.license.id || "Custom"}</span>
                    </span>
                  )}
                </div>
              </div>
            </div>

            {/* Quick action button & close */}
            <div className="flex items-center gap-2">
              {installedItem && (
                <button
                  onClick={handleUninstall}
                  className="flex items-center gap-1.5 px-3 py-2 rounded-lg bg-red-500/15 hover:bg-red-500/25 border border-red-500/30 text-red-300 font-semibold text-xs transition-all"
                  title="Remove installed file from instance"
                >
                  <IconTrash size={14} />
                  <span>Uninstall</span>
                </button>
              )}

              {recommendedVersion && (
                <button
                  onClick={() => onInstallVersion(recommendedVersion)}
                  className="flex items-center gap-2 px-4 py-2 rounded-lg bg-gradient-to-r from-emerald-500 to-teal-500 hover:from-emerald-400 hover:to-teal-400 text-zinc-950 font-bold text-xs shadow-lg shadow-emerald-500/20 hover:scale-[1.02] active:scale-[0.98] transition-all"
                >
                  <IconDownload size={14} />
                  <span>{installedItem ? "Reinstall / Update" : "Install Recommended"}</span>
                </button>
              )}

              <button
                onClick={onClose}
                className="w-8 h-8 rounded-lg bg-white/[0.06] hover:bg-white/[0.12] text-zinc-400 hover:text-zinc-200 flex items-center justify-center transition-colors"
              >
                ✕
              </button>
            </div>
          </div>

          {/* Navigation Tabs */}
          <div className="flex items-center gap-2 mt-5">
            <button
              onClick={() => setActiveTab("overview")}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                activeTab === "overview"
                  ? "bg-white/10 text-white border border-white/20"
                  : "text-zinc-400 hover:text-zinc-200"
              }`}
            >
              Overview & Description
            </button>
            <button
              onClick={() => setActiveTab("versions")}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                activeTab === "versions"
                  ? "bg-white/10 text-white border border-white/20"
                  : "text-zinc-400 hover:text-zinc-200"
              }`}
            >
              Versions ({versions.length})
            </button>
            {project.gallery && project.gallery.length > 0 && (
              <button
                onClick={() => setActiveTab("gallery")}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                  activeTab === "gallery"
                    ? "bg-white/10 text-white border border-white/20"
                    : "text-zinc-400 hover:text-zinc-200"
                }`}
              >
                Gallery ({project.gallery.length})
              </button>
            )}
          </div>
        </div>

        {/* Modal Body */}
        <div className="flex-1 overflow-y-auto px-8 py-6 custom-scrollbar">
          {activeTab === "overview" && (
            <div className="space-y-6">
              {/* Recommended version callout card */}
              {recommendedVersion ? (
                <div className="p-4 rounded-lg bg-emerald-500/10 border border-emerald-500/25 flex items-center justify-between gap-4">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="w-2 h-2 rounded-full bg-emerald-400" />
                      <span className="text-xs font-bold text-emerald-400 uppercase tracking-wider">
                        Recommended Version for {activeInstance?.name || "Active Instance"}
                      </span>
                    </div>
                    <div className="text-sm font-semibold text-zinc-100 mt-1">
                      {recommendedVersion.name} ({recommendedVersion.version_number})
                    </div>
                    <div className="text-xs text-zinc-400 mt-0.5">
                      Supports MC {recommendedVersion.game_versions.join(", ")} • Loaders:{" "}
                      {recommendedVersion.loaders.join(", ")}
                    </div>
                  </div>

                  <button
                    onClick={() => onInstallVersion(recommendedVersion)}
                    className="px-4 py-2 rounded-lg bg-emerald-500 hover:bg-emerald-400 text-zinc-950 font-bold text-xs shadow-md transition-all shrink-0"
                  >
                    Install Now
                  </button>
                </div>
              ) : (
                <div className="p-4 rounded-lg bg-amber-500/10 border border-amber-500/25 text-amber-300 text-xs">
                  ⚠️ No exact version found matching your instance ({activeInstance?.loader} {activeInstance?.version}). Switch to the "Versions" tab to choose a compatible release.
                </div>
              )}

              {/* Description Body */}
              <div className="prose prose-invert prose-sm max-w-none text-zinc-300 whitespace-pre-wrap leading-relaxed font-sans text-xs">
                {project.body || project.description}
              </div>
            </div>
          )}

          {activeTab === "versions" && (
            <div className="space-y-4">
              {/* Header filter toggle */}
              <div className="flex items-center justify-between pb-2 border-b border-white/[0.06]">
                <div className="text-xs text-zinc-400">
                  {showAllVersions
                    ? `Showing all ${versions.length} versions (including incompatible)`
                    : `Showing ${compatibleVersions.length} compatible versions for ${activeInstance?.version || ""}`}
                </div>

                <label className="flex items-center gap-2 text-xs text-zinc-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={showAllVersions}
                    onChange={(e) => setShowAllVersions(e.target.checked)}
                    className="rounded bg-zinc-900 border-white/20 text-white focus:ring-0"
                  />
                  <span>Show all versions</span>
                </label>
              </div>

              {/* Version items list */}
              {displayedVersions.map((ver) => {
                const isRecommended = ver.id === recommendedVersion?.id;
                const primaryFile = ver.files.find((f) => f.primary) || ver.files[0];

                return (
                  <div
                    key={ver.id}
                    className={`p-4 rounded-lg border transition-all flex items-center justify-between gap-4 ${
                      isRecommended
                        ? "bg-emerald-500/10 border-emerald-500/30"
                        : "bg-zinc-900/60 border-white/[0.06] hover:border-white/20"
                    }`}
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-bold text-sm text-zinc-100">{ver.name}</span>
                        <span
                          className={`px-1.5 py-0.5 rounded text-[10px] font-semibold uppercase ${
                            ver.version_type === "release"
                              ? "bg-emerald-500/20 text-emerald-400 border border-emerald-500/30"
                              : ver.version_type === "beta"
                              ? "bg-amber-500/20 text-amber-400 border border-amber-500/30"
                              : "bg-red-500/20 text-red-400 border border-red-500/30"
                          }`}
                        >
                          {ver.version_type}
                        </span>
                        {isRecommended && (
                          <span className="px-1.5 py-0.5 rounded bg-emerald-500 text-zinc-950 font-bold text-[10px]">
                            Recommended
                          </span>
                        )}
                      </div>

                      <div className="flex items-center gap-3 text-xs text-zinc-400 mt-1">
                        <span>Ver: {ver.version_number}</span>
                        <span>•</span>
                        <span>
                          Loaders: {ver.loaders.length > 0 ? ver.loaders.join(", ") : (project.project_type === "shader" || project.project_type === "resourcepack" ? "Universal / Any" : "Universal")}
                        </span>
                        <span>•</span>
                        <span>MC: {ver.game_versions.slice(0, 3).join(", ")}</span>
                        {primaryFile && (
                          <>
                            <span>•</span>
                            <span>{formatFileSize(primaryFile.size)}</span>
                          </>
                        )}
                      </div>
                    </div>

                    <button
                      onClick={() => onInstallVersion(ver)}
                      className="px-3.5 py-1.5 rounded-lg bg-white text-zinc-950 hover:bg-zinc-200 border border-white/20 font-semibold text-xs transition-all shrink-0"
                    >
                      Install
                    </button>
                  </div>
                );
              })}
            </div>
          )}

          {activeTab === "gallery" && project.gallery && (
            <div className="space-y-4">
              {project.gallery[selectedGalleryIdx] && (
                <div className="rounded-lg overflow-hidden border border-white/10 bg-black/50 aspect-video flex items-center justify-center">
                  <img
                    src={project.gallery[selectedGalleryIdx].url}
                    alt={project.gallery[selectedGalleryIdx].title || "Gallery image"}
                    className="max-h-full max-w-full object-contain"
                  />
                </div>
              )}

              <div className="grid grid-cols-4 gap-3">
                {project.gallery.map((item, idx) => (
                  <button
                    key={item.url}
                    onClick={() => setSelectedGalleryIdx(idx)}
                    className={`rounded-lg overflow-hidden border aspect-video transition-all ${
                      selectedGalleryIdx === idx
                        ? "border-white/80 shadow-md"
                        : "border-white/10 opacity-60 hover:opacity-100"
                    }`}
                  >
                    <img src={item.url} alt="" className="w-full h-full object-cover" />
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
