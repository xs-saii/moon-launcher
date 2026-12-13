import React, { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import { IconClose, IconLayers, IconDownload, IconAlertTriangle } from "../icons";
import { useDownloader } from "../../hooks/useDownloader";
import { isCompanionSupportedVersion, COMPANION_26_VERSIONS } from "../../constants/companion";

interface VersionEntry {
  id: string;
  type: string;
  url: string;
  releaseTime: string;
}

interface MojangManifest {
  latest: {
    release: string;
    snapshot: string;
  };
  versions: VersionEntry[];
}

interface CreateInstanceModalProps {
  isOpen: boolean;
  onClose: () => void;
  onInstanceCreated: () => void;
}

export const CreateInstanceModal: React.FC<CreateInstanceModalProps> = ({
  isOpen,
  onClose,
  onInstanceCreated,
}) => {
  const [manifest, setManifest] = useState<MojangManifest | null>(null);
  const [search, setSearch] = useState("");
  const [filterType, setFilterType] = useState<"release" | "snapshot" | "all">("release");
  const [selectedVersion, setSelectedVersion] = useState<string>("1.21.11");
  const [selectedLoader, setSelectedLoader] = useState<"vanilla" | "fabric">("fabric");
  const [instanceName, setInstanceName] = useState<string>("Minecraft 1.21.11 (Fabric)");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const { progress } = useDownloader();

  useEffect(() => {
    if (!isOpen) return;
    setErrorMsg(null);

    const loadVersions = async () => {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const data = await invoke<MojangManifest>("fetch_version_manifest");
        setManifest(data);
        const defaultVer = data.versions?.find((v) => v.id === "1.21.11")?.id || data.latest?.release || "1.21.11";
        setSelectedVersion(defaultVer);
        setSelectedLoader("fabric");
        setInstanceName(`Minecraft ${defaultVer} (Fabric)`);
      } catch (err) {
        console.warn("Using fallback version manifest", err);
        setManifest({
          latest: { release: "26.3", snapshot: "26.3" },
          versions: [
            { id: "26.3", type: "release", url: "", releaseTime: "2026-12-01" },
            { id: "1.21.11", type: "release", url: "", releaseTime: "2025-11-04" },
            { id: "1.21.1", type: "release", url: "", releaseTime: "2024-08-08" },
            { id: "1.21", type: "release", url: "", releaseTime: "2024-06-13" },
            { id: "1.20.6", type: "release", url: "", releaseTime: "2024-04-29" },
            { id: "1.20.4", type: "release", url: "", releaseTime: "2023-12-07" },
            { id: "1.20.1", type: "release", url: "", releaseTime: "2023-06-12" },
            { id: "1.19.4", type: "release", url: "", releaseTime: "2023-03-14" },
            { id: "1.18.2", type: "release", url: "", releaseTime: "2022-02-28" },
            { id: "1.16.5", type: "release", url: "", releaseTime: "2021-01-15" },
            { id: "1.12.2", type: "release", url: "", releaseTime: "2017-09-18" },
          ],
        });
      }
    };

    loadVersions();
  }, [isOpen]);

  const handleSelectVersion = (ver: string) => {
    setSelectedVersion(ver);
    setInstanceName(`Minecraft ${ver}${selectedLoader === "fabric" ? " (Fabric)" : ""}`);
  };

  const handleLoaderChange = (loader: "vanilla" | "fabric") => {
    setSelectedLoader(loader);
    setInstanceName(`Minecraft ${selectedVersion}${loader === "fabric" ? " (Fabric)" : ""}`);
  };

  const handleCreate = async () => {
    try {
      setIsSubmitting(true);
      setErrorMsg(null);
      setStatusMsg(`Initializing instance & game files...`);

      const { invoke } = await import("@tauri-apps/api/core");
      let unlisten: (() => void) | undefined;
      try {
        const { listen } = await import("@tauri-apps/api/event");
        unlisten = await listen<any>("launch-progress", (event) => {
          if (event.payload?.message) {
            setStatusMsg(event.payload.message);
          }
        });
      } catch (err) {
        console.warn("Progress listener skipped:", err);
      }

      try {
        await invoke("create_instance", {
          name: instanceName.trim() || `Minecraft ${selectedVersion}`,
          version: selectedVersion,
          loader: selectedLoader,
        });
      } finally {
        if (unlisten) {
          try {
            unlisten();
          } catch (_) {}
        }
      }

      setStatusMsg("Instance created successfully!");
      onInstanceCreated();
      setTimeout(() => {
        onClose();
        setIsSubmitting(false);
        setStatusMsg(null);
      }, 600);
    } catch (err: any) {
      console.error("Error creating instance:", err);
      setErrorMsg(`Error creating instance: ${err.toString()}`);
      setIsSubmitting(false);
    }
  };

  const filteredVersions = (manifest?.versions || []).filter((v) => {
    const matchesSearch = v.id.toLowerCase().includes(search.toLowerCase());
    const matchesType =
      filterType === "all"
        ? true
        : filterType === "release"
        ? v.type === "release"
        : v.type === "snapshot";
    return matchesSearch && matchesType;
  });

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 bg-black/70 backdrop-blur-sm">
          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 10 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-lg max-h-[92vh] flex flex-col"
          >
            <GlassPanel className="p-4 sm:p-5 border border-white/[0.1] bg-[#13151b] flex flex-col max-h-[86vh] rounded-xl overflow-hidden">
              {/* Header */}
              <div className="flex items-center justify-between border-b border-white/[0.06] pb-3 shrink-0">
                <div className="flex items-center gap-2.5">
                  <div className="w-8 h-8 rounded-lg bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                    <IconLayers size={17} />
                  </div>
                  <div>
                    <h3 className="text-base font-bold text-zinc-100 leading-tight">Create New Instance</h3>
                    <p className="text-[11px] text-zinc-400">
                      Choose your Minecraft version and mod loader.
                    </p>
                  </div>
                </div>
                {!isSubmitting && (
                  <button
                    onClick={onClose}
                    className="w-7 h-7 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 transition-colors"
                  >
                    <IconClose size={15} />
                  </button>
                )}
              </div>

              {/* Progress View When Creating */}
              {isSubmitting ? (
                <div className="py-6 space-y-4 my-auto">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2.5">
                      <div className="w-8 h-8 rounded-lg bg-white/[0.08] border border-white/20 flex items-center justify-center text-white">
                        <span className="w-2 h-2 rounded-full bg-white animate-pulse" />
                      </div>
                      <div>
                        <div className="font-semibold text-xs text-zinc-100 flex items-center gap-1.5">
                          <span>{progress?.current_file ? `Configuring ${progress.current_file}` : `Preparing Minecraft ${selectedVersion}...`}</span>
                          {progress && (
                            <span className="text-[9px] font-mono px-1.5 py-0.2 rounded bg-white/[0.08] text-white border border-white/20">
                              {progress.status}
                            </span>
                          )}
                        </div>
                        <div className="text-[11px] text-zinc-400 font-mono mt-0.5">
                          {progress && progress.status?.includes("cache")
                            ? `Instant: ${(progress.downloaded_bytes / (1024 * 1024)).toFixed(1)} MB from local store`
                            : progress && progress.total_bytes > 0
                            ? `${(progress.downloaded_bytes / (1024 * 1024)).toFixed(1)} / ${(progress.total_bytes / (1024 * 1024)).toFixed(1)} MB • ${(progress.speed_bps / (1024 * 1024)).toFixed(2)} MB/s`
                            : "Setting up folders & companion engine..."}
                        </div>
                      </div>
                    </div>
                    <div className="text-xl font-black font-mono bg-white bg-clip-text text-transparent">
                      {progress?.percent ? `${Math.round(progress.percent)}%` : "..."}
                    </div>
                  </div>

                  {/* Visual Progress Bar */}
                  <div className="relative w-full h-2.5 bg-zinc-900/90 rounded-full overflow-hidden border border-white/10 p-0.5">
                    <motion.div
                      className="h-full bg-white rounded-full shadow-[0_0_10px_rgba(255,255,255,0.4)]"
                      initial={{ width: "10%" }}
                      animate={{ width: progress?.percent ? `${Math.max(10, progress.percent)}%` : "60%" }}
                      transition={{ ease: "easeOut", duration: 0.15 }}
                    />
                  </div>

                  {statusMsg && (
                    <div className="text-[11px] font-mono text-white text-center bg-white/[0.08] border border-white/20 py-1.5 rounded-lg">
                      {statusMsg}
                    </div>
                  )}
                </div>
              ) : (
                <>
                  {/* Form Scrollable Area */}
                  <div className="flex-1 overflow-y-auto space-y-3 pr-1 py-2.5 min-h-0 custom-scrollbar">
                    {/* Error Notification */}
                    {errorMsg && (
                      <div className="p-2.5 rounded-lg bg-red-500/15 border border-red-500/30 text-xs text-red-300 flex items-center gap-2">
                        <IconAlertTriangle size={15} className="text-red-400 shrink-0" />
                        <span className="flex-1">{errorMsg}</span>
                      </div>
                    )}

                    {/* Instance Name Input */}
                    <div className="space-y-1">
                      <label className="text-[11px] font-semibold text-zinc-300 uppercase tracking-wide">
                        Instance Name
                      </label>
                      <input
                        type="text"
                        value={instanceName}
                        onChange={(e) => setInstanceName(e.target.value)}
                        className="w-full px-3 py-2 rounded-xl bg-zinc-900/60 border border-white/10 text-xs text-zinc-200 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20 transition-colors"
                        placeholder="e.g. Survival 1.21.11"
                      />
                    </div>

                    {/* Mod Loader Selector */}
                    <div className="space-y-1">
                      <label className="text-[11px] font-semibold text-zinc-300 uppercase tracking-wide">
                        Mod Loader
                      </label>
                      <div className="grid grid-cols-2 gap-2">
                        <button
                          type="button"
                          onClick={() => handleLoaderChange("fabric")}
                          className={`p-2.5 rounded-xl border text-left transition-all active:scale-[0.99] ${
                            selectedLoader === "fabric"
                              ? "bg-white/[0.1] border-white/30 text-white shadow-sm"
                              : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-zinc-200"
                          }`}
                        >
                          <div className="font-semibold text-xs flex items-center gap-1.5">
                            <span>Fabric Loader</span>
                            <span className="text-[8px] uppercase px-1 rounded bg-white/[0.08] text-white border border-white/20 font-mono">Recommended</span>
                          </div>
                          <div className="text-[10px] opacity-75 mt-0.5">Fast and lightweight with full mod support</div>
                        </button>

                        <button
                          type="button"
                          onClick={() => handleLoaderChange("vanilla")}
                          className={`p-2.5 rounded-xl border text-left transition-all active:scale-[0.99] ${
                            selectedLoader === "vanilla"
                              ? "bg-white/[0.1] border-white/30 text-white shadow-sm"
                              : "bg-zinc-900/40 border-white/[0.06] text-zinc-400 hover:text-zinc-200"
                          }`}
                        >
                          <div className="font-semibold text-xs">Vanilla</div>
                          <div className="text-[10px] opacity-75 mt-0.5">Clean official Minecraft release</div>
                        </button>
                      </div>
                    </div>

                    {/* Version Browser */}
                    <div className="space-y-1.5">
                      <div className="flex items-center justify-between">
                        <label className="text-[11px] font-semibold text-zinc-300 uppercase tracking-wide">
                          Minecraft Version
                        </label>
                        <div className="flex items-center gap-1 text-[10px]">
                          {(["release", "snapshot", "all"] as const).map((t) => (
                            <button
                              key={t}
                              type="button"
                              onClick={() => setFilterType(t)}
                              className={`px-2 py-0.5 rounded capitalize transition-colors ${
                                filterType === t
                                  ? "bg-white/[0.12] text-white font-semibold border border-white/25"
                                  : "text-zinc-400 hover:text-zinc-200"
                              }`}
                            >
                              {t}
                            </button>
                          ))}
                        </div>
                      </div>

                      <input
                        type="text"
                        value={search}
                        onChange={(e) => setSearch(e.target.value)}
                        className="w-full px-3 py-2 rounded-xl bg-zinc-900/40 border border-white/[0.08] text-xs text-zinc-300 placeholder-zinc-500 focus:outline-none focus:border-white/30 focus:ring-1 focus:ring-white/20"
                        placeholder="Search version (e.g. 1.21.11, 1.21, 1.20)..."
                      />

                      <div className="h-28 overflow-y-auto space-y-1 pr-1.5 border border-white/[0.06] rounded-lg p-1.5 bg-zinc-900/30 custom-scrollbar">
                        {filteredVersions.length === 0 ? (
                          <div className="h-full flex items-center justify-center text-[11px] text-zinc-500">
                            No matching versions found
                          </div>
                        ) : (
                          filteredVersions.slice(0, 50).map((v) => (
                            <div
                              key={v.id}
                              onClick={() => handleSelectVersion(v.id)}
                              className={`px-2.5 py-1.5 rounded flex items-center justify-between text-xs cursor-pointer transition-colors ${
                                selectedVersion === v.id
                                  ? "bg-white/[0.12] text-white border border-white/30 font-semibold"
                                  : "hover:bg-white/[0.04] text-zinc-300"
                              }`}
                            >
                              <div className="flex items-center gap-1.5">
                                <span>{v.id}</span>
                                {v.id === "1.21.11" || (COMPANION_26_VERSIONS as readonly string[]).includes(v.id) ? (
                                  <span className="text-[9px] px-1 py-0.2 rounded bg-white/[0.08] text-white border border-white/20 font-semibold">
                                    Moon Flagship
                                  </span>
                                ) : manifest?.latest?.release === v.id ? (
                                  <span className="text-[9px] px-1 py-0.2 rounded bg-emerald-500/20 text-emerald-400 border border-emerald-500/30">
                                    Latest
                                  </span>
                                ) : null}
                              </div>
                              <span className="text-[10px] font-mono text-zinc-500">
                                {v.releaseTime ? v.releaseTime.slice(0, 10) : "Official"}
                              </span>
                            </div>
                          ))
                        )}
                      </div>
                    </div>

                    {/* Flux Companion Mod Support Notice */}
                    {(() => {
                      const isMoonSupported = isCompanionSupportedVersion(selectedVersion);
                      return (
                    <div className={`p-2.5 rounded-lg border flex items-center justify-between text-[11px] transition-colors ${
                      isMoonSupported
                        ? "bg-white/[0.08] border-white/30 text-white"
                        : "bg-amber-500/10 border-amber-500/25 text-amber-200"
                    }`}>
                      <div className="flex items-center gap-2">
                        {isMoonSupported ? (
                          <span className="w-1.5 h-1.5 rounded-full bg-white animate-pulse shrink-0" />
                        ) : (
                          <IconAlertTriangle size={13} className="text-amber-400 shrink-0" />
                        )}
                        <span className="leading-tight">
                          {isMoonSupported
                            ? "Moon Companion Available: Custom HUDs, keystrokes, and clean menus."
                            : `Moon Client features target 26.1–26.4, 1.21.x, and 1.16.5. Other versions run standard ${selectedLoader === "fabric" ? "Fabric" : "Vanilla"}.`}
                        </span>
                      </div>
                      <span className={`text-[9px] font-mono uppercase px-1.5 py-0.5 rounded font-bold shrink-0 ml-2 border ${
                        isMoonSupported
                          ? "bg-white/[0.1] text-white border-white/40"
                          : "bg-zinc-800 text-zinc-400 border-zinc-700"
                      }`}>
                        {isMoonSupported ? "Moon Included" : "Standard"}
                      </span>
                    </div>
                      );
                    })()}
                  </div>

                  {/* Actions Footer */}
                  <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-white/[0.06] shrink-0">
                    <GlassButton variant="ghost" size="sm" onClick={onClose}>
                      <span>Cancel</span>
                    </GlassButton>
                    <GlassButton
                      variant="primary"
                      size="sm"
                      onClick={handleCreate}
                      disabled={!instanceName.trim()}
                    >
                      <IconDownload size={14} />
                      <span>Create & Download</span>
                    </GlassButton>
                  </div>
                </>
              )}
            </GlassPanel>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
};
