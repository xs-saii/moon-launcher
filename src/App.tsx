import React, { useState, useEffect, useCallback, useRef } from "react";
import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { motion, AnimatePresence } from "framer-motion";
import { HeroStage } from "./components/common/HeroStage";
import { GlassPanel } from "./components/common/GlassPanel";
import {
  IconPlay,
  IconLayers,
  IconBox,
  IconDownload,
  IconSettings,
  IconMinus,
  IconClose,
  FluxLogo,
  FluxLogoSmall,
} from "./components/icons";
import { useDownloader } from "./hooks/useDownloader";
import { isCompanionSupportedVersion, getRecommendedJavaVersion } from "./constants/companion";
import { CreateInstanceModal } from "./components/instances/CreateInstanceModal";
import { InstanceConfig } from "./components/instances/InstanceSettingsModal";
import { InstanceConfigView } from "./components/instances/InstanceConfigView";
import { AccountModal } from "./components/auth/AccountModal";
import { GameConsoleModal } from "./components/console/GameConsoleModal";
import { ToastContainer } from "./components/common/ToastContainer";
import { PlayerAvatar } from "./components/common/PlayerAvatar";
import { toast } from "./stores/useToastStore";
import { useAuthStore } from "./stores/useAuthStore";
import { FLUX_PERFORMANCE_MODS } from "./constants/performanceEngine";
import { open as openBrowser } from "@tauri-apps/plugin-shell";
import { ModrinthBrowser } from "./components/modrinth/ModrinthBrowser";
import { ProjectDetailsModal } from "./components/modrinth/ProjectDetailsModal";
import { DependencyResolutionModal } from "./components/modrinth/DependencyResolutionModal";
import { useModrinthStore, ProjectVersion, SearchResultHit } from "./stores/useModrinthStore";
import { IconCompass } from "./components/icons/NavIcons";
import { useThemeStore } from "./stores/useThemeStore";
import { KineticLoader } from "./components/common/KineticLoader";
import { UpdateCheckerCard } from "./components/settings/UpdateCheckerCard";
import { AppStartupLoadingScreen } from "./components/common/AppStartupLoadingScreen";
import { MandatoryUpdateModal, UpdateInfo } from "./components/update/MandatoryUpdateModal";
import { DownloadCenterView } from "./components/downloads/DownloadCenterView";
import { initGlobalDownloadListener, useDownloadStore } from "./stores/useDownloadStore";

interface SystemInfo {
  app_name: string;
  app_version: string;
  total_ram_mb: number;
  available_ram_mb: number;
  cpu_count: number;
  flux_memory_mb?: number;
  flux_cpu_pct?: number;
}

