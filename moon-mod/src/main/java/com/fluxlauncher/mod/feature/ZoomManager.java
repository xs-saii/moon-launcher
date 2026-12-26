package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import net.minecraft.util.math.MathHelper;

/**
 * OptiFine / Lunar-grade Next-Gen Cinematic Zoom Engine.
 * Features:
 * - Frame-rate independent subpixel exponential easing (60Hz to 360Hz+ buttery smooth)
 * - Proportional mouse sensitivity scaling (zero twitching while zoomed)
 * - Dynamic mouse scroll wheel zooming (scroll up/down while zooming to adjust scope depth)
 * - Zero GC allocation during render frames
 */
public class ZoomManager {

    private static float currentZoom = 1.0f;
    private static float targetZoom = 1.0f;
    private static float scrollZoomFactor = 0.0f;
    private static long lastFrameTime = System.nanoTime();

    public static void tick() {
        updateTarget();
    }

    private static void updateTarget() {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.zoom == null || !cfg.zoom.enabled || FluxKeyBinds.zoomKey == null) {
            targetZoom = 1.0f;
            scrollZoomFactor = 0.0f;
            return;
        }

        float base = Float.isFinite(cfg.zoom.zoomFactor) && cfg.zoom.zoomFactor > 1.0f
                ? cfg.zoom.zoomFactor : 4.0f;
        base = Math.max(1.5f, base);

        boolean holding = isHoldingZoomKey();
        if (holding) {
            if (targetZoom <= 1.005f && currentZoom <= 1.005f) {
                lastFrameTime = System.nanoTime();
            }
            targetZoom = MathHelper.clamp(base + scrollZoomFactor, 1.5f, 25.0f);
        } else {
            targetZoom = 1.0f;
            if (!cfg.zoom.rememberLastZoom) {
                scrollZoomFactor = 0.0f;
            }
        }
    }

    /**
     * Intercepts mouse scroll events when holding the zoom key to zoom in/out dynamically.
     * @return true if consumed
     */
    public static boolean onMouseScroll(double vertical) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.zoom.enabled || FluxKeyBinds.zoomKey == null) {
            return false;
        }

        if (isHoldingZoomKey() && cfg.zoom.scrollZoom) {
            float step = MathHelper.clamp(cfg.zoom.scrollSensitivity, 0.25f, 4.0f);
            if (vertical > 0) {
                // Scroll Up: Zoom In deeper
                scrollZoomFactor = Math.min(18.0f, scrollZoomFactor + step);
            } else if (vertical < 0) {
                // Scroll Down: Zoom Out wider
                scrollZoomFactor = Math.max(-(cfg.zoom.zoomFactor - 1.5f), scrollZoomFactor - step);
            }
            float base = Math.max(1.5f, cfg.zoom.zoomFactor);
            targetZoom = MathHelper.clamp(base + scrollZoomFactor, 1.5f, 25.0f);
            return true;
        }
        return false;
    }

    /**
     * Calculates the exact frame-interpolated FOV multiplier on every render frame.
     */
    public static float getFovMultiplier() {
        updateTarget();
        updateAnimation();
        return MathHelper.clamp(1.0f / Math.max(1.0f, currentZoom), 0.04f, 1.0f);
    }

    private static void updateAnimation() {
        long now = System.nanoTime();
        float dt = (now - lastFrameTime) / 1_000_000_000.0f;
        lastFrameTime = now;

        // Clamp delta time to avoid large jumps on lag spikes
        if (dt > 0.1f) dt = 0.1f;
        if (dt <= 0.0f) return;

        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.zoom.smoothInterpolation) {
            currentZoom = targetZoom;
            return;
        }

        // Frame-rate independent exponential easing (half-life transition curve)
        // speed = 14.0f delivers snappy, cinematic, responsive zoom with zero stair-stepping
        float speed = 14.0f;
        float blend = 1.0f - (float) Math.exp(-speed * dt);
        currentZoom += (targetZoom - currentZoom) * blend;

        if (Math.abs(currentZoom - targetZoom) < 0.002f) {
            currentZoom = targetZoom;
        }
    }

    public static boolean isZooming() {
        updateTarget();
        return currentZoom > 1.005f || targetZoom > 1.005f;
    }

    public static boolean isHoldingZoomKey() {
        if (FluxKeyBinds.zoomKey == null) return false;
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc == null || mc.currentScreen != null
                || com.fluxlauncher.mod.vector.FluxVectorOverlay.visible
                || com.fluxlauncher.mod.vector.FluxVectorNotch.isExpanded()) {
            return false;
        }
        if (FluxKeyBinds.zoomKey.isPressed()) return true;
        if (mc.getWindow() == null || mc.getWindow().getHandle() == 0L) return false;
        try {
            String tKey = FluxKeyBinds.zoomKey.getBoundKeyTranslationKey();
            if (tKey == null || tKey.isEmpty()) return false;
            net.minecraft.client.util.InputUtil.Key key = net.minecraft.client.util.InputUtil.fromTranslationKey(tKey);
            int code = key.getCode();
            if (code == org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN) return false;
            long win = mc.getWindow().getHandle();
            if (key.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM) {
                return org.lwjgl.glfw.GLFW.glfwGetKey(win, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            } else if (key.getCategory() == net.minecraft.client.util.InputUtil.Type.MOUSE) {
                return org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static float getCurrentZoom() {
        return currentZoom;
    }

    public static void reset() {
        currentZoom = 1.0f;
        targetZoom = 1.0f;
        scrollZoomFactor = 0.0f;
        lastFrameTime = System.nanoTime();
    }
}
