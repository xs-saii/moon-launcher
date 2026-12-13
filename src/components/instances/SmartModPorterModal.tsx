import React, { useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import { IconClose } from "../icons/WindowControls";
import {
  IconCheck,
  IconAlertTriangle,
  IconBolt,
  IconDownload,
  IconPackage,
} from "../icons/NavIcons";
import { toast } from "../../stores/useToastStore";

export interface PortedModCandidate {
  source_filename: string;
  mod_id: string;
  display_name: string;
  source_version: string | null;
  is_performance_engine_mod: boolean;
  status: "ready" | "already_installed" | "skipped_performance_engine" | "not_found";
  status_reason: string;
  target_version_id: string | null;
  target_version_number: string | null;
  target_filename: string | null;
  target_download_url: string | null;
  target_file_size: number | null;
  icon_url: string | null;
  project_id: string | null;
}

export interface PortScanResult {
  total_scanned: number;
  ready_count: number;
  skipped_performance_count: number;
  already_installed_count: number;
  unavailable_count: number;
  mods: PortedModCandidate[];
}

export interface PortInstallTarget {
  project_id: string;
  project_name: string;
  version_id: string;
  version_number: string;
  download_url: string;
  filename: string;
  sha1: string | null;
  icon_url: string | null;
}

interface SmartModPorterModalProps {
  isOpen: boolean;
  onClose: () => void;
  targetInstance: {
    id: string;
    name: string;
    version: string;
    loader: string;
  };
  allInstances: Array<{
    id: string;
    name: string;
    version: string;
    loader: string;
  }>;
  onSuccess?: () => void;
}

export const SmartModPorterModal: React.FC<SmartModPorterModalProps> = ({
  isOpen,
  onClose,
  targetInstance,
  allInstances,
  onSuccess,
}) => {
  const [sourceMode, setSourceMode] = useState<"instance" | "folder">("instance");
  const [selectedSourceInstanceId, setSelectedSourceInstanceId] = useState<string>("");
  const [customFolderPath, setCustomFolderPath] = useState<string>("");
  const [isScanning, setIsScanning] = useState(false);
  const [scanResult, setScanResult] = useState<PortScanResult | null>(null);
  const [selectedModIds, setSelectedModIds] = useState<Set<string>>(new Set());
  const [filterTab, setFilterTab] = useState<"all" | "ready" | "performance" | "unavailable">("all");
  const [isInstalling, setIsInstalling] = useState(false);
  const [installProgress, setInstallProgress] = useState<string | null>(null);

  // Other instances excluding current target
  const otherInstances = allInstances.filter((inst) => inst.id !== targetInstance.id);

  // Initialize selected instance if empty
  React.useEffect(() => {
    if (otherInstances.length > 0 && !selectedSourceInstanceId) {
      setSelectedSourceInstanceId(otherInstances[0].id);
    }
  }, [otherInstances, selectedSourceInstanceId]);

  const handleBrowseFolder = () => {
    const path = prompt("Enter or paste the path to your other launcher's mods folder:\n(e.g. C:\\Users\\...\\.minecraft\\mods)");
    if (path && path.trim()) {
      setCustomFolderPath(path.trim());
    }
  };

  const handleStartScan = async () => {
    setIsScanning(true);
    setScanResult(null);

    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const result = await invoke<PortScanResult>("port_scan_mods", {
        sourcePath: sourceMode === "folder" ? customFolderPath : null,
        sourceInstanceId: sourceMode === "instance" ? selectedSourceInstanceId : null,
        targetInstanceId: targetInstance.id,
      });

      setScanResult(result);

      // Pre-select all 'ready' mods
      const readyIds = new Set<string>();
      result.mods.forEach((m) => {
        if (m.status === "ready") {
          readyIds.add(m.mod_id);
        }
      });
      setSelectedModIds(readyIds);

      toast.success(`Scanned ${result.total_scanned} mods. ${result.ready_count} ready to port!`);
    } catch (e: any) {
      toast.error(`Mod scan failed: ${e?.message || e}`);
    } finally {
      setIsScanning(false);
    }
  };

  const toggleSelectMod = (modId: string) => {
    setSelectedModIds((prev) => {
      const next = new Set(prev);
      if (next.has(modId)) {
        next.delete(modId);
      } else {
        next.add(modId);
      }
      return next;
    });
  };

  const handleSelectAll = (select: boolean) => {
    if (!scanResult) return;
    if (select) {
      const next = new Set<string>();
      scanResult.mods.forEach((m) => {
        if (m.status === "ready") next.add(m.mod_id);
      });
      setSelectedModIds(next);
    } else {
      setSelectedModIds(new Set());
    }
  };

  const handleInstallSelected = async () => {
    if (!scanResult) return;
    const targets: PortInstallTarget[] = [];

    scanResult.mods.forEach((m) => {
      if (selectedModIds.has(m.mod_id) && m.status === "ready" && m.target_download_url && m.target_filename && m.target_version_id) {
        targets.push({
          project_id: m.project_id || m.mod_id,
          project_name: m.display_name,
          version_id: m.target_version_id,
          version_number: m.target_version_number || "latest",
          download_url: m.target_download_url,
          filename: m.target_filename,
          sha1: null,
          icon_url: m.icon_url,
        });
      }
    });

    if (targets.length === 0) {
      toast.info("No compatible mods selected for installation.");
      return;
    }

    setIsInstalling(true);
    setInstallProgress(`Porting & downloading ${targets.length} mods to ${targetInstance.version}...`);

    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const installedCount = await invoke<number>("port_install_mods", {
        targetInstanceId: targetInstance.id,
        targets,
      });

      toast.success(`Successfully ported ${installedCount} mods to ${targetInstance.name}!`);
      if (onSuccess) onSuccess();
      onClose();
    } catch (e: any) {
      toast.error(`Port failed: ${e?.message || e}`);
    } finally {
      setIsInstalling(false);
      setInstallProgress(null);
    }
  };

  if (!isOpen) return null;

  const filteredMods = scanResult
    ? scanResult.mods.filter((m) => {
        if (filterTab === "ready") return m.status === "ready";
        if (filterTab === "performance") return m.status === "skipped_performance_engine";
        if (filterTab === "unavailable") return m.status === "not_found";
        return true;
      })
    : [];

  return (
    <AnimatePresence>
      <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/75 backdrop-blur-md">
        <motion.div
          initial={{ opacity: 0, scale: 0.95, y: 10 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.95, y: 10 }}
          transition={{ duration: 0.2 }}
          className="w-full max-w-3xl"
        >
          <GlassPanel className="p-6 border border-white/10 shadow-2xl flex flex-col max-h-[85vh] bg-[#0c0c0f]">
            {/* Header */}
            <div className="flex items-center justify-between pb-4 border-b border-white/10 shrink-0">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                  <IconBolt size={22} />
                </div>
                <div>
                  <h2 className="text-base font-bold text-white flex items-center gap-2">
                    <span>Smart Mod Porter</span>
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded-full bg-white/[0.08] text-white border border-white/10">
                      Target: {targetInstance.loader} {targetInstance.version}
                    </span>
                  </h2>
                  <p className="text-xs text-zinc-400">
                    Scan mods from another version or folder. Resolves clean 1.21.11 Fabric builds & avoids the 7 core performance mods.
                  </p>
                </div>
              </div>

              <button
                onClick={onClose}
                className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 transition-colors"
              >
                <IconClose size={16} />
              </button>
            </div>

            {/* Source Selection Section */}
            <div className="pt-4 pb-3 space-y-3 shrink-0">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setSourceMode("instance")}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all border ${
                    sourceMode === "instance"
                      ? "bg-white/[0.1] text-white border-white/25"
                      : "bg-white/[0.03] text-zinc-400 border-white/5 hover:text-white"
                  }`}
                >
                  From Another Flux Instance
                </button>
                <button
                  type="button"
                  onClick={() => setSourceMode("folder")}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all border ${
                    sourceMode === "folder"
                      ? "bg-white/[0.1] text-white border-white/25"
                      : "bg-white/[0.03] text-zinc-400 border-white/5 hover:text-white"
                  }`}
                >
                  Select Other Launcher Folder
                </button>
              </div>

              {sourceMode === "instance" ? (
                <div className="flex items-center gap-3">
                  <div className="flex-1">
                    <label className="text-[11px] font-bold text-zinc-300 block mb-1">
                      Choose Source Instance to Copy Mods From:
                    </label>
                    <select
                      value={selectedSourceInstanceId}
                      onChange={(e) => setSelectedSourceInstanceId(e.target.value)}
                      className="w-full bg-[#09090b] border border-white/10 rounded-xl px-3 py-2 text-xs text-white font-mono focus:outline-none focus:border-white/40"
                    >
                      {otherInstances.length === 0 ? (
                        <option value="">No other instances found</option>
                      ) : (
                        otherInstances.map((inst) => (
                          <option key={inst.id} value={inst.id}>
                            {inst.name} ({inst.loader} {inst.version})
                          </option>
                        ))
                      )}
                    </select>
                  </div>
                  <div className="pt-5">
                    <GlassButton
                      size="sm"
                      variant="primary"
                      onClick={handleStartScan}
                      disabled={isScanning || !selectedSourceInstanceId}
                    >
                      {isScanning ? "Scanning..." : "Scan & Match Mods"}
                    </GlassButton>
                  </div>
                </div>
              ) : (
                <div className="space-y-2">
                  <label className="text-[11px] font-bold text-zinc-300 block">
                    Path to Other Mods Folder (.minecraft/mods, Prism, CurseForge):
                  </label>
                  <div className="flex items-center gap-2">
                    <input
                      type="text"
                      placeholder="C:\Users\...\AppData\Roaming\.minecraft\mods"
                      value={customFolderPath}
                      onChange={(e) => setCustomFolderPath(e.target.value)}
                      className="flex-1 bg-[#09090b] border border-white/10 rounded-xl px-3 py-2 text-xs text-white font-mono placeholder-zinc-600 focus:outline-none focus:border-white/40"
                    />
                    <GlassButton size="sm" variant="secondary" onClick={handleBrowseFolder}>
                      Browse Folder
                    </GlassButton>
                    <GlassButton
                      size="sm"
                      variant="primary"
                      onClick={handleStartScan}
                      disabled={isScanning || !customFolderPath.trim()}
                    >
                      {isScanning ? "Scanning..." : "Scan & Match"}
                    </GlassButton>
                  </div>
                </div>
              )}
            </div>

            {/* Results Body */}
            <div className="flex-1 overflow-y-auto min-h-[260px] py-2 border-t border-white/10 space-y-3 custom-scrollbar">
              {isScanning ? (
                <div className="h-64 flex flex-col items-center justify-center space-y-3 text-center">
                  <div className="w-8 h-8 rounded-full border-2 border-white border-t-transparent animate-spin" />
                  <div className="text-xs font-mono text-white">
                    Scanning source mods & resolving {targetInstance.version} builds on Modrinth...
                  </div>
                  <div className="text-[11px] text-zinc-500">
                    Filtering out the 7 core performance mods managed by Flux
                  </div>
                </div>
              ) : !scanResult ? (
                <div className="h-64 flex flex-col items-center justify-center text-center p-6 space-y-2">
                  <IconPackage size={36} className="text-zinc-600 mb-1" />
                  <div className="text-xs font-bold text-zinc-300">
                    Ready to Scan & Port Mods
                  </div>
                  <p className="text-[11px] text-zinc-500 max-w-md">
                    Select a source instance or paste a mod folder above. Moon will automatically match each mod to a 1.21.11 Fabric release and exclude duplicates of the 7 performance mods.
                  </p>
                </div>
              ) : (
                <div className="space-y-3">
                  {/* Category Pills & Select All Header */}
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 bg-black/40 p-2.5 rounded-xl border border-white/5">
                    <div className="flex items-center gap-1.5 flex-wrap text-xs">
                      <button
                        onClick={() => setFilterTab("all")}
                        className={`px-2.5 py-1 rounded-lg font-mono text-[11px] transition-all ${
                          filterTab === "all"
                            ? "bg-white/15 text-white font-bold"
                            : "text-zinc-400 hover:text-white"
                        }`}
                      >
                        All ({scanResult.total_scanned})
                      </button>
                      <button
                        onClick={() => setFilterTab("ready")}
                        className={`px-2.5 py-1 rounded-lg font-mono text-[11px] transition-all ${
                          filterTab === "ready"
                            ? "bg-emerald-500/20 text-emerald-300 border border-emerald-500/30 font-bold"
                            : "text-emerald-400/80 hover:text-emerald-300"
                        }`}
                      >
                        Ready ({scanResult.ready_count})
                      </button>
                      <button
                        onClick={() => setFilterTab("performance")}
                        className={`px-2.5 py-1 rounded-lg font-mono text-[11px] transition-all ${
                          filterTab === "performance"
                            ? "bg-white/[0.08] text-white border border-white/10 font-bold"
                            : "text-zinc-300/80 hover:text-white"
                        }`}
                      >
                        ⚡ 7 Performance Mods ({scanResult.skipped_performance_count})
                      </button>
                      <button
                        onClick={() => setFilterTab("unavailable")}
                        className={`px-2.5 py-1 rounded-lg font-mono text-[11px] transition-all ${
                          filterTab === "unavailable"
                            ? "bg-amber-500/20 text-amber-300 border border-amber-500/30 font-bold"
                            : "text-amber-400/80 hover:text-amber-300"
                        }`}
                      >
                        Unavailable ({scanResult.unavailable_count})
                      </button>
                    </div>

                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => handleSelectAll(true)}
                        className="text-[11px] text-white hover:underline font-mono"
                      >
                        Select All Ready
                      </button>
                      <span className="text-zinc-600">•</span>
                      <button
                        onClick={() => handleSelectAll(false)}
                        className="text-[11px] text-zinc-400 hover:underline font-mono"
                      >
                        Deselect All
                      </button>
                    </div>
                  </div>

                  {/* Scanned Mods List */}
                  <div className="space-y-2">
                    {filteredMods.length === 0 ? (
                      <div className="py-8 text-center text-xs text-zinc-500 font-mono">
                        No mods match this filter.
                      </div>
                    ) : (
                      filteredMods.map((mod) => {
                        const isSelected = selectedModIds.has(mod.mod_id);
                        const isReady = mod.status === "ready";
                        const isPerf = mod.status === "skipped_performance_engine";
                        const isUnavailable = mod.status === "not_found";
                        const isInstalled = mod.status === "already_installed";

                        return (
                          <div
                            key={mod.source_filename}
                            className={`p-3 rounded-xl border transition-all flex items-center justify-between gap-3 ${
                              isPerf
                                ? "bg-white/[0.03] border-white/10 text-zinc-300"
                                : isReady
                                ? isSelected
                                  ? "bg-emerald-950/25 border-emerald-500/40 text-zinc-200"
                                  : "bg-white/[0.02] border-white/5 hover:border-white/10"
                                : isUnavailable
                                ? "bg-amber-950/15 border-amber-500/20 text-zinc-400"
                                : "bg-white/[0.02] border-white/5 opacity-75"
                            }`}
                          >
                            <div className="flex items-center gap-3 min-w-0">
                              {/* Checkbox for ready mods */}
                              {isReady ? (
                                <input
                                  type="checkbox"
                                  checked={isSelected}
                                  onChange={() => toggleSelectMod(mod.mod_id)}
                                  className="w-4 h-4 rounded accent-white cursor-pointer shrink-0"
                                />
                              ) : isPerf ? (
                                <span className="w-4 h-4 flex items-center justify-center text-zinc-300 font-bold shrink-0">
                                  ⚡
                                </span>
                              ) : isUnavailable ? (
                                <IconAlertTriangle size={15} className="text-amber-400 shrink-0" />
                              ) : (
                                <IconCheck size={15} className="text-zinc-500 shrink-0" />
                              )}

                              <div className="min-w-0">
                                <div className="flex items-center gap-2 flex-wrap">
                                  <span className="font-bold text-xs text-white truncate">
                                    {mod.display_name}
                                  </span>
                                  {mod.source_version && (
                                    <span className="text-[10px] font-mono text-zinc-400 bg-black/40 px-1.5 py-0.5 rounded border border-white/5">
                                      Source: {mod.source_version}
                                    </span>
                                  )}
                                  {isPerf && (
                                    <span className="px-2 py-0.5 rounded text-[9px] font-mono font-bold bg-white/[0.08] text-white border border-white/10">
                                      Moon Performance Engine
                                    </span>
                                  )}
                                  {isReady && (
                                    <span className="px-2 py-0.5 rounded text-[9px] font-mono font-bold bg-emerald-500/20 text-emerald-300 border border-emerald-500/30">
                                      ➔ {mod.target_version_number || "Compatible"}
                                    </span>
                                  )}
                                  {isInstalled && (
                                    <span className="px-2 py-0.5 rounded text-[9px] font-mono bg-white/5 text-zinc-400">
                                      Already Installed
                                    </span>
                                  )}
                                </div>

                                <div className="text-[11px] font-mono mt-0.5 truncate text-zinc-400">
                                  {isPerf ? (
                                    <span className="text-zinc-300 font-sans">
                                      {mod.status_reason}
                                    </span>
                                  ) : isReady ? (
                                    <span className="text-emerald-400/90">
                                      Target file: {mod.target_filename}
                                    </span>
                                  ) : (
                                    <span className="text-zinc-500">
                                      {mod.status_reason}
                                    </span>
                                  )}
                                </div>
                              </div>
                            </div>

                            {/* Right Status Indicator */}
                            <div className="text-right shrink-0">
                              {isReady ? (
                                <button
                                  type="button"
                                  onClick={() => toggleSelectMod(mod.mod_id)}
                                  className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all ${
                                    isSelected
                                      ? "bg-emerald-500/20 text-emerald-300 border border-emerald-500/40"
                                      : "bg-white/5 text-zinc-400 hover:text-white"
                                  }`}
                                >
                                  {isSelected ? "Selected ✓" : "Exclude"}
                                </button>
                              ) : isPerf ? (
                                <span className="text-[10px] font-mono text-zinc-300 px-2 py-1 rounded bg-white/[0.06] border border-white/10 font-bold">
                                  Skipped
                                </span>
                              ) : (
                                <span className="text-[10px] font-mono text-zinc-500 px-2 py-1 rounded bg-black/40">
                                  Ignored
                                </span>
                              )}
                            </div>
                          </div>
                        );
                      })
                    )}
                  </div>
                </div>
              )}
            </div>

            {/* Modal Footer with Action Buttons */}
            <div className="pt-4 mt-2 border-t border-white/10 flex flex-col sm:flex-row items-center justify-between gap-3 shrink-0">
              <div className="text-xs text-zinc-400 font-mono">
                {scanResult ? (
                  <span>
                    Selected: <strong className="text-white">{selectedModIds.size}</strong> mods to install
                  </span>
                ) : (
                  <span>Select an instance or folder above</span>
                )}
              </div>

              <div className="flex items-center gap-2">
                <GlassButton variant="ghost" size="sm" onClick={onClose} disabled={isInstalling}>
                  Cancel
                </GlassButton>

                {scanResult && scanResult.ready_count > 0 && (
                  <GlassButton
                    variant="primary"
                    size="sm"
                    onClick={handleInstallSelected}
                    disabled={isInstalling || selectedModIds.size === 0}
                  >
                    {isInstalling ? (
                      installProgress || "Downloading Mods..."
                    ) : (
                      <>
                        <IconDownload size={15} />
                        <span>Port & Install {selectedModIds.size} Compatible Mods</span>
                      </>
                    )}
                  </GlassButton>
                )}
              </div>
            </div>
          </GlassPanel>
        </motion.div>
      </div>
    </AnimatePresence>
  );
};
