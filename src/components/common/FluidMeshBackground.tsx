import React, { useEffect, useRef } from "react";

interface Star {
  x: number;
  y: number;
  vx: number;
  vy: number;
  size: number;
  depth: number;
  baseAlpha: number;
  phase: number;
  freq: number;
}

/**
 * Obsidian Starlight Particle Engine for Flux Launcher Main UI.
 * Matches the flagship Lunar/Flux Client obsidian stardust aesthetic:
 * - 180 drifting, twinkling starlight particles with sinusoidal shimmer
 * - Multi-layer depth with 4-point sparkle crosshairs on accent stars
 * - Interactive inertia-damped mouse parallax
 * - Deep velvet obsidian background (#050608) with zero CPU lag
 */
export const FluidMeshBackground: React.FC = () => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    let animId: number;
    let width = (canvas.width = window.innerWidth);
    let height = (canvas.height = window.innerHeight);
    const frameIntervalMs = 1000 / 60;
    let lastFrameAt = 0;
    let backgroundGradient: CanvasGradient;

    let mouseX = width / 2;
    let mouseY = height / 2;
    let smoothMouseX = mouseX;
    let smoothMouseY = mouseY;

    const STAR_COUNT = 180;
    const stars: Star[] = [];

    for (let i = 0; i < STAR_COUNT; i++) {
      const depth = 0.2 + Math.random() * 0.8;
      stars.push({
        x: Math.random() * width,
        y: Math.random() * height,
        vx: (Math.random() - 0.5) * 0.15,
        vy: 0.15 + depth * 0.35,
        size: 0.9 + depth * 1.8,
        depth,
        baseAlpha: 0.35 + depth * 0.55,
        phase: Math.random() * Math.PI * 2,
        freq: 0.8 + Math.random() * 1.5,
      });
    }

    const handleResize = () => {
      if (!canvas) return;
      width = canvas.width = window.innerWidth;
      height = canvas.height = window.innerHeight;
      backgroundGradient = ctx.createRadialGradient(
        width / 2,
        height * 0.4,
        50,
        width / 2,
        height * 0.4,
        Math.max(width, height) * 0.85
      );
      backgroundGradient.addColorStop(0, "rgba(255, 255, 255, 0.025)");
      backgroundGradient.addColorStop(0.5, "rgba(15, 23, 42, 0.015)");
      backgroundGradient.addColorStop(1, "rgba(0, 0, 0, 0.55)");
    };

    const handleMouseMove = (e: MouseEvent) => {
      mouseX = e.clientX;
      mouseY = e.clientY;
    };

    window.addEventListener("resize", handleResize);
    window.addEventListener("mousemove", handleMouseMove);
    handleResize();

    let lastTime = performance.now();
    let isRunning = false;

    const render = (time: number) => {
      if (document.hidden || !document.hasFocus()) {
        isRunning = false;
        return;
      }

      if (time - lastFrameAt < frameIntervalMs) {
        animId = requestAnimationFrame(render);
        return;
      }

      const dt = Math.min(0.1, (time - lastTime) / 1000);
      lastTime = time;
      lastFrameAt = time;

      smoothMouseX += (mouseX - smoothMouseX) * 0.04;
      smoothMouseY += (mouseY - smoothMouseY) * 0.04;
      const offsetX = (smoothMouseX - width / 2) * 0.025;
      const offsetY = (smoothMouseY - height / 2) * 0.025;

      ctx.fillStyle = "#050608";
      ctx.fillRect(0, 0, width, height);

      ctx.fillStyle = backgroundGradient;
      ctx.fillRect(0, 0, width, height);

      const t = time / 1000;
      for (let i = 0; i < stars.length; i++) {
        const s = stars[i];
        s.x += s.vx * dt * 60;
        s.y += s.vy * dt * 60;

        if (s.y > height + 10) {
          s.y = -10;
          s.x = Math.random() * width;
        } else if (s.y < -10) {
          s.y = height + 10;
        }
        if (s.x > width + 10) {
          s.x = -10;
        } else if (s.x < -10) {
          s.x = width + 10;
        }

        const drawX = s.x - offsetX * s.depth;
        const drawY = s.y - offsetY * s.depth;
        const shimmer = Math.sin(t * s.freq + s.phase);
        const alpha = Math.max(0.08, Math.min(1.0, s.baseAlpha + shimmer * 0.28));

        ctx.fillStyle = `rgba(255, 255, 255, ${alpha})`;
        ctx.beginPath();
        ctx.arc(drawX, drawY, s.size * 0.5, 0, Math.PI * 2);
        ctx.fill();

        if (s.size > 1.6 && alpha > 0.55) {
          const arm = s.size * 2.2;
          ctx.strokeStyle = `rgba(255, 255, 255, ${alpha * 0.45})`;
          ctx.lineWidth = 0.75;
          ctx.beginPath();
          ctx.moveTo(drawX - arm, drawY);
          ctx.lineTo(drawX + arm, drawY);
          ctx.moveTo(drawX, drawY - arm);
          ctx.lineTo(drawX, drawY + arm);
          ctx.stroke();
        }
      }

      animId = requestAnimationFrame(render);
    };

    const startAnimation = () => {
      if (isRunning || document.hidden || !document.hasFocus()) return;
      isRunning = true;
      lastTime = performance.now();
      lastFrameAt = lastTime - frameIntervalMs;
      animId = requestAnimationFrame(render);
    };

    const stopAnimation = () => {
      isRunning = false;
      cancelAnimationFrame(animId);
    };

    const handleVisibilityChange = () => {
      if (document.hidden) stopAnimation();
      else startAnimation();
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("focus", startAnimation);
    window.addEventListener("blur", stopAnimation);
    startAnimation();

    return () => {
      stopAnimation();
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("focus", startAnimation);
      window.removeEventListener("blur", stopAnimation);
      window.removeEventListener("resize", handleResize);
      window.removeEventListener("mousemove", handleMouseMove);
    };
  }, []);

  return (
    <canvas
      ref={canvasRef}
      className="fixed inset-0 pointer-events-none z-0 overflow-hidden"
    />
  );
};
