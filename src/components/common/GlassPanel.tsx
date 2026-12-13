import React from "react";

interface GlassPanelProps {
  children: React.ReactNode;
  className?: string;
  interactive?: boolean;
  onClick?: () => void;
  onContextMenu?: (e: React.MouseEvent) => void;
}

export const GlassPanel: React.FC<GlassPanelProps> = ({
  children,
  className = "",
  interactive = false,
  onClick,
  onContextMenu,
}) => {
  return (
    <div
      onClick={onClick}
      onContextMenu={onContextMenu}
      className={`glass-panel rounded-xl p-5 ${
        interactive ? "glass-panel-interactive cursor-pointer" : ""
      } ${className}`}
    >
      {children}
    </div>
  );
};
