import React, { useState, useEffect } from "react";
import { motion } from "framer-motion";
import { GlassPanel } from "../common/GlassPanel";
import { GlassButton } from "../common/GlassButton";
import { useDownloader } from "../../hooks/useDownloader";

export interface JavaRuntime {
  name: string;
  major_version: number;
  path: string;
  is_managed: boolean;
  is_valid: boolean;
}

export const JavaManager: React.FC = () => {
  const [runtimes, setRuntimes] = useState<JavaRuntime[]>([]);
  const [installingVersion, setInstallingVersion] = useState<number | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const { progress } = useDownloader();

  const fetchRuntimes = async () => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const list = await invoke<JavaRuntime[]>("detect_java_runtimes");
      setRuntimes(list);
    } catch {
      // Mock for browser preview
      setRuntimes([
        {
          name: "System Java 21 (Temurin)",
          major_version: 21,
          path: "C:\\Program Files\\Eclipse Adoptium\\jre-21\\bin\\javaw.exe",
          is_managed: false,
          is_valid: true,
        },
      ]);
    }
  };

  useEffect(() => {
    fetchRuntimes();
  }, []);

  const handleInstallAdoptium = async (version: number) => {
    try {
      setInstallingVersion(version);
      setStatusMessage(`Contacting Adoptium API and downloading Java ${version}...`);

      const { invoke } = await import("@tauri-apps/api/core");
      const runtime = await invoke<JavaRuntime>("install_adoptium_java", {
        majorVersion: version,
      });

      setStatusMessage(`Successfully installed ${runtime.name}!`);
      await fetchRuntimes();
    } catch (err: any) {
      setStatusMessage(`Installation failed: ${err.toString()}`);
    } finally {
      setInstallingVersion(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h3 className="text-base font-bold text-zinc-100">Java Runtime Environments</h3>
          <p className="text-xs text-zinc-400">
            Moon Launcher automatically selects the matching JRE from Adoptium per Minecraft version.
          </p>
        </div>
        <GlassButton size="sm" variant="secondary" onClick={fetchRuntimes}>
          <span>Scan Runtimes</span>
        </GlassButton>
      </div>

      {/* Real-time Download Progress Bar during Java installation */}
      {installingVersion !== null && (
        <GlassPanel className="p-4 space-y-3 border border-white/10 bg-zinc-900/60">
          <div className="flex items-center justify-between">
            <div className="space-y-0.5">
              <div className="text-xs font-semibold text-zinc-200 flex items-center gap-2">
                <span>{progress?.current_file ? `Streaming ${progress.current_file}` : `Downloading Java ${installingVersion}...`}</span>
                <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-white/[0.08] text-white border border-white/20">
                  {progress?.status || "Connecting..."}
                </span>
              </div>
              <div className="text-[11px] font-mono text-zinc-400">
                {progress && progress.total_bytes > 0
                  ? `${(progress.downloaded_bytes / (1024 * 1024)).toFixed(1)} MB / ${(progress.total_bytes / (1024 * 1024)).toFixed(1)} MB • ${(progress.speed_bps / (1024 * 1024)).toFixed(2)} MB/s`
                  : statusMessage || "Connecting to Adoptium..."}
              </div>
            </div>
            <div className="text-xl font-mono font-bold text-white">
              {progress?.percent ? `${Math.round(progress.percent)}%` : "..."}
            </div>
          </div>
          <div className="w-full h-2.5 bg-zinc-950 rounded-full overflow-hidden border border-white/10">
            <motion.div
              className="h-full bg-gradient-to-r from-white to-zinc-300 rounded-full shadow-[0_0_8px_rgba(255,255,255,0.4)]"
              initial={{ width: "2%" }}
              animate={{ width: progress?.percent ? `${Math.max(2, progress.percent)}%` : "10%" }}
              transition={{ ease: "easeOut", duration: 0.15 }}
            />
          </div>
        </GlassPanel>
      )}

      {statusMessage && installingVersion === null && (
        <div className="p-3 rounded-xl bg-white/[0.06] border border-white/10 text-xs text-zinc-300 font-mono">
          {statusMessage}
        </div>
      )}

      {/* Detected Runtimes List */}
      <div className="grid grid-cols-1 gap-3">
        {runtimes.length === 0 ? (
          <GlassPanel className="p-4 text-center text-xs text-zinc-400">
            No Java runtimes currently detected. Download an Adoptium runtime below.
          </GlassPanel>
        ) : (
          runtimes.map((r, idx) => (
            <GlassPanel
              key={idx}
              className="p-4 flex items-center justify-between border border-white/[0.06] bg-zinc-900/40"
            >
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  <span className="font-semibold text-sm text-zinc-200">{r.name}</span>
                  <span className="text-[10px] font-mono font-semibold px-2 py-0.5 rounded bg-white/[0.08] text-white border border-white/20">
                    Java {r.major_version}
                  </span>
                  {r.is_managed ? (
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                      Managed (Moon)
                    </span>
                  ) : (
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-zinc-500/10 text-zinc-400 border border-zinc-500/20">
                      System Installed
                    </span>
                  )}
                </div>
                <div className="text-[11px] font-mono text-zinc-400 truncate max-w-xl">
                  {r.path}
                </div>
              </div>
              <div className="flex items-center gap-2">
                <span className="w-2 h-2 rounded-full bg-emerald-400" />
                <span className="text-xs text-zinc-300">Ready</span>
              </div>
            </GlassPanel>
          ))
        )}
      </div>

      {/* Auto Install Options */}
      <div className="space-y-3 pt-2">
        <h4 className="text-xs font-semibold text-zinc-300 uppercase tracking-wider">
          Download Adoptium Temurin JRE
        </h4>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          {[
            { ver: 21, label: "Java 21 (Recommended)", desc: "For Minecraft 1.20.5+ and 1.21" },
            { ver: 17, label: "Java 17", desc: "For Minecraft 1.17 to 1.20.4" },
            { ver: 8, label: "Java 8", desc: "For legacy Minecraft ≤1.16.5" },
          ].map((item) => (
            <GlassPanel
              key={item.ver}
              className="p-4 flex flex-col justify-between space-y-3 border border-white/[0.06] bg-zinc-900/30"
            >
              <div>
                <div className="font-semibold text-sm text-zinc-100">{item.label}</div>
                <div className="text-[11px] text-zinc-400 mt-1">{item.desc}</div>
              </div>
              <GlassButton
                size="sm"
                variant="primary"
                disabled={installingVersion !== null}
                onClick={() => handleInstallAdoptium(item.ver)}
              >
                <span>{installingVersion === item.ver ? "Installing..." : "Auto-Download"}</span>
              </GlassButton>
            </GlassPanel>
          ))}
        </div>
      </div>
    </div>
  );
};
