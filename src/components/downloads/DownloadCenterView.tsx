import React, { useState } from "react";
import { motion } from "framer-motion";
import {
  IconDownload,
  IconCheck,
  IconTrash,
  IconPackage,
  IconLayers,
} from "../icons";
import {
  useDownloadStore,
  DownloadCategory,
  TrackedDownload,
} from "../../stores/useDownloadStore";

export const DownloadCenterView: React.FC = () => {
  const {
    downloads,
    clearCompleted,
  } = useDownloadStore();

  const [filter, setFilter] = useState<DownloadCategory | "all">("all");

  const activeDownloads = downloads.filter((d: TrackedDownload) => d.status === "downloading");
  const completedDownloads = downloads.filter((d: TrackedDownload) => d.status === "completed");

  const filteredDownloads = downloads.filter((item: TrackedDownload) => {
    if (filter === "all") return true;
    return item.category === filter;
  });

  const modsCount = downloads.filter((d: TrackedDownload) => d.category === "mods").length;
  const versionsCount = downloads.filter((d: TrackedDownload) => d.category === "versions").length;
  const updatesCount = downloads.filter((d: TrackedDownload) => d.category === "updates").length;

  const formatBytes = (bytes: number) => {
    if (bytes === 0) return "0 B";
    const k = 1024;
    const sizes = ["B", "KB", "MB", "GB"];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return `${(bytes / Math.pow(k, i)).toFixed(1)} ${sizes[i]}`;
  };

  const getCategoryIcon = (category: DownloadCategory) => {
    switch (category) {
      case "mods":
        return <IconPackage size={16} />;
      case "versions":
        return <IconLayers size={16} />;
      case "updates":
        return <IconDownload size={16} />;
      default:
        return <IconDownload size={16} />;
    }
  };

  const getCategoryLabel = (category: DownloadCategory) => {
    switch (category) {
      case "mods":
        return "Mod / Pack";
      case "versions":
        return "Client Version";
      case "updates":
        return "Update";
      default:
        return "File";
    }
  };

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      {/* Top Header Bar */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 pb-4 border-b border-white/[0.08]">
        <div>
          <h1 className="text-xl font-bold text-white flex items-center gap-3">
            <span>Download Center</span>
            {activeDownloads.length > 0 && (
              <span className="flex items-center gap-1.5 px-2.5 py-0.5 rounded-md text-xs font-medium bg-white/[0.07] text-white border border-white/10">
                <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
                {activeDownloads.length} Active
              </span>
            )}
          </h1>
          <p className="text-xs text-zinc-400 mt-1">
            Real-time tracking for mod packages, client versions, and runtime files.
          </p>
        </div>

        <div className="flex items-center gap-2">
          {completedDownloads.length > 0 && (
            <button
              onClick={clearCompleted}
              title="Clear finished download history"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium text-zinc-300 hover:text-white bg-zinc-900/90 border border-white/10 hover:border-white/20 active:scale-[0.98] transition-all cursor-pointer shadow-sm"
            >
              <IconTrash size={13} />
              <span>Clear History</span>
            </button>
          )}
        </div>
      </div>

      {/* Category Filter Selector Pills */}
      <div className="flex flex-wrap items-center gap-2">
        {[
          { id: "all" as DownloadCategory, label: "All Downloads", count: downloads.length },
          { id: "mods" as DownloadCategory, label: "Mods & Packs", count: modsCount },
          { id: "versions" as DownloadCategory, label: "Client Versions", count: versionsCount },
          { id: "updates" as DownloadCategory, label: "Launcher Updates", count: updatesCount },
        ].map((tab) => {
          const isActive = filter === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setFilter(tab.id)}
              className={`flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-medium transition-all active:scale-[0.98] ${
                isActive
                  ? "bg-white/[0.12] text-white border border-white/25 font-semibold shadow-sm"
                  : "bg-zinc-900/60 hover:bg-zinc-800 text-zinc-400 hover:text-zinc-200 border border-white/[0.06]"
              }`}
            >
              <span>{tab.label}</span>
              <span className={`px-1.5 py-0.2 rounded text-[10px] font-mono ${
                isActive ? "bg-white/15 text-white" : "bg-white/[0.06] text-zinc-400"
              }`}>
                {tab.count}
              </span>
            </button>
          );
        })}
      </div>

      {/* Active Live Downloads */}
      {activeDownloads.length > 0 && (
        <div className="space-y-3">
          <h2 className="text-xs font-mono uppercase tracking-wider text-white font-semibold flex items-center gap-2">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
            <span>Active Transfers ({activeDownloads.length})</span>
          </h2>

          <div className="space-y-2.5">
            {activeDownloads.map((dl: TrackedDownload) => (
              <div
                key={dl.id}
                className="p-4 space-y-3 rounded-xl border border-white/10 bg-[#0e0e12] shadow-sm"
              >
                <div className="flex items-center justify-between gap-4">
                  <div className="flex items-center gap-3 min-w-0">
                    <div className="w-8 h-8 rounded-md bg-white/[0.06] border border-white/10 text-white flex items-center justify-center shrink-0">
                      {getCategoryIcon(dl.category)}
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="font-semibold text-xs text-white truncate">{dl.name}</span>
                        <span className="text-[10px] font-mono px-1.5 py-0.2 rounded bg-zinc-800 text-zinc-300 border border-white/10 shrink-0">
                          {getCategoryLabel(dl.category)}
                        </span>
                      </div>
                      <div className="text-[11px] text-zinc-400 font-mono mt-0.5">
                        {formatBytes(dl.downloadedBytes)} / {formatBytes(dl.totalBytes)}
                        {dl.speedBps > 0 && (
                          <span> • {(dl.speedBps / (1024 * 1024)).toFixed(2)} MB/s</span>
                        )}
                      </div>
                    </div>
                  </div>

                  <div className="text-sm font-bold font-mono text-white shrink-0">
                    {Math.round(dl.percent)}%
                  </div>
                </div>

                {/* Progress Bar (High-contrast clean linear bar) */}
                <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10 p-[1px]">
                  <motion.div
                    className="h-full bg-white rounded-full shadow-[0_0_8px_rgba(255,255,255,0.4)]"
                    animate={{ width: `${Math.max(3, dl.percent)}%` }}
                    transition={{ ease: "easeOut", duration: 0.15 }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Completed & Historical Downloads List */}
      <div className="space-y-3">
        <h2 className="text-xs font-mono uppercase tracking-wider text-zinc-400 font-semibold">
          {filter === "all" ? "Download History" : `${getCategoryLabel(filter)} History`} ({filteredDownloads.filter((d: TrackedDownload) => d.status === "completed").length})
        </h2>

        {filteredDownloads.length === 0 ? (
          <div className="p-10 rounded-xl border border-white/[0.06] bg-[#0c0c0f] text-center flex flex-col items-center justify-center">
            <div className="w-10 h-10 rounded-md bg-white/[0.04] border border-white/10 flex items-center justify-center text-zinc-500 mb-2.5">
              <IconPackage size={20} />
            </div>
            <h3 className="text-xs font-semibold text-zinc-300">No downloads recorded</h3>
            <p className="text-[11px] text-zinc-500 mt-1 max-w-sm">
              Installed mods, downloaded versions, and assets will appear here.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-white/[0.04] border border-white/[0.08] rounded-xl bg-[#0b0b0e] overflow-hidden shadow-sm">
            {filteredDownloads
              .filter((d: TrackedDownload) => d.status === "completed")
              .map((dl: TrackedDownload) => (
                <div
                  key={dl.id}
                  className="flex items-center justify-between p-3 hover:bg-white/[0.02] transition-colors"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <div className="w-7 h-7 rounded-md bg-emerald-500/10 border border-emerald-500/20 text-emerald-400 flex items-center justify-center shrink-0">
                      <IconCheck size={14} />
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-medium text-white truncate">{dl.name}</span>
                        <span className="text-[9px] font-mono px-1.5 py-0.2 rounded bg-zinc-800 text-zinc-400 border border-white/10">
                          {getCategoryLabel(dl.category)}
                        </span>
                      </div>
                      <div className="text-[10px] text-zinc-500 font-mono mt-0.5">
                        {formatBytes(dl.totalBytes)}
                        {dl.timestamp && (
                          <span> • {new Date(dl.timestamp).toLocaleTimeString()}</span>
                        )}
                      </div>
                    </div>
                  </div>

                  <span className="text-[10px] font-mono text-emerald-400 shrink-0">
                    Completed
                  </span>
                </div>
              ))}
          </div>
        )}
      </div>
    </div>
  );
};
