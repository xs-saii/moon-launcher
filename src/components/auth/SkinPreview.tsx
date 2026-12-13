import React, { useEffect, useRef } from "react";

interface SkinPreviewProps {
  skinUrl?: string | null;
  variant?: "classic" | "slim" | null;
  className?: string;
}

export const SkinPreview: React.FC<SkinPreviewProps> = ({
  skinUrl,
  variant = "classic",
  className = "",
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const width = 140;
    const height = 240;
    canvas.width = width;
    canvas.height = height;

    ctx.clearRect(0, 0, width, height);

    const isSlim = variant === "slim";
    const armW = isSlim ? 3 : 4;
    const scale = 6;
    const totalW = (armW * 2 + 8) * scale;
    const totalH = 32 * scale;
    const offsetX = Math.floor((width - totalW) / 2);
    const offsetY = Math.floor((height - totalH) / 2) - 4;

    // Draw floor shadow
    ctx.save();
    ctx.beginPath();
    ctx.ellipse(width / 2, offsetY + totalH + 6, totalW / 2 + 8, 8, 0, 0, Math.PI * 2);
    ctx.fillStyle = "rgba(0, 0, 0, 0.35)";
    ctx.fill();
    ctx.restore();

    if (!skinUrl) {
      // Default placeholder silhouette
      ctx.fillStyle = "rgba(255, 255, 255, 0.08)";
      // Head
      ctx.fillRect(offsetX + armW * scale, offsetY, 8 * scale, 8 * scale);
      // Torso
      ctx.fillRect(offsetX + armW * scale, offsetY + 8 * scale, 8 * scale, 12 * scale);
      // Right arm
      ctx.fillRect(offsetX, offsetY + 8 * scale, armW * scale, 12 * scale);
      // Left arm
      ctx.fillRect(offsetX + (armW + 8) * scale, offsetY + 8 * scale, armW * scale, 12 * scale);
      // Right leg
      ctx.fillRect(offsetX + armW * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      // Left leg
      ctx.fillRect(offsetX + (armW + 4) * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);

      // Subtle border stroke
      ctx.strokeStyle = "rgba(255, 255, 255, 0.2)";
      ctx.lineWidth = 1;
      ctx.strokeRect(offsetX + armW * scale, offsetY, 8 * scale, 8 * scale);
      ctx.strokeRect(offsetX + armW * scale, offsetY + 8 * scale, 8 * scale, 12 * scale);
      ctx.strokeRect(offsetX, offsetY + 8 * scale, armW * scale, 12 * scale);
      ctx.strokeRect(offsetX + (armW + 8) * scale, offsetY + 8 * scale, armW * scale, 12 * scale);
      ctx.strokeRect(offsetX + armW * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      ctx.strokeRect(offsetX + (armW + 4) * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      return;
    }

    let isMounted = true;
    const img = new Image();
    img.crossOrigin = "anonymous";

    img.onload = () => {
      if (!isMounted || !canvasRef.current) return;
      const c = canvasRef.current;
      const g = c.getContext("2d");
      if (!g) return;

      g.clearRect(0, 0, width, height);

      // Redraw floor shadow
      g.save();
      g.beginPath();
      g.ellipse(width / 2, offsetY + totalH + 6, totalW / 2 + 8, 8, 0, 0, Math.PI * 2);
      g.fillStyle = "rgba(0, 0, 0, 0.4)";
      g.fill();
      g.restore();

      g.imageSmoothingEnabled = false;

      const is64x64 = img.height >= 64;

      // 1. Head: Base (8, 8, 8, 8)
      g.drawImage(img, 8, 8, 8, 8, offsetX + armW * scale, offsetY, 8 * scale, 8 * scale);
      // Head: Overlay (40, 8, 8, 8)
      g.drawImage(img, 40, 8, 8, 8, offsetX + armW * scale, offsetY, 8 * scale, 8 * scale);

      // 2. Torso: Base (20, 20, 8, 12)
      g.drawImage(img, 20, 20, 8, 12, offsetX + armW * scale, offsetY + 8 * scale, 8 * scale, 12 * scale);
      if (is64x64) {
        // Torso: Overlay (20, 36, 8, 12)
        g.drawImage(img, 20, 36, 8, 12, offsetX + armW * scale, offsetY + 8 * scale, 8 * scale, 12 * scale);
      }

      // 3. Right Arm: Base (44, 20, armW, 12)
      g.drawImage(img, 44, 20, armW, 12, offsetX, offsetY + 8 * scale, armW * scale, 12 * scale);
      if (is64x64) {
        // Right Arm: Overlay (44, 36, armW, 12)
        g.drawImage(img, 44, 36, armW, 12, offsetX, offsetY + 8 * scale, armW * scale, 12 * scale);
      }

      // 4. Left Arm:
      if (is64x64) {
        // Base (36, 52, armW, 12)
        g.drawImage(img, 36, 52, armW, 12, offsetX + (armW + 8) * scale, offsetY + 8 * scale, armW * scale, 12 * scale);
        // Overlay (52, 52, armW, 12)
        g.drawImage(img, 52, 52, armW, 12, offsetX + (armW + 8) * scale, offsetY + 8 * scale, armW * scale, 12 * scale);
      } else {
        // Legacy 64x32: Mirrored right arm
        g.save();
        g.translate(offsetX + (armW + 8 + armW) * scale, 0);
        g.scale(-1, 1);
        g.drawImage(img, 44, 20, 4, 12, 0, offsetY + 8 * scale, armW * scale, 12 * scale);
        g.restore();
      }

      // 5. Right Leg: Base (4, 20, 4, 12)
      g.drawImage(img, 4, 20, 4, 12, offsetX + armW * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      if (is64x64) {
        // Right Leg: Overlay (4, 36, 4, 12)
        g.drawImage(img, 4, 36, 4, 12, offsetX + armW * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      }

      // 6. Left Leg:
      if (is64x64) {
        // Base (20, 52, 4, 12)
        g.drawImage(img, 20, 52, 4, 12, offsetX + (armW + 4) * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
        // Overlay (0, 52, 4, 12)
        g.drawImage(img, 0, 52, 4, 12, offsetX + (armW + 4) * scale, offsetY + 20 * scale, 4 * scale, 12 * scale);
      } else {
        // Legacy 64x32: Mirrored right leg
        g.save();
        g.translate(offsetX + (armW + 4 + 4) * scale, 0);
        g.scale(-1, 1);
        g.drawImage(img, 4, 20, 4, 12, 0, offsetY + 20 * scale, 4 * scale, 12 * scale);
        g.restore();
      }
    };

    img.src = skinUrl;

    return () => {
      isMounted = false;
    };
  }, [skinUrl, variant]);

  return (
    <div className={`relative flex items-center justify-center p-3 rounded-2xl bg-zinc-950/60 border border-white/10 ${className}`}>
      <canvas
        ref={canvasRef}
        style={{ width: 140, height: 240, imageRendering: "pixelated" }}
        className="block drop-shadow-[0_10px_20px_rgba(0,0,0,0.5)]"
      />
    </div>
  );
};
