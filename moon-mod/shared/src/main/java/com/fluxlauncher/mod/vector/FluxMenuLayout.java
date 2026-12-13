package com.fluxlauncher.mod.vector;

/** Pure layout math shared by drawing, clipping and input. Units are canvas pixels. */
public final class FluxMenuLayout {
    public static final float WIDTH = 900f, HEIGHT = 480f;
    public static final float MARGIN = 28f;
    public static final float NAV_TOP = 76f, NAV_HEIGHT = 26f;
    public static final float GRID_TOP = NAV_TOP + NAV_HEIGHT + 24f;
    public static final float GRID_INSET = 6f, GAP = 12f, CARD_HEIGHT = 80f;
    public static final float ROW_HEIGHT = 48f, ROW_GAP = 8f;

    private FluxMenuLayout() {}

    public static float fitScale(int width, int height) {
        // No minimum scale that can force the canvas beyond a small window.
        return Math.max(0.01f, Math.min(1.8f,
                Math.min(Math.min(1600f, width * 0.88f) / WIDTH,
                        Math.min(980f, height * 0.90f) / HEIGHT)));
    }

    public static float inverse(float pixel, float origin, float scale,
                                float animationScale, float animationOffset, float extent) {
        float center = extent * 0.5f;
        return center + ((pixel - origin) / scale - center - animationOffset) / animationScale;
    }

    public static float scrollLimit(int rows, float rowHeight, float gap, float inset, float viewport) {
        return Math.max(0f, rows * rowHeight + Math.max(0, rows - 1) * gap + inset * 2f - viewport);
    }
}
