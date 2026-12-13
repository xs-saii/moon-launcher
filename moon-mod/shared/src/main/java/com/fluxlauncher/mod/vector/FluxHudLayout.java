package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;

/** Resolves saved HUD coordinates against a stable reference viewport. */
public final class FluxHudLayout {
    private FluxHudLayout() {}

    /** Initialize the coordinate reference once; never rewrite widget positions on resize. */
    public static void resize(FluxConfig config, int width, int height) {
        if (config == null || width <= 0 || height <= 0) return;
        if (config.hudLayoutWidth > 0 && config.hudLayoutHeight > 0) return;
        config.hudLayoutWidth = width;
        config.hudLayoutHeight = height;
        FluxConfigManager.save();
    }

    public static int resolveX(FluxConfig config, int x, int itemWidth, int viewportWidth) {
        if (config == null || config.hudLayoutWidth <= 0 || viewportWidth <= 0) return x;
        return position(x, itemWidth, config.hudLayoutWidth, viewportWidth);
    }

    public static int resolveY(FluxConfig config, int y, int itemHeight, int viewportHeight) {
        if (config == null || config.hudLayoutHeight <= 0 || viewportHeight <= 0) return y;
        return position(y, itemHeight, config.hudLayoutHeight, viewportHeight);
    }

    public static int storeX(FluxConfig config, int x, int itemWidth, int viewportWidth) {
        if (config == null || config.hudLayoutWidth <= 0 || viewportWidth <= 0) return x;
        return position(x, itemWidth, viewportWidth, config.hudLayoutWidth);
    }

    public static int storeY(FluxConfig config, int y, int itemHeight, int viewportHeight) {
        if (config == null || config.hudLayoutHeight <= 0 || viewportHeight <= 0) return y;
        return position(y, itemHeight, viewportHeight, config.hudLayoutHeight);
    }

    public static int position(int position, int itemSize, int oldViewport, int newViewport) {
        if (position < 0) return position; // Preserve auto-anchor sentinel values.
        int oldRange = Math.max(0, oldViewport - itemSize);
        int newRange = Math.max(0, newViewport - itemSize);
        if (oldRange == 0) return 0;
        int result = Math.round((float) position / oldRange * newRange);
        return Math.max(0, Math.min(newRange, result));
    }
}
