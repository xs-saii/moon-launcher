import React, { useState, useEffect } from "react";
import { IconFolder, IconCopy, IconCheck, IconAlertTriangle, IconTerminal } from "../icons";

export interface CrashDiagnosis {
  category: string;
  title: string;
  remedy: string;
}

export interface CrashReportInfo {
  filename: string;
  timestamp: number;
  formatted_time: string;
  size_bytes: number;
  title: string;
  summary: string;
  suspected_mod?: string | null;
  is_recent: boolean;
  is_latest_log?: boolean;
  diagnosis?: CrashDiagnosis | null;
}

interface CrashReportViewerProps {
  instanceId: string;
  instanceName?: string;
  onOpenFolder?: () => Promise<void> | void;
}

export const CrashReportViewer: React.FC<CrashReportViewerProps> = ({
  instanceId,
  instanceName,
  onOpenFolder,
}) => {
  const [reports, setReports] = useState<CrashReportInfo[]>([]);
  const [selectedReport, setSelectedReport] = useState<CrashReportInfo | null>(null);
  const [reportContent, setReportContent] = useState<string>("");
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [isCopied, setIsCopied] = useState<boolean>(false);
  const [searchFilter, setSearchFilter] = useState<string>("");
  const [contentSearch, setContentSearch] = useState<string>("");

  const fetchReports = async () => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const list = await invoke<CrashReportInfo[]>("launch_list_crash_reports", { instanceId });
      setReports(list);
      if (list.length > 0) {
        setSelectedReport((prev) =>
          prev && list.some((r) => r.filename === prev.filename) ? prev : list[0]
        );
      }
    } catch (err) {
      console.warn("Failed to list crash reports:", err);
    }
  };

  useEffect(() => {
    fetchReports();
  }, [instanceId]);

  useEffect(() => {
    if (!selectedReport) {
      setReportContent("");
      return;
    }
    const loadContent = async () => {
      setIsLoading(true);
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const text = await invoke<string>("launch_read_crash_report", {
          instanceId,
          filename: selectedReport.filename,
        });
        setReportContent(text);
      } catch (err) {
        setReportContent(`Failed to read crash report file: ${selectedReport.filename}\nError: ${err}`);
      } finally {
        setIsLoading(false);
      }
    };
    loadContent();
  }, [selectedReport]);

  const handleCopy = async () => {
    if (!reportContent) return;
    try {
      await navigator.clipboard.writeText(reportContent);
      setIsCopied(true);
      setTimeout(() => setIsCopied(false), 2000);
    } catch (err) {
      console.warn("Clipboard copy failed:", err);
    }
  };

  const handleOpenFolder = async () => {
    if (onOpenFolder) {
      await onOpenFolder();
      return;
    }
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("launch_open_crash_reports_dir", { instanceId });
    } catch (err) {
      console.warn("Failed to open crash folder:", err);
    }
  };

  const formatSize = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`;
    return `${(bytes / 1024).toFixed(1)} KB`;
  };

  const filteredReports = reports.filter((r) => {
    if (!searchFilter.trim()) return true;
    const q = searchFilter.toLowerCase();
    return (
      r.filename.toLowerCase().includes(q) ||
      r.title.toLowerCase().includes(q) ||
      r.summary.toLowerCase().includes(q)
    );
  });

  const renderContentLines = () => {
    if (!reportContent) return null;
    const lines = reportContent.split("\n");
    const q = contentSearch.trim().toLowerCase();

    return lines.map((line, idx) => {
      const isMatch = q && line.toLowerCase().includes(q);
      let colorClass = "text-zinc-300";

      if (line.includes("Exception") || line.includes("Error:") || line.includes("FATAL") || line.includes("CrashReport")) {
        colorClass = "text-red-400 font-medium";
      } else if (line.trim().startsWith("at ")) {
        colorClass = "text-zinc-400";
      } else if (line.startsWith("//") || line.startsWith("----")) {
        colorClass = "text-amber-400/90 font-medium";
      } else if (line.startsWith("Time:") || line.startsWith("Description:")) {
        colorClass = "text-white font-semibold";
      } else if (line.startsWith("--") || line.startsWith("Details:") || line.startsWith("Thread:")) {
        colorClass = "text-zinc-200 font-semibold";
      } else if (line.trim().startsWith("Flux") || line.trim().startsWith("Fabric")) {
        colorClass = "text-emerald-400";
      }

      return (
        <div
          key={idx}
          className={`flex leading-relaxed font-mono text-[11px] px-2 py-0.5 hover:bg-white/[0.04] transition-colors ${
            isMatch ? "bg-amber-500/20 text-amber-200" : ""
          }`}
        >
          <span className="w-12 text-right pr-4 text-zinc-600 select-none shrink-0 font-mono text-[10px]">
            {idx + 1}
          </span>
          <span className={`whitespace-pre-wrap break-all ${colorClass}`}>{line}</span>
        </div>
      );
    });
  };

  return (
    <div className="flex-1 flex flex-col md:flex-row overflow-hidden min-h-0 border border-white/[0.08] rounded-lg bg-[#0c0c0f]">
      {/* Left Pane: Crash Reports List (Clean edge-to-edge list, zero nested cards) */}
      <div className="w-full md:w-72 flex flex-col border-r border-white/[0.08] bg-[#09090b] shrink-0">
        {/* Header Toolbar */}
        <div className="p-3 border-b border-white/[0.08] flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 overflow-hidden">
            <IconAlertTriangle size={15} className="text-red-400 shrink-0" />
            <span className="text-xs font-semibold text-white truncate">
              {instanceName ? `${instanceName} Crashes` : "Crash Reports"}
            </span>
            <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-zinc-800 text-zinc-400 border border-white/10">
              {reports.length}
            </span>
          </div>
          <button
            type="button"
            onClick={fetchReports}
            className="text-[11px] text-zinc-400 hover:text-white font-mono px-1.5 py-0.5 rounded hover:bg-white/[0.06] transition-colors"
          >
            Refresh
          </button>
        </div>

        {/* Search input */}
        <div className="p-2 border-b border-white/[0.08]">
          <input
            type="text"
            placeholder="Filter reports..."
            value={searchFilter}
            onChange={(e) => setSearchFilter(e.target.value)}
            className="w-full px-2.5 py-1 text-xs bg-zinc-900 border border-white/10 rounded-md text-zinc-200 placeholder-zinc-500 focus:outline-none focus:border-white/30 font-mono"
          />
        </div>

        {/* Flush Report Rows */}
        <div className="flex-1 overflow-y-auto divide-y divide-white/[0.04] [scrollbar-gutter:stable]">
          {reports.length === 0 ? (
            <div className="p-6 text-center text-xs text-zinc-500">
              No crash reports found for this instance.
            </div>
          ) : filteredReports.length === 0 ? (
            <div className="p-4 text-center text-xs text-zinc-500">
              No reports matching "{searchFilter}"
            </div>
          ) : (
            filteredReports.map((rep) => {
              const isSelected = selectedReport?.filename === rep.filename;
              return (
                <button
                  key={rep.filename}
                  type="button"
                  onClick={() => setSelectedReport(rep)}
                  className={`w-full text-left p-3 transition-colors relative select-none ${
                    isSelected
                      ? "bg-red-500/10 text-white"
                      : "text-zinc-300 hover:bg-white/[0.04]"
                  }`}
                >
                  {/* Left Active Rail */}
                  {isSelected && (
                    <span className="absolute left-0 top-0 bottom-0 w-0.5 bg-red-500" />
                  )}
                  <div className="flex items-center justify-between gap-1 mb-1">
                    <span className="text-[11px] font-mono text-zinc-400">
                      {rep.formatted_time}
                    </span>
                    {rep.is_recent && (
                      <span className="px-1.5 py-0.2 rounded text-[9px] font-bold bg-red-500/20 text-red-300 border border-red-500/30">
                        CRASH
                      </span>
                    )}
                  </div>
                  <div className="text-xs font-semibold text-white truncate mb-0.5">
                    {rep.title}
                  </div>
                  <div className="text-[10px] text-zinc-400 truncate font-mono">
                    {rep.summary}
                  </div>
                  <div className="flex items-center justify-between text-[10px] text-zinc-500 mt-1.5 font-mono">
                    <span className="truncate pr-2">{rep.filename}</span>
                    <span className="shrink-0">{formatSize(rep.size_bytes)}</span>
                  </div>
                </button>
              );
            })
          )}
        </div>

        {/* Bottom Folder Button */}
        <div className="p-2 border-t border-white/[0.08] bg-[#09090b]">
          <button
            type="button"
            onClick={handleOpenFolder}
            className="w-full flex items-center justify-center gap-2 px-3 py-1.5 text-xs text-zinc-300 hover:text-white rounded-md bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.08] transition-colors"
          >
            <IconFolder size={14} className="text-zinc-400" />
            <span>Open Crash Folder</span>
          </button>
        </div>
      </div>

      {/* Right Pane: Selected Report Stacktrace (Clean Workbench, zero nested boxes) */}
      <div className="flex-1 flex flex-col overflow-hidden min-h-0 bg-[#0a0a0d]">
        {selectedReport ? (
          <>
            {/* Top Toolbar */}
            <div className="p-3 border-b border-white/[0.08] bg-[#0c0c10] flex flex-col sm:flex-row sm:items-center justify-between gap-3 shrink-0">
              <div className="space-y-0.5">
                <div className="flex items-center gap-2">
                  <span className="px-2 py-0.5 rounded text-[10px] font-bold font-mono bg-red-500/20 text-red-300 border border-red-500/30">
                    CRASH DETECTED
                  </span>
                  <span className="text-xs font-mono text-zinc-400">
                    {selectedReport.formatted_time}
                  </span>
                </div>
                <h4 className="text-xs font-bold text-white truncate max-w-lg">
                  {selectedReport.title}
                </h4>
                {selectedReport.suspected_mod && (
                  <div className="text-[11px] font-mono text-amber-300">
                    Suspected mod: {selectedReport.suspected_mod}
                  </div>
                )}
                {selectedReport.diagnosis && (
                  <div className="mt-1.5 px-2.5 py-1.5 rounded bg-red-500/10 border border-red-500/25 text-[11px] text-red-200 max-w-xl">
                    <span className="font-semibold text-red-300">{selectedReport.diagnosis.title}: </span>
                    <span className="text-zinc-300">{selectedReport.diagnosis.remedy}</span>
                  </div>
                )}
              </div>

              <div className="flex items-center gap-2">
                <input
                  type="text"
                  placeholder="Find in log..."
                  value={contentSearch}
                  onChange={(e) => setContentSearch(e.target.value)}
                  className="w-36 px-2.5 py-1 text-xs bg-zinc-900 border border-white/10 rounded-md text-zinc-200 placeholder-zinc-500 focus:outline-none focus:border-white/30 font-mono"
                />

                <button
                  type="button"
                  onClick={handleCopy}
                  className="inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium rounded-md bg-white/[0.08] hover:bg-white/[0.14] text-white border border-white/15 transition-colors cursor-pointer"
                >
                  {isCopied ? (
                    <>
                      <IconCheck size={14} className="text-emerald-400" />
                      <span>Copied!</span>
                    </>
                  ) : (
                    <>
                      <IconCopy size={14} />
                      <span>Copy Log</span>
                    </>
                  )}
                </button>
              </div>
            </div>

            {/* Code Viewer Viewport */}
            <div className="flex-1 p-3 overflow-y-auto overflow-x-auto select-text font-mono text-[11px] leading-relaxed [scrollbar-gutter:stable]">
              {isLoading ? (
                <div className="h-full flex items-center justify-center text-zinc-500 italic">
                  Loading crash report contents...
                </div>
              ) : (
                renderContentLines()
              )}
            </div>

            {/* Footer Summary */}
            <div className="px-3 py-2 border-t border-white/[0.08] bg-[#09090b] flex items-center justify-between text-[11px] text-zinc-400 font-mono shrink-0">
              <span>{reportContent.split("\n").length} total lines</span>
              <span>File: {selectedReport.filename} ({formatSize(selectedReport.size_bytes)})</span>
            </div>
          </>
        ) : (
          <div className="flex-1 flex flex-col items-center justify-center p-8 text-center text-zinc-500">
            <IconTerminal size={36} className="mb-2 text-zinc-600" />
            <h5 className="text-sm font-semibold text-zinc-300 mb-1">No Crash Report Selected</h5>
            <p className="text-xs text-zinc-500 max-w-sm">
              Select a crash report from the list on the left to inspect its stack trace and diagnostics.
            </p>
          </div>
        )}
      </div>
    </div>
  );
};
