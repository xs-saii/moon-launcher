package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.util.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Initial Launch Loading Screen (SplashOverlay).
 * Minimalist luxury monochrome moon emblem that fills vertically with pure white
 * from bottom to top as loading completes. Loads directly from classpath via STBImage
 * so frame 1 is never black while Minecraft's ResourceManager initializes.
 */
public final class FluxVectorLoadingScreen {
    private FluxVectorLoadingScreen() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");

    private static int directLogoTex = 0;
    private static boolean directLoadAttempted = false;

    private static float smoothProgress = 0.02f;
    public static float currentProgress = 0.02f;
    public static float worldProgress = 0.05f;
    public static float pulseTime = 0f;
    public static String currentStage = "Initializing Moon Client Engine...";
    public static float fadeOutAlpha = 1.0f;
    public static boolean finished = false;

    public static void finish() {
        finished = true;
    }

    public static void update(float progress, String stage, float fadeAlpha) {
        currentProgress = progress;
        currentStage = stage;
        fadeOutAlpha = fadeAlpha;
    }

    public static void update(float progress, String stage) {
        currentProgress = progress;
        currentStage = stage;
    }

    private static int getOrLoadDirectLogoTexture() {
        if (directLogoTex != 0) return directLogoTex;
        if (!directLoadAttempted) {
            directLoadAttempted = true;
            try (InputStream is = FluxVectorLoadingScreen.class.getResourceAsStream("/assets/fluxmod/textures/gui/icons/logo_flux_512.png")) {
                if (is != null) {
                    byte[] bytes = is.readAllBytes();
                    ByteBuffer buf = BufferUtils.createByteBuffer(bytes.length);
                    buf.put(bytes);
                    buf.flip();

                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        IntBuffer w = stack.mallocInt(1);
                        IntBuffer h = stack.mallocInt(1);
                        IntBuffer comp = stack.mallocInt(1);
                        STBImage.stbi_set_flip_vertically_on_load(false);
                        ByteBuffer pixels = STBImage.stbi_load_from_memory(buf, w, h, comp, 4);
                        if (pixels != null) {
                            int prevRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
                            int prevSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
                            int prevSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
                            int prevAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
                            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
                            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
                            int tex = GL11.glGenTextures();
                            try {
                                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w.get(0), h.get(0), 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                            } finally {
                                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLen);
                                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
                                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
                                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlign);
                            }
                            STBImage.stbi_image_free(pixels);
                            directLogoTex = tex;
                            return directLogoTex;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
    }

    public static volatile boolean reloadingTransparent = false;
    private static Object lastBlurScreen = null;
    private static float blurFadeIn = 0f;

    public static void render(float dt, int fbW, int fbH, float progress, String stageText) {
        if (!FluxConfigManager.get().masterEnabled) return;
        if (finished && !reloadingTransparent) return;
        renderDirect(dt, fbW, fbH, progress, reloadingTransparent ? 0.92f : fadeOutAlpha);
    }

    public static void renderDirect(float dt, int fbW, int fbH, float progress, float alpha) {
        renderInternal(dt, fbW, fbH, progress, alpha, 0, reloadingTransparent ? "Reloading Resources..." : null, reloadingTransparent);
    }

    public static void renderBlurred(float dt, int fbW, int fbH, float progress, float alpha, int blurTex, String label) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        Object cur = mc != null ? mc.currentScreen : null;
        if (cur != lastBlurScreen) {
            lastBlurScreen = cur;
            blurFadeIn = 0f;
            smoothProgress = 0.08f;
        }
        blurFadeIn = smooth(blurFadeIn, 1f, dt, 10f);
        renderInternal(dt, fbW, fbH, progress, alpha * blurFadeIn, blurTex, label, false);
    }

    private static void renderInternal(float dt, int fbW, int fbH, float progress, float alpha, int blurTex, String label, boolean halfTransparent) {
        if (!FluxConfigManager.get().masterEnabled) return;

        pulseTime += dt;
        smoothProgress = smooth(smoothProgress, Math.max(0.02f, Math.min(1.0f, progress)), dt, 10f);

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(alpha);
        if (gAlpha <= 0.005f) return;

        float uiScale = Math.max(0.85f, Math.min(fbW / 1280f, fbH / 720f));
        // 1. Backdrop: Half-transparent obsidian for runtime reloads, Moon night landscape when not in-world, or blurred world
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (halfTransparent) {
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.020f, 0.020f, 0.026f, 0.68f * gAlpha});
        } else if (mc != null && mc.world == null
                && FluxTextureHelper.getSmoothTextureId(Identifier.of("fluxmod", "textures/gui/moon_menu_bg.png")) != 0) {
            FluxVectorMainMenu.renderMenuBackdrop(fbW, fbH, blurTex, uiScale, dt);
        } else if (blurTex != 0 && dl != null) {
            dl.addImage((long) blurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(withAlpha(WHITE, gAlpha)));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.58f * gAlpha});
        } else {
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.028f, 0.028f, 0.035f, gAlpha});
        }
        float centerX = fbW / 2f;
        float centerY = fbH / 2f;

        // 2. High-Detail Emblem - Directly loaded for instant Frame 1 visibility
        int logoTex = getOrLoadDirectLogoTexture();
        float logoSize = 148f * uiScale;
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = centerY - logoSize / 2f;
            float rx = lx + logoSize;
            float ry = ly + logoSize;

            // Base layer: Muted charcoal/grey silhouette
            dl.addImage((long) logoTex, lx, ly, rx, ry, 0f, 0f, 1f, 1f, col(new float[]{0.22f, 0.22f, 0.26f, 0.92f}));

            // Active filling layer: Crisp bright white, revealing vertically from bottom to top
            float p = clamp01(smoothProgress);
            if (p > 0.001f) {
                float fillH = logoSize * p;
                float fillTopY = ry - fillH;
                float v0 = 1.0f - p;
                dl.addImage((long) logoTex, lx, fillTopY, rx, ry, 0f, v0, 1f, 1f, col(WHITE));
            }
        }

        if (label != null && !label.isEmpty()) {
            float savedFontScale = hudFontScale;
            hudFontScale = uiScale;
            textBox(label, 0f, centerY + logoSize * 0.5f + 22f * uiScale, fbW, 24f * uiScale, 4, COLOR_TEXT_SECONDARY, true, true);
            hudFontScale = savedFontScale;
        }
    }
}
