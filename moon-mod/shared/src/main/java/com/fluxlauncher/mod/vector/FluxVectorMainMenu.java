package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Main Menu for Flux Client.
 * Replaces vanilla title screen with frosted grey/whitish glass,
 * bilinear-filtered crescent emblem, and wide modern squircle architecture.
 * Zero stars, zero circular pill buttons.
 */
public final class FluxVectorMainMenu {
    private FluxVectorMainMenu() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");

    private static float animOpen = 0f;
    private static float time = 0f;
    private static TitleScreen scaleScreen;
    private static int lastConfiguredGuiScale = Integer.MIN_VALUE;
    private static float cachedPreferredGuiScale = 1f;

    // Button hover animation states
    private static float hoverSp = 0f, hoverMp = 0f, hoverFlux = 0f, hoverOpt = 0f, hoverQuit = 0f;
    public static Runnable pendingAction;

    public static void render(float dt, int fbW, int fbH, double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(mc.currentScreen instanceof TitleScreen)) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        time += dt;
        animOpen = smooth(animOpen, 1f, dt, 12f);

        // Coordinate space: full physical monitor framebuffer
        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(animOpen);

        float mx = (float) mouseX;
        float my = (float) mouseY;

        // The panorama remains Minecraft's; every Flux screen now shares one
        // dark-glass tint and the same hardware blur treatment.
        FluxVectorBackdrop.draw(blurTex, fbW, fbH, gAlpha);

        // 2. Center layout geometry with responsive scaling for high-DPI displays
        float uiScale = getUiScale(mc, fbW, fbH);
        float previousHudFontScale = hudFontScale;
        hudFontScale = uiScale;
        float centerX = fbW / 2f;
        float centerY = fbH / 2f;

        float logoSize = 48f * uiScale;
        float btnH = 20f * uiScale;
        float gap = 7f * uiScale;
        float dockGap = 7f * uiScale;
        float btnW = Math.max(1f, Math.min(200f * uiScale, fbW - 36f * uiScale));
        float dockW = (btnW - dockGap) / 2f;
        float stackH = logoSize + 10f * uiScale + 30f * uiScale + 16f * uiScale
                + btnH * 3f + gap * 2f + 10f * uiScale + btnH;
        float contentTop = Math.max(12f * uiScale, (fbH - stackH) * 0.5f);

