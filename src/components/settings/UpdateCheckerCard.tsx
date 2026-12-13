import React, { useState, useEffect } from "react";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { motion } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import { IconDownload, FluxLogoSmall } from "../icons";
import { toast } from "../../stores/useToastStore";

interface UpdateInfo {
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

export const UpdateCheckerCard: React.FC = () => {
  const [isChecking, setIsChecking] = useState(false);
  const [isUpdating, setIsUpdating] = useState(false);
  const [updateInfo, setUpdateInfo] = useState<UpdateInfo | null>(null);
  const [progress, setProgress] = useState<UpdateProgress | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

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

  const handleCheckForUpdates = async () => {
    try {
      setIsChecking(true);
      setStatusMessage("Checking GitHub releases for latest NSIS installer...");
      const info = await invoke<UpdateInfo>("check_for_launcher_updates");
      setUpdateInfo(info);
      if (info.available) {
        toast.info(`New version ${info.latest_version} is available!`);
        setStatusMessage(`Update ${info.latest_version} ready to install.`);
      } else {
        toast.success("Moon Launcher is up to date!");
        setStatusMessage("You are running the latest version of Moon Launcher.");
      }
    } catch (err: any) {
      toast.error(`Update check failed: ${err.toString()}`);
      setStatusMessage(`Error: ${err.toString()}`);
    } finally {
      setIsChecking(false);
    }
  };

  const handleInstallUpdate = async () => {
    if (!updateInfo?.download_url) return;

    try {
      setIsUpdating(true);
      setStatusMessage("Downloading seamless update package (zero installer required)...");
      await invoke("download_and_install_nsis_update", {
        downloadUrl: updateInfo.download_url,
        silent: false,
      });
      setStatusMessage("Update applied! Restarting Moon Launcher...");
    } catch (err: any) {
      toast.error(`Failed to install update: ${err.toString()}`);
      setStatusMessage(`Update error: ${err.toString()}`);
      setIsUpdating(false);
    }
  };

  return (
    <GlassPanel className="p-6 space-y-5 border border-white/[0.08]">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-3.5">
          <div className="w-10 h-10 rounded-xl bg-white/[0.08] border border-white/20 flex items-center justify-center shrink-0 text-white">
            <FluxLogoSmall size={20} />
          </div>
          <div>
            <div className="flex items-center gap-2">
              <h3 className="text-sm font-semibold text-zinc-100">Application Updates</h3>
              <span className="text-[11px] px-2 py-0.5 rounded bg-white/[0.06] text-zinc-300 border border-white/[0.08] font-medium">
                Auto-Update
              </span>
            </div>
            <p className="text-xs text-zinc-400 mt-0.5">
              Current Version: <span className="text-zinc-200 font-medium">{updateInfo?.current_version || "3.0.2"}</span>
            </p>
          </div>
        </div>

        <GlassButton
          variant="secondary"
          size="sm"
          disabled={isChecking || isUpdating}
          onClick={handleCheckForUpdates}
        >
          {isChecking ? (
            <span className="w-3.5 h-3.5 border-2 border-transparent border-t-current rounded-full animate-spin shrink-0" />
          ) : (
            <IconDownload size={14} />
          )}
          <span>{isChecking ? "Checking..." : "Check for Updates"}</span>
        </GlassButton>
      </div>

      {statusMessage && (
        <div className="text-xs font-mono text-zinc-400 bg-white/[0.02] p-3 rounded-xl border border-white/[0.06] flex items-center justify-between">
          <span>{statusMessage}</span>
          {updateInfo?.available && (
            <span className="text-white font-semibold">v{updateInfo.latest_version} Available</span>
          )}
        </div>
      )}

      {/* When Update is Available */}
      {updateInfo?.available && (
        <motion.div
          initial={{ opacity: 0, height: 0 }}
          animate={{ opacity: 1, height: "auto" }}
          className="p-4 rounded-xl bg-white/[0.08] border border-white/20 space-y-4"
        >
          <div className="flex items-center justify-between">
            <div>
              <div className="text-sm font-bold text-zinc-100 flex items-center gap-2">
                <span>Moon Launcher {updateInfo.latest_version}</span>
                <span className="text-[10px] font-mono px-1.5 py-0.2 rounded bg-white/10 text-white">New Release</span>
              </div>
              <p className="text-xs text-zinc-400 mt-0.5">
                Published {updateInfo.published_at ? new Date(updateInfo.published_at).toLocaleDateString() : "recently"}
              </p>
            </div>

            <div className="flex items-center gap-3">
              <GlassButton
                variant="primary"
                size="sm"
                disabled={isUpdating}
                onClick={handleInstallUpdate}
              >
                {isUpdating ? (
                  <span className="w-3.5 h-3.5 border-2 border-transparent border-t-current rounded-full animate-spin shrink-0" />
                ) : (
                  <IconDownload size={14} />
                )}
                <span>{isUpdating ? "Updating..." : "Update & Restart"}</span>
              </GlassButton>
            </div>
          </div>

          {/* Release Notes */}
          {updateInfo.release_notes && (
            <div className="p-3 rounded-lg bg-zinc-950/60 border border-white/10 text-xs text-zinc-300 font-mono max-h-32 overflow-y-auto custom-scrollbar whitespace-pre-wrap">
              {updateInfo.release_notes}
            </div>
          )}

          {/* Download Progress Bar */}
          {isUpdating && progress && (
            <div className="space-y-1.5">
              <div className="flex justify-between text-[11px] font-mono text-zinc-300">
                <span>Downloading update package...</span>
                <span className="text-white font-bold">{Math.round(progress.percent)}%</span>
              </div>
              <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10">
                <motion.div
                  className="h-full bg-white shadow-[0_0_8px_rgba(255,255,255,0.4)] rounded-full"
                  animate={{ width: `${Math.max(3, progress.percent)}%` }}
                  transition={{ ease: "easeOut", duration: 0.1 }}
                />
              </div>
            </div>
          )}
        </motion.div>
      )}
    </GlassPanel>
  );
};
