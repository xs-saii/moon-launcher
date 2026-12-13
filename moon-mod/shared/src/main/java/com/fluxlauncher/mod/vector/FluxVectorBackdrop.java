package com.fluxlauncher.mod.vector;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Shared dark-glass tint for Flux-owned full-screen surfaces; individual screens
 * choose a blur radius suited to their underlying scene.
 */
public final class FluxVectorBackdrop {
    private FluxVectorBackdrop() {}

    public static void draw(int blurTex, int width, int height, float opacity) {
        if (width <= 0 || height <= 0) return;
        if (dl != null && blurTex != 0) {
            dl.addImage((long) blurTex, 0, 0, width, height, 0f, 1f, 1f, 0f, col(WHITE));
        }

        float time = System.nanoTime() / 1_000_000_000f;
        float drift = (float) Math.sin(time * 0.18f);
        fillRect(0, 0, width, height, 0f,
                new float[]{0.012f, 0.020f, 0.040f, 0.46f * clamp01(opacity)});
        ambient(width * (0.18f + drift * 0.025f), height * 0.30f, width * 0.46f,
                new float[]{0.12f, 0.31f, 0.72f, 0.065f * clamp01(opacity)});
        ambient(width * (0.84f - drift * 0.03f), height * 0.78f, width * 0.35f,
                new float[]{0.16f, 0.24f, 0.52f, 0.048f * clamp01(opacity)});
        fillRect(0, 0, width, height, 0f,
                new float[]{0.004f, 0.008f, 0.018f, 0.12f * clamp01(opacity)});
    }
}
