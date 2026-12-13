package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Pause Menu (GameMenuScreen) for Flux Client.
 * Displays hardware Gaussian backdrop blur and obsidian floating pill architecture over the live game world.
 */
public final class FluxVectorPauseMenu {
    private FluxVectorPauseMenu() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");

    private static float animOpen = 0f;
    private static float time = 0f;

    // Hover animation states
    private static float hoverBack = 0f, hoverFlux = 0f, hoverOpt = 0f, hoverQuit = 0f;

    // Thread-safe deferred screen navigation action
    public static Runnable pendingAction = null;

    public static void onOpen() {
        animOpen = 0f;
        hoverBack = 0f;
        hoverFlux = 0f;
        hoverOpt = 0f;
        hoverQuit = 0f;
        pendingAction = null;
    }

    public static void render(float dt, int fbW, int fbH, double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        time += dt;
        animOpen = smooth(animOpen, 1f, dt, 14f);

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(animOpen);

        float mx = (float) mouseX;
        float my = (float) mouseY;

        // Match the title, options, dashboard and HUD editor backdrop.
        FluxVectorBackdrop.draw(blurTex, fbW, fbH, gAlpha);

        // Keep the complete header + action stack centered and inside the viewport.
        float uiScale = Math.min(1.15f, Math.min(fbW / 900f, fbH / 560f));
        uiScale = Math.max(0.55f, uiScale);
        float centerX = fbW / 2f;

        // 2. Responsive, vertically grouped emblem and heading.
        float guiScale = (float) mc.getWindow().getScaleFactor();
        float logoSize = 48f * uiScale;
        float titleGap = 8f * uiScale;
        float buttonHeaderGap = 18f * uiScale;
        float btnW = Math.max(1f, Math.min(200f * guiScale,
                Math.min(fbW - 40f * uiScale, 420f * uiScale)));
        float btnH = Math.max(16f, Math.min(20f * guiScale, 30f * uiScale));
        float gap = 7f * uiScale;
        float groupH = btnH * 4f + gap * 3f;
        float[] titleSz = textSize("GAME MENU", 8);
        float titleH = Math.max(24f, titleSz[1]);
        float contentH = logoSize + titleGap + titleH + buttonHeaderGap + groupH;
        float contentTop = Math.max(12f * uiScale, (fbH - contentH) / 2f);

        // Crescent Emblem
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = contentTop;
            dl.addImage((long) logoTex, lx, ly, lx + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        float titleY = contentTop + logoSize + titleGap;
        text("GAME MENU", centerX - titleSz[0] / 2f, titleY, 8, WHITE);

        // 3. Compact native-style actions, sized to both GUI scale and viewport.
        float btnX = centerX - btnW / 2f;
        float startY = titleY + titleH + buttonHeaderGap;

        // Button 1: BACK TO GAME
        boolean hovBack = mx >= btnX && mx <= btnX + btnW && my >= startY && my <= startY + btnH;
        hoverBack = smooth(hoverBack, hovBack ? 1f : 0f, dt, 18f);
        drawPauseButton(btnX, startY, btnW, btnH, "BACK TO GAME", hoverBack, true);
        if (FluxVectorInput.clicked && hovBack) {
            FluxVectorInput.playClick();
            mc.setScreen(null);
        }

        // Button 2: FLUX SETTINGS
        float sp2Y = startY + btnH + gap;
        boolean hovFlux = mx >= btnX && mx <= btnX + btnW && my >= sp2Y && my <= sp2Y + btnH;
        hoverFlux = smooth(hoverFlux, hovFlux ? 1f : 0f, dt, 18f);
        drawPauseButton(btnX, sp2Y, btnW, btnH, "FLUX SETTINGS", hoverFlux, false);
        if (FluxVectorInput.clicked && hovFlux) {
            FluxVectorInput.playOpen();
            FluxVectorOverlay.open();
        }

        // Button 3: OPTIONS
        float sp3Y = sp2Y + btnH + gap;
        boolean hovOpt = mx >= btnX && mx <= btnX + btnW && my >= sp3Y && my <= sp3Y + btnH;
        hoverOpt = smooth(hoverOpt, hovOpt ? 1f : 0f, dt, 18f);
        drawPauseButton(btnX, sp3Y, btnW, btnH, "OPTIONS", hoverOpt, false);
        if (FluxVectorInput.clicked && hovOpt) {
            FluxVectorInput.playClick();
            pendingAction = () -> {
                mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
            };
        }

        // Button 4: QUIT / DISCONNECT
        float sp4Y = sp3Y + btnH + gap;
        boolean singleplayer = mc.isInSingleplayer();
        String quitLabel = singleplayer ? "SAVE AND QUIT" : "DISCONNECT";
        boolean hovQuit = mx >= btnX && mx <= btnX + btnW && my >= sp4Y && my <= sp4Y + btnH;
        hoverQuit = smooth(hoverQuit, hovQuit ? 1f : 0f, dt, 18f);
        drawPauseButton(btnX, sp4Y, btnW, btnH, quitLabel, hoverQuit, false);
        if (FluxVectorInput.clicked && hovQuit) {
            FluxVectorInput.playClick();
            pendingAction = () -> {
                mc.disconnect(net.minecraft.client.world.ClientWorld.QUITTING_MULTIPLAYER_TEXT);
                TitleScreen titleScreen = new TitleScreen();
                if (singleplayer) {
                    mc.setScreen(titleScreen);
                } else {
                    mc.setScreen(new MultiplayerScreen(titleScreen));
                }
            };
        }
    }

    private static void drawPauseButton(float x, float y, float w, float h, String label, float hovAnim, boolean primary) {
        FluxVectorMainMenu.drawMenuButton(x, y, w, h, label, hovAnim);
    }
}
