package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxHudEditorScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Pause Menu (GameMenuScreen) for Flux Client.
 * Displays hardware Gaussian backdrop blur and premium monochrome styling over the live game world.
 * Features top-left player & world info chip, top-right utility dock, and balanced action button stack.
 */
public final class FluxVectorPauseMenu {
    private FluxVectorPauseMenu() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");

    private static float animOpen = 0f;
    private static float time = 0f;
    private static boolean justOpened = false;

    // Center button hover animation states (140-180ms ease-out cubic)
    private static float hoverBack = 0f;
    private static float hoverFlux = 0f;
    private static float hoverOpt = 0f;
    private static float hoverHud = 0f;
    private static float hoverQuit = 0f;

    // Center button pressed animation states (70-90ms tactile feedback)
    private static float pressBack = 0f;
    private static float pressFlux = 0f;
    private static float pressOpt = 0f;
    private static float pressHud = 0f;
    private static float pressQuit = 0f;

    // Top-left user chip states
    private static float hoverUser = 0f;
    private static float pressUser = 0f;

    // Top-right utility dock states
    private static float hoverDockHud = 0f;
    private static float hoverDockFlux = 0f;
    private static float hoverDockOpt = 0f;
    private static float pressDockHud = 0f;
    private static float pressDockFlux = 0f;
    private static float pressDockOpt = 0f;

    // Thread-safe deferred screen navigation action
    public static Runnable pendingAction = null;

    public static void onOpen() {
        animOpen = 0f;
        justOpened = true;
        hoverBack = 0f;
        hoverFlux = 0f;
        hoverOpt = 0f;
        hoverHud = 0f;
        hoverQuit = 0f;
        pressBack = 0f;
        pressFlux = 0f;
        pressOpt = 0f;
        pressHud = 0f;
        pressQuit = 0f;
        hoverUser = 0f;
        pressUser = 0f;
        hoverDockHud = 0f;
        hoverDockFlux = 0f;
        hoverDockOpt = 0f;
        pressDockHud = 0f;
        pressDockFlux = 0f;
        pressDockOpt = 0f;
        pendingAction = null;
    }

