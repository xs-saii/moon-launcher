import React from "react";
import { IconMinus, IconClose, FluxLogoSmall } from "../icons";
import { useProfileStore } from "../../stores/useProfileStore";

interface TitleBarProps {
  onOpenProfileManager?: () => void;
}

export const TitleBar: React.FC<TitleBarProps> = ({ onOpenProfileManager }) => {
  const { profiles, activeProfileId } = useProfileStore();
  const activeProfile = profiles.find((p) => p.id === activeProfileId);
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

  return (
    <header className="h-11 w-full flex items-center justify-between px-3 select-none border-b border-white/[0.06] bg-[#08080c]/95 z-50 shrink-0">
      {/* Brand & Logo (Draggable) */}
      <div
        data-tauri-drag-region
        onMouseDown={handleStartDrag}
        className="flex items-center gap-2.5 cursor-default py-2"
      >
        <div className="w-6 h-6 flex items-center justify-center">
          <FluxLogoSmall size={20} />
        </div>
        <span className="font-bold text-sm tracking-wide text-white">
          Moon Launcher
        </span>
        <span className="text-[10px] font-mono font-semibold px-1.5 py-0.5 rounded bg-white/[0.08] text-white border border-white/20 ml-1">
          v2.2.0
        </span>
      </div>

      {/* Spacious Middle Drag Region */}
      <div
        data-tauri-drag-region
        onMouseDown={handleStartDrag}
        className="flex-1 h-full cursor-default"
      />

      {/* Profile Switcher Pill & Window Controls */}
      <div
        onMouseDown={(e) => e.stopPropagation()}
        className="flex items-center gap-2 relative z-50"
        style={{ WebkitAppRegion: "no-drag" } as React.CSSProperties}
      >
        <button
          type="button"
          onClick={onOpenProfileManager}
          className="flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.08] hover:border-white/25 text-xs text-zinc-200 transition-all cursor-pointer"
          title="Switch active local profile"
        >
          <span className="w-1.5 h-1.5 rounded-full bg-white animate-pulse shadow-[0_0_6px_rgba(255,255,255,0.7)]" />
          <span className="font-medium text-zinc-200">
            {activeProfile?.name || "Default"}
          </span>
          <span className="text-[10px] font-mono text-zinc-400">▾</span>
        </button>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onMouseDown={(e) => e.stopPropagation()}
            onClick={handleMinimize}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-white/10 active:scale-95 transition-all cursor-pointer outline-none focus:outline-none"
            title="Minimize"
          >
            <IconMinus size={16} />
          </button>
          <button
            type="button"
            onMouseDown={(e) => e.stopPropagation()}
            onClick={handleClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-zinc-400 hover:text-white hover:bg-red-600 active:scale-95 transition-all cursor-pointer outline-none focus:outline-none"
            title="Close"
          >
            <IconClose size={16} />
          </button>
        </div>
      </div>
    </header>
  );
};
