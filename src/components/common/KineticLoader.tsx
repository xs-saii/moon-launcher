import React from "react";
import { KineticFluxLogo } from "../icons";

interface KineticLoaderProps {
  size?: number;
  label?: string;
  sublabel?: string;
}

export const KineticLoader: React.FC<KineticLoaderProps> = ({
  size = 48,
  label,
  sublabel,
}) => {
  return (
    <div className="flex flex-col items-center justify-center gap-3 p-4 select-none">
      <div className="relative flex items-center justify-center" style={{ width: size + 24, height: size + 24 }}>
        {/* Outer glowing orbital ring */}
        <div className="absolute inset-0 rounded-full border-2 border-transparent border-t-[var(--color-primary)] border-r-white/40 animate-spin" />
        
        {/* Counter-rotating inner ring */}
        <div
          className="absolute inset-2 rounded-full border border-transparent border-b-[var(--color-accent)] border-l-[var(--color-primary)] animate-spin"
          style={{ animationDirection: "reverse", animationDuration: "1.2s" }}
        />

        {/* Ambient radial blur glow */}
        <div
          className="absolute inset-1 rounded-full opacity-40 blur-md pointer-events-none"
          style={{ background: "radial-gradient(circle, var(--color-primary) 0%, transparent 70%)" }}
        />

        {/* Center Kinetic Logo Icon */}
        <div className="relative z-10 flex items-center justify-center animate-pulse">
          <KineticFluxLogo size={size * 0.65} />
        </div>
      </div>

      {label && (
        <div className="text-center space-y-0.5">
          <div className="text-sm font-bold tracking-wide text-zinc-100 flex items-center justify-center gap-2">
            <span>{label}</span>
          </div>
          {sublabel && (
            <div className="text-xs font-mono text-[var(--color-text-dim,#64748b)]">
              {sublabel}
            </div>
          )}
        </div>
      )}

      {/* Shimmering fluid progress beam */}
      <div className="w-56 h-2 rounded-full bg-[#0e121b] overflow-hidden relative mt-1 border border-white/40 shadow-[0_0_10px_rgba(255,255,255,0.2)]">
        <div className="absolute inset-y-0 w-28 bg-gradient-to-r from-transparent via-white to-transparent animate-shimmer" />
      </div>
    </div>
  );
};
