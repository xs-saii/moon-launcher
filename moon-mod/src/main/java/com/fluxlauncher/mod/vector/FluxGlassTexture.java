package com.fluxlauncher.mod.vector;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;

/**
 * Procedural High-Precision Smoked Glass Lighting & Glow Texture Atlas for Flux Client.
 * 
 * Generates a 256x256 RGBA8 texture with hardware GL_LINEAR interpolation:
 * - U axis (horizontal, 0..1): Continuous hover progress (0.0 = idle, 1.0 = hovered).
 * - V axis (vertical, 0..1): Normalized vertical position along the button (0.0 = top, 1.0 = bottom).
 * 
 * Accurately models:
 * - Idle lighting gradient: Top white 5%, Mid white 2%, Bottom black 4%
 * - Hovered lighting gradient: Top white 12%, Mid white 5%, Bottom white 1%
 * - Internal illumination: Soft 6.5% white glow fading inward over the upper 18% of button height
 * - Smooth frame-rate independent cubic easing across hover progress
 */
public final class FluxGlassTexture {
    private static int textureId = 0;
    private static boolean inited = false;
    private static boolean failed = false;

    private static final int TEX_SIZE = 256;

    private FluxGlassTexture() {}

    public static int getTextureId() {
        if (!inited && !failed) {
            init();
        }
        return textureId;
    }

    public static synchronized void init() {
        if (inited || failed) return;
        try {
            ByteBuffer buffer = BufferUtils.createByteBuffer(TEX_SIZE * TEX_SIZE * 4);

            for (int v = 0; v < TEX_SIZE; v++) {
                float yNorm = v / (float) (TEX_SIZE - 1); // 0.0 (top) to 1.0 (bottom)

                for (int u = 0; u < TEX_SIZE; u++) {
                    float hover = u / (float) (TEX_SIZE - 1); // 0.0 (idle) to 1.0 (hover)

                    // 1. Surface Shine Gradient Profile
                    // Default state: Top +0.05, Mid +0.02, Bottom -0.04 (black)
                    // Hovered state: Top +0.12, Mid +0.05, Bottom +0.01 (white)
                    float topAlpha = lerp(0.05f, 0.12f, hover);
                    float midAlpha = lerp(0.02f, 0.05f, hover);
                    float botAlpha = lerp(-0.04f, 0.01f, hover);

                    // 2. Soft Internal Glow (fading inward from upper edge, max ~6.5% opacity on hover)
                    float glowReach = 0.18f; // Upper 18% of the surface
                    float glowFactor = 0f;
                    if (yNorm < glowReach) {
                        float dist = yNorm / glowReach;
                        float falloff = 1.0f - dist;
                        glowFactor = falloff * falloff * (0.065f * hover);
                    }

                    // 3. Vertical Interpolation with smooth cosine transition
                    float shine;
                    if (yNorm <= 0.5f) {
                        float t = yNorm / 0.5f;
                        float smoothT = (1.0f - (float) Math.cos(t * Math.PI)) * 0.5f;
                        shine = lerp(topAlpha, midAlpha, smoothT) + glowFactor;
                    } else {
                        float t = (yNorm - 0.5f) / 0.5f;
                        float smoothT = (1.0f - (float) Math.cos(t * Math.PI)) * 0.5f;
                        shine = lerp(midAlpha, botAlpha, smoothT);
                    }

                    // 4. Color Assignment
                    float r, g, b, a;
                    if (shine >= 0f) {
                        r = 1.0f;
                        g = 1.0f;
                        b = 1.0f;
                        a = Math.min(1.0f, shine);
                    } else {
                        // Negative shine represents subtle black shading on the bottom in idle state
                        r = 0.0f;
                        g = 0.0f;
                        b = 0.0f;
                        a = Math.min(1.0f, -shine);
                    }

                    buffer.put((byte) (r * 255f + 0.5f));
                    buffer.put((byte) (g * 255f + 0.5f));
                    buffer.put((byte) (b * 255f + 0.5f));
                    buffer.put((byte) (a * 255f + 0.5f));
                }
            }
            buffer.flip();

            textureId = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, TEX_SIZE, TEX_SIZE, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            inited = true;
            System.out.println("[FluxGlassTexture] Smoked glass lighting texture atlas generated successfully!");
        } catch (Throwable t) {
            failed = true;
            System.err.println("[FluxGlassTexture] Failed to generate glass lighting texture: " + t);
        }
    }

    public static synchronized void dispose() {
        if (textureId != 0) {
            GL11.glDeleteTextures(textureId);
            textureId = 0;
        }
        inited = false;
        failed = false;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
