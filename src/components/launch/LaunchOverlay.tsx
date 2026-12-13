import React from "react";
import { motion, AnimatePresence } from "framer-motion";
import { IconTerminal, IconClose } from "../icons";
import { GlassButton } from "../common/GlassButton";

interface LaunchOverlayProps {
  isOpen: boolean;
  instanceName: string;
  loader: string;
  version: string;
  statusText: string | null;
  progressPercent?: number | null;
  downloadDetail?: string | null;
  onViewConsole: () => void;
  onStopLaunch?: () => void;
}

export const LaunchOverlay: React.FC<LaunchOverlayProps> = ({
  isOpen,
  instanceName,
  loader,
  version,
  statusText,
  progressPercent = null,
  downloadDetail = null,
  onViewConsole,
  onStopLaunch,
}) => {
  return (
    <AnimatePresence>
      {isOpen && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.2 }}
          className="fixed inset-0 z-50 flex items-center justify-center p-6 bg-black/85 backdrop-blur-2xl select-none"
        >
          <motion.div
            initial={{ scale: 0.94, opacity: 0, y: 12 }}
            animate={{ scale: 1, opacity: 1, y: 0 }}
            exit={{ scale: 0.94, opacity: 0, y: 12 }}
            transition={{ type: "spring", stiffness: 350, damping: 28 }}
            className="w-full max-w-md p-8 rounded-2xl bg-zinc-950/95 border border-white/10 shadow-2xl flex flex-col items-center text-center space-y-6 relative overflow-hidden"
          >
            {/* Ambient Radial Lighting */}
            <div className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-72 h-72 bg-white/5 rounded-full blur-3xl pointer-events-none" />

            {/* High-Detail Moon Emblem - Liquid Vertical Fill */}
            <div className="relative z-10 w-28 h-28 flex items-center justify-center select-none pointer-events-none">
              <img
                src="/moon_logo.png"
                alt="Moon Logo Base"
                className="absolute inset-0 w-full h-full object-contain filter grayscale brightness-[0.24] opacity-80"
                draggable={false}
              />
              <div
                className="absolute inset-0 w-full h-full transition-[clip-path] duration-150 ease-out"
                style={{
                  clipPath: `inset(${Math.max(0, 100 - (progressPercent !== null && progressPercent !== undefined ? progressPercent : 45))}% -28px -28px -28px)`,
                }}
              >
                <img
                  src="/moon_logo.png"
                  alt="Moon Logo Fill"
                  className="w-full h-full object-contain drop-shadow-[0_0_22px_rgba(255,255,255,0.4)]"
                  draggable={false}
                />
              </div>
            </div>

            {/* Typography */}
            <div className="space-y-1.5 relative z-10">
              <h3 className="text-xl font-extrabold tracking-wide text-white uppercase">
                Launching Moon Client
              </h3>
              <div className="flex items-center justify-center gap-2 text-xs font-mono text-zinc-400">
                <span className="font-semibold text-zinc-200">{instanceName}</span>
                <span>•</span>
                <span className="text-zinc-300 font-bold uppercase">{loader} {version}</span>
              </div>
            </div>

            {/* Progress Bar & Real-time Status */}
            <div className="w-full space-y-2.5 relative z-10">
              <div className="flex items-center justify-between text-xs font-mono text-zinc-400 px-0.5">
                <span className="truncate max-w-[270px] text-left">
                  {statusText || downloadDetail || "Initializing game engine..."}
                </span>
                <span className="font-bold text-white">
                  {progressPercent !== null && progressPercent !== undefined ? `${Math.round(progressPercent)}%` : ""}
                </span>
              </div>

              <div className="w-full h-2.5 bg-[#0e121b] rounded-full overflow-hidden border border-white/50 shadow-[0_0_14px_rgba(255,255,255,0.2)] p-[1.5px]">
                {progressPercent !== null && progressPercent !== undefined ? (
                  <motion.div
                    className="h-full bg-white rounded-full shadow-[0_0_12px_rgba(255,255,255,0.45)]"
                    animate={{ width: `${Math.max(4, Math.min(100, progressPercent))}%` }}
                    transition={{ ease: "easeOut", duration: 0.2 }}
                  />
                ) : (
                  <motion.div
                    className="h-full bg-white/80 rounded-full"
                    initial={{ width: "10%" }}
                    animate={{
                      width: ["15%", "45%", "75%", "92%"],
                    }}
                    transition={{
                      duration: 2.2,
                      repeat: Infinity,
                      repeatType: "reverse",
                      ease: "easeInOut",
                    }}
                  />
                )}
              </div>

              {downloadDetail && downloadDetail !== statusText && (
                <div className="flex items-center justify-center gap-2 text-xs text-zinc-500 font-mono">
                  <span className="w-1 h-1 rounded-full bg-white/50 shrink-0" />
                  <span className="truncate max-w-xs">{downloadDetail}</span>
                </div>
              )}
            </div>

            {/* Action Buttons: Stop Launch + View Live Console */}
            <div className="pt-2 relative z-10 flex items-center justify-center gap-3">
              {onStopLaunch && (
                <GlassButton
                  variant="danger"
                  size="sm"
                  onClick={onStopLaunch}
                  title="Cancel and abort the launch process"
                >
                  <IconClose size={13} />
                  <span>Stop Launch</span>
                </GlassButton>
              )}
              <GlassButton
                variant="secondary"
                size="sm"
                onClick={onViewConsole}
                title="Open live game output and crash diagnostics console"
              >
                <IconTerminal size={14} />
                <span>View Live Console</span>
              </GlassButton>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
