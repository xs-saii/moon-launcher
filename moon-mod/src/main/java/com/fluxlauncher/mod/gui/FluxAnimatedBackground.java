package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import net.minecraft.client.gui.DrawContext;

/**
 * Frosted Glass Ambient Background Engine for Flux Client.
 * Renders a sleek, luxury monochrome aesthetic matching the Flux Launcher:
 * - Frosted grey/whitish ambient gradient backdrop
 * - Soft pearl translucent overlay
 * - Subtle cinematic contrast vignettes
 * - Zero star motes or pure black void
 */
public class FluxAnimatedBackground {

    private static final FluxAnimatedBackground INSTANCE = new FluxAnimatedBackground();

    public static FluxAnimatedBackground getInstance() {
        return INSTANCE;
    }

    private boolean initialized = false;
    private int lastWidth = -1;
    private int lastHeight = -1;

    private long lastRenderNanos = 0;
    private float totalTime = 0.0f;
    private float smoothMouseX = 0.0f;
    private float smoothMouseY = 0.0f;

    private FluxAnimatedBackground() {}

    /**
     * Initializes background dimensions on screen resize.
     */
    public void init(int width, int height) {
        if (width <= 0 || height <= 0) return;
        if (initialized && width == lastWidth && height == lastHeight) return;

        initialized = true;
        lastWidth = width;
        lastHeight = height;
    }

    /**
     * Primary background render pipeline.
     */
    public void render(DrawContext context, int width, int height, int mouseX, int mouseY, float delta) {
        int w = Math.max(width, context.getScaledWindowWidth());
        int h = Math.max(height, context.getScaledWindowHeight());
        if (w <= 0) w = 854;
        if (h <= 0) h = 480;
        if (!initialized || w != lastWidth || h != lastHeight) {
            init(w, h);
        }

        long now = System.nanoTime();
        if (lastRenderNanos == 0) lastRenderNanos = now;
        float dt = (now - lastRenderNanos) / 1_000_000_000.0f;
        dt = Math.max(0.001f, Math.min(0.05f, dt));
        lastRenderNanos = now;
        totalTime += dt;

        // Smooth inertia mouse tracking
        if (smoothMouseX == 0.0f && smoothMouseY == 0.0f) {
            smoothMouseX = mouseX;
            smoothMouseY = mouseY;
        } else {
            smoothMouseX = FluxAnimationUtils.damp(smoothMouseX, (float) mouseX, 6.0f, dt);
            smoothMouseY = FluxAnimationUtils.damp(smoothMouseY, (float) mouseY, 6.0f, dt);
        }

        // 1. Deep Minecraft End Void gradient background
        int topColor = 0xFF070510;
        int botColor = 0xFF140A24;
        context.fillGradient(0, 0, w, h, topColor, botColor);

        // Subtle End Portal violet nebula wash + rising Ender motes
        context.fill(0, 0, w, h, 0x168B5CF6);
        for (int i = 0; i < 36; i++) {
            float speed = 0.04f + (i % 5) * 0.015f;
            float px = ((i * 73 % 100) / 100.0f) * w + (float) Math.sin(totalTime * 0.7f + i) * 6f;
            float py = ((1.0f - ((totalTime * speed + (i * 0.17f)) % 1.0f)) * h);
            int sz = (i % 3 == 0) ? 2 : 1;
            int col = (i % 4 == 0) ? 0x66D946EF : 0x55A78BFA;
            int ix = Math.round(px);
            int iy = Math.round(py);
            context.fill(ix, iy, ix + sz, iy + sz, col);
        }

        // 2. Subtle End horizon vignette overlay
        context.fillGradient(0, 0, w, 70, 0x45000000, 0x00000000);
        context.fillGradient(0, h - 85, w, h, 0x00000000, 0x55000000);
    }
}
