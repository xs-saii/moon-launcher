import React, { useState, useEffect, useRef } from "react";

interface PlayerAvatarProps {
  skinUrl?: string | null;
  username: string;
  uuid?: string;
  accountType?: "microsoft" | "offline";
  size?: number;
  className?: string;
}

function drawDefaultSteveHead(ctx: CanvasRenderingContext2D, size: number) {
  const s = size / 8;
  ctx.fillStyle = "#b98d72"; // skin base
  ctx.fillRect(0, 0, size, size);
  ctx.fillStyle = "#2b1d12"; // hair top
  ctx.fillRect(0, 0, size, Math.ceil(s * 2));
  ctx.fillRect(0, 0, Math.ceil(s), Math.ceil(s * 3));
  ctx.fillRect(size - Math.ceil(s), 0, Math.ceil(s), Math.ceil(s * 3));
  ctx.fillStyle = "#ffffff"; // sclera
  ctx.fillRect(Math.floor(s * 1), Math.floor(s * 4), Math.ceil(s), Math.ceil(s));
  ctx.fillRect(Math.floor(s * 6), Math.floor(s * 4), Math.ceil(s), Math.ceil(s));
  ctx.fillStyle = "#3f3885"; // eyes
  ctx.fillRect(Math.floor(s * 2), Math.floor(s * 4), Math.ceil(s), Math.ceil(s));
  ctx.fillRect(Math.floor(s * 5), Math.floor(s * 4), Math.ceil(s), Math.ceil(s));
  ctx.fillStyle = "#9d6e54"; // nose
  ctx.fillRect(Math.floor(s * 3), Math.floor(s * 5), Math.ceil(s * 2), Math.ceil(s));
  ctx.fillStyle = "#5c3424"; // beard/mouth
  ctx.fillRect(Math.floor(s * 2), Math.floor(s * 6), Math.ceil(s * 4), Math.ceil(s * 2));
  ctx.fillStyle = "#8a5c44";
  ctx.fillRect(Math.floor(s * 3), Math.floor(s * 6), Math.ceil(s * 2), Math.ceil(s));
}

export const PlayerAvatar: React.FC<PlayerAvatarProps> = ({
  skinUrl,
  username,
  uuid,
  accountType,
  size = 40,
  className = "",
}) => {
  const [useFallback, setUseFallback] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const isOfflineV3Uuid = Boolean(uuid && uuid.length >= 15 && uuid[14] === "3");
  const canUseCdn = !skinUrl && accountType !== "offline" && !isOfflineV3Uuid && Boolean(uuid);

  useEffect(() => {
    setUseFallback(false);
    setLoadFailed(false);

    if (!skinUrl) {
      if (!canUseCdn && canvasRef.current) {
        const canvas = canvasRef.current;
        canvas.width = size;
        canvas.height = size;
        const ctx = canvas.getContext("2d");
        if (ctx) {
          ctx.imageSmoothingEnabled = false;
          drawDefaultSteveHead(ctx, size);
        }
      }
      return;
    }

    let isMounted = true;
    const img = new Image();
    img.crossOrigin = "anonymous";

    img.onload = () => {
      if (!isMounted || !canvasRef.current) return;
      const canvas = canvasRef.current;
      canvas.width = size;
      canvas.height = size;
      const ctx = canvas.getContext("2d");
      if (!ctx) return;

      ctx.imageSmoothingEnabled = false;
      ctx.clearRect(0, 0, size, size);
      // 1. Draw base face layer from skin texture: rect (8, 8, 8, 8)
      ctx.drawImage(img, 8, 8, 8, 8, 0, 0, size, size);
      // 2. Composite hat / hair overlay layer: rect (40, 8, 8, 8)
      ctx.drawImage(img, 40, 8, 8, 8, 0, 0, size, size);
    };

    img.onerror = () => {
      if (isMounted) setUseFallback(true);
    };

    img.src = skinUrl;

    return () => {
      isMounted = false;
    };
  }, [skinUrl, size, username, canUseCdn]);

  const headUrl = canUseCdn ? `https://mc-heads.net/avatar/${uuid}/${size}` : null;

  return (
    <div
      style={{ width: size, height: size }}
      className={`rounded-xl overflow-hidden shrink-0 flex items-center justify-center font-bold text-white bg-zinc-800 shadow-sm border border-white/10 ${className}`}
    >
      {(skinUrl && !useFallback) || !canUseCdn ? (
        <canvas
          ref={canvasRef}
          style={{ width: size, height: size, imageRendering: "pixelated" }}
          className="w-full h-full block"
        />
      ) : headUrl && !loadFailed ? (
        <img
          src={headUrl}
          alt={username}
          style={{ imageRendering: "pixelated" }}
          className="w-full h-full object-cover block"
          onError={() => setLoadFailed(true)}
        />
      ) : (
        <span className="text-xs uppercase font-mono tracking-wider font-bold">
          {(username || "PL").slice(0, 2).toUpperCase()}
        </span>
      )}
    </div>
  );
};
