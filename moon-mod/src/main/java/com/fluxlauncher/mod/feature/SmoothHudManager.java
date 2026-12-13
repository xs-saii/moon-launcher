package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;

/**
 * High-performance smooth scrolling engine for hotbar slot selection
 * and inventory screens.
 */
public final class SmoothHudManager {
    // Hotbar selection box smooth glide state
    private static float currentHotbarX;
    private static boolean hotbarInitialized = false;
    private static long lastHotbarNano = 0L;

    // Inventory container scroll state
    private static float targetScroll;
    private static float currentScroll;
    private static long lastScrollNano;

    private SmoothHudManager() {}

    public static boolean isEnabled() {
        FluxConfig cfg = FluxConfigManager.get();
        return cfg != null && cfg.masterEnabled && cfg.smoothHud != null && cfg.smoothHud.enabled;
    }

    /**
     * Calculates the sub-pixel horizontal offset for the hotbar selection indicator.
     */
    public static float getHotbarSmoothOffsetX(int targetX) {
        long now = System.nanoTime();
        if (!hotbarInitialized || Math.abs((float) targetX - currentHotbarX) > 185.0f) {
            currentHotbarX = (float) targetX;
            hotbarInitialized = true;
            lastHotbarNano = now;
            return 0f;
        }

        float dt = (float) Math.clamp((now - lastHotbarNano) / 1_000_000_000.0, 0.001, 0.1);
        lastHotbarNano = now;

        FluxConfig cfg = FluxConfigManager.get();
        int speed = cfg != null && cfg.smoothHud != null ? cfg.smoothHud.scrollSpeed : 5;
        // Friction constant: 1..10 maps to 14.0..34.0 (buttery smooth with rapid response)
        float friction = 14.0f + (float) Math.clamp(speed, 1, 10) * 2.0f;

        float k = (float) (1.0 - Math.exp(-friction * dt));
        currentHotbarX += ((float) targetX - currentHotbarX) * k;

        if (Math.abs((float) targetX - currentHotbarX) < 0.08f) {
            currentHotbarX = (float) targetX;
        }

        return currentHotbarX - (float) targetX;
    }

    public static void resetHotbar() {
        hotbarInitialized = false;
    }

    public static float getTargetScroll() {
        return targetScroll;
    }

    public static float getCurrentScroll() {
        return currentScroll;
    }

    public static void setTargetScroll(float target) {
        targetScroll = Math.clamp(target, 0f, 1f);
    }

    public static void setDirectScroll(float scroll) {
        targetScroll = Math.clamp(scroll, 0f, 1f);
        currentScroll = targetScroll;
        lastScrollNano = 0L;
    }

    public static float updateSmoothScroll() {
        if (!isEnabled()) {
            return targetScroll;
        }

        long now = System.nanoTime();
        if (lastScrollNano == 0L) {
            lastScrollNano = now;
        }
        float dt = (float) Math.clamp((now - lastScrollNano) / 1_000_000_000.0, 0.001, 0.1);
        lastScrollNano = now;

        FluxConfig cfg = FluxConfigManager.get();
        int speed = cfg != null && cfg.smoothHud != null ? cfg.smoothHud.scrollSpeed : 5;
        float friction = 10.0f + (float) Math.clamp(speed, 1, 10) * 2.4f;

        float k = (float) (1.0 - Math.exp(-friction * dt));
        currentScroll += (targetScroll - currentScroll) * k;

        if (Math.abs(targetScroll - currentScroll) < 0.001f) {
            currentScroll = targetScroll;
        }
        return currentScroll;
    }
}