export const App: React.FC = () => {
  const [isInitialAppLoading, setIsInitialAppLoading] = useState(true);
  const handleStartupLoaded = useCallback(() => {
    setIsInitialAppLoading(false);
  }, []);
  const [mandatoryUpdate, setMandatoryUpdate] = useState<UpdateInfo | null>(null);
  const [isUpdateModalDismissed, setIsUpdateModalDismissed] = useState(false);
  const [activeTab, setActiveTab] = useState<"play" | "instances" | "modrinth" | "downloads" | "settings">("play");
  const [systemInfo, setSystemInfo] = useState<SystemInfo | null>(null);
  const [instances, setInstances] = useState<InstanceConfig[]>([]);
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [settingsInstance, setSettingsInstance] = useState<InstanceConfig | null>(null);
  const [isAccountModalOpen, setIsAccountModalOpen] = useState(false);
  const [selectedInstanceId, setSelectedInstanceId] = useState<string | null>(null);
  const [sortOrder, setSortOrder] = useState<"last_played" | "name" | "version">("last_played");
  const [showInstancesPanel, setShowInstancesPanel] = useState<boolean>(
    () => localStorage.getItem("moon_ui_show_instances") !== "false"
  );
  const [rocketBlast, setRocketBlast] = useState(false);

  const toggleInstancesPanel = () => {
    setShowInstancesPanel((prev) => {
      const next = !prev;
      localStorage.setItem("moon_ui_show_instances", String(next));
      return next;
    });
  };


  const { accounts, activeAccount, hasFetched: authHasFetched, fetchAccounts } = useAuthStore();
  const hasPromptedAccountRef = useRef(false);
  const { fetchTheme } = useThemeStore();
  const { isDownloading } = useDownloader();
  const isAnyDownloadActive = useDownloadStore((s) => s.downloads.some((d) => d.status === "downloading"));

  const {
    selectedProject,
    projectVersions,
    openProjectDetails,
    closeProjectDetails,
    resolutionResult,
    isInstalling,
    installedItems,
    fetchInstalledItems,
    openDependencyResolver,
    closeDependencyResolver,
    confirmInstallation,
  } = useModrinthStore();



  const sortedInstances = React.useMemo(() => {
    return [...instances].sort((a, b) => {
      if (sortOrder === "name") {
        return a.name.localeCompare(b.name);
      }
      if (sortOrder === "version") {
        return (b.version || "").localeCompare(a.version || "");
      }
      const aTime = a.last_played
        ? (a.last_played < 10000000000 ? a.last_played * 1000 : a.last_played)
        : (a.created_at < 10000000000 ? a.created_at * 1000 : a.created_at || 0);
      const bTime = b.last_played
        ? (b.last_played < 10000000000 ? b.last_played * 1000 : b.last_played)
        : (b.created_at < 10000000000 ? b.created_at * 1000 : b.created_at || 0);
      return bTime - aTime;
    });
  }, [instances, sortOrder]);

  const filteredInstances = sortedInstances;



  const activeInstance = React.useMemo(() => {
    if (selectedInstanceId) {
      const found = instances.find((i) => i.id === selectedInstanceId);
      if (found) return found;
    }
    return sortedInstances[0] || null;
  }, [instances, selectedInstanceId, sortedInstances]);

  useEffect(() => {
    if (activeInstance?.id && !installedItems[activeInstance.id]) {
      fetchInstalledItems(activeInstance.id);
    }
  }, [activeInstance?.id]);

  const handleSelectProject = async (hit: SearchResultHit) => {
    try {
      const isLoaderIndependent = hit.project_type === "resourcepack" || hit.project_type === "shader";
      await openProjectDetails(
        hit.project_id,
        isLoaderIndependent ? undefined : activeInstance?.loader,
        isLoaderIndependent ? undefined : activeInstance?.version
      );
    } catch (e) {
      toast.error(`Failed to load project details: ${e}`);
    }
  };

  const handleInstallVersion = async (version: ProjectVersion) => {
    if (!activeInstance) {
      toast.error("Please create or select an instance first!");
      return;
    }
    try {
      await openDependencyResolver(
        version.id,
        activeInstance.id,
        activeInstance.version,
        activeInstance.loader
      );
    } catch (e) {
      toast.error(`Failed to resolve dependencies: ${e}`);
    }
  };

  const handleConfirmInstall = async (optionalIds: string[]) => {
    try {
      await confirmInstallation(optionalIds);
      toast.success("Installed successfully to instance!");
      closeDependencyResolver();
      closeProjectDetails();
    } catch (e) {
      toast.error(`Installation failed: ${e}`);
    }
  };

  // Launch and Live Game Process State
  const [launchingInstanceId, setLaunchingInstanceId] = useState<string | null>(null);
  const [runningInstanceId, setRunningInstanceId] = useState<string | null>(null);
  const [runningPid, setRunningPid] = useState<number | null>(null);
  const [launchStatus, setLaunchStatus] = useState<string | null>(null);
  const [launchProgress, setLaunchProgress] = useState<number | null>(null);
  const [downloadDetail, setDownloadDetail] = useState<string | null>(null);
  const [isConsoleOpen, setIsConsoleOpen] = useState(false);
  const [consoleInitialTab, setConsoleInitialTab] = useState<"console" | "crashes">("console");
  const [consoleInstance, setConsoleInstance] = useState<InstanceConfig | null>(null);
  const [gameLogs, setGameLogs] = useState<Array<{ line: string; stream: string }>>([]);

  const launchingInstanceIdRef = useRef<string | null>(null);
  const runningInstanceIdRef = useRef<string | null>(null);

  useEffect(() => {
    launchingInstanceIdRef.current = launchingInstanceId;
  }, [launchingInstanceId]);

  useEffect(() => {
    runningInstanceIdRef.current = runningInstanceId;
  }, [runningInstanceId]);

  const selectedInstance = React.useMemo(() => {
    if (selectedInstanceId) {
      const found = instances.find((i) => i.id === selectedInstanceId);
      if (found) return found;
    }
    if (runningInstanceId) {
      const running = instances.find((i) => i.id === runningInstanceId);
      if (running) return running;
    }
    return sortedInstances[0] || null;
  }, [instances, selectedInstanceId, runningInstanceId, sortedInstances]);

  // Disable default browser/Edge right-click context menu globally
  useEffect(() => {
    const handleGlobalContextMenu = (e: MouseEvent) => {
      e.preventDefault();
    };
    window.addEventListener("contextmenu", handleGlobalContextMenu, true);
    document.addEventListener("contextmenu", handleGlobalContextMenu, true);
    return () => {
      window.removeEventListener("contextmenu", handleGlobalContextMenu, true);
      document.removeEventListener("contextmenu", handleGlobalContextMenu, true);
    };
  }, []);

  // Listen for real-time game logs, launch progress, and game exit events
  useEffect(() => {
    let unlistenProgress: (() => void) | undefined;
    let unlistenDl: (() => void) | undefined;
    let unlistenLog: (() => void) | undefined;
    let unlistenExit: (() => void) | undefined;
        let unlistenWindowShown: (() => void) | undefined;
    let flushTimeout: ReturnType<typeof setTimeout> | null = null;

    const setupListeners = async () => {
      try {
        unlistenProgress = await listen<any>("launch-progress", (event) => {
          if (!launchingInstanceIdRef.current && !runningInstanceIdRef.current) {
            return;
          }
          setLaunchStatus(event.payload.message);
          if (typeof event.payload.progress === "number") {
            setLaunchProgress(Math.round(event.payload.progress * 100));
          }
        });

        unlistenDl = await listen<any>("download://progress", (event) => {
          if (!launchingInstanceIdRef.current && !runningInstanceIdRef.current) {
            return;
          }
          const dl = event.payload;
          if (!dl) return;
          if (dl.status?.includes("cache")) {
            setDownloadDetail(`${dl.current_file} (Instant verified from local store)`);
            if (typeof dl.percent === "number") {
              setLaunchProgress(Math.round(dl.percent));
            }
          } else if (dl.total_bytes > 0 && dl.downloaded_bytes > 0) {
            const mbDown = (dl.downloaded_bytes / (1024 * 1024)).toFixed(1);
            const mbTot = (dl.total_bytes / (1024 * 1024)).toFixed(1);
            const speed = (dl.speed_bps / (1024 * 1024)).toFixed(1);
            setDownloadDetail(`${dl.current_file} (${mbDown}/${mbTot} MB • ${speed} MB/s)`);
            if (typeof dl.percent === "number") {
              setLaunchProgress((prev) => Math.max(prev ?? 15, Math.round(dl.percent)));
            }
          }
        });

        let logBuffer: Array<{ line: string; stream: string }> = [];

        const flushLogs = () => {
          if (logBuffer.length === 0) return;
          const incoming = logBuffer;
          logBuffer = [];
          flushTimeout = null;
          setGameLogs((prev) => {
            const combined = prev.concat(incoming);
            return combined.length > 1500 ? combined.slice(-1500) : combined;
          });
        };

        unlistenLog = await listen<any>("game-log", (event) => {
          const rawLine = event.payload?.line || "";
          logBuffer.push({ line: rawLine, stream: event.payload.stream });
          if (!flushTimeout) {
            flushTimeout = setTimeout(flushLogs, 80);
          }
          if (rawLine) {
            if (rawLine.includes("Loading ") && rawLine.includes("mods")) {
              setLaunchStatus(rawLine.replace(/\[.*?\]\s*/g, ""));
            } else if (rawLine.includes("Loading Minecraft")) {
              setLaunchStatus("Bootstrapping Minecraft & Fabric Loader...");
            } else if (rawLine.includes("MIXIN Subsystem")) {
              setLaunchStatus("Applying mod mixins & engine hooks...");
            } else if (rawLine.includes("Searching for graphics cards") || rawLine.includes("Found graphics adapter")) {
              setLaunchStatus("Initializing GPU graphics pipeline...");
            } else if (rawLine.includes("Vanilla bootstrap")) {
              setLaunchStatus("Bootstrapping Minecraft core engine...");
            } else if (rawLine.includes("Setting user:")) {
              setLaunchStatus("Initializing player profile & textures...");
            } else if (rawLine.includes("Reloading ResourceManager") || rawLine.includes("Reloading")) {
              setLaunchStatus("Loading game textures & resource packs...");
            }
          }
        });

        const restoreLauncherWindow = async () => {
          try {
            const { getCurrentWindow } = await import("@tauri-apps/api/window");
            const win = getCurrentWindow();
            await win.show();
            await win.unminimize();
            await win.setFocus();
          } catch (err) {
            console.warn("Failed to restore window:", err);
          }
        };

        unlistenWindowShown = await listen<any>("game-window-shown", async (_event) => {
          setLaunchingInstanceId(null);
          setLaunchStatus(null);
          setLaunchProgress(null);
          setDownloadDetail(null);
          setIsConsoleOpen(false);
          try {
            const { getCurrentWindow } = await import("@tauri-apps/api/window");
            await getCurrentWindow().hide();
          } catch (err) {
            console.warn("Failed to hide window on game-window-shown:", err);
          }
        });

        unlistenExit = await listen<any>("game-exit", async (event) => {
          setRunningInstanceId(null);
          setRunningPid(null);
          setLaunchingInstanceId(null);
          setLaunchStatus(null);
          setLaunchProgress(null);
          setDownloadDetail(null);
          await restoreLauncherWindow();
          const code = event.payload.exit_code;
          const isNormalOrUserClose = code === 0 || code === -1073741510 || code === 143 || code === 130;
          if (!isNormalOrUserClose) {
            toast.error(`Game stopped unexpectedly (Exit code: ${code}). Opening crash diagnostics.`);
            setConsoleInitialTab("crashes");
            setIsConsoleOpen(true);
          } else {
            setIsConsoleOpen(false);
            toast.info("Game client closed normally.");
          }
        });
      } catch (e) {
        console.warn("Event listeners setup failed", e);
      }
    };

    setupListeners();

    return () => {
      if (flushTimeout) clearTimeout(flushTimeout);
      unlistenProgress?.();
      unlistenDl?.();
      unlistenLog?.();
      unlistenWindowShown?.();
      unlistenExit?.();
    };
  }, []);

  // Redundant Heartbeat Poller: verifies OS process status every second
  // Ensures that closing Minecraft via Alt+F4 or window X instantly resets state
  useEffect(() => {
    if (!runningInstanceId) return;

    const interval = setInterval(async () => {
      try {
        const isRunning = await invoke<boolean>("is_instance_running", {
          instanceId: runningInstanceId,
        });
        if (!isRunning) {
          setRunningInstanceId(null);
          setRunningPid(null);
          setLaunchingInstanceId(null);
          setLaunchStatus(null);
          setLaunchProgress(null);
          setDownloadDetail(null);
          setIsConsoleOpen(false);
          try {
            const { getCurrentWindow } = await import("@tauri-apps/api/window");
            const win = getCurrentWindow();
            await win.show();
            await win.unminimize();
            await win.setFocus();
          } catch {}
        }
      } catch (e) {
        console.warn("Heartbeat error checking instance process", e);
      }
    }, 1000);

    return () => clearInterval(interval);
  }, [runningInstanceId]);

  // When Game Console opens, fetch latest logs from disk
  useEffect(() => {
    if (isConsoleOpen) {
      const targetId = runningInstanceId || activeInstance?.id;
      if (targetId) {
        invoke<string[]>("launch_get_latest_log", { instanceId: targetId })
          .then((lines) => {
            if (lines && lines.length > 0) {
              setGameLogs(lines.map((l) => ({ line: l, stream: "stdout" })));
            }
          })
          .catch((err) => console.log("No latest.log available:", err));
      }
    }
  }, [isConsoleOpen, runningInstanceId, activeInstance?.id]);

  const handleMinimize = async (e?: React.MouseEvent) => {
    if (e) {
      e.preventDefault();
      e.stopPropagation();
    }
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("window_minimize");
    } catch {
      try {
        const { getCurrentWindow } = await import("@tauri-apps/api/window");
        await getCurrentWindow().minimize();
      } catch (err) {
        console.warn("Minimize failed:", err);
      }
    }
  };

  const handleClose = async (e?: React.MouseEvent) => {
    if (e) {
      e.preventDefault();
      e.stopPropagation();
    }
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      await invoke("window_close");
    } catch {
      try {
        const { getCurrentWindow } = await import("@tauri-apps/api/window");
        await getCurrentWindow().close();
      } catch (err) {
        console.warn("Close failed:", err);
      }
    }
  };

  const handleStartDrag = async (e: React.MouseEvent) => {
    if (e.button === 0) {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        await invoke("window_start_dragging");
      } catch (err) {
        console.warn("Drag failed:", err);
      }
    }
  };

  const handleLaunch = async (inst: InstanceConfig) => {
    if (runningInstanceId) {
      toast.info("A Minecraft instance is already running. Showing game console.");
      setIsConsoleOpen(true);
      return;
    }

    if (!activeAccount) {
      toast.error("Please add or select a Minecraft account before launching.");
      setIsAccountModalOpen(true);
      return;
    }

    try {
      setConsoleInstance(inst);
      setConsoleInitialTab("console");
      setLaunchingInstanceId(inst.id);
      setLaunchStatus("Preparing launch environment & checking client binaries...");
      setLaunchProgress(5);
      setDownloadDetail(null);
      setGameLogs([]);

      const pid = await invoke<number>("launch_instance", { instanceId: inst.id });

      setRunningInstanceId(inst.id);
      setRunningPid(pid);
      setLaunchStatus("Minecraft running! Opening game window...");
      setLaunchProgress(100);
      toast.success(`"${inst.name}" running (PID: ${pid}). Game window opening...`);

      // Auto-dismiss launch overlay after 1.5 seconds so user's desktop/screen is never blocked
      setTimeout(() => {
        setLaunchingInstanceId((curr) => (curr === inst.id ? null : curr));
        setLaunchStatus(null);
        setLaunchProgress(null);
        setDownloadDetail(null);
      }, 1500);
    } catch (err: any) {
      setLaunchingInstanceId(null);
      setLaunchStatus(null);
      setLaunchProgress(null);
      setDownloadDetail(null);
      toast.error(`Launch failed: ${err.toString()}`);
    }
  };

  const handleKill = async (instanceId: string) => {
    try {
      await invoke("kill_instance", { instanceId });
      toast.info("Instance process killed.");
      setRunningInstanceId(null);
      setRunningPid(null);
      setLaunchingInstanceId(null);
      try {
        const { getCurrentWindow } = await import("@tauri-apps/api/window");
        const win = getCurrentWindow();
        await win.show();
        await win.unminimize();
        await win.setFocus();
      } catch {}
    } catch (err: any) {
      toast.error(`Failed to terminate instance: ${err.toString()}`);
    }
  };

  const handleStopLaunch = async () => {
    if (launchingInstanceId) {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        await invoke("kill_instance", { instanceId: launchingInstanceId }).catch(() => {});
      } catch {}
      setLaunchingInstanceId(null);
      setLaunchStatus(null);
      setLaunchProgress(null);
      setDownloadDetail(null);
      toast.info("Launch cancelled.");
    }
  };

  const fetchInstances = async () => {
    try {
      const { invoke } = await import("@tauri-apps/api/core");
      const list = await invoke<InstanceConfig[]>("list_instances");
      setInstances(list);
    } catch {
      setInstances([
        {
          id: "vanilla-1-21-1",
          name: "Latest Release",
          version: "1.21.1",
          loader: "vanilla",
          min_ram_mb: 2048,
          max_ram_mb: 4096,
          java_path: null,
          jvm_flags: null,
          created_at: Date.now(),
        },
      ]);
    }
  };

  useEffect(() => {
    const fetchSystemInfo = async () => {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const info = await invoke<SystemInfo>("get_system_info");
        setSystemInfo(info);
      } catch {
        setSystemInfo({
          app_name: "Moon Launcher",
          app_version: "3.0.2",
          total_ram_mb: 32768,
          available_ram_mb: 20480,
          cpu_count: 12,
          flux_memory_mb: 68.4,
          flux_cpu_pct: 0.1,
        });
      }
    };

    const checkForMandatoryUpdates = async () => {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const info = await invoke<UpdateInfo>("check_for_launcher_updates");
        if (info && info.available) {
          setMandatoryUpdate(info);
          toast.info(`New update available: v${info.latest_version} — ${info.release_notes || "Bugs fixed"}`, 8000);
        }
      } catch (e) {
        console.warn("Background update check failed:", e);
      }
    };

    // Live OS telemetry polling every 2 seconds
    fetchSystemInfo();
    const statsInterval = setInterval(fetchSystemInfo, 2000);

    fetchInstances();
    fetchAccounts();
    fetchTheme();
    checkForMandatoryUpdates();
    initGlobalDownloadListener();

    return () => clearInterval(statsInterval);
  }, []);

  useEffect(() => {
    if (!isInitialAppLoading && authHasFetched && accounts.length === 0 && !hasPromptedAccountRef.current) {
      hasPromptedAccountRef.current = true;
      setIsAccountModalOpen(true);
    }
  }, [isInitialAppLoading, authHasFetched, accounts.length]);

  return (
    <div className="flex flex-col h-screen w-screen overflow-hidden bg-[#0b0c10] text-[#e8e8ea] select-none relative">
      {/* Unified Draggable Top Navigation Bar */}
      <header
        data-tauri-drag-region
        onMouseDown={handleStartDrag}
        className="h-14 w-full shrink-0 flex items-center justify-between px-4 border-b border-white/[0.07] bg-[#0e1015] z-40 select-none cursor-default"
      >
        {/* Left: Moon Branding & Version */}
        <div data-tauri-drag-region className="flex items-center gap-2.5 shrink-0 cursor-default">
          <FluxLogoSmall size={20} />
          <span className="font-extrabold text-xs tracking-wider text-white uppercase">
            Moon
          </span>
          <span className="text-[11px] font-medium px-2 py-0.5 rounded-md bg-white/[0.06] text-zinc-300 border border-white/[0.08]">
            v{systemInfo?.app_version || "3.0.2"}
          </span>
          {mandatoryUpdate && (
            <button
              type="button"
              data-tauri-drag-region="none"
              style={{ WebkitAppRegion: "no-drag" } as React.CSSProperties}
              onClick={() => setIsUpdateModalDismissed(false)}
              className="flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-[10px] font-mono font-semibold bg-white/[0.08] text-white border border-white/[0.14] hover:bg-white/[0.14] transition-all cursor-pointer"
              title={`New update v${mandatoryUpdate.latest_version} available`}
            >
              <IconDownload size={11} className="shrink-0" />
              <span>v{mandatoryUpdate.latest_version} Ready</span>
            </button>
          )}
        </div>

        {/* Center: Clean Top Navigation Pills (No overlapping dark box) */}
        <nav
          data-tauri-drag-region="none"
          style={{ WebkitAppRegion: "no-drag" } as React.CSSProperties}
          onMouseDown={(e) => e.stopPropagation()}
          className="flex items-center gap-1"
        >
          {[
            { id: "play", label: "Play", icon: IconPlay },
            { id: "modrinth", label: "Mods", icon: IconCompass },
            { id: "downloads", label: "Downloads", icon: IconDownload },
            { id: "settings", label: "Settings", icon: IconSettings },
          ].map((tab) => {
            const isActive = activeTab === tab.id && !settingsInstance;
            const Icon = tab.icon;
            return (
              <button
                key={tab.id}
                type="button"
                aria-current={isActive ? "page" : undefined}
                onClick={() => {
                  setActiveTab(tab.id as any);
                  setSettingsInstance(null);
                }}
                className={`relative flex items-center gap-2 px-3.5 py-1.5 rounded-lg text-xs font-semibold transition-colors cursor-pointer ${
                  isActive ? "text-white" : "text-zinc-400 hover:text-zinc-100"
                }`}
              >
                {isActive && (
                  <motion.div
                    layoutId="topNavActivePill"
                    transition={{ type: "spring", stiffness: 450, damping: 34 }}
                    className="absolute inset-0 rounded-lg bg-white/[0.12] border border-white/[0.18]"
                  />
                )}
                <Icon size={14} className="relative z-10" />
                <span className="relative z-10">{tab.label}</span>
                {tab.id === "downloads" && (isDownloading || isAnyDownloadActive) && (
                  <span className="relative z-10 w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
                )}
              </button>
            );
          })}

          {runningInstanceId && (
            <button
              type="button"
              onClick={() => {
                setConsoleInitialTab("console");
                setIsConsoleOpen(true);
              }}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 hover:bg-emerald-500/25 transition-colors cursor-pointer ml-1"
            >
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
              <span>Console</span>
            </button>
          )}
        </nav>

        {/* Right: Account Pill + Window Controls */}
        <div
          data-tauri-drag-region="none"
          style={{ WebkitAppRegion: "no-drag" } as React.CSSProperties}
          className="flex items-center gap-2 shrink-0"
          onMouseDown={(e) => e.stopPropagation()}
        >
          <button
            type="button"
            onClick={() => setIsAccountModalOpen(true)}
            className="flex items-center gap-2 px-2.5 py-1 rounded-xl bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.1] transition-all cursor-pointer"
            title="Switch or manage Minecraft account"
          >
            {activeAccount ? (
              <PlayerAvatar
                skinUrl={activeAccount.skin_url}
                username={activeAccount.username}
                uuid={activeAccount.id}
                accountType={activeAccount.account_type}
                size={22}
              />
            ) : (
              <span className="w-[22px] h-[22px] rounded-md bg-white/[0.08] border border-white/15 flex items-center justify-center text-[10px] font-bold text-zinc-300">
                ?
              </span>
            )}
            <span className="text-xs font-bold text-white max-w-[110px] truncate">
              {activeAccount ? activeAccount.username : "Select Account"}
            </span>
          </button>

          <button
            type="button"
            onClick={handleMinimize}
            className="w-7 h-7 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/[0.08] active:scale-95 transition-all cursor-pointer"
            title="Minimize"
          >
            <IconMinus size={14} />
          </button>
          <button
            type="button"
            onClick={handleClose}
            className="w-7 h-7 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-red-500/80 active:scale-95 transition-all cursor-pointer"
            title="Close"
          >
            <IconClose size={14} />
          </button>
        </div>
      </header>

      {/* Full-Width Main Workspace */}
      <div className="flex flex-1 overflow-hidden h-[calc(100vh-3.5rem)] relative z-10">
        {/* Main Content Viewport */}
        <main className="flex-1 relative h-full min-h-0 overflow-hidden">
          {/* Instance Config / Settings View (Overlay) */}
          {settingsInstance && (
            <div className="absolute inset-0 w-full h-full flex flex-col overflow-hidden z-20 bg-[#0d0d12]/95 backdrop-blur-xl pointer-events-auto">
              <InstanceConfigView
                instance={settingsInstance}
                onBack={() => setSettingsInstance(null)}
                onUpdated={fetchInstances}
                onDeleted={() => {
                  setSettingsInstance(null);
                  fetchInstances();
                }}
                onLaunch={() => handleLaunch(settingsInstance)}
                isLaunching={launchingInstanceId === settingsInstance.id}
                isRunning={runningInstanceId === settingsInstance.id}
              />
            </div>
          )}

          {/* Play Home View */}
          <div
            aria-hidden={activeTab !== "play" || Boolean(settingsInstance)}
            className={`launcher-tab-panel absolute inset-0 w-full h-full flex flex-col p-5 gap-3 overflow-hidden ${
              activeTab === "play" && !settingsInstance ? "is-active" : ""
            }`}
          >
            {(() => {
              const isRunning = runningInstanceId !== null;
              const isLaunching = launchingInstanceId !== null;
              const primary = selectedInstance || sortedInstances[0] || null;
              const versionStr = primary?.version || "26.3";
              const loaderStr = primary?.loader === "vanilla" ? "Vanilla" : "Fabric";
              const ramGb = ((primary?.max_ram_mb || 4096) / 1024).toFixed(1);
              const isMoonSupported =
                versionStr === "26.3" ||
                versionStr.startsWith("1.21") ||
                versionStr.startsWith("1.16");

              return (
                <>
                  {/* Hero: real animated GIF scene + 3D Minecraft player */}
                  <div className="relative w-full flex-1 min-h-[260px] rounded-xl overflow-hidden border border-white/[0.1]">
                    <HeroStage
                      active={activeTab === "play" && !settingsInstance}
                      username={activeAccount?.username}
                      skinUrl={activeAccount?.skin_url}
                      uuid={activeAccount?.id}
                      accountType={activeAccount?.account_type}
                      skinVariant={activeAccount?.skin_variant}
                      isStanding={!showInstancesPanel}
                      versionStr={versionStr}
                      loaderStr={loaderStr}
                      instanceName={primary?.name || "Minecraft"}
                      ramGb={ramGb}
                      modCount={primary ? (installedItems[primary.id]?.length || 0) : 0}
                      isLaunching={isLaunching}
                      isRunning={isRunning}
                      moonEnabled={primary ? isMoonSupported && primary.enable_flux_mod !== false : false}
                    />
                    <div className="absolute inset-y-0 right-0 w-[40%] bg-gradient-to-l from-black/65 via-black/25 to-transparent pointer-events-none" />

                    {/* Instance info + Launch (right side, clear of the campfire) */}
                    <div className="absolute right-5 bottom-5 z-10 flex flex-col items-end gap-3 text-right w-[260px]">
                      <div className="space-y-0.5 min-w-0 w-full">
                        <div className="text-xs font-medium text-zinc-300">
                          {primary ? `${loaderStr} ${versionStr} · ${ramGb} GB RAM` : "No instance selected"}
                        </div>
                        <h1 className="text-xl font-bold text-white truncate" title={primary?.name}>
                          {primary ? primary.name : "Create an Instance"}
                        </h1>
                        <p className="text-xs text-zinc-400">
                          {primary
                            ? isMoonSupported && primary.enable_flux_mod !== false
                              ? "Moon Client enabled"
                              : `${loaderStr} profile`
                            : "Create a profile below to get started"}
                        </p>
                      </div>

                      {launchStatus && (isLaunching || isRunning) ? (
                        <div className="moon-card w-full p-3 rounded-xl space-y-2 text-left">
                          <div className="flex items-center justify-between text-xs gap-2">
                            <span className="text-white font-semibold truncate">
                              {isRunning ? "Game Running" : launchStatus || "Launching..."}
                            </span>
                            <span className="text-zinc-300 tabular-nums shrink-0">
                              {Math.round((launchProgress || 0) * 100)}%
                            </span>
                          </div>
                          <div className="w-full h-1.5 rounded-full bg-black/60 overflow-hidden">
                            <div
                              className="h-full bg-[#eceef2] transition-all duration-300"
                              style={{ width: `${Math.min(100, Math.round((launchProgress || 0) * 100))}%` }}
                            />
                          </div>
                          <div className="flex items-center justify-end gap-1.5 pt-0.5">
                            <button
                              type="button"
                              onClick={() => {
                                setConsoleInitialTab("console");
                                setIsConsoleOpen(true);
                              }}
                              className="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.08] text-zinc-200 hover:text-white transition-colors cursor-pointer"
                            >
                              Console
                            </button>
                            {isLaunching && (
                              <button
                                type="button"
                                onClick={handleStopLaunch}
                                className="px-2.5 py-1 rounded-lg text-[11px] font-medium bg-red-500/15 hover:bg-red-500/25 border border-red-500/25 text-red-300 transition-colors cursor-pointer"
                              >
                                Cancel
                              </button>
                            )}
                          </div>
                        </div>
                      ) : (
                        <div className="flex items-center gap-2">
                          {primary && (
                            <motion.button
                              type="button"
                              whileHover={{ scale: 1.04 }}
                              whileTap={{ scale: 0.95 }}
                              onClick={() => setSettingsInstance(primary)}
                              className="px-3 py-2.5 rounded-xl bg-[#161820]/90 hover:bg-[#1f222d] border border-white/[0.1] text-zinc-200 hover:text-white transition-colors cursor-pointer"
                              title="Configure Instance"
                            >
                              <IconSettings size={16} />
                            </motion.button>
                          )}
                          <motion.button
                            type="button"
                            whileHover={{ scale: 1.02 }}
                            whileTap={{ scale: 0.96 }}
                            disabled={!primary}
                            onClick={() => {
                              if (!primary || rocketBlast) return;
                              setRocketBlast(true);
                              setTimeout(() => handleLaunch(primary), 550);
                              setTimeout(() => setRocketBlast(false), 1600);
                            }}
                            className="moon-btn-primary px-7 py-2.5 rounded-xl text-sm flex items-center justify-center gap-2.5 cursor-pointer disabled:opacity-40 overflow-hidden"
                          >
                            <motion.span
                              animate={
                                rocketBlast || isLaunching
                                  ? {
                                      y: [0, 1.5, -24, 18, 0],
                                      x: [0, -1.5, 14, -10, 0],
                                      rotate: [0, -6, -14, 0, 0],
                                      opacity: [1, 1, 0, 0, 1],
                                    }
                                  : { y: 0, x: 0, rotate: 0, opacity: 1 }
                              }
                              transition={{ duration: 1.5, times: [0, 0.2, 0.65, 0.72, 1], ease: "easeInOut" }}
                              className="inline-flex items-center justify-center"
                            >
                              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
                                <path d="M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z" />
                                <path d="m12 15-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z" />
                                <path d="M9 12H4s.55-3.03 2-4c1.62-1.08 5 0 5 0" />
                                <path d="M12 15v5s3.03-.55 4-2c1.08-1.62 0-5 0-5" />
                              </svg>
                            </motion.span>
                            <span>Launch</span>
                          </motion.button>
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Bottom Grid (Compact, animated, collapsible, no FLIP flicker) */}
                  <div className="grid grid-cols-12 gap-3 shrink-0">
                    {/* Instances */}
                    <div className="col-span-12 moon-card rounded-xl p-3.5 flex flex-col gap-2.5 min-h-0 transition-all duration-200">
                      <div className="flex items-center justify-between shrink-0">
                        <div className="flex items-center gap-2">
                          <IconLayers size={13} className="text-zinc-300" />
                          <span className="text-xs font-semibold text-zinc-200">
                            Instances
                          </span>
                          <span className="text-[11px] px-1.5 py-0.2 rounded bg-white/[0.06] text-zinc-400 tabular-nums">
                            {sortedInstances.length}
                          </span>
                        </div>
                        <div className="flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => setIsCreateModalOpen(true)}
                            className="text-[11px] font-medium text-zinc-200 hover:text-white px-2.5 py-1 rounded-md bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.1] transition-colors cursor-pointer"
                          >
                            + New
                          </button>
                          <button
                            type="button"
                            onClick={toggleInstancesPanel}
                            className="text-[11px] font-medium text-zinc-400 hover:text-white px-2 py-1 rounded-md bg-white/[0.04] hover:bg-white/[0.09] border border-white/[0.08] transition-colors cursor-pointer"
                          >
                            {showInstancesPanel ? "Hide" : "Show"}
                          </button>
                        </div>
                      </div>

                      <AnimatePresence initial={false}>
                        {showInstancesPanel && (
                          <motion.div
                            key="instances-grid"
                            initial={{ opacity: 0, height: 0 }}
                            animate={{ opacity: 1, height: "auto" }}
                            exit={{ opacity: 0, height: 0 }}
                            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
                            className="overflow-hidden"
                          >
                            <div className="grid grid-cols-3 gap-2 max-h-[188px] overflow-y-auto pr-1 pt-0.5">
                              {sortedInstances.map((inst) => {
                                const isSelected = primary?.id === inst.id;
                                return (
                                  <div
                                    key={inst.id}
                                    onClick={() => setSelectedInstanceId(inst.id)}
                                    className={`p-2.5 rounded-lg border transition-all duration-150 cursor-pointer flex flex-col justify-between gap-2 hover:-translate-y-0.5 active:scale-[0.99] ${
                                      isSelected
                                        ? "bg-[#1e212b] border-white/25"
                                        : "bg-[#101217] border-white/[0.07] hover:border-white/15 hover:bg-[#151820]"
                                    }`}
                                  >
                                    <div className="space-y-0.5">
                                      <div className="flex items-center justify-between gap-1.5">
                                        <span className="text-[10px] font-medium px-1.5 py-0.2 rounded bg-white/[0.06] text-zinc-300 border border-white/[0.08]">
                                          {inst.loader === "vanilla" ? "Vanilla" : "Fabric"} {inst.version}
                                        </span>
                                        {isSelected && (
                                          <span className="text-[10px] font-medium text-emerald-400">
                                            Active
                                          </span>
                                        )}
                                      </div>
                                      <div className="text-xs font-semibold text-white truncate pt-0.5">
                                        {inst.name}
                                      </div>
                                      <div className="text-[11px] text-zinc-400">
                                        {((inst.max_ram_mb || 4096) / 1024).toFixed(1)} GB RAM
                                      </div>
                                    </div>
                                    <div className="flex items-center justify-between pt-1.5 border-t border-white/[0.06]">
                                      <button
                                        type="button"
                                        onClick={(e) => {
                                          e.stopPropagation();
                                          setSettingsInstance(inst);
                                        }}
                                        className="text-[11px] font-medium text-zinc-300 hover:text-white px-2 py-0.5 rounded bg-white/[0.05] hover:bg-white/[0.1] cursor-pointer transition-colors"
                                      >
                                        Configure
                                      </button>
                                      <button
                                        type="button"
                                        onClick={(e) => {
                                          e.stopPropagation();
                                          setSelectedInstanceId(inst.id);
                                          handleLaunch(inst);
                                        }}
                                        className="text-[11px] font-semibold text-zinc-950 bg-[#eceef2] hover:bg-white px-2.5 py-0.5 rounded cursor-pointer transition-colors"
                                      >
                                        Play
                                      </button>
                                    </div>
                                  </div>
                                );
                              })}

                              <motion.button
                                type="button"
                                whileHover={{ y: -2 }}
                                whileTap={{ scale: 0.985 }}
                                onClick={() => setIsCreateModalOpen(true)}
                                className="p-2.5 rounded-lg border border-dashed border-white/[0.12] hover:border-white/25 bg-transparent hover:bg-white/[0.03] transition-colors cursor-pointer flex flex-col items-center justify-center gap-0.5 text-zinc-400 hover:text-white min-h-[96px]"
                              >
                                <span className="text-base font-semibold leading-none">+</span>
                                <span className="text-[11px] font-medium">New Instance</span>
                              </motion.button>
                            </div>
                          </motion.div>
                        )}
                      </AnimatePresence>
                    </div>
                  </div>
                </>
              );
            })()}
          </div>

          {/* Instances Tab (Zero flicker - kept mounted in DOM) */}
          <div
            aria-hidden={activeTab !== "instances" || Boolean(settingsInstance)}
            className={`launcher-tab-panel absolute inset-0 w-full h-full flex flex-col justify-between p-5 overflow-hidden ${
              activeTab === "instances" && !settingsInstance
                ? "is-active"
                : ""
            }`}
          >
<div className="space-y-3.5 flex-1 min-h-0 flex flex-col">
                  {/* Top Header Bar */}
                  <div className="flex items-center justify-between pb-2.5 border-b border-white/[0.08] shrink-0">
                    <div className="flex items-center gap-2.5">
                      <IconLayers size={17} className="text-white" />
                      <h1 className="text-sm font-extrabold tracking-tight text-white">
                        Instances
                      </h1>
                    </div>
                    <div className="flex items-center gap-2 text-xs text-zinc-400">
                      <span className="w-1.5 h-1.5 rounded-full bg-white shadow-[0_0_8px_rgba(255,255,255,0.85)]" />
                      <span className="text-zinc-300 font-semibold">Ready</span>
                    </div>
                  </div>

                  {/* Selected Instance Hero Banner (Balanced proportions, landscape artwork) */}
                  {(() => {
                    const isRunning = runningInstanceId !== null;
                    const isLaunching = launchingInstanceId !== null;
                    const primary = selectedInstance || sortedInstances[0] || null;
                    const versionStr = primary?.version || "1.21.11";
                    const isCompanionSupported = isCompanionSupportedVersion(versionStr);
                    const ramGb = ((primary?.max_ram_mb || 4096) / 1024).toFixed(1);
                    const jreVer = getRecommendedJavaVersion(versionStr);

                    if (launchStatus && (isLaunching || isRunning)) {
                      return (
                        <div className="rounded-xl border border-white/20 bg-zinc-900/90 shadow-xl flex flex-col md:flex-row items-stretch justify-between shrink-0 overflow-hidden min-h-[175px]">
                          {/* Left: Animated Status Center */}
                          <div className="flex-1 p-5 flex flex-col items-center justify-center space-y-3">
                            <KineticLoader
                              size={42}
                              label={
                                launchStatus.toLowerCase().includes("download") ||
                                launchStatus.toLowerCase().includes("asset") ||
                                launchStatus.toLowerCase().includes("binar") ||
                                launchStatus.toLowerCase().includes("librar") ||
                                launchStatus.toLowerCase().includes("provisioning")
                                  ? "Downloading Game Dependencies Before Play..."
                                  : "Launching Moon Client..."
                              }
                              sublabel={launchStatus}
                            />
                            {launchProgress !== null && (
                              <div className="w-full max-w-md space-y-1.5 pt-1">
                                <div className="flex justify-between text-xs font-mono text-zinc-200">
                                  <span className="truncate pr-2">{downloadDetail || "Download & validation progress"}</span>
                                  <span className="font-bold shrink-0">{launchProgress}%</span>
                                </div>
                                <div className="w-full h-2 bg-zinc-950 rounded-full overflow-hidden border border-white/10 p-0.5">
                                  <motion.div
                                    className="h-full bg-white rounded-full shadow-[0_0_8px_rgba(255,255,255,0.4)]"
                                    initial={{ width: "2%" }}
                                    animate={{ width: `${Math.max(2, launchProgress)}%` }}
                                    transition={{ ease: "easeOut", duration: 0.15 }}
                                  />
                                </div>
                              </div>
                            )}
                          </div>

                          {/* Right: Artwork Banner with Seamless Obsidian Mask & Crisp Emblem */}
                          <div className="hidden md:block relative w-5/12 min-w-[260px] h-auto overflow-hidden shrink-0 select-none bg-transparent [mask-image:linear-gradient(to_right,transparent_0%,black_35%)]">
                            <img
                              src="/flux_background.jpg"
                              alt="Moon Background"
                              className="w-full h-full object-cover object-center opacity-75"
                            />
                            <div className="absolute inset-0 bg-gradient-to-r from-transparent via-[#09090b]/30 to-transparent pointer-events-none" />

                            <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                              <FluxLogo size={52} className="drop-shadow-[0_4px_24px_rgba(255,255,255,0.4)]" />
                            </div>

                            <div className="absolute bottom-2.5 right-3 text-[10px] font-mono text-zinc-300 bg-black/80 px-2.5 py-0.5 rounded border border-white/10">
                              {primary?.loader || "FABRIC"} {primary?.version || "1.21.11"} • LAUNCHING
                            </div>
                          </div>
                        </div>
                      );
                    }

                    return (
                      <div className="relative rounded-2xl border border-white/[0.10] bg-[#0b0b10] flex flex-col md:flex-row items-stretch justify-between shrink-0 overflow-hidden shadow-xl min-h-[158px]">
                        {/* Subtle ambient monochrome edge highlight */}
                        <div className="pointer-events-none absolute inset-x-0 top-0 h-px bg-gradient-to-r from-transparent via-white/25 to-transparent" />

                        {/* Left: Info & Launch Actions */}
                        <div className="relative z-10 min-w-0 flex-1 p-4 flex flex-col justify-between space-y-2.5">
                          <div className="space-y-1">
                            <div className="flex items-center gap-2 text-xs">
                              <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-white/[0.08] text-white border border-white/20 font-bold text-[10px] tracking-wide">
                                <span className="w-1.5 h-1.5 rounded-full bg-white shadow-[0_0_8px_rgba(255,255,255,0.9)]" />
                                SELECTED INSTANCE
                              </span>
                            </div>

                            <h2 className="text-xl md:text-2xl font-extrabold text-white truncate tracking-tight">
                              {primary ? primary.name : "Create an instance to start"}
                            </h2>
                            <p className="text-xs text-zinc-400 truncate font-medium">
                              A familiar world. A fresh adventure.
                            </p>

                            {/* Spec Badges */}
                            <div className="flex flex-wrap items-center gap-2 pt-1 text-[11px] font-mono">
                              <span className="px-2.5 py-1 rounded bg-zinc-900 border border-white/10 text-zinc-300">
                                {ramGb} GB RAM
                              </span>
                              <span className="px-2.5 py-1 rounded bg-zinc-900 border border-white/10 text-zinc-300">
                                Java {jreVer}
                              </span>
                              
                              {isCompanionSupported ? (
                                <span className="px-2.5 py-1 rounded-md bg-white/[0.08] text-zinc-100 border border-white/20 font-semibold">
                                  Moon Companion Available • {versionStr}
                                </span>
                              ) : (
                                <span className="px-2.5 py-1 rounded-md bg-zinc-800/80 text-zinc-400 border border-white/10 font-medium">
                                  Vanilla
                                </span>
                              )}
                            </div>
                          </div>

                          {/* Action Buttons */}
                          <div className="flex items-center gap-3 pt-1">
                            {primary ? (
                              <>
                                <button
                                  type="button"
                                  disabled={isLaunching}
                                  onClick={() => {
                                    if (isRunning) {
                                      setIsConsoleOpen(true);
                                    } else {
                                      handleLaunch(primary);
                                    }
                                  }}
                                  className="inline-flex items-center gap-2 px-6 py-2.5 rounded-xl font-bold text-xs bg-white text-zinc-950 hover:bg-zinc-200 hover:shadow-[0_0_24px_rgba(255,255,255,0.28)] active:scale-[0.98] transition-all cursor-pointer shadow-[0_0_16px_rgba(255,255,255,0.14)] select-none border border-white/20"
                                >
                                  {isLaunching ? (
                                    <span className="w-3.5 h-3.5 border-2 border-transparent border-t-zinc-950 rounded-full animate-spin shrink-0" />
                                  ) : (
                                    <IconPlay size={14} />
                                  )}
                                  <span>
                                    {isRunning
                                      ? "Console"
                                      : isLaunching
                                      ? launchProgress !== null
                                        ? `${launchProgress}%`
                                        : "Starting..."
                                      : "Play Minecraft"}
                                  </span>
                                </button>

                                <button
                                  type="button"
                                  onClick={() => setSettingsInstance(primary)}
                                  className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl text-xs font-semibold bg-white/[0.04] text-zinc-200 hover:text-white hover:bg-white/[0.08] border border-white/10 hover:border-white/25 transition-all cursor-pointer"
                                  title="Configure settings"
                                >
                                  <IconSettings size={14} />
                                  <span>Configure</span>
                                </button>

                                <button
                                  type="button"
                                  onClick={() => setIsCreateModalOpen(true)}
                                  className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl font-mono text-xs font-medium text-zinc-300 hover:text-white hover:bg-white/[0.08] active:scale-[0.98] border border-white/10 hover:border-white/25 transition-all cursor-pointer shadow-sm"
                                >
                                  <span>+ New Instance</span>
                                </button>
                              </>
                            ) : (
                              <button
                                type="button"
                                onClick={() => setIsCreateModalOpen(true)}
                                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-md font-mono font-bold text-xs bg-white text-zinc-950 hover:bg-zinc-200 transition-all cursor-pointer"
                              >
                                <span>+ New Instance</span>
                              </button>
                            )}
                          </div>
                        </div>

                        {/* Right: Artwork Banner with Seamless Obsidian Mask & Crisp Emblem */}
                        <div className="hidden md:block relative w-5/12 min-w-[260px] h-auto overflow-hidden shrink-0 select-none bg-transparent [mask-image:linear-gradient(to_right,transparent_0%,black_35%)]">
                          <img
                            src="/flux_background.jpg"
                            alt="Moon Background"
                            className="w-full h-full object-cover object-center opacity-75"
                          />
                          <div className="absolute inset-0 bg-gradient-to-r from-transparent via-[#09090b]/30 to-transparent pointer-events-none" />

                          {/* Centered Minimalist White Crescent Star Emblem */}
                          <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                            <FluxLogo size={52} className="drop-shadow-[0_4px_24px_rgba(255,255,255,0.4)]" />
                          </div>

                          <div className="absolute bottom-2.5 right-3 text-[10px] font-mono text-zinc-300 bg-black/80 px-2.5 py-0.5 rounded border border-white/10">
                            {primary?.loader || "FABRIC"} {primary?.version || "1.21.11"} • BETA
                          </div>
                        </div>
                      </div>
                    );
                  })()}

                  {/* All Instances Section Header */}
                  <div className="flex items-center justify-between shrink-0 pt-0.5">
                    <div className="flex items-center gap-2">
                      <h2 className="text-xs font-semibold tracking-wider text-zinc-200 uppercase">
                        All Instances
                      </h2>
                    </div>

                    <div className="flex items-center gap-2">
                      <select
                        value={sortOrder}
                        onChange={(e) => setSortOrder(e.target.value as any)}
                        className="bg-zinc-900/95 border border-white/10 hover:border-white/20 rounded-lg px-3 py-1.5 text-xs text-zinc-300 focus:outline-none focus:border-white/30 cursor-pointer transition-colors"
                      >
                        <option value="last_played">Last Played</option>
                        <option value="name">Instance Name</option>
                        <option value="version">Minecraft Version</option>
                      </select>

                      <button
                        type="button"
                        onClick={() => setIsCreateModalOpen(true)}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-white/[0.08] hover:bg-white/[0.14] active:scale-[0.98] text-white border border-white/15 hover:border-white/25 transition-all cursor-pointer shadow-sm"
                      >
                        <span>+ New Instance</span>
                      </button>
                    </div>
                  </div>

                  {/* Balanced Instances Grid (No vertical clipping, smooth GPU hover, zero backdrop-blur flicker) */}
                  <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3 flex-1 min-h-0 overflow-y-auto pr-1 pt-0.5 pb-1 content-start">
                    {filteredInstances.map((inst) => {
                      const isSelected = selectedInstance?.id === inst.id;
                      const instVer = inst?.version || "1.21.1";
                      const isFluxModSupported =
                        instVer === "26.3" ||
                        instVer.startsWith("1.21") ||
                        instVer.startsWith("1.16");
                      const ramMb = inst?.max_ram_mb || 4096;
                      const jreNum = instVer.startsWith("1.16") || instVer.startsWith("1.12") ? "8" : instVer.startsWith("1.17") || instVer.startsWith("1.18") || instVer.startsWith("1.19") || instVer === "1.20" || instVer === "1.20.1" || instVer === "1.20.2" || instVer === "1.20.4" ? "17" : "21";

                      return (
                        <div
                          key={inst.id}
                          onClick={() => setSelectedInstanceId(inst.id)}
                          onContextMenu={(e: React.MouseEvent) => {
                            e.preventDefault();
                            e.stopPropagation();
                            setSettingsInstance(inst);
                          }}
                          className={`group relative flex flex-col justify-between p-3.5 rounded-xl transition-all duration-200 ease-out cursor-pointer select-none min-h-[164px] hover:-translate-y-0.5 ${
                            isSelected
                              ? "border border-white/30 bg-[#121216] shadow-[0_8px_24px_rgba(0,0,0,0.5),0_0_20px_rgba(255,255,255,0.06)]"
                              : "border border-white/[0.08] bg-[#0c0c11]/95 hover:border-white/25 hover:bg-[#121219] hover:shadow-lg"
                          }`}
                        >
                          <div className="min-w-0">
                            {/* Card Header with Icon, Loader Badge, and Settings */}
                            <div className="flex items-center justify-between gap-2 mb-1.5">
                              <div className="flex items-center gap-2 min-w-0">
                                <div className="w-7 h-7 rounded-md bg-white/[0.06] border border-white/10 flex items-center justify-center text-zinc-300 shrink-0">
                                  <IconBox size={14} />
                                </div>
                                <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-zinc-900 text-zinc-300 border border-white/10 uppercase truncate">
                                  {inst.loader} {instVer}
                                </span>
                              </div>

                              <div className="flex items-center gap-1 text-[10px] font-mono text-zinc-400 shrink-0">
                                <span>Java {jreNum}</span>
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    setSettingsInstance(inst);
                                  }}
                                  className="p-1 rounded text-zinc-500 hover:text-white transition-colors"
                                  title="Configure instance"
                                >
                                  <IconSettings size={13} />
                                </button>
                              </div>
                            </div>

                            <h3 className="font-extrabold text-[15px] tracking-tight text-white truncate transition-colors">
                              {inst.name}
                            </h3>
                            <div className="text-[11px] text-zinc-400 mt-0.5 flex items-center gap-1.5 font-medium">
                              <span className={`w-1.5 h-1.5 rounded-full shrink-0 ${isSelected ? "bg-white shadow-[0_0_8px_rgba(255,255,255,0.9)]" : "bg-zinc-500"}`} />
                              <span className="truncate">{isSelected ? "Selected Instance" : "Ready to play"}</span>
                            </div>

                            <div className="mt-2">
                              {isFluxModSupported ? (
                                <span className="inline-flex items-center gap-1 text-[10px] px-2 py-0.5 rounded-md bg-white/[0.08] text-zinc-100 border border-white/20 font-semibold">
                                  Moon Mod Supported
                                </span>
                              ) : (
                                <span className="inline-flex items-center gap-1 text-[10px] px-2 py-0.5 rounded-md bg-zinc-800/80 text-zinc-400 border border-white/10 font-medium">
                                  Vanilla
                                </span>
                              )}
                            </div>
                          </div>

                          {/* Card Footer: RAM and Play Button (cleanly inside card) */}
                          <div className="flex items-center justify-between pt-2 border-t border-white/[0.08] mt-2.5 shrink-0">
                            <span className="text-[11px] font-mono text-zinc-400 font-medium">
                              {Math.round(ramMb / 1024)} GB RAM
                            </span>

                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                handleLaunch(inst);
                              }}
                              className="px-3.5 py-1.5 rounded-lg text-xs font-bold bg-white text-zinc-950 hover:bg-zinc-200 active:scale-[0.96] flex items-center gap-1.5 transition-all shadow-md shadow-white/10 hover:shadow-white/25 cursor-pointer"
                            >
                              <IconPlay size={12} />
                              <span>Play</span>
                            </button>
                          </div>
                        </div>
                      );
                    })}
                  </div>

                  {/* Single Clean Footer Bar (No duplicate branding text) */}
                  <div className="flex items-center justify-between text-[11px] font-mono text-zinc-500 pt-2 border-t border-white/[0.06] shrink-0">
                    <div className="flex items-center gap-2">
                      <span className="w-1.5 h-1.5 rounded-full bg-white shadow-[0_0_6px_rgba(255,255,255,0.7)]" />
                      <span className="text-zinc-400">Ready to play</span>
                    </div>
                    <span className="text-zinc-500 text-[10px]">Client Engine Active</span>
                  </div>
                </div>
              </div>


          {/* Modrinth / Mods & Packs Tab (Zero flicker - kept mounted in DOM) */}
          <div
            aria-hidden={activeTab !== "modrinth" || Boolean(settingsInstance)}
            className={`launcher-tab-panel absolute inset-0 w-full h-full flex flex-col overflow-hidden ${
              activeTab === "modrinth" && !settingsInstance
                ? "is-active"
                : ""
            }`}
          >
            <ModrinthBrowser
                  activeInstance={activeInstance}
                  instances={sortedInstances}
                  onSelectInstance={(id) => setSelectedInstanceId(id)}
                  onSelectProject={handleSelectProject}
                />
          </div>


          {/* Downloads Tab (Zero flicker - kept mounted in DOM) */}
          <div
            aria-hidden={activeTab !== "downloads" || Boolean(settingsInstance)}
            className={`launcher-tab-panel absolute inset-0 w-full h-full overflow-y-auto px-8 py-6 [scrollbar-gutter:stable] ${
              activeTab === "downloads" && !settingsInstance
                ? "is-active"
                : ""
            }`}
          >
            <div className="max-w-5xl mx-auto pr-3">
              <DownloadCenterView />
            </div>
          </div>


          {/* Settings Tab (Zero flicker - kept mounted in DOM) */}
          <div
            aria-hidden={activeTab !== "settings" || Boolean(settingsInstance)}
            className={`launcher-tab-panel absolute inset-0 w-full h-full overflow-y-auto px-8 py-6 [scrollbar-gutter:stable] ${
              activeTab === "settings" && !settingsInstance
                ? "is-active"
                : ""
            }`}
          >
            <div className="space-y-6 max-w-4xl mx-auto pr-3">
                  <h2 className="text-xl font-bold">Launcher Settings</h2>

                  {/* Working Launcher Settings (Storage, Memory, Auto-Update) */}
                  <div className="p-5 rounded-xl border border-white/[0.08] bg-[#13151b] space-y-4">
                    <div>
                      <h3 className="text-sm font-semibold text-white">
                        Launcher Configuration
                      </h3>
                      <p className="text-xs text-zinc-400 mt-0.5">
                        Core storage and memory settings for Minecraft instances.
                      </p>
                    </div>

                    <div className="space-y-3 pt-1">
                      {/* Storage Location */}
                      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 p-4 rounded-xl bg-[#101217] border border-white/[0.07]">
                        <div className="space-y-0.5">
                          <div className="text-xs font-semibold text-white">Data Storage Folder</div>
                          <div className="text-xs text-zinc-400">
                            Instances, downloaded assets, and mod configurations
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={async () => {
                            try {
                              const { invoke } = await import("@tauri-apps/api/core");
                              await invoke("open_data_folder");
                            } catch (e: any) {
                              toast.error(`Could not open data folder: ${e}`);
                            }
                          }}
                          className="px-3.5 py-1.5 rounded-lg text-xs font-medium bg-[#181a21] hover:bg-[#21242d] active:scale-[0.98] text-white border border-white/10 hover:border-white/20 transition-colors self-start sm:self-auto cursor-pointer"
                        >
                          Open Folder
                        </button>
                      </div>

                      {/* Default RAM Allocation */}
                      <div className="p-4 rounded-xl bg-[#101217] border border-white/[0.07] space-y-1.5">
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-semibold text-white">Default Instance Memory (RAM)</span>
                          <span className="text-xs font-semibold text-zinc-200 px-2 py-0.5 rounded bg-white/[0.06] border border-white/[0.08]">
                            4 GB
                          </span>
                        </div>
                        <div className="text-xs text-zinc-400">
                          Java heap allocated to new instances (can be customized per instance in Configure).
                        </div>
                      </div>

                      {/* Auto Java Runtime Info */}
                      <div className="flex items-center justify-between p-4 rounded-xl bg-[#101217] border border-white/[0.07]">
                        <div className="space-y-0.5">
                          <div className="text-xs font-semibold text-white">Java Runtime Manager</div>
                          <div className="text-xs text-zinc-400">
                            Java 21, 17, and 8 are automatically downloaded and managed per instance.
                          </div>
                        </div>
                        <span className="text-xs text-zinc-200 bg-white/[0.06] px-2.5 py-0.5 rounded border border-white/[0.08] font-medium">
                          Automatic
                        </span>
                      </div>
                    </div>
                  </div>

                  {/* Updates Section */}
                  <UpdateCheckerCard />

                  {/* General Settings */}
                  <GlassPanel className="p-5 space-y-4">
                    <div className="flex items-center justify-between">
                      <div>
                        <div className="font-semibold text-sm text-zinc-200">Global Storage Directory</div>
                        <div className="text-xs text-zinc-400 font-mono mt-0.5">~/.moonlauncher/cache/</div>
                      </div>
                      <span className="text-xs bg-white/[0.06] text-zinc-300 px-2.5 py-1 rounded border border-white/[0.08] font-medium">
                        Active
                      </span>
                    </div>

                    <div className="flex items-center justify-between border-t border-white/[0.06] pt-4">
                      <div>
                        <div className="font-semibold text-sm text-zinc-200">Global Deduplication Cache</div>
                        <div className="text-xs text-zinc-400">Shared asset and library cache across instances</div>
                      </div>
                      <span className="text-xs text-zinc-300 font-medium">Enabled</span>
                    </div>
                  </GlassPanel>

                  {/* Open Source & Flux Performance Engine Attribution */}
                  <GlassPanel className="p-6 space-y-4">
                    <div>
                      <h3 className="text-sm font-semibold text-zinc-200">Moon Performance Engine & Open Source Attribution</h3>
                      <p className="text-xs text-zinc-400 mt-1">
                        Moon Launcher combines genuine original Moon optimizations with industry-standard open-source performance projects to achieve zero-stutter frame rates.
                      </p>
                    </div>

                    <div className="divide-y divide-white/[0.06] border-t border-[var(--glass-border)] pt-2">
                      {FLUX_PERFORMANCE_MODS.map((mod) => (
                        <div key={mod.id} className="py-2.5 flex items-center justify-between gap-4">
                          <div className="min-w-0">
                            <div className="flex items-center gap-2">
                              <span className="text-sm font-semibold text-zinc-200">{mod.name}</span>
                              <span className="text-xs text-zinc-400">by {mod.author}</span>
                              <span className={`px-1.5 py-0.5 rounded text-[10px] font-mono uppercase ${
                                mod.license === "MIT"
                                  ? "bg-white/[0.08] text-white border border-white/20"
                                  : "bg-zinc-800 text-zinc-300 border border-white/10"
                              }`}>
                                {mod.license}
                              </span>
                            </div>
                            <p className="text-xs text-zinc-400 mt-0.5">{mod.description}</p>
                          </div>

                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await openBrowser(mod.url);
                              } catch {
                                window.open(mod.url, "_blank");
                              }
                            }}
                            className="text-xs text-zinc-300 hover:text-white font-mono underline shrink-0"
                          >
                            Source Code ↗
                          </button>
                        </div>
                      ))}
                    </div>
                  </GlassPanel>
                </div>
              </div>
        </main>
      </div>

      {/* Create Instance Wizard Modal */}
      <CreateInstanceModal
        isOpen={isCreateModalOpen}
        onClose={() => setIsCreateModalOpen(false)}
        onInstanceCreated={fetchInstances}
      />

      {/* Account Manager & Switcher Modal */}
      <AccountModal
        isOpen={isAccountModalOpen}
        onClose={() => setIsAccountModalOpen(false)}
      />

      {/* Modrinth Project Details Modal */}
      {selectedProject && (
        <ProjectDetailsModal
          project={selectedProject}
          versions={projectVersions}
          activeInstance={activeInstance}
          onClose={closeProjectDetails}
          onInstallVersion={handleInstallVersion}
        />
      )}

      {/* Modrinth Dependency Resolution & Confirmation Modal */}
      {resolutionResult && (
        <DependencyResolutionModal
          resolution={resolutionResult}
          isInstalling={isInstalling}
          onCancel={closeDependencyResolver}
          onConfirm={handleConfirmInstall}
        />
      )}

      {/* Real-time Game Console & Log Streamer */}
      <GameConsoleModal
        isOpen={isConsoleOpen}
        onClose={() => setIsConsoleOpen(false)}
        instanceName={
          consoleInstance?.name ||
          instances.find((i) => i.id === (runningInstanceId || launchingInstanceId))?.name ||
          activeInstance?.name ||
          "Minecraft Game Instance"
        }
        instanceId={consoleInstance?.id || runningInstanceId || launchingInstanceId || activeInstance?.id || ""}
        isRunning={runningInstanceId !== null}
        pid={runningPid}
        logs={gameLogs}
        onClearLogs={() => setGameLogs([])}
        onKillInstance={() => runningInstanceId && handleKill(runningInstanceId)}
        initialTab={consoleInitialTab}
      />

      {/* Update Modal with User Control (Dismissible or Install on Demand) */}
      {mandatoryUpdate && !isUpdateModalDismissed && (
        <MandatoryUpdateModal
          updateInfo={mandatoryUpdate}
          autoStart={true}
          onClose={() => setIsUpdateModalDismissed(true)}
        />
      )}

      {/* 2-Second Startup Loading Screen */}
      {isInitialAppLoading && (
        <AppStartupLoadingScreen onLoaded={handleStartupLoaded} />
      )}

      {/* In-app Glassmorphic Toast Notifications */}
      <ToastContainer />
    </div>
  );
};

export default App;
