import React, { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import { IconClose, IconSettings, IconFolder, IconTrash, IconDownload, FluxLogoSmall, IconAlertTriangle } from "../icons";
import { useDownloader } from "../../hooks/useDownloader";
import { isCompanionSupportedVersion } from "../../constants/companion";
import { toast } from "../../stores/useToastStore";
import { InstalledContentTab } from "./InstalledContentTab";
import { CrashReportViewer } from "../console/CrashReportViewer";

export interface InstanceConfig {
  id: string;
  name: string;
  version: string;
  loader: string;
  min_ram_mb: number;
  max_ram_mb: number;
  java_path: string | null;
  jvm_flags: string | null;
  created_at: number;
  enable_flux_mod?: boolean;
  last_played?: number | null;
}

interface InstanceSettingsModalProps {
  instance: InstanceConfig | null;
  isOpen: boolean;
  onClose: () => void;
  onUpdated: () => void;
  onDeleted: () => void;
}

const AIKAR_FLAGS =
  "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1";

export const InstanceSettingsModal: React.FC<InstanceSettingsModalProps> = ({
  instance,
  isOpen,
  onClose,
  onUpdated,
  onDeleted,
}) => {
  const [name, setName] = useState("");
  const [maxRamMb, setMaxRamMb] = useState(4096);
  const [minRamMb, setMinRamMb] = useState(2048);
  const [jvmPreset, setJvmPreset] = useState<"default" | "aikar" | "custom">("default");
  const [customFlags, setCustomFlags] = useState("");
  const [javaPath, setJavaPath] = useState("");
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [isDownloadingFiles, setIsDownloadingFiles] = useState(false);
  const [activeModalTab, setActiveModalTab] = useState<"general" | "content" | "crashes">("general");
  const [enableFluxMod, setEnableFluxMod] = useState<boolean>(true);
  const { progress } = useDownloader();

  useEffect(() => {
    if (instance) {
      setName(instance.name);
      setMaxRamMb(instance.max_ram_mb || 4096);
      setMinRamMb(instance.min_ram_mb || 2048);
      setJavaPath(instance.java_path || "");
      setEnableFluxMod(instance.enable_flux_mod !== false);

      if (instance.jvm_flags === AIKAR_FLAGS) {
        setJvmPreset("aikar");
        setCustomFlags(AIKAR_FLAGS);
      } else if (instance.jvm_flags && instance.jvm_flags.trim().length > 0) {
        setJvmPreset("custom");
        setCustomFlags(instance.jvm_flags);
      } else {
        setJvmPreset("default");
        setCustomFlags("");
      }
    }
  }, [instance, isOpen]);

  if (!instance) return null;

  const handlePresetChange = (preset: "default" | "aikar" | "custom") => {
    setJvmPreset(preset);
    if (preset === "aikar") {
      setCustomFlags(AIKAR_FLAGS);
    } else if (preset === "default") {
      setCustomFlags("");
    }
  };

  const handleSave = async () => {
    try {
      setIsSaving(true);
      const { invoke } = await import("@tauri-apps/api/core");

      const flags = jvmPreset === "aikar" ? AIKAR_FLAGS : jvmPreset === "custom" ? customFlags : null;

      const updated: InstanceConfig = {
        ...instance,
        name,
        min_ram_mb: minRamMb,
        max_ram_mb: maxRamMb,
        java_path: javaPath.trim().length > 0 ? javaPath.trim() : null,
        jvm_flags: flags,
        enable_flux_mod: enableFluxMod,
      };

      await invoke("update_instance_config", { config: updated });
      setStatusMsg("Settings saved!");
      onUpdated();
      setTimeout(() => {
        onClose();
        setIsSaving(false);
        setStatusMsg(null);
      }, 500);
    } catch (err: any) {
      setStatusMsg(`Error: ${err.toString()}`);
      setIsSaving(false);
    }
  };

  const handleDownloadFiles = async () => {
    try {
      setIsDownloadingFiles(true);
      setStatusMsg(`Verifying and downloading files for ${instance.name}...`);
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("download_instance_files", { id: instance.id });
      setStatusMsg("Instance client binaries and manifest verified & ready!");
      setTimeout(() => setStatusMsg(null), 3000);
    } catch (err: any) {
      setStatusMsg(`Download error: ${err.toString()}`);
    } finally {
      setIsDownloadingFiles(false);
    }
  };

  const handleOpenFolder = async () => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("open_instance_folder", { id: instance.id });
    } catch (err) {
      console.warn("Failed to open folder:", err);
    }
  };

  const handleDelete = async () => {
    const shouldDelete = window.confirm(
      `Are you sure you want to delete "${instance.name}"?\nThis will permanently remove the instance, installed mods, and local configs.`
    );
    if (!shouldDelete) return;

    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("delete_instance", { id: instance.id });
      toast.success(`Deleted instance "${instance.name}"`);
      onDeleted();
      onClose();
    } catch (err: any) {
      setStatusMsg(`Delete error: ${err.toString()}`);
    }
  };

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm">
          <motion.div
            initial={{ opacity: 0, scale: 0.95, y: 16 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 16 }}
            transition={{ type: "spring", stiffness: 350, damping: 28 }}
            className={`w-full ${activeModalTab !== "general" ? "max-w-4xl" : "max-w-xl"} transition-all duration-200`}
          >
            <GlassPanel className="p-6 border border-white/10 bg-zinc-950/90 backdrop-blur-2xl shadow-2xl space-y-6">
              {/* Header */}
              <div className="flex items-center justify-between border-b border-white/[0.06] pb-4">
                <div className="flex items-center gap-3">
                  <div className="w-9 h-9 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                    <IconSettings size={20} />
                  </div>
                  <div>
                    <h3 className="text-lg font-bold text-zinc-100">{instance.name}</h3>
                    <p className="text-xs text-zinc-400">
                      Configure memory, Java arguments, crash logs, and directories.
                    </p>
                  </div>
                </div>
                <button
                  onClick={onClose}
                  className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 transition-colors"
                >
                  <IconClose size={18} />
                </button>
              </div>

              {/* Tab selector */}
              <div className="flex items-center gap-2 border-b border-white/[0.06] pb-3">
                <button
                  type="button"
                  onClick={() => setActiveModalTab("general")}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all ${
                    activeModalTab === "general"
                      ? "bg-white/[0.12] text-white font-semibold border border-white/25 shadow-sm"
                      : "text-zinc-400 hover:text-zinc-200"
                  }`}
                >
                  General & Memory
                </button>
                <button
                  type="button"
                  onClick={() => setActiveModalTab("content")}
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold transition-all ${
                    activeModalTab === "content"
                      ? "bg-white/[0.12] text-white font-semibold border border-white/25 shadow-sm"
                      : "text-zinc-400 hover:text-zinc-200"
                  }`}
                >
                  Installed Content
                </button>
                <button
                  type="button"
                  onClick={() => setActiveModalTab("crashes")}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold transition-all ${
                    activeModalTab === "crashes"
                      ? "bg-red-500/20 text-red-300 border border-red-500/40"
                      : "text-zinc-400 hover:text-zinc-200"
                  }`}
                >
                  <IconAlertTriangle size={13} className="text-red-400" />
                  <span>Crash Logs</span>
                </button>
              </div>

              {activeModalTab === "crashes" ? (
                <div className="h-[480px] flex flex-col min-h-0">
                  <CrashReportViewer instanceId={instance.id} instanceName={instance.name} />
                </div>
              ) : activeModalTab === "content" ? (
                <InstalledContentTab instanceId={instance.id} />
              ) : (
                <>
                  {/* Name & Quick Actions */}
                  <div className="flex items-end gap-3">
                <div className="flex-1 space-y-1.5">
                  <label className="text-xs font-semibold text-zinc-300 uppercase tracking-wide">
                    Instance Name
                  </label>
                  <input
                    type="text"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-zinc-900/60 border border-white/10 text-sm text-zinc-200 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
                  />
                </div>
                <GlassButton variant="secondary" size="md" onClick={handleDownloadFiles} disabled={isDownloadingFiles} title="Download or verify Minecraft client jar">
                  <IconDownload size={16} />
                  <span>{isDownloadingFiles ? "Downloading..." : "Download Jar"}</span>
                </GlassButton>
                <GlassButton variant="secondary" size="md" onClick={handleOpenFolder} title="Open in Windows Explorer">
                  <IconFolder size={16} />
                  <span>Folder</span>
                </GlassButton>
              </div>

              {/* Flux Companion Mod Toggle Card */}
              {(() => {
                const isFluxModSupported = isCompanionSupportedVersion(instance.version);
                return (
                  <div className={`p-3.5 rounded-xl border flex items-center justify-between gap-3 ${
                    isFluxModSupported ? "bg-zinc-900/50 border-white/[0.08]" : "bg-amber-500/[0.04] border-amber-500/25"
                  }`}>
                    <div className="flex items-center gap-3">
                      <div className={`w-9 h-9 rounded-xl border flex items-center justify-center shrink-0 ${
                        isFluxModSupported
                          ? "bg-white/[0.08] border-white/20 text-white"
                          : "bg-amber-500/15 border-amber-500/30 text-amber-400"
                      }`}>
                        <FluxLogoSmall size={18} />
                      </div>
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="text-sm font-bold text-zinc-100">Moon Companion Mod</span>
                          {isFluxModSupported ? (
                            <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-emerald-500/15 text-emerald-400 border border-emerald-500/30 font-semibold flex items-center gap-1">
                              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
                              Moon Companion Available
                            </span>
                          ) : (
                            <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-amber-500/15 text-amber-400 border border-amber-500/30 font-semibold flex items-center gap-1">
                              <span className="w-1.5 h-1.5 rounded-full bg-amber-400" />
                              Unsupported
                            </span>
                          )}
                        </div>
                        <p className="text-xs text-zinc-400">
                          {isFluxModSupported
                            ? "Auto-injects in-game HUDs (FPS, CPS, Keystrokes, Coordinates), cinematic zoom, and custom main menu on launch."
                            : "Moon Companion Mod targets Minecraft 26.1–26.4, 1.21.x, and 1.16.x. This instance will launch in standard clean mode."}
                        </p>
                      </div>
                    </div>

                    {isFluxModSupported ? (
                      <button
                        type="button"
                        onClick={() => setEnableFluxMod(!enableFluxMod)}
                        className={`relative inline-flex h-6 w-11 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 ease-in-out focus:outline-none ${
                          enableFluxMod ? "bg-white shadow-md shadow-white/20" : "bg-zinc-800"
                        }`}
                        role="switch"
                        aria-checked={enableFluxMod}
                        title={enableFluxMod ? "Moon Mod will be injected on launch" : "Moon Mod injection disabled"}
                      >
                        <span
                          aria-hidden="true"
                          className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow ring-0 transition duration-200 ease-in-out ${
                            enableFluxMod ? "translate-x-5 bg-zinc-950" : "translate-x-0 bg-white"
                          }`}
                        />
                      </button>
                    ) : (
                      <span className="text-[11px] font-mono px-2 py-0.5 rounded bg-zinc-800 text-zinc-400 border border-zinc-700 select-none">
                        Disabled
                      </span>
                    )}
                  </div>
                );
              })()}

              {/* Live Download Progress if active in modal */}
              {isDownloadingFiles && (
                <div className="p-3.5 rounded-xl bg-zinc-900/60 border border-[var(--color-accent-mid)]/30 space-y-2">
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-semibold text-zinc-200">
                      {progress?.current_file ? `Streaming ${progress.current_file}` : "Downloading version files..."}
                    </span>
                    <span className="font-mono text-white font-bold">
                      {progress?.percent ? `${Math.round(progress.percent)}%` : "..."}
                    </span>
                  </div>
                  <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10">
                    <motion.div
                      className="h-full bg-white text-zinc-950 font-bold hover:bg-zinc-200 rounded-full"
                      initial={{ width: "2%" }}
                      animate={{ width: progress?.percent ? `${Math.max(2, progress.percent)}%` : "15%" }}
                      transition={{ ease: "easeOut", duration: 0.15 }}
                    />
                  </div>
                  <div className="text-[11px] font-mono text-zinc-400 flex justify-between">
                    <span>
                      {progress && progress.total_bytes > 0
                        ? `${(progress.downloaded_bytes / (1024 * 1024)).toFixed(1)} MB / ${(progress.total_bytes / (1024 * 1024)).toFixed(1)} MB`
                        : "Contacting Mojang CDN..."}
                    </span>
                    <span>
                      {progress && progress.speed_bps > 0
                        ? `${(progress.speed_bps / (1024 * 1024)).toFixed(2)} MB/s`
                        : ""}
                    </span>
                  </div>
                </div>
              )}

              {/* RAM Allocation Slider */}
              <div className="space-y-3 p-4 rounded-xl bg-zinc-900/40 border border-white/[0.06]">
                <div className="flex items-center justify-between">
                  <label className="text-xs font-semibold text-zinc-300 uppercase tracking-wide">
                    Allocated Memory (RAM)
                  </label>
                  <span className="font-mono text-xs font-bold text-white bg-white/[0.08] px-2.5 py-0.5 rounded-lg border border-white/15">
                    {Math.round(maxRamMb / 1024 * 10) / 10} GB ({maxRamMb} MB)
                  </span>
                </div>

                <input
                  type="range"
                  min={1024}
                  max={16384}
                  step={512}
                  value={maxRamMb}
                  onChange={(e) => setMaxRamMb(Number(e.target.value))}
                  className="w-full accent-white cursor-pointer"
                />

                <div className="flex items-center gap-2 pt-1">
                  {[2048, 4096, 6144, 8192, 12288].map((mb) => (
                    <button
                      key={mb}
                      type="button"
                      onClick={() => setMaxRamMb(mb)}
                      className={`px-2.5 py-1 rounded-lg text-xs font-mono transition-colors ${
                        maxRamMb === mb
                          ? "bg-white text-zinc-950 border border-white font-bold shadow-sm"
                          : "bg-white/[0.03] text-zinc-400 hover:text-zinc-200"
                      }`}
                    >
                      {mb / 1024}GB
                    </button>
                  ))}
                </div>
              </div>

              {/* JVM Presets */}
              <div className="space-y-2">
                <label className="text-xs font-semibold text-zinc-300 uppercase tracking-wide">
                  JVM GC Flag Preset
                </label>
                <div className="grid grid-cols-3 gap-2 text-xs">
                  {[
                    { id: "default", label: "Default" },
                    { id: "aikar", label: "Aikar's High-FPS" },
                    { id: "custom", label: "Custom Flags" },
                  ].map((p) => (
                    <button
                      key={p.id}
                      type="button"
                      onClick={() => handlePresetChange(p.id as any)}
                      className={`py-2 px-3 rounded-xl border text-center transition-all ${
                        jvmPreset === p.id
                          ? "bg-white/[0.12] text-white border-white/30 font-semibold shadow-sm"
                          : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-zinc-200"
                      }`}
                    >
                      {p.label}
                    </button>
                  ))}
                </div>

                {jvmPreset !== "default" && (
                  <textarea
                    rows={3}
                    value={customFlags}
                    onChange={(e) => setCustomFlags(e.target.value)}
                    readOnly={jvmPreset === "aikar"}
                    className="w-full px-3 py-2 rounded-xl bg-zinc-900/60 border border-white/10 font-mono text-[11px] text-zinc-300 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors resize-none mt-2"
                    placeholder="Enter custom JVM arguments..."
                  />
                )}
              </div>
            </>
          )}

          {statusMsg && (
                <div className="p-3 rounded-xl bg-white/[0.08] border border-white/20 text-xs font-mono text-white">
                  {statusMsg}
                </div>
              )}

              {/* Action Buttons */}
              <div className="flex items-center justify-between pt-3 border-t border-white/[0.06]">
                <GlassButton
                  variant="danger"
                  size="md"
                  onClick={handleDelete}
                >
                  <IconTrash size={16} />
                  <span>Delete</span>
                </GlassButton>

                <div className="flex items-center gap-3">
                  <GlassButton variant="ghost" size="md" onClick={onClose} disabled={isSaving}>
                    <span>Cancel</span>
                  </GlassButton>
                  <GlassButton variant="primary" size="md" onClick={handleSave} disabled={isSaving}>
                    <span>{isSaving ? "Saving..." : "Save Settings"}</span>
                  </GlassButton>
                </div>
              </div>
            </GlassPanel>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
};
