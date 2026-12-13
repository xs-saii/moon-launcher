package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Initial Launch Loading Screen (SplashOverlay).
 * Renders smooth hardware mipmapped crescent emblem, fluid loading shimmer,
 * and obsidian capsule progress bar.
 */
public final class FluxVectorLoadingScreen {
    private FluxVectorLoadingScreen() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");

    private static float time = 0f;
    private static float smoothProgress = 0f;
    private static float terrainSmoothProgress = 0f;
    private static boolean active = false;
    private static boolean terrainActive = false;
    public static float currentProgress = 0f;
    public static String currentStage = "Initializing Flux Client Engine...";
    public static boolean finished = false;

    public static void start() {
        if (active) return;
        active = true;
        terrainActive = false;
        finished = false;
        time = 0f;
        smoothProgress = 0f;
        currentProgress = 0f;
    }

    public static void finish() {
        finished = true;
        active = false;
        terrainActive = false;
    }

    public static void update(float progress, String stage) {
        currentProgress = progress;
        currentStage = stage;
    }

    public static void render(float dt, int fbW, int fbH, float progress, String stageText) {
        renderFrame(dt, fbW, fbH, progress, stageText, false);
    }

    /** Terrain loading uses the same opaque, unblurred surface after the startup splash has finished. */
    public static void renderTerrain(float dt, int fbW, int fbH, float progress, String stageText) {
        if (!terrainActive) {
            terrainActive = true;
            terrainSmoothProgress = 0f;
        }
        renderFrame(dt, fbW, fbH, progress, stageText, true, true);
    }

    private static void renderFrame(float dt, int fbW, int fbH, float progress,
                                    String stageText, boolean force) {
        renderFrame(dt, fbW, fbH, progress, stageText, force, false);
    }

