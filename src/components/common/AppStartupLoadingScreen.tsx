import React, { useState, useEffect, useRef } from "react";
import { motion, AnimatePresence } from "framer-motion";

interface AppStartupLoadingScreenProps {
  onLoaded: () => void;
}

export const AppStartupLoadingScreen: React.FC<AppStartupLoadingScreenProps> = ({ onLoaded }) => {
  const [progress, setProgress] = useState(0);
  const [isFinished, setIsFinished] = useState(false);

  const onLoadedRef = useRef(onLoaded);
  onLoadedRef.current = onLoaded;

  const startedRef = useRef(false);

  useEffect(() => {
    if (startedRef.current) return;
    startedRef.current = true;

    // Immediately signal Tauri window to show now that the dark loading screen is mounted
    const revealWindow = async () => {
      try {
        const { getCurrentWindow } = await import("@tauri-apps/api/window");
        await getCurrentWindow().show();
        await getCurrentWindow().setFocus();
      } catch {
        try {
          const { invoke } = await import("@tauri-apps/api/core");
          await invoke("window_show");
        } catch {
          // Fallback in web/preview mode
        }
      }
    };
    revealWindow();

    // Smooth, cinematic progress pacing from 0% to 100%
    const startTime = performance.now();
    const duration = 1050;

    const interval = setInterval(() => {
      const elapsed = performance.now() - startTime;
      const currentPct = Math.min(100, Math.round((elapsed / duration) * 100));
      setProgress(currentPct);

      if (elapsed >= duration) {
        clearInterval(interval);
        setProgress(100);
        setTimeout(() => {
          setIsFinished(true);
          setTimeout(() => {
            onLoadedRef.current?.();
          }, 280);
        }, 120);
      }
    }, 16);

    return () => {
      startedRef.current = false;
      clearInterval(interval);
    };
  }, []);

  return (
    <AnimatePresence>
      {!isFinished && (
        <motion.div
          key="moon-startup-splash"
          initial={{ opacity: 1 }}
          exit={{ opacity: 0, scale: 1.02 }}
          transition={{ duration: 0.35, ease: "easeInOut" }}
          className="fixed inset-0 z-[9999] flex flex-col items-center justify-center bg-[#070709] select-none overflow-hidden"
          style={{ WebkitAppRegion: "drag" } as React.CSSProperties}
        >
          {/* Subtle ambient radial starlight glow */}
          <div className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[420px] h-[420px] bg-white/[0.03] rounded-full blur-[120px] pointer-events-none" />

          {/* High-Detail Moon Logo Filling Container */}
          <div className="relative w-44 h-44 flex items-center justify-center select-none pointer-events-none">
            {/* Background Base: Dimmed Logo (pure opacity, no filter/mask box) */}
            <img
              src="/moon_logo.png"
              alt="Moon Logo Base"
              className="absolute inset-0 w-full h-full object-contain opacity-[0.18]"
              draggable={false}
            />

            {/* Foreground Fill: Crisp White Logo filling vertically from bottom to top */}
            <div
              className="absolute inset-0 w-full h-full"
              style={{
                clipPath: `inset(${Math.max(0, 100 - progress)}% 0 0 0)`,
              }}
            >
              <img
                src="/moon_logo.png"
                alt="Moon Logo Fill"
                className="w-full h-full object-contain"
                draggable={false}
              />
            </div>
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
