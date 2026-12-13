import React, { useState, useEffect, useRef } from "react";
import { motion } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import {
  IconArrowLeft,
  IconPlay,
  IconSettings,
  IconFolder,
  IconTrash,
  IconDownload,
  FluxLogoSmall,
  IconAlertTriangle,
  IconPackage,
  IconTerminal,
  IconCheck,
} from "../icons";
import { useDownloader } from "../../hooks/useDownloader";
import { isCompanionSupportedVersion } from "../../constants/companion";
import { toast } from "../../stores/useToastStore";
import { InstalledContentTab } from "./InstalledContentTab";
import { CrashReportViewer } from "../console/CrashReportViewer";
import { InstanceConfig } from "./InstanceSettingsModal";

interface InstanceConfigViewProps {
  instance: InstanceConfig;
  onBack: () => void;
  onUpdated: () => void;
  onDeleted: () => void;
  onLaunch?: () => void;
  isLaunching?: boolean;
  isRunning?: boolean;
}

const AIKAR_FLAGS =
  "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1";

export const InstanceConfigView: React.FC<InstanceConfigViewProps> = ({
  instance,
  onBack,
  onUpdated,
  onDeleted,
  onLaunch,
  isLaunching = false,
  isRunning = false,
}) => {
  const [name, setName] = useState(instance.name);
  const [maxRamMb, setMaxRamMb] = useState(instance.max_ram_mb || 4096);
  const [minRamMb, setMinRamMb] = useState(instance.min_ram_mb || 2048);
  const [jvmPreset, setJvmPreset] = useState<"default" | "aikar" | "custom">("default");
  const [customFlags, setCustomFlags] = useState("");
  const [javaPath, setJavaPath] = useState(instance.java_path || "");
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [isDownloadingFiles, setIsDownloadingFiles] = useState(false);
  const [activeTab, setActiveTab] = useState<"general" | "jvm" | "content" | "crashes">("general");
  const [enableFluxMod, setEnableFluxMod] = useState<boolean>(instance.enable_flux_mod !== false);
  const { progress } = useDownloader();
  const contentBodyRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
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
  }, [instance]);

  const handlePresetChange = (preset: "default" | "aikar" | "custom") => {
    setJvmPreset(preset);
    if (preset === "aikar") {
      setCustomFlags(AIKAR_FLAGS);
    } else if (preset === "default") {
      setCustomFlags("");
    }
  };

  const hasUnsavedChanges =
    name !== instance.name ||
    maxRamMb !== (instance.max_ram_mb || 4096) ||
    javaPath !== (instance.java_path || "") ||
    enableFluxMod !== (instance.enable_flux_mod !== false) ||
    (jvmPreset === "aikar" && instance.jvm_flags !== AIKAR_FLAGS) ||
    (jvmPreset === "custom" && customFlags !== (instance.jvm_flags || "")) ||
    (jvmPreset === "default" && !!instance.jvm_flags);

  const handleSave = async () => {
    try {
      setIsSaving(true);
      const { invoke } = await import("@tauri-apps/api/core");

      const resolvedFlags =
        jvmPreset === "aikar"
          ? AIKAR_FLAGS
          : jvmPreset === "custom"
          ? customFlags.trim()
          : "";

      const updated = {
        ...instance,
        name: name.trim(),
        min_ram_mb: minRamMb,
        max_ram_mb: maxRamMb,
        jvm_flags: resolvedFlags || null,
        java_path: javaPath.trim() || null,
        enable_flux_mod: enableFluxMod,
      };

      await invoke("update_instance_config", { config: updated });

      toast.success("Instance settings saved successfully");
      onUpdated();
    } catch (err: any) {
      console.error("Save failed:", err);
      toast.error(`Save failed: ${err}`);
    } finally {
      setIsSaving(false);
    }
  };

  const handleOpenFolder = async () => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("open_instance_folder", { id: instance.id });
    } catch (err: any) {
      toast.error(`Could not open folder: ${err}`);
    }
  };

  const handleDownloadFiles = async () => {
    try {
      setIsDownloadingFiles(true);
      setStatusMsg("Ensuring instance files and assets...");
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("download_instance_files", { id: instance.id });
      toast.success("Instance verification complete!");
      setStatusMsg(null);
    } catch (err: any) {
      toast.error(`Verification error: ${err}`);
      setStatusMsg(`Error: ${err}`);
    } finally {
      setIsDownloadingFiles(false);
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
      toast.success(`Instance "${instance.name}" deleted.`);
      onDeleted();
    } catch (err: any) {
      toast.error(`Delete failed: ${err}`);
    }
  };

  return (
    <motion.div
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, y: 6 }}
      transition={{ duration: 0.16 }}
      className="w-full h-full flex flex-col bg-[#09090b] text-zinc-100 overflow-hidden select-none"
    >
      {/* 1. Header Bar */}
      <div className="shrink-0 px-6 py-4 border-b border-white/[0.08] bg-[#0e0f14] flex items-center justify-between z-10 gap-4">
        <div className="flex items-center gap-3.5 min-w-0 flex-1 pr-2">
          <button
            type="button"
            onClick={() => {
              if (hasUnsavedChanges && !window.confirm("You have unsaved changes. Leave without saving?")) {
                return;
              }
              onBack();
            }}
            className="w-9 h-9 rounded-xl flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/[0.08] active:scale-95 transition-all cursor-pointer border border-white/[0.08] shrink-0"
            title="Return to Play"
          >
            <IconArrowLeft size={18} />
          </button>

          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-2.5">
              <h2 className="text-lg font-bold text-white truncate max-w-sm">
                {name || instance.name}
              </h2>
              <span className="text-[11px] font-medium px-2 py-0.5 rounded-md bg-white/[0.07] text-zinc-200 border border-white/10 shrink-0 whitespace-nowrap">
                {instance.loader === "vanilla" ? "Vanilla" : "Fabric"} {instance.version}
              </span>
            </div>
            <p className="text-xs text-zinc-400 mt-0.5 truncate">
              Play / <span className="text-zinc-300">{instance.name}</span>
            </p>
          </div>
        </div>

        {/* Action Controls (Always single line, no text wrapping) */}
        <div className="flex items-center gap-2 shrink-0">
          {onLaunch && (
            <GlassButton
              variant="primary"
              size="sm"
              onClick={onLaunch}
              disabled={isLaunching || isRunning}
              title={isRunning ? "Instance is already running" : "Launch this instance now"}
              className="bg-white hover:bg-zinc-200 text-zinc-950 font-bold border-none whitespace-nowrap px-3.5 py-1.5"
            >
              <IconPlay size={14} className="fill-current" />
              <span>{isRunning ? "Running" : isLaunching ? "Launching..." : "Play Now"}</span>
            </GlassButton>
          )}

          <GlassButton
            variant="secondary"
            size="sm"
            onClick={handleDownloadFiles}
            disabled={isDownloadingFiles}
            title="Download or verify Minecraft client jar from Mojang CDN"
            className="whitespace-nowrap px-3 py-1.5"
          >
            <IconDownload size={14} />
            <span>{isDownloadingFiles ? "Verifying..." : "Verify Jar"}</span>
          </GlassButton>

          <GlassButton
            variant="secondary"
            size="sm"
            onClick={handleOpenFolder}
            title="Open instance folder in Windows Explorer"
            className="whitespace-nowrap px-3 py-1.5"
          >
            <IconFolder size={14} />
            <span>Open Folder</span>
          </GlassButton>

          <GlassButton
            variant="danger"
            size="sm"
            onClick={handleDelete}
            title="Delete this Minecraft instance"
            className="whitespace-nowrap px-3 py-1.5"
          >
            <IconTrash size={14} />
            <span>Delete Instance</span>
          </GlassButton>
        </div>
      </div>

      {/* 2. Sub-Navigation Tabs Bar */}
      <div className="shrink-0 px-6 pt-3 pb-0 border-b border-white/[0.08] bg-[#0e1015] flex items-center gap-2">
        {[
          { id: "general", label: "General & Memory", icon: IconSettings },
          { id: "jvm", label: "Java & JVM Flags", icon: IconTerminal },
          { id: "content", label: "Installed Content", icon: IconPackage },
          { id: "crashes", label: "Crash Logs & Diagnostics", icon: IconAlertTriangle },
        ].map((tab) => {
          const Icon = tab.icon;
          const isActive = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => {
                setActiveTab(tab.id as any);
                if (contentBodyRef.current) {
                  contentBodyRef.current.scrollTop = 0;
                }
              }}
              className={`flex items-center gap-2 px-4 py-2.5 text-xs font-medium rounded-t-lg transition-colors duration-150 cursor-pointer relative border-t border-x ${
                isActive
                  ? "text-white bg-[#13151b] border-white/10 font-semibold"
                  : "text-zinc-400 hover:text-white hover:bg-white/[0.03] border-transparent"
              }`}
            >
              <Icon size={14} className={isActive ? "text-white" : "text-zinc-400"} />
              <span>{tab.label}</span>
              {isActive && (
                <motion.div
                  layoutId="instanceConfigTabUnderline"
                  transition={{ type: "spring", stiffness: 460, damping: 34 }}
                  className="absolute bottom-0 left-0 right-0 h-0.5 bg-[#eceef2]"
                />
              )}
            </button>
          );
        })}
      </div>

      {/* 3. Main Content Body with Smooth Vertical Scrolling */}
      <div ref={contentBodyRef} className="flex-1 overflow-y-auto custom-scrollbar p-6 space-y-6 min-h-0">
        {/* Status notification */}
        {statusMsg && (
          <div className="p-3.5 rounded-xl bg-white/[0.08] border border-white/20 text-xs font-mono text-white flex items-center justify-between">
            <span>{statusMsg}</span>
            <button onClick={() => setStatusMsg(null)} className="text-zinc-400 hover:text-white">✕</button>
          </div>
        )}

        {/* Live Download Progress if active */}
        {isDownloadingFiles && (
          <GlassPanel className="p-4 border border-white/20 space-y-2.5 bg-zinc-900/80">
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-zinc-200">
                {progress?.current_file ? `Streaming ${progress.current_file}` : "Downloading version files..."}
              </span>
              <span className="font-mono text-white font-bold">
                {progress?.percent ? `${Math.round(progress.percent)}%` : "..."}
              </span>
            </div>
            <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10">
              <div
                className="h-full bg-white rounded-full transition-all duration-150"
                style={{ width: `${progress?.percent ? Math.max(2, progress.percent) : 15}%` }}
              />
            </div>
            <div className="text-[11px] font-mono text-zinc-400 flex justify-between">
              <span>
                {progress && progress.total_bytes > 0
                  ? `${(progress.downloaded_bytes / (1024 * 1024)).toFixed(1)} MB / ${(progress.total_bytes / (1024 * 1024)).toFixed(1)} MB`
                  : "Connecting to Mojang CDN..."}
              </span>
              <span>
                {progress && progress.speed_bps > 0
                  ? `${(progress.speed_bps / (1024 * 1024)).toFixed(2)} MB/s`
                  : ""}
              </span>
            </div>
          </GlassPanel>
        )}

        {/* TAB 1: General & RAM (Persistent DOM to eliminate glitches) */}
        <div className={activeTab === "general" ? "space-y-5 w-full" : "hidden"}>
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
            {/* Instance Name */}
            <GlassPanel className="p-5 border border-white/[0.08] space-y-2.5 flex flex-col justify-between">
              <div className="space-y-2">
                <label className="text-xs font-bold text-zinc-300 uppercase tracking-wider">
                  Instance Name
                </label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Instance Name..."
                  className="w-full px-4 py-2.5 rounded-xl bg-zinc-900/80 border border-white/10 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
                />
              </div>
              <p className="text-xs text-zinc-400">
                Displays on the main launcher screen and in-game window title.
              </p>
            </GlassPanel>

            {/* Custom Java Path */}
            <GlassPanel className="p-5 border border-white/[0.08] space-y-2.5 flex flex-col justify-between">
              <div className="space-y-2">
                <label className="text-xs font-bold text-zinc-300 uppercase tracking-wider">
                  Java Runtime Executable
                </label>
                <input
                  type="text"
                  value={javaPath}
                  onChange={(e) => setJavaPath(e.target.value)}
                  placeholder="Leave blank to use automatically managed Adoptium JRE..."
                  className="w-full px-4 py-2.5 rounded-xl bg-zinc-900/80 border border-white/10 font-mono text-xs text-white placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
                />
              </div>
              <p className="text-xs text-zinc-400 leading-relaxed">
                Moon Launcher automatically isolates and manages Adoptium Temurin Java runtimes.
              </p>
            </GlassPanel>
          </div>

          {/* Moon Companion Mod Card */}
          {(() => {
            const isFluxModSupported = isCompanionSupportedVersion(instance.version);
            return (
              <GlassPanel className={`p-5 border flex items-center justify-between gap-4 transition-all ${
                isFluxModSupported
                  ? "border-white/[0.08]"
                  : "border-zinc-700/50 bg-zinc-900/40"
              }`}>
                <div className="flex items-center gap-4">
                  <div className={`w-12 h-12 rounded-xl border flex items-center justify-center shrink-0 ${
                    isFluxModSupported
                      ? "bg-white/[0.08] border-white/20 text-white"
                      : "bg-zinc-800 border-zinc-700 text-zinc-400"
                  }`}>
                    <FluxLogoSmall size={24} />
                  </div>
                  <div>
                    <div className="flex items-center gap-2.5">
                      <span className="text-base font-bold text-white">Moon Companion Mod</span>
                      {isFluxModSupported ? (
                        <span className="text-[11px] px-2.5 py-0.5 rounded-md bg-white/[0.07] text-zinc-200 border border-white/10 font-medium">
                          Moon Companion Available
                        </span>
                      ) : (
                        <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-zinc-800 text-zinc-400 border border-zinc-700 font-semibold flex items-center gap-1">
                          <span className="w-1.5 h-1.5 rounded-full bg-zinc-500" />
                          Unsupported on {instance.version}
                        </span>
                      )}
                    </div>
                    <p className="text-xs text-zinc-400 mt-1 leading-relaxed">
                      {isFluxModSupported
                        ? "Includes custom HUDs (FPS, Keystrokes, Armor, CPS, Coordinates, Ping), clean modern typography, smooth zoom, and custom in-game menus."
                        : "Moon Client companion features (in-game HUDs, clean menus, custom fonts) target Minecraft 26.1–26.4, 1.21.x, and 1.16.x. Other versions run in clean standard vanilla or loader mode."}
                    </p>
                  </div>
                </div>

                {isFluxModSupported ? (
                  <button
                    type="button"
                    onClick={() => setEnableFluxMod(!enableFluxMod)}
                    className={`relative inline-flex h-7 w-12 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 ease-in-out focus:outline-none ${
                      enableFluxMod ? "bg-white shadow-md shadow-white/20" : "bg-zinc-800"
                    }`}
                    role="switch"
                    aria-checked={enableFluxMod}
                  >
                    <span
                      className={`pointer-events-none inline-block h-6 w-6 transform rounded-full shadow ring-0 transition duration-200 ease-in-out ${
                        enableFluxMod ? "translate-x-5 bg-zinc-950" : "translate-x-0 bg-white"
                      }`}
                    />
                  </button>
                ) : (
                  <span className="text-xs font-mono px-2.5 py-1 rounded-lg bg-zinc-800 text-zinc-400 border border-zinc-700 select-none">
                    Disabled (1.21.11 Only)
                  </span>
                )}
              </GlassPanel>
            );
          })()}

          {/* RAM Allocation */}
          <GlassPanel className="p-5 border border-white/[0.08] space-y-4">
            <div className="flex items-center justify-between">
              <div>
                <h4 className="text-sm font-bold text-white">Allocated Memory (RAM)</h4>
                <p className="text-xs text-zinc-400 mt-0.5">
                  Specify maximum JVM heap allocation for this Minecraft instance.
                </p>
              </div>
              <div className="text-right">
                <span className="font-mono text-sm font-bold text-white bg-white/[0.08] px-3 py-1 rounded-lg border border-white/20 shadow-sm">
                  {Math.round((maxRamMb / 1024) * 10) / 10} GB ({maxRamMb} MB)
                </span>
              </div>
            </div>

            {(() => {
              const ramPct = Math.max(0, Math.min(100, ((maxRamMb - 1024) / (16384 - 1024)) * 100));
              return (
                <div className="space-y-2 pt-1">
                  <input
                    type="range"
                    min={1024}
                    max={16384}
                    step={512}
                    value={maxRamMb}
                    onChange={(e) => setMaxRamMb(Number(e.target.value))}
                    style={{
                      background: `linear-gradient(to right, #ffffff 0%, #ffffff ${ramPct}%, rgba(255,255,255,0.16) ${ramPct}%, rgba(255,255,255,0.16) 100%)`,
                    }}
                    className="w-full h-2 rounded-full appearance-none cursor-pointer border border-white/10 accent-white [&::-webkit-slider-thumb]:appearance-none [&::-webkit-slider-thumb]:w-4 [&::-webkit-slider-thumb]:h-4 [&::-webkit-slider-thumb]:rounded-full [&::-webkit-slider-thumb]:bg-white [&::-webkit-slider-thumb]:border-2 [&::-webkit-slider-thumb]:border-zinc-950 [&::-webkit-slider-thumb]:shadow-[0_0_10px_rgba(255,255,255,0.65)]"
                  />
                  <div className="flex justify-between text-[10px] font-mono text-zinc-500">
                    <span>1 GB</span>
                    <span>4 GB</span>
                    <span>8 GB</span>
                    <span>12 GB</span>
                    <span>16 GB</span>
                  </div>
                </div>
              );
            })()}

            <div className="flex flex-wrap items-center gap-2 pt-1">
              {[2048, 4096, 6144, 8192, 12288, 16384].map((mb) => (
                <button
                  key={mb}
                  type="button"
                  onClick={() => setMaxRamMb(mb)}
                  className={`px-3 py-1.5 rounded-xl text-xs font-mono transition-all cursor-pointer ${
                    maxRamMb === mb
                      ? "bg-white text-zinc-950 font-bold border border-white shadow-sm"
                      : "bg-white/[0.04] text-zinc-400 hover:text-white hover:bg-white/[0.08] border border-white/[0.08] active:scale-[0.97]"
                  }`}
                >
                  {mb / 1024}GB
                </button>
              ))}
            </div>
          </GlassPanel>
        </div>

        {/* TAB 2: JVM & GC Optimization (Persistent DOM) */}
        <div className={activeTab === "jvm" ? "space-y-6 w-full" : "hidden"}>
          <GlassPanel className="p-5 border border-white/[0.08] space-y-4">
            <div>
              <h4 className="text-sm font-bold text-white">Garbage Collector & JVM Presets</h4>
              <p className="text-xs text-zinc-400 mt-0.5">
                Choose an optimized GC strategy to eliminate micro-stutters and frame spikes.
              </p>
            </div>

            <div className="grid grid-cols-3 gap-3 text-xs">
              {[
                {
                  id: "default",
                  label: "Default JVM",
                  desc: "Vanilla standard JVM parameters with default memory tuning.",
                },
                {
                  id: "aikar",
                  label: "Aikar's High-FPS G1GC",
                  desc: "Competitive esports GC tuning optimizing survivor ratios and pause times.",
                },
                {
                  id: "custom",
                  label: "Custom Arguments",
                  desc: "Enter your own customized JVM flags and garbage collector parameters.",
                },
              ].map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => handlePresetChange(p.id as any)}
                  className={`p-3.5 rounded-xl border text-left transition-all cursor-pointer flex flex-col justify-between ${
                    jvmPreset === p.id
                      ? "bg-white/[0.1] text-white border-white/40 font-bold shadow-sm"
                      : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-white hover:bg-zinc-900/70"
                  }`}
                >
                  <span className="font-semibold">{p.label}</span>
                  <span className="text-[11px] font-normal text-zinc-400 mt-2 leading-relaxed">
                    {p.desc}
                  </span>
                </button>
              ))}
            </div>

            {jvmPreset !== "default" && (
              <div className="pt-2 space-y-2">
                <div className="flex items-center justify-between text-xs text-zinc-400">
                  <span className="font-semibold uppercase tracking-wider text-[11px]">JVM Argument Line</span>
                  {jvmPreset === "aikar" && (
                    <span className="text-white font-mono text-[11px]">Aikar's Flags (Read-Only)</span>
                  )}
                </div>
                <textarea
                  rows={4}
                  value={customFlags}
                  onChange={(e) => setCustomFlags(e.target.value)}
                  readOnly={jvmPreset === "aikar"}
                  className="w-full px-4 py-3 rounded-xl bg-zinc-950/80 border border-white/10 font-mono text-xs text-zinc-200 focus:outline-none focus:border-white/30 resize-none leading-relaxed"
                  placeholder="-XX:+UseG1GC ..."
                />
              </div>
            )}
          </GlassPanel>
        </div>

        {/* TAB 3: Installed Content (Persistent DOM - zero re-fetch flicker) */}
        <div className={activeTab === "content" ? "h-[620px] flex flex-col min-h-0" : "hidden"}>
          <InstalledContentTab instanceId={instance.id} />
        </div>

        {/* TAB 4: Crash Diagnostics (Persistent DOM) */}
        <div className={activeTab === "crashes" ? "h-[620px] flex flex-col min-h-0" : "hidden"}>
          <CrashReportViewer
            instanceId={instance.id}
            instanceName={instance.name}
            onOpenFolder={handleOpenFolder}
          />
        </div>
      </div>

      {/* 4. Sticky Bottom Save Bar */}
      <div className="shrink-0 px-6 py-3.5 border-t border-white/[0.08] bg-zinc-950/90 backdrop-blur-xl flex items-center justify-between">
        <div className="flex items-center gap-2">
          {hasUnsavedChanges ? (
            <span className="text-xs text-white font-medium flex items-center gap-1.5">
              <span className="w-2 h-2 rounded-full bg-white animate-pulse" />
              You have unsaved changes
            </span>
          ) : (
            <span className="text-xs text-zinc-400 flex items-center gap-1.5">
              <IconCheck size={14} className="text-white" />
              All settings saved
            </span>
          )}
        </div>

        <div className="flex items-center gap-3">
          <GlassButton
            variant="ghost"
            size="md"
            onClick={onBack}
            disabled={isSaving}
          >
            <span>Close</span>
          </GlassButton>

          <GlassButton
            variant="primary"
            size="md"
            onClick={handleSave}
            disabled={isSaving || !hasUnsavedChanges}
            className="bg-white hover:bg-zinc-200 text-zinc-950 font-bold border-none"
          >
            {isSaving ? (
              <span className="w-3.5 h-3.5 border-2 border-transparent border-t-current rounded-full animate-spin shrink-0" />
            ) : (
              <IconCheck size={16} />
            )}
            <span>{isSaving ? "Saving..." : "Save Settings"}</span>
          </GlassButton>
        </div>
      </div>
    </motion.div>
  );
};