    private static void renderFrame(float dt, int fbW, int fbH, float progress,
                                    String stageText, boolean force, boolean terrain) {
        if (!FluxConfigManager.get().masterEnabled || (finished && !force) || fbW <= 0 || fbH <= 0) return;

        time += dt;
        float targetProgress = Math.max(0.04f, Math.min(1.0f, progress));
        if (terrain) {
            terrainSmoothProgress = smooth(terrainSmoothProgress, targetProgress, dt, 8f);
        } else {
            smoothProgress = smooth(smoothProgress, targetProgress, dt, 12f);
        }
        float shownProgress = terrain ? terrainSmoothProgress : smoothProgress;

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = 1f;

        // 1. Deep Obsidian Studio Backdrop
        fillRect(0, 0, fbW, fbH, 0f, new float[]{0.02f, 0.025f, 0.038f, 1.0f});

        float uiScale = Math.max(1.0f, Math.min(fbW / 1280f, fbH / 720f));
        float centerX = fbW / 2f;
        float centerY = fbH / 2f;

        // Slow, restrained Flux-blue light drift keeps the launch screen alive
        // without competing with its logo or progress information.
        float drift = (float) Math.sin(time * 0.24f);
        ambient(centerX - fbW * 0.14f + drift * fbW * 0.035f, centerY - 42f * uiScale,
                Math.min(fbW, fbH) * 0.48f, new float[]{0.20f, 0.38f, 0.82f, 0.16f});
        ambient(centerX + fbW * 0.20f - drift * fbW * 0.045f, centerY + 70f * uiScale,
                Math.min(fbW, fbH) * 0.38f, new float[]{0.16f, 0.24f, 0.58f, 0.12f});
        fillRect(0, 0, fbW, fbH, 0f, new float[]{0.008f, 0.012f, 0.025f, 0.32f});

        // 2. Hardware Mipmapped Logo Emblem
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        float logoSize = 72f * uiScale;
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = centerY - 140f * uiScale + (float) Math.sin(time * 0.8f) * 2f * uiScale;
            dl.addImage((long) logoTex, lx, ly, lx + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        // 3. Brand Title
        float[] titleSz = textSize("FLUX CLIENT v2.0.0", 8);
        text("FLUX CLIENT v2.0.0", centerX - titleSz[0] / 2f, centerY - 52f * uiScale, 8, WHITE);

        // 4. Progress Capsule Bar (Wider, proportional, luxury cyber-glass)
        float barW = Math.min(fbW - 32f, Math.max(280f, Math.min(480f, fbW * 0.32f)));
        float barH = 10f * uiScale;
        float barX = centerX - barW / 2f;
        float barY = centerY + 18f * uiScale;
        float barR = barH / 2f;

        // Track bed with specular border
        fillRect(barX, barY, barW, barH, barR, new float[]{0.05f, 0.07f, 0.11f, 0.85f});
        strokeRect(barX, barY, barW, barH, barR, 1.0f, withAlpha(WHITE, 0.20f));

        // Active Fill Bar
        float fillW = Math.max(barH, barW * clamp01(shownProgress));
        fillRect(barX, barY, fillW, barH, barR, WHITE);

        // Animated Shimmer Wave across progress bar
        float shimmerX = barX + ((time * 240f) % (barW + 80f)) - 40f;
        if (shimmerX > barX && shimmerX < barX + fillW) {
            float shmW = Math.min(60f, barX + fillW - shimmerX);
            fillRect(shimmerX, barY, shmW, barH, barR, withAlpha(WHITE, 0.45f));
        }

        // 5. Stage Status & Percentage Typography
        int pct = (int) Math.round(shownProgress * 100);
        String pctStr = pct + "%";
        float[] pctSz = textSize(pctStr, 6);
        text(pctStr, barX + barW - pctSz[0], barY - 24f * uiScale, 6, WHITE);

        String stage = stageText != null ? stageText : "Loading game assets...";
        text(stage, barX, barY - 24f * uiScale, 2, WHITE);
    }

    /**
     * Branded treatment for Minecraft's short "Preparing resources" message
     * screen. It uses the live panorama framebuffer as a blurred glass backdrop.
     */
    public static void renderMessage(float dt, int fbW, int fbH, String rawStatus, int blurTex) {
        if (!FluxConfigManager.get().masterEnabled || fbW <= 0 || fbH <= 0) return;

        time += dt;
        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = 1f;

        FluxVectorBackdrop.draw(blurTex, fbW, fbH, 1f);

        float uiScale = Math.max(0.78f, Math.min(1.25f, Math.min(fbW / 1280f, fbH / 720f)));
        float centerX = fbW * 0.5f;
        float centerY = fbH * 0.5f;
        float drift = (float) Math.sin(time * 0.22f);
        ambient(centerX - fbW * 0.16f + drift * fbW * 0.04f, centerY - 34f * uiScale,
                Math.min(fbW, fbH) * 0.46f, new float[]{0.18f, 0.34f, 0.76f, 0.12f});
        ambient(centerX + fbW * 0.20f - drift * fbW * 0.035f, centerY + 84f * uiScale,
                Math.min(fbW, fbH) * 0.34f, new float[]{0.14f, 0.22f, 0.54f, 0.10f});

        float logoSize = 58f * uiScale;
        float logoY = centerY - 118f * uiScale;
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        if (logoTex != 0 && dl != null) {
            dl.addImage((long) logoTex, centerX - logoSize * 0.5f, logoY,
                    centerX + logoSize * 0.5f, logoY + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        float[] brandSize = textSize("FLUX CLIENT", 8);
        text("FLUX CLIENT", centerX - brandSize[0] * 0.5f, logoY + logoSize + 13f * uiScale, 8, WHITE);

        String status = rawStatus == null || rawStatus.isBlank() ? "Preparing resources..." : rawStatus;
        String normalized = status.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("preparing") || normalized.contains("resource")) {
            status = "Preparing resources";
        } else if (normalized.contains("saving")) {
            status = "Saving world";
        }
        float[] statusSize = textSize(status, 2);
        text(status, centerX - statusSize[0] * 0.5f, centerY + 17f * uiScale, 2, WHITE);

        String eyebrow = "WORLD INITIALIZATION";
        float[] eyebrowSize = textSize(eyebrow, 4);
        text(eyebrow, centerX - eyebrowSize[0] * 0.5f, centerY + 42f * uiScale, 4,
                new float[]{0.72f, 0.78f, 0.89f, 0.82f});

        float barW = Math.min(fbW - 48f * uiScale, Math.max(220f * uiScale, Math.min(430f * uiScale, fbW * 0.34f)));
        float barH = Math.max(4f, 5f * uiScale);
        float barX = centerX - barW * 0.5f;
        float barY = centerY + 72f * uiScale;
        fillRect(barX, barY, barW, barH, barH * 0.5f, new float[]{0.025f, 0.035f, 0.065f, 0.92f});
        strokeRect(barX, barY, barW, barH, barH * 0.5f, 1f, withAlpha(WHITE, 0.20f));

        float segmentW = barW * 0.24f;
        float travel = (time * 180f) % (barW + segmentW);
        float segmentX = barX + travel - segmentW;
        float visibleX = Math.max(barX, segmentX);
        float visibleRight = Math.min(barX + barW, segmentX + segmentW);
        if (visibleRight > visibleX) {
            fillRect(visibleX, barY + 1f, visibleRight - visibleX, Math.max(2f, barH - 2f),
                    barH * 0.5f, new float[]{0.78f, 0.86f, 1f, 0.86f});
        }
    }
}
