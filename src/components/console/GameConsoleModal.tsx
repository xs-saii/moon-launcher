import React, { useState, useEffect, useRef } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { IconClose, IconTerminal, IconTrash, IconAlertTriangle } from "../icons";
import { CrashReportViewer } from "./CrashReportViewer";

interface LogLine {
  line: string;
  stream: string;
}

interface GameConsoleModalProps {
  isOpen: boolean;
  onClose: () => void;
  instanceName: string;
  instanceId: string;
  isRunning: boolean;
  pid: number | null;
  logs: LogLine[];
  onClearLogs: () => void;
  onKillInstance: () => void;
  initialTab?: "console" | "crashes";
}

export const GameConsoleModal: React.FC<GameConsoleModalProps> = ({
  isOpen,
  onClose,
  instanceName,
  instanceId,
  isRunning,
  pid,
  logs,
  onClearLogs,
  onKillInstance,
  initialTab = "console",
}) => {
  const [activeTab, setActiveTab] = useState<"console" | "crashes">(initialTab);
  const [autoScroll, setAutoScroll] = useState(true);
  const logContainerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (isOpen && initialTab) {
      setActiveTab(initialTab);
    }
  }, [isOpen, initialTab]);

  useEffect(() => {
    if (activeTab === "console" && autoScroll && logContainerRef.current) {
      logContainerRef.current.scrollTop = logContainerRef.current.scrollHeight;
    }
  }, [logs, autoScroll, activeTab]);

  if (!isOpen) return null;

  const formatLogLevel = (line: string) => {
    if (
      line.includes("/ERROR") ||
      line.includes("Exception") ||
      line.includes("Error") ||
      line.startsWith("[ERR]")
    ) {
      return "text-red-400 font-medium";
    }
    if (line.includes("/WARN") || line.includes("Warning")) {
      return "text-amber-400";
    }
    if (line.includes("/INFO")) {
      return "text-zinc-300";
    }
    if (line.startsWith("[Moon Launcher]") || line.startsWith("[Flux Launcher]")) {
      return "text-white font-semibold";
    }
    return "text-zinc-400";
  };

  return (
    <AnimatePresence>
      <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/75 backdrop-blur-sm">
        <motion.div
          initial={{ opacity: 0, scale: 0.98 }}
          animate={{ opacity: 1, scale: 1 }}
          exit={{ opacity: 0, scale: 0.98 }}
          transition={{ duration: 0.15, ease: "easeOut" }}
          className="w-full max-w-5xl h-[84vh] flex flex-col"
        >
          <div className="flex-1 flex flex-col p-5 border border-white/10 bg-[#0c0c0f] shadow-2xl rounded-xl overflow-hidden min-h-0">
            {/* Header Toolbar */}
            <div className="flex flex-col sm:flex-row sm:items-center justify-between border-b border-white/[0.08] pb-3 gap-3 shrink-0">
              <div className="flex items-center gap-3">
                <div className="w-8 h-8 rounded-md bg-white/[0.06] border border-white/10 flex items-center justify-center text-white">
                  <IconTerminal size={16} />
                </div>
                <div>
                  <div className="flex items-center gap-2">
                    <h3 className="text-sm font-bold text-white">{instanceName}</h3>
                    {isRunning ? (
                      <span className="flex items-center gap-1.5 px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/15 text-emerald-400 border border-emerald-500/30">
                        <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
                        Running (PID {pid || "..."})
                      </span>
                    ) : (
                      <span className="px-2 py-0.5 rounded text-[10px] font-mono bg-zinc-800 text-zinc-400 border border-white/10">
                        Stopped
                      </span>
                    )}
                  </div>
                  <p className="text-[10px] text-zinc-500 font-mono">
                    ID: {instanceId}
                  </p>
                </div>
              </div>

              {/* View Switcher: Live Console vs Crash Reports */}
              <div className="flex items-center gap-2">
                <div className="flex items-center gap-1 bg-zinc-900 p-0.5 rounded-md border border-white/10">
                  <button
                    type="button"
                    onClick={() => setActiveTab("console")}
                    className={`px-3 py-1 rounded text-xs font-medium transition-all ${
                      activeTab === "console"
                        ? "bg-white/[0.1] text-white font-semibold border border-white/15"
                        : "text-zinc-400 hover:text-white"
                    }`}
                  >
                    Live Console
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveTab("crashes")}
                    className={`flex items-center gap-1.5 px-3 py-1 rounded text-xs font-medium transition-all ${
                      activeTab === "crashes"
                        ? "bg-red-500/20 text-red-300 font-semibold border border-red-500/30"
                        : "text-zinc-400 hover:text-white"
                    }`}
                  >
                    <IconAlertTriangle size={13} className="text-red-400" />
                    <span>Crash Reports</span>
                  </button>
                </div>

                {activeTab === "console" && (
                  <>
                    <label className="flex items-center gap-1.5 text-xs text-zinc-400 cursor-pointer select-none px-2 py-1 rounded hover:bg-white/[0.04]">
                      <input
                        type="checkbox"
                        checked={autoScroll}
                        onChange={(e) => setAutoScroll(e.target.checked)}
                        className="rounded border-white/20 bg-zinc-900 text-white focus:ring-0"
                      />
                      <span>Auto-scroll</span>
                    </label>

                    <button
                      onClick={onClearLogs}
                      title="Clear console output"
                      className="p-1.5 rounded-md text-zinc-400 hover:text-white hover:bg-white/[0.06] transition-colors"
                    >
                      <IconTrash size={15} />
                    </button>
                  </>
                )}

                {isRunning && (
                  <button
                    onClick={onKillInstance}
                    className="px-2.5 py-1 text-xs font-semibold rounded-lg bg-red-500/20 hover:bg-red-500 text-red-200 hover:text-white border border-red-500/30 active:scale-95 transition-all cursor-pointer"
                  >
                    Kill Process
                  </button>
                )}

                <button
                  onClick={onClose}
                  className="p-1.5 rounded-md text-zinc-400 hover:text-white hover:bg-white/[0.06] transition-colors ml-1"
                >
                  <IconClose size={15} />
                </button>
              </div>
            </div>

            {/* Main Content Area */}
            <div className="flex-1 overflow-hidden min-h-0 pt-3 flex flex-col">
              {activeTab === "console" ? (
                <>
                  <div
                    ref={logContainerRef}
                    className="flex-1 bg-[#070709] border border-white/[0.08] rounded-md p-3.5 overflow-y-auto select-text text-xs leading-relaxed font-mono [scrollbar-gutter:stable]"
                  >
                    {logs.length === 0 ? (
                      <div className="h-full flex items-center justify-center text-zinc-500 italic">
                        No logs recorded yet. Launching game client...
                      </div>
                    ) : (
                      logs.map((entry, idx) => (
                        <div
                          key={idx}
                          className={`font-mono whitespace-pre-wrap break-all ${formatLogLevel(
                            entry.line
                          )}`}
                        >
                          {entry.line}
                        </div>
                      ))
                    )}
                  </div>

                  {/* Footer Controls */}
                  <div className="mt-2.5 flex items-center justify-between text-xs text-zinc-500 shrink-0 font-mono">
                    <span>{logs.length} lines captured</span>
                    <button
                      onClick={onClose}
                      className="px-3 py-1 text-xs rounded-md bg-zinc-900 border border-white/10 text-zinc-300 hover:text-white hover:bg-zinc-800 transition-colors"
                    >
                      Dismiss
                    </button>
                  </div>
                </>
              ) : (
                <CrashReportViewer instanceId={instanceId} instanceName={instanceName} />
              )}
            </div>
          </div>
        </motion.div>
      </div>
    </AnimatePresence>
  );
};