        // Use the high-resolution 2048px Flux crescent; mipmaps keep it crisp at UI size.
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = contentTop;
            dl.addImage((long) logoTex, lx, ly, lx + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        float[] titleSz = textSize("FLUX CLIENT", 8);
        float titleY = contentTop + logoSize + 10f * uiScale;
        text("FLUX CLIENT", centerX - titleSz[0] / 2f, titleY, 8, WHITE);
        float[] verSz = textSize("v2.0.0", 3);
        text("v2.0.0", centerX - verSz[0] / 2f, titleY + 22f * uiScale, 3, withAlpha(WHITE, 0.70f));

        // Match vanilla's 200 by 20 GUI-unit controls, bounded by the viewport.
        float btnX = centerX - btnW / 2f;
        float startY = titleY + 30f * uiScale + 16f * uiScale;

        // Button 1: SINGLEPLAYER
        boolean hovSp = mx >= btnX && mx <= btnX + btnW && my >= startY && my <= startY + btnH;
        hoverSp = smooth(hoverSp, hovSp ? 1f : 0f, dt, 18f);
        drawMenuButton(btnX, startY, btnW, btnH, "SINGLEPLAYER", hoverSp, true, uiScale);
        if (FluxVectorInput.clicked && hovSp) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new SelectWorldScreen(mc.currentScreen));
        }

        // Button 2: MULTIPLAYER
        float sp2Y = startY + btnH + gap;
        boolean hovMp = mx >= btnX && mx <= btnX + btnW && my >= sp2Y && my <= sp2Y + btnH;
        hoverMp = smooth(hoverMp, hovMp ? 1f : 0f, dt, 18f);
        drawMenuButton(btnX, sp2Y, btnW, btnH, "MULTIPLAYER", hoverMp, true, uiScale);
        if (FluxVectorInput.clicked && hovMp) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new MultiplayerScreen(mc.currentScreen));
        }

        // Button 3: FLUX SETTINGS
        float sp3Y = sp2Y + btnH + gap;
        boolean hovFlux = mx >= btnX && mx <= btnX + btnW && my >= sp3Y && my <= sp3Y + btnH;
        hoverFlux = smooth(hoverFlux, hovFlux ? 1f : 0f, dt, 18f);
        drawMenuButton(btnX, sp3Y, btnW, btnH, "FLUX SETTINGS", hoverFlux, true, uiScale);
        if (FluxVectorInput.clicked && hovFlux) {
            FluxVectorInput.playOpen();
            pendingAction = FluxVectorOverlay::open;
        }

        // 4. Quick Action Dock on Bottom Row
        float dockY = sp3Y + btnH + 10f * uiScale;
        float dockBtnW = dockW;
        float dockBtnH = btnH;
        float dockX1 = centerX - dockBtnW - dockGap / 2f;
        float dockX2 = centerX + dockGap / 2f;

        // Options
        boolean hovOpt = mx >= dockX1 && mx <= dockX1 + dockBtnW && my >= dockY && my <= dockY + dockBtnH;
        hoverOpt = smooth(hoverOpt, hovOpt ? 1f : 0f, dt, 18f);
        drawDockButton(dockX1, dockY, dockBtnW, dockBtnH, "OPTIONS", hoverOpt, uiScale);
        if (FluxVectorInput.clicked && hovOpt) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
        }

        // Quit
        boolean hovQuit = mx >= dockX2 && mx <= dockX2 + dockBtnW && my >= dockY && my <= dockY + dockBtnH;
        hoverQuit = smooth(hoverQuit, hovQuit ? 1f : 0f, dt, 18f);
        drawDockButton(dockX2, dockY, dockBtnW, dockBtnH, "QUIT GAME", hoverQuit, uiScale);
        if (FluxVectorInput.clicked && hovQuit) {
            FluxVectorInput.playClick();
            pendingAction = mc::scheduleStop;
        }
        hudFontScale = previousHudFontScale;
    }

    /**
     * Keep the chosen menu scale stable while the window is resized. Minecraft's
     * resolved scale factor can change with the window dimensions (especially in
     * Auto mode), so capture it per title-screen instance and only let the layout
     * shrink when the new viewport physically cannot contain the menu.
     */
    private static float preferredGuiScale(MinecraftClient mc, TitleScreen screen) {
        int configuredScale = mc.options.getGuiScale().getValue();
        if (screen != scaleScreen || configuredScale != lastConfiguredGuiScale) {
            scaleScreen = screen;
            lastConfiguredGuiScale = configuredScale;
            cachedPreferredGuiScale = configuredScale > 0
                    ? configuredScale
                    : Math.max(1f, (float) mc.getWindow().getScaleFactor());
        }
        return cachedPreferredGuiScale;
    }

    public static float getUiScale(MinecraftClient mc, int fbW, int fbH) {
        if (mc == null || !(mc.currentScreen instanceof TitleScreen titleScreen)
                || fbW <= 0 || fbH <= 0) return 1f;
        float fitScaleX = Math.max(0.45f, (fbW - 24f) / 236f);
        float fitScaleY = Math.max(0.45f, (fbH - 24f) / 208f);
        // Give large displays a little more presence without changing the
        // user's chosen GUI scale or exceeding the safe menu bounds.
        float preferredScale = preferredGuiScale(mc, titleScreen) * 1.12f;
        float fitted = Math.max(0.45f,
                Math.min(preferredScale, Math.min(fitScaleX, fitScaleY)));
        // Keep scale changes smooth while resizing and make the font atlas bake
        // at the same physical scale used by the menu geometry.
        return Math.max(0.45f, (float) Math.floor(fitted * 16f) / 16f);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label, float hovAnim) {
        drawMenuButton(x, y, w, h, label, hovAnim, true);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label, float hovAnim, boolean enabled) {
        drawMenuButton(x, y, w, h, label, hovAnim, enabled, 1f);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label,
                                       float hovAnim, boolean enabled, float uiScale) {
        float r = 6f * uiScale;
        float p = enabled ? clamp01(hovAnim) : 0f;

        // Ambient drop shadow
        fillRect(x - 2f * uiScale, y + 2f * uiScale, w + 4f * uiScale, h + 4f * uiScale, r + 2f * uiScale,
                new float[]{0.01f, 0.02f, 0.04f, enabled ? 0.28f : 0.12f});

        float[] bg = enabled
                ? lerp(new float[]{0.045f, 0.065f, 0.10f, 0.78f}, WHITE, p)
                : new float[]{0.025f, 0.035f, 0.05f, 0.55f};
        float[] border = enabled ? lerp(withAlpha(WHITE, 0.22f), WHITE, p) : withAlpha(WHITE, 0.10f);
        float[] textCol = enabled ? lerp(WHITE, DARK_TEXT, p) : withAlpha(WHITE, 0.42f);

        fillRect(x, y, w, h, r, bg);
        strokeRect(x, y, w, h, r, uiScale, border);
        drawFittedButtonLabel(label, x, y, w, h, textCol, uiScale);
    }

    private static void drawFittedButtonLabel(String label, float x, float y, float w, float h, float[] color, float uiScale) {
        float logicalHeight = h / Math.max(0.01f, uiScale);
        int font = logicalHeight < 22f ? 6 : logicalHeight < 34f ? 7 : 8;
        textBoxFit(label, x, y, w, h, font, color);
    }

    private static void drawDockButton(float x, float y, float w, float h, String label, float hovAnim) {
        drawMenuButton(x, y, w, h, label, hovAnim);
    }

    private static void drawDockButton(float x, float y, float w, float h, String label, float hovAnim, float uiScale) {
        drawMenuButton(x, y, w, h, label, hovAnim, true, uiScale);
    }
}
