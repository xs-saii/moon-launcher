import React, { useState, useEffect } from "react";
import { motion } from "framer-motion";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { GlassButton } from "../common/GlassButton";
import { FluxLogoSmall, IconDownload } from "../icons";

export interface UpdateInfo {
  available: boolean;
  current_version: string;
  latest_version: string;
  release_notes: string;
  download_url: string | null;
  published_at: string | null;
}

interface UpdateProgress {
  percent: number;
  downloaded_bytes: number;
  total_bytes: number;
}

interface MandatoryUpdateModalProps {
  updateInfo: UpdateInfo;
  autoStart?: boolean;
  onClose?: () => void;
}

export const MandatoryUpdateModal: React.FC<MandatoryUpdateModalProps> = ({ updateInfo, autoStart = false, onClose }) => {
  const [isUpdating, setIsUpdating] = useState(false);
  const [progress, setProgress] = useState<UpdateProgress | null>(null);
  const [statusMessage, setStatusMessage] = useState<string>("An update is available for Moon Launcher.");
  const [error, setError] = useState<string | null>(null);
  const autoStartedRef = React.useRef(false);

  useEffect(() => {
    let unlisten: (() => void) | undefined;
    listen<UpdateProgress>("update-download-progress", (event) => {
      setProgress(event.payload);
    }).then((un) => {
      unlisten = un;
    });

    return () => {
      unlisten?.();
    };
  }, []);

  useEffect(() => {
    if (autoStart && !autoStartedRef.current && updateInfo.download_url) {
      autoStartedRef.current = true;
      handleStartUpdate();
    }
  }, [autoStart, updateInfo.download_url]);

  const handleStartUpdate = async () => {
    if (!updateInfo.download_url) return;

    try {
      setIsUpdating(true);
      setError(null);
      setStatusMessage("Downloading Moon Launcher update (no installer required)...");

      await invoke("download_and_install_nsis_update", {
        downloadUrl: updateInfo.download_url,
        silent: false,
      });

      setStatusMessage("Update downloaded! Swapping in-place and restarting...");
    } catch (err: any) {
      console.error("Mandatory update failed:", err);
      setError(err?.toString() || "Failed to download update package.");
      setIsUpdating(false);
      setStatusMessage("Update failed. Please retry.");
    }
  };

  const handleExitApp = async () => {
    try {
      await invoke("window_close");
    } catch {
      window.close();
    }
  };

  const downloadedMB = progress ? (progress.downloaded_bytes / (1024 * 1024)).toFixed(1) : "0.0";
  const totalMB = progress && progress.total_bytes > 0 ? (progress.total_bytes / (1024 * 1024)).toFixed(1) : "--";

  return (
    <div className="fixed inset-0 z-[9990] flex items-center justify-center p-6 bg-black/80 backdrop-blur-sm select-none">
      <motion.div
        initial={{ scale: 0.96, opacity: 0, y: 10 }}
        animate={{ scale: 1, opacity: 1, y: 0 }}
        transition={{ duration: 0.16 }}
        className="w-full max-w-lg rounded-xl bg-[#13151b] border border-white/[0.1] p-6 space-y-5 relative overflow-hidden"
      >
        {/* Top Header */}
        <div className="flex items-start gap-4">
          <div className="w-12 h-12 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center shrink-0 text-white">
            <FluxLogoSmall size={28} />
          </div>
          <div className="space-y-1 flex-1 min-w-0">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <h2 className="text-lg font-bold text-zinc-100 tracking-wide">
                  New Update Available
                </h2>
                <span className="px-2 py-0.5 rounded-full text-[10px] font-mono font-bold bg-white/[0.08] text-white border border-white/20">
                  v{updateInfo.latest_version}
                </span>
              </div>
              {onClose && !isUpdating && (
                <button
                  onClick={onClose}
                  className="w-7 h-7 rounded-lg bg-white/5 hover:bg-white/10 text-zinc-400 hover:text-zinc-100 flex items-center justify-center text-sm transition-colors"
                  title="Dismiss & continue testing"
                >
                  ✕
                </button>
              )}
            </div>
            <div className="flex items-center gap-2 text-xs font-mono text-zinc-400">
              <span className="text-zinc-400">Installed: v{updateInfo.current_version}</span>
              <span>→</span>
              <span className="text-white font-semibold">Latest: v{updateInfo.latest_version}</span>
            </div>
          </div>
        </div>

        {/* Release Notes Preview */}
        <div className="space-y-2">
          <div className="text-xs font-semibold text-zinc-300 uppercase tracking-wider">
            Release Notes (v{updateInfo.latest_version})
          </div>
          <div className="p-3.5 rounded-xl bg-zinc-950/70 border border-white/10 text-xs text-zinc-300 leading-relaxed font-sans max-h-32 overflow-y-auto">
            {updateInfo.release_notes || "Performance optimizations, critical UI fixes, and security improvements."}
          </div>
        </div>

        {/* Live Progress Bar or Status */}
        {isUpdating ? (
          <div className="space-y-2.5 p-4 rounded-xl bg-white/[0.04] border border-white/10">
            <div className="flex items-center justify-between text-xs font-mono">
              <span className="text-zinc-200 font-semibold">{statusMessage}</span>
              <span className="text-white font-bold">{progress?.percent ? `${progress.percent}%` : "0%"}</span>
            </div>
            <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10 p-[1px]">
              <motion.div
                className="h-full bg-white rounded-full shadow-[0_0_8px_rgba(255,255,255,0.4)]"
                style={{ width: `${progress?.percent || 0}%` }}
                transition={{ ease: "linear", duration: 0.1 }}
              />
            </div>
            <div className="flex items-center justify-between text-[11px] font-mono text-zinc-400">
              <span>{downloadedMB} MB / {totalMB} MB</span>
              <span className="text-[10px] text-zinc-500">Zero-Prompt In-Place Upgrade</span>
            </div>
          </div>
        ) : (
          <div className="text-xs text-zinc-400">
            {error ? (
              <span className="text-red-400 font-mono">{error}</span>
            ) : (
              <span>This update is required to access multiplayer servers and launch game instances safely.</span>
            )}
          </div>
        )}

        {/* Action Controls */}
        <div className="flex items-center justify-between pt-2 border-t border-white/[0.08]">
          <GlassButton
            variant="ghost"
            size="md"
            onClick={onClose || handleExitApp}
            disabled={isUpdating}
            className="text-xs text-zinc-400 hover:text-zinc-200"
          >
            {onClose ? "Remind Me Later" : "Exit Launcher"}
          </GlassButton>

          <GlassButton
            variant="primary"
            size="md"
            onClick={handleStartUpdate}
            disabled={isUpdating}
            className="px-5 py-2.5 text-xs font-bold"
          >
            <IconDownload size={15} />
            <span>{isUpdating ? "Applying Update..." : "Update & Restart"}</span>
          </GlassButton>
        </div>
      </motion.div>
    </div>
  );
};
