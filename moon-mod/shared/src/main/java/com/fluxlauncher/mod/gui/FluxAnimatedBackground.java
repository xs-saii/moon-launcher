package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import com.fluxlauncher.mod.util.FluxRenderUtils;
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

        // 1. Soft frosted grey/whitish luxury glass gradient background
        int topColor = 0xFF242A35;
        int botColor = 0xFF181D26;
        context.fillGradient(0, 0, w, h, topColor, botColor);

        // Slow, diffuse Flux-blue blooms give loading screens visible motion
        // without turning the background into a distracting particle effect.
        float parallaxX = (smoothMouseX - w * 0.5f) / Math.max(1f, w);
        float parallaxY = (smoothMouseY - h * 0.5f) / Math.max(1f, h);
        float driftA = (float) Math.sin(totalTime * 0.22f);
        float driftB = (float) Math.cos(totalTime * 0.17f);
        int glowRadius = Math.max(64, Math.round(Math.min(w, h) * 0.54f));
        FluxRenderUtils.drawRadialGlow(context,
                Math.round(w * (0.24f + driftA * 0.045f + parallaxX * 0.025f)),
                Math.round(h * (0.36f + parallaxY * 0.025f)),
                glowRadius, 0x285785F4);
        FluxRenderUtils.drawRadialGlow(context,
                Math.round(w * (0.80f - driftB * 0.04f)),
                Math.round(h * (0.72f + driftA * 0.035f)),
                Math.max(56, Math.round(glowRadius * 0.76f)), 0x1C7380D8);

        // Translucent pearl / grey-whitish frosted overlay (zero stars, clean luxury glass)
        int pearlOverlay = 0x22CBD5E1;
        context.fill(0, 0, w, h, pearlOverlay);

        // 2. Subtle luxury vignette overlay
        context.fillGradient(0, 0, w, 70, 0x35000000, 0x00000000);
        context.fillGradient(0, h - 85, w, h, 0x00000000, 0x40000000);
    }
}