    public static void render(float dt, int fbW, int fbH, double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        time += dt;
        if (justOpened) {
            justOpened = false;
        } else {
            animOpen = FluxMenuMotion.stepValue(animOpen, 1f, dt, 14f);
        }

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        animPivotX = -1f;
        animPivotY = -1f;
        gAlpha = 1f;

        float mx = (float) mouseX;
        float my = (float) mouseY;

        // 1. Hardware Blurred In-Game World + Neutral Charcoal Dimming
        if (dl != null && blurTex != 0) {
            dl.addImage((long) blurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(WHITE));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.45f});
        } else {
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.85f});
        }

        // Responsive scaling following Minecraft's GUI scale & fullscreen height
        float guiScale = (float) mc.getWindow().getScaleFactor();
        float uiScale = computeUiScale(fbW, fbH, guiScale);
        float easedOpen = easeOutCubic(clamp01(animOpen));
        animPivotX = fbW * 0.5f;
        animPivotY = fbH * 0.5f;
        animScale = 0.96f + 0.04f * easedOpen;
        animDY = (1f - easedOpen) * 14f * uiScale;
        gAlpha = clamp01(0.25f + 0.75f * easedOpen);

        float centerX = fbW / 2f;
        float centerY = fbH / 2f;

        float savedFontScale = hudFontScale;
        hudFontScale = uiScale;
        try {
            boolean whOpen = FluxVectorWorldHost.isOpen();
            float effMx = whOpen ? -9999f : mx;
            float effMy = whOpen ? -9999f : my;

            // 2. Top-Left Player & World Info Chip (Avatar + Username + Status)
            renderUserChip(mc, effMx, effMy, dt, uiScale);
            if (mc.isInSingleplayer()) {
                FluxVectorWorldHost.renderTriggerPill(24f * uiScale, 70f * uiScale, 32f * uiScale, effMx, effMy, dt, uiScale, true);
            }

            // 3. Top-Right Quick Utility Dock (Edit HUD, Flux Settings, Options)
            renderTopRightDock(mc, effMx, effMy, dt, fbW, uiScale);

            // 4. Centered Flux Crescent Emblem & Header
            renderBranding(centerX, centerY, uiScale);

            // 5. Center Action Buttons (Back to Game, Flux Settings, Options & Edit HUD, Quit)
            renderCenterButtons(mc, effMx, effMy, dt, centerX, centerY, fbW, fbH, uiScale);

            // 6. Built-in World Host Modal
            FluxVectorWorldHost.renderModal(dt, fbW, fbH, mx, my, uiScale);
        } finally {
            hudFontScale = savedFontScale;
            animPivotX = -1f;
            animPivotY = -1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = 1f;
        }
    }

    private static void renderUserChip(MinecraftClient mc, float mx, float my, float dt, float uiScale) {
        float chipX = 24f * uiScale;
        float chipY = 20f * uiScale;
        float chipH = 42f * uiScale;

        // In-game server/world info and ping
        int ping = 0;
        try {
            if (mc.getNetworkHandler() != null && mc.player != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                if (entry != null) ping = Math.max(0, entry.getLatency());
            }
        } catch (Throwable ignored) {}

        String subtitle;
        if (mc.isInSingleplayer()) {
            subtitle = "Singleplayer";
        } else {
            ServerInfo sInfo = mc.getCurrentServerEntry();
            String sName = FluxVectorHud.resolveServerLabel(sInfo);
            subtitle = ping > 0 ? sName + " (" + ping + "ms)" : sName;
        }

        String username = mc.getSession() != null && mc.getSession().getUsername() != null
                ? mc.getSession().getUsername() : "Moon User";

        float[] uSz = textSize(username, 4);
        float[] sSz = textSize(subtitle, 4);
        float textMaxW = Math.max(uSz[0], sSz[0] + 10f * uiScale);
        float chipW = Math.max(160f * uiScale, 48f * uiScale + textMaxW + 20f * uiScale);

        boolean hov = mx >= chipX && mx <= chipX + chipW && my >= chipY && my <= chipY + chipH;
        boolean isDown = FluxVectorInput.down;
        hoverUser = smooth(hoverUser, hov ? 1f : 0f, dt, 18f);
        pressUser = smooth(pressUser, (hov && isDown) ? 1f : 0f, dt, 32f);

        drawGlassSurface(chipX, chipY, chipW, chipH, RADIUS_BUTTON + 2f, hoverUser, pressUser);

        // Player Head Avatar
        float avSize = 28f * uiScale;
        float avX = chipX + 7f * uiScale;
        float avY = chipY + (chipH - avSize) / 2f;
        FluxVectorMainMenu.drawPlayerAvatar(mc, avX, avY, avSize);

        // Username
        float textX = avX + avSize + 8f * uiScale;
        text(username, textX, avY + 1f * uiScale, 4, COLOR_TEXT_PRIMARY);

        // Live Status dot + Subtitle
        float dotX = textX + 3f * uiScale;
        float dotY = avY + 19f * uiScale;
        // Emerald green online / singleplayer indicator dot (#10B981)
        circleFilled(dotX, dotY, 2.5f * uiScale, new float[]{0.063f, 0.725f, 0.506f, 0.95f});
        text(subtitle, dotX + 7f * uiScale, avY + 14f * uiScale, 4, COLOR_TEXT_MUTED);

        if (FluxVectorInput.clicked && hov) {
            FluxVectorInput.playClick();
        }
    }

    private static void renderTopRightDock(MinecraftClient mc, float mx, float my, float dt, int fbW, float uiScale) {
        float btnSize = 34f * uiScale;
        float gap = 8f * uiScale;
        float startX = fbW - 24f * uiScale - (btnSize * 3 + gap * 2);
        float btnY = 20f * uiScale;
        boolean isDown = FluxVectorInput.down;

        // Button 1: Edit HUD (Layout icon)
        float b1X = startX;
        boolean hovHud = mx >= b1X && mx <= b1X + btnSize && my >= btnY && my <= btnY + btnSize;
        hoverDockHud = smooth(hoverDockHud, hovHud ? 1f : 0f, dt, 18f);
        pressDockHud = smooth(pressDockHud, (hovHud && isDown) ? 1f : 0f, dt, 32f);
        drawGlassIconButton(b1X, btnY, btnSize, hoverDockHud, pressDockHud);
        FluxVectorMainMenu.drawLayoutIcon(b1X + btnSize / 2f, btnY + btnSize / 2f, 15f * uiScale,
                lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, easeOutCubic(hoverDockHud)));
        if (FluxVectorInput.clicked && hovHud) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new FluxHudEditorScreen(mc.currentScreen));
        }

        // Button 2: Flux Settings / Mods (Sliders icon)
        float b2X = b1X + btnSize + gap;
        boolean hovFlux = mx >= b2X && mx <= b2X + btnSize && my >= btnY && my <= btnY + btnSize;
        hoverDockFlux = smooth(hoverDockFlux, hovFlux ? 1f : 0f, dt, 18f);
        pressDockFlux = smooth(pressDockFlux, (hovFlux && isDown) ? 1f : 0f, dt, 32f);
        drawGlassIconButton(b2X, btnY, btnSize, hoverDockFlux, pressDockFlux);
        FluxVectorMainMenu.drawSlidersIcon(b2X + btnSize / 2f, btnY + btnSize / 2f, 15f * uiScale,
                lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, easeOutCubic(hoverDockFlux)));
        if (FluxVectorInput.clicked && hovFlux) {
            FluxVectorInput.playOpen();
            pendingAction = FluxVectorOverlay::open;
        }

        // Button 3: Minecraft Options (Gear icon)
        float b3X = b2X + btnSize + gap;
        boolean hovOpt = mx >= b3X && mx <= b3X + btnSize && my >= btnY && my <= btnY + btnSize;
        hoverDockOpt = smooth(hoverDockOpt, hovOpt ? 1f : 0f, dt, 18f);
        pressDockOpt = smooth(pressDockOpt, (hovOpt && isDown) ? 1f : 0f, dt, 32f);
        drawGlassIconButton(b3X, btnY, btnSize, hoverDockOpt, pressDockOpt);
        FluxVectorMainMenu.drawGearIcon(b3X + btnSize / 2f, btnY + btnSize / 2f, 15f * uiScale,
                lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, easeOutCubic(hoverDockOpt)));
        if (FluxVectorInput.clicked && hovOpt) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
        }
    }

    private static void renderBranding(float centerX, float centerY, float uiScale) {
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        float logoSize = 56f * uiScale;
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = centerY - 145f * uiScale;
            dl.addImage((long) logoTex, lx, ly, lx + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        float[] titleSz = textSize("GAME MENU", 8);
        text("GAME MENU", centerX - titleSz[0] / 2f, centerY - 82f * uiScale, 8, COLOR_TEXT_PRIMARY);
    }

    private static void renderCenterButtons(MinecraftClient mc, float mx, float my, float dt,
                                            float centerX, float centerY, int fbW, int fbH, float uiScale) {
        float btnW = Math.min(fbW - 48f, 264f * uiScale);
        float btnH = 40f * uiScale;
        float btnX = centerX - btnW / 2f;
        float startY = centerY - 22f * uiScale;
        float gap = 8f * uiScale;
        boolean isDown = FluxVectorInput.down;

        // Button 1: BACK TO GAME
        boolean hovBack = mx >= btnX && mx <= btnX + btnW && my >= startY && my <= startY + btnH;
        hoverBack = smooth(hoverBack, hovBack ? 1f : 0f, dt, 18f);
        pressBack = smooth(pressBack, (hovBack && isDown) ? 1f : 0f, dt, 32f);
        FluxVectorMainMenu.drawMenuButton(btnX, startY, btnW, btnH, "Back to Game", hoverBack, pressBack, 0, uiScale);
        if (FluxVectorInput.clicked && hovBack) {
            FluxVectorInput.playClick();
            mc.setScreen(null);
        }

        // Button 2: MOON SETTINGS
        float sp2Y = startY + btnH + gap;
        boolean hovFlux = mx >= btnX && mx <= btnX + btnW && my >= sp2Y && my <= sp2Y + btnH;
        hoverFlux = smooth(hoverFlux, hovFlux ? 1f : 0f, dt, 18f);
        pressFlux = smooth(pressFlux, (hovFlux && isDown) ? 1f : 0f, dt, 32f);
        FluxVectorMainMenu.drawMenuButton(btnX, sp2Y, btnW, btnH, "Moon Settings", hoverFlux, pressFlux, 3, uiScale);
        if (FluxVectorInput.clicked && hovFlux) {
            FluxVectorInput.playOpen();
            pendingAction = FluxVectorOverlay::open;
        }

        // Side-by-side Row: Options... and Edit HUD
        float dockY = sp2Y + btnH + gap;
        float dockGap = 8f * uiScale;
        float dockBtnW = (btnW - dockGap) / 2f;
        float dockX1 = btnX;
        float dockX2 = btnX + dockBtnW + dockGap;

        // Button 3a: OPTIONS...
        boolean hovOpt = mx >= dockX1 && mx <= dockX1 + dockBtnW && my >= dockY && my <= dockY + btnH;
        hoverOpt = smooth(hoverOpt, hovOpt ? 1f : 0f, dt, 18f);
        pressOpt = smooth(pressOpt, (hovOpt && isDown) ? 1f : 0f, dt, 32f);
        FluxVectorMainMenu.drawMenuButton(dockX1, dockY, dockBtnW, btnH, "Options...", hoverOpt, pressOpt, 4, uiScale);
        if (FluxVectorInput.clicked && hovOpt) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
        }

        // Button 3b: EDIT HUD
        boolean hovHud = mx >= dockX2 && mx <= dockX2 + dockBtnW && my >= dockY && my <= dockY + btnH;
        hoverHud = smooth(hoverHud, hovHud ? 1f : 0f, dt, 18f);
        pressHud = smooth(pressHud, (hovHud && isDown) ? 1f : 0f, dt, 32f);
        FluxVectorMainMenu.drawMenuButton(dockX2, dockY, dockBtnW, btnH, "Edit HUD", hoverHud, pressHud, 6, uiScale);
        if (FluxVectorInput.clicked && hovHud) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new FluxHudEditorScreen(mc.currentScreen));
        }

        // Button 4: DISCONNECT / SAVE & QUIT
        float sp4Y = dockY + btnH + gap;
        boolean singleplayer = mc.isInSingleplayer();
        String quitLabel = singleplayer ? "Save & Quit to Title" : "Disconnect";
        boolean hovQuit = mx >= btnX && mx <= btnX + btnW && my >= sp4Y && my <= sp4Y + btnH;
        hoverQuit = smooth(hoverQuit, hovQuit ? 1f : 0f, dt, 18f);
        pressQuit = smooth(pressQuit, (hovQuit && isDown) ? 1f : 0f, dt, 32f);
        FluxVectorMainMenu.drawMenuButton(btnX, sp4Y, btnW, btnH, quitLabel, hoverQuit, pressQuit, 5, uiScale,
                new float[]{0.88f, 0.44f, 0.44f, 1.0f}, new float[]{0.98f, 0.30f, 0.30f, 1.0f});
        if (FluxVectorInput.clicked && hovQuit) {
            FluxVectorInput.playClick();
            pendingAction = () -> {
                mc.disconnect(ClientWorld.QUITTING_MULTIPLAYER_TEXT);
                TitleScreen titleScreen = new TitleScreen();
                if (singleplayer) {
                    mc.setScreen(titleScreen);
                } else {
                    mc.setScreen(new MultiplayerScreen(titleScreen));
                }
            };
        }
    }

    private static void renderFooterMetadata(int fbW, int fbH, float uiScale) {
        // Bottom-Left: Tag Icon + "Minecraft 1.21.11 | Fabric"
        float blX = 24f * uiScale;
        float blY = fbH - 24f * uiScale;
        FluxVectorMainMenu.drawTagIcon(blX + 6f * uiScale, blY + 5f * uiScale, 10f * uiScale, COLOR_TEXT_SECONDARY);
        text("Minecraft 1.21.11  |  Fabric", blX + 16f * uiScale, blY, 4, COLOR_TEXT_SECONDARY);

        // Bottom-Right: Crescent Icon + "Moon Client v3.2.0"
        String brText = "Moon Client  v3.2.0";
        float[] brSz = textSize(brText, 4);
        float brX = fbW - 24f * uiScale - brSz[0] - 18f * uiScale;
        float brY = fbH - 24f * uiScale;
        FluxVectorMainMenu.drawCrescentIcon(brX + 6f * uiScale, brY + 5f * uiScale, 10f * uiScale, COLOR_TEXT_SECONDARY);
        text(brText, brX + 16f * uiScale, brY, 4, COLOR_TEXT_SECONDARY);
    }
}
