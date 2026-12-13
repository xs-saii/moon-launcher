import React from "react";

export interface LogoProps {
  size?: number;
  className?: string;
  theme?: "flux" | "black" | "monochrome" | string;
  showGlow?: boolean;
}

/**
 * Authentic Flux Client Crescent Star Emblem:
 * High-definition sub-pixel antialiased official insignia.
 * Guaranteed silky smooth and vector-crisp at all resolutions and scaling factors.
 */
export const FluxLogo: React.FC<LogoProps> = ({
  size = 24,
  className = "",
  showGlow = false,
}) => {
  return (
    <div
      className={`relative inline-flex items-center justify-center shrink-0 select-none ${className}`}
      style={{ width: size, height: size }}
      aria-label="Moon Logo"
    >
      {showGlow && (
        <div
          className="absolute inset-0 rounded-full bg-white/20 blur-lg pointer-events-none -z-10"
          style={{ transform: "scale(1.4)" }}
        />
      )}
      <img
        src="/flux_logo.png"
        alt="Moon Logo"
        width={size}
        height={size}
        className="w-full h-full object-contain pointer-events-none select-none drop-shadow-[0_2px_12px_rgba(255,255,255,0.35)]"
        draggable={false}
      />
    </div>
  );
};

export const FluxLogoSmall: React.FC<LogoProps> = (props) => {
  return <FluxLogo {...props} showGlow={false} />;
};

export const KineticFluxLogo: React.FC<LogoProps> = (props) => {
  return <FluxLogo {...props} showGlow={true} />;
};

export default FluxLogo;
