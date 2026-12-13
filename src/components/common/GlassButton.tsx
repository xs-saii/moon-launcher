import React from "react";

interface GlassButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "primary" | "secondary" | "danger" | "ghost";
  size?: "sm" | "md" | "lg";
  children: React.ReactNode;
}

export const GlassButton: React.FC<GlassButtonProps> = ({
  variant = "primary",
  size = "md",
  children,
  className = "",
  disabled,
  ...props
}) => {
  const sizeStyles = {
    sm: "px-3 py-1.5 text-[11px] font-medium rounded-xl gap-1.5 tracking-wide",
    md: "px-4 py-2.5 text-xs font-semibold rounded-xl gap-2 tracking-wide",
    lg: "px-5 py-3 text-xs font-bold rounded-xl gap-2.5 tracking-wide",
  };

  const variantStyles = {
    primary:
      "bg-[#eceef2] hover:bg-white text-zinc-950 font-bold border border-white/15 active:bg-zinc-200",
    secondary:
      "bg-[#181a21] hover:bg-[#21242d] text-zinc-200 border border-white/10 hover:border-white/20 active:bg-[#15171d]",
    danger:
      "bg-red-500/12 hover:bg-red-500/20 text-red-300 border border-red-500/25 hover:border-red-500/45 active:bg-red-500/15",
    ghost:
      "bg-transparent hover:bg-white/[0.06] text-zinc-300 hover:text-white border border-transparent active:bg-white/[0.04] hover:border-white/10",
  };

  return (
    <button
      disabled={disabled}
      className={`inline-flex items-center justify-center font-sans font-medium select-none whitespace-nowrap shrink-0 transition-[color,background-color,border-color,box-shadow,transform] duration-150 ease-out active:scale-[0.98] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/50 focus-visible:ring-offset-2 focus-visible:ring-offset-zinc-950 ${
        sizeStyles[size]
      } ${variantStyles[variant]} ${
        disabled ? "opacity-50 cursor-not-allowed shadow-none" : "cursor-pointer"
      } ${className}`}
      {...props}
    >
      {children}
    </button>
  );
};
