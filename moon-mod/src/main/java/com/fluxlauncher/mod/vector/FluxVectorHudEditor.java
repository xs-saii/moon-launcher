package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxHudEditorScreen;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Vector HUD Layout Editor for Flux Client.
 * Renders all HUD module previews, the floating top toolbar, and hardware
 * Gaussian backdrop blur through the shared ImGui smoked obsidian glass pipeline,
 * eliminating jagged integer corners and matching Main/Pause menu aesthetics.
 */
public final class FluxVectorHudEditor {
    private FluxVectorHudEditor() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");

    private static float animOpen = 0f;
    private static int draggingModule = -1;
    private static boolean resizingMusicNotch = false;
    private static float resizeStartMouseX = 0f;
    private static float resizeStartScale = 1.0f;
    private static float dragOffsetX = 0f;
    private static float dragOffsetY = 0f;

    private static float hoverReset = 0f, pressReset = 0f;
    private static float hoverSave = 0f, pressSave = 0f;
    private static final float[] hoverMods = new float[13];

    public static Runnable pendingAction = null;

    public static void onOpen() {
        animOpen = 0f;
        draggingModule = -1;
        resizingMusicNotch = false;
        hoverReset = pressReset = hoverSave = pressSave = 0f;
        for (int i = 0; i < hoverMods.length; i++) hoverMods[i] = 0f;
        pendingAction = null;
    }

    public static void render(FluxHudEditorScreen screen, float dt, int fbW, int fbH,
                              double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || screen == null) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        animOpen = smooth(animOpen, 1f, dt, 14f);

        float guiScale = mc.getWindow() != null ? (float) mc.getWindow().getScaleFactor() : 1f;
        if (guiScale < 1f) guiScale = 1f;
        float guiW = fbW / guiScale;
        float guiH = fbH / guiScale;

        ox = 0f;
        oy = 0f;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(animOpen);

        float mx = (float) mouseX;
        float my = (float) mouseY;
        float savedFontScale = hudFontScale;
        hudFontScale = Math.min(2f, Math.max(1f, guiScale / 2f));

        try {
            // 1. Hardware Blurred In-Game World + Charcoal Dimming
            if (dl != null && blurTex != 0) {
                dl.addImage((long) blurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(WHITE));
                fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.45f * gAlpha});
            } else {
                fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.72f * gAlpha});
            }

            FluxConfig cfg = FluxConfigManager.get();

            // 2. Floating Top Control Bar (Smoked Obsidian Glass)
            float barW = Math.min(guiW - 16f, 360f) * guiScale;
            float barH = 30f * guiScale;
            float barX = (fbW - barW) / 2f;
            float barY = 8f * guiScale;
            drawGlassSurface(barX, barY, barW, barH, 10f * guiScale, 0f, 0f);

            // Real Moon Logo + Title
            int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
            float logoSize = 16f * guiScale;
            float titleX = barX + 12f * guiScale;
            if (logoTex != 0 && dl != null) {
                float ly = barY + (barH - logoSize) / 2f;
                dl.addImage((long) logoTex, titleX, ly, titleX + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
                titleX += logoSize + 8f * guiScale;
            }
            float[] titleSz = textSize("MOON HUD EDITOR", 5);
            text("MOON HUD EDITOR", titleX, barY + (barH - titleSz[1]) / 2f, 5, COLOR_TEXT_PRIMARY);

            // Toolbar Action Buttons
            float btnH = 22f * guiScale;
            float btnY = barY + (barH - btnH) / 2f;
            float btnSaveW = 78f * guiScale;
            float btnResetW = 92f * guiScale;
            float btnSaveX = barX + barW - btnSaveW - 5f * guiScale;
            float btnResetX = btnSaveX - btnResetW - 5f * guiScale;

            boolean hovReset = hit(mx, my, btnResetX, btnY, btnResetW, btnH);
            hoverReset = smooth(hoverReset, hovReset ? 1f : 0f, dt, 18f);
            pressReset = smooth(pressReset, (hovReset && FluxVectorInput.down) ? 1f : 0f, dt, 32f);
            drawGlassButton(btnResetX, btnY, btnResetW, btnH, "Reset Defaults", hoverReset, pressReset, true, guiScale * 0.85f);

            boolean hovSave = hit(mx, my, btnSaveX, btnY, btnSaveW, btnH);
            hoverSave = smooth(hoverSave, hovSave ? 1f : 0f, dt, 18f);
            pressSave = smooth(pressSave, (hovSave && FluxVectorInput.down) ? 1f : 0f, dt, 32f);
            drawGlassButton(btnSaveX, btnY, btnSaveW, btnH, "Save & Exit", hoverSave, pressSave, true, guiScale * 0.85f);

            if (FluxVectorInput.clicked) {
                if (hovReset) {
                    FluxVectorInput.playClick();
                    resetDefaults(cfg, (int) guiW, (int) guiH);
                } else if (hovSave) {
                    FluxVectorInput.playClick();
                    FluxConfigManager.save();
                    pendingAction = screen::close;
                }
            }

            // 3. Handle Dragging Release
            if (!FluxVectorInput.down && draggingModule != -1) {
                draggingModule = -1;
                FluxConfigManager.save();
            }

            // 4. Module Geometry & Rendering (dynamic sizing matching FluxVectorHud.drawHudPill)
            float[] fpsSz = textSize("144 FPS | 6.9ms", 5);
            float fpsW = fpsSz[0] / guiScale + 12f, fpsH = fpsSz[1] / guiScale + 8f;
            float[] cpsSz = textSize("12 | 14 CPS", 5);
            float cpsW = cpsSz[0] / guiScale + 12f, cpsH = cpsSz[1] / guiScale + 8f;
            float[] pingSz = textSize("18ms | World", 5);
            float pingW = pingSz[0] / guiScale + 12f, pingH = pingSz[1] / guiScale + 8f;
            float[] coordsSz = textSize("X: 124  Y: 64  Z: -82", 5);
            float coordsW = coordsSz[0] / guiScale + 12f, coordsH = coordsSz[1] / guiScale + 8f;
            float[] clockSz = textSize("12:00 PM (Day 1)", 5);
            float clockW = clockSz[0] / guiScale + 12f, clockH = clockSz[1] / guiScale + 8f;

            int armorSlots = cfg.armor.showOffhand ? 5 : 4;
            float armorW = cfg.armor.horizontal ? (armorSlots * 26f) : 64f;
            float armorH = cfg.armor.horizontal ? 32f : (armorSlots * 22f + 8f);
            float keyW = 76f, keyH = 84f;
            float potW = 104f, potH = 60f;
            float perfW = Math.max(115f, cfg.perfGraph.width), perfH = Math.max(48f, cfg.perfGraph.height);
            float blkW = 120f, blkH = 30f;
            float statsW = 134f, statsH = 22f;
            float sbW = 122f, sbH = 82f;
            float musicScale = FluxVectorMusicNotch.getNotchScale(cfg);
            float musicW = FluxVectorMusicNotch.getLogicalWidth(false, musicScale);
            float musicH = FluxVectorMusicNotch.getLogicalHeight(musicScale);

            int clockX = cfg.clock.x <= 0 ? (int) guiW - 120 : cfg.clock.x;
            int potX = cfg.potionEffects.x <= 0 ? (int) guiW - 110 : cfg.potionEffects.x;
            int potY = cfg.potionEffects.y <= 0 ? 34 : cfg.potionEffects.y;
            int perfX = cfg.perfGraph.x <= 0 ? (int) guiW - (int) perfW - 8 : cfg.perfGraph.x;
            int perfY = cfg.perfGraph.y <= 0 ? (int) guiH - (int) perfH - 40 : cfg.perfGraph.y;
            int statsX = cfg.sessionStats.x <= 0 ? (int) guiW - 142 : cfg.sessionStats.x;
            int statsY = cfg.sessionStats.y <= 0 ? (int) guiH - 100 : cfg.sessionStats.y;
            int sbX = cfg.scoreboardTab.x < 0 ? (int) guiW - (int) sbW - 10 : cfg.scoreboardTab.x;
            int sbY = cfg.scoreboardTab.y < 0 ? (int) (guiH - sbH) / 2 : cfg.scoreboardTab.y;
            int musicX = cfg.music.notchX < 0f ? (int) ((guiW - musicW) / 2f) : (int) cfg.music.notchX;
            int musicY = cfg.music.notchY < 0f ? 46 : (int) cfg.music.notchY;
            if (cfg.music.notchX < 0f && musicY < 44) {
                musicY = 46;
            }

            // Mouse click to start dragging a module (if not clicking toolbar)
            float mouseGuiX = mx / guiScale;
            float mouseGuiY = my / guiScale;
            boolean clickedToolbar = hit(mx, my, barX, barY, barW, barH);
            if (FluxVectorInput.clicked && !clickedToolbar && draggingModule == -1) {
                if (cfg.fps.enabled && hit(mouseGuiX, mouseGuiY, cfg.fps.x, cfg.fps.y, fpsW, fpsH)) {
                    startDrag(0, mouseGuiX, mouseGuiY, cfg.fps.x, cfg.fps.y);
                } else if (cfg.cps.enabled && hit(mouseGuiX, mouseGuiY, cfg.cps.x, cfg.cps.y, cpsW, cpsH)) {
                    startDrag(1, mouseGuiX, mouseGuiY, cfg.cps.x, cfg.cps.y);
                } else if (cfg.ping.enabled && hit(mouseGuiX, mouseGuiY, cfg.ping.x, cfg.ping.y, pingW, pingH)) {
                    startDrag(2, mouseGuiX, mouseGuiY, cfg.ping.x, cfg.ping.y);
                } else if (cfg.armor.enabled && hit(mouseGuiX, mouseGuiY, cfg.armor.x, cfg.armor.y, armorW, armorH)) {
                    startDrag(3, mouseGuiX, mouseGuiY, cfg.armor.x, cfg.armor.y);
                } else if (cfg.keystrokes.enabled && hit(mouseGuiX, mouseGuiY, cfg.keystrokes.x, cfg.keystrokes.y, keyW, keyH)) {
                    startDrag(4, mouseGuiX, mouseGuiY, cfg.keystrokes.x, cfg.keystrokes.y);
                } else if (cfg.coords.enabled && hit(mouseGuiX, mouseGuiY, cfg.coords.x, cfg.coords.y, coordsW, coordsH)) {
                    startDrag(5, mouseGuiX, mouseGuiY, cfg.coords.x, cfg.coords.y);
                } else if (cfg.clock.enabled && hit(mouseGuiX, mouseGuiY, clockX, cfg.clock.y, clockW, clockH)) {
                    cfg.clock.x = clockX;
                    startDrag(6, mouseGuiX, mouseGuiY, cfg.clock.x, cfg.clock.y);
                } else if (cfg.perfGraph.enabled && hit(mouseGuiX, mouseGuiY, perfX, perfY, perfW, perfH)) {
                    cfg.perfGraph.x = perfX; cfg.perfGraph.y = perfY;
                    startDrag(7, mouseGuiX, mouseGuiY, cfg.perfGraph.x, cfg.perfGraph.y);
                } else if (cfg.potionEffects.enabled && hit(mouseGuiX, mouseGuiY, potX, potY, potW, potH)) {
                    cfg.potionEffects.x = potX; cfg.potionEffects.y = potY;
                    startDrag(8, mouseGuiX, mouseGuiY, cfg.potionEffects.x, cfg.potionEffects.y);
                } else if (cfg.blockInspector.enabled && hit(mouseGuiX, mouseGuiY, cfg.blockInspector.x, cfg.blockInspector.y, blkW, blkH)) {
                    startDrag(9, mouseGuiX, mouseGuiY, cfg.blockInspector.x, cfg.blockInspector.y);
                } else if (cfg.sessionStats.enabled && cfg.sessionStats.showInHud && hit(mouseGuiX, mouseGuiY, statsX, statsY, statsW, statsH)) {
                    cfg.sessionStats.x = statsX; cfg.sessionStats.y = statsY;
                    startDrag(10, mouseGuiX, mouseGuiY, cfg.sessionStats.x, cfg.sessionStats.y);
                } else if (cfg.scoreboardTab.restyleScoreboard && hit(mouseGuiX, mouseGuiY, sbX, sbY, sbW, sbH)) {
                    cfg.scoreboardTab.x = sbX; cfg.scoreboardTab.y = sbY;
                    startDrag(11, mouseGuiX, mouseGuiY, cfg.scoreboardTab.x, cfg.scoreboardTab.y);
                } else if (cfg.music.enabled && cfg.music.showNotch && hit(mouseGuiX, mouseGuiY, musicX + musicW - 14f, musicY + musicH - 14f, 18f, 18f)) {
                    resizingMusicNotch = true;
                    resizeStartMouseX = mouseGuiX;
                    resizeStartScale = musicScale;
                    FluxVectorInput.playClick();
                } else if (cfg.music.enabled && cfg.music.showNotch && hit(mouseGuiX, mouseGuiY, musicX, musicY, musicW, musicH)) {
                    startDrag(12, mouseGuiX, mouseGuiY, musicX, musicY);
                }
            }

            if (resizingMusicNotch) {
                if (FluxVectorInput.down) {
                    float delta = (mouseGuiX - resizeStartMouseX) / 180f;
                    cfg.music.notchScale = Math.max(0.70f, Math.min(1.60f, Math.round((resizeStartScale + delta) * 20f) / 20f));
                    musicScale = FluxVectorMusicNotch.getNotchScale(cfg);
                    musicW = FluxVectorMusicNotch.getLogicalWidth(false, musicScale);
                    musicH = FluxVectorMusicNotch.getLogicalHeight(musicScale);
                    musicX = cfg.music.notchX < 0f ? (int) ((guiW - musicW) / 2f) : (int) cfg.music.notchX;
                } else {
                    resizingMusicNotch = false;
                }
            }

            // Update active dragged module position (2px snap + center snap guides + bounds clamp)
            if (draggingModule != -1 && FluxVectorInput.down) {
                int targetX = Math.round((mouseGuiX - dragOffsetX) / 2.0f) * 2;
                int targetY = Math.round((mouseGuiY - dragOffsetY) / 2.0f) * 2;
                float dragW = switch (draggingModule) {
                    case 0 -> fpsW; case 1 -> cpsW; case 2 -> pingW; case 3 -> armorW; case 4 -> keyW;
                    case 5 -> coordsW; case 6 -> clockW; case 7 -> perfW; case 8 -> potW; case 9 -> blkW;
                    case 10 -> statsW; case 11 -> sbW; default -> musicW;
                };
                float dragH = switch (draggingModule) {
                    case 0 -> fpsH; case 1 -> cpsH; case 2 -> pingH; case 3 -> armorH; case 4 -> keyH;
                    case 5 -> coordsH; case 6 -> clockH; case 7 -> perfH; case 8 -> potH; case 9 -> blkH;
                    case 10 -> statsH; case 11 -> sbH; default -> musicH;
                };
                if (Math.abs((targetX + dragW / 2f) - guiW / 2f) <= 4f) {
                    targetX = Math.round(guiW / 2f - dragW / 2f);
                    line(fbW / 2f, 0, fbW / 2f, fbH, 1f, withAlpha(WHITE, 0.35f));
                }
                if (Math.abs((targetY + dragH / 2f) - guiH / 2f) <= 4f) {
                    targetY = Math.round(guiH / 2f - dragH / 2f);
                    line(0, fbH / 2f, fbW, fbH / 2f, 1f, withAlpha(WHITE, 0.35f));
                }
                int igW = (int) guiW, igH = (int) guiH;
                switch (draggingModule) {
                    case 0 -> { cfg.fps.x = FluxRenderUtils.clampX(targetX, (int) fpsW, igW); cfg.fps.y = FluxRenderUtils.clampY(targetY, (int) fpsH, igH); }
                    case 1 -> { cfg.cps.x = FluxRenderUtils.clampX(targetX, (int) cpsW, igW); cfg.cps.y = FluxRenderUtils.clampY(targetY, (int) cpsH, igH); }
                    case 2 -> { cfg.ping.x = FluxRenderUtils.clampX(targetX, (int) pingW, igW); cfg.ping.y = FluxRenderUtils.clampY(targetY, (int) pingH, igH); }
                    case 3 -> { cfg.armor.x = FluxRenderUtils.clampX(targetX, (int) armorW, igW); cfg.armor.y = FluxRenderUtils.clampY(targetY, (int) armorH, igH); }
                    case 4 -> { cfg.keystrokes.x = FluxRenderUtils.clampX(targetX, (int) keyW, igW); cfg.keystrokes.y = FluxRenderUtils.clampY(targetY, (int) keyH, igH); }
                    case 5 -> { cfg.coords.x = FluxRenderUtils.clampX(targetX, (int) coordsW, igW); cfg.coords.y = FluxRenderUtils.clampY(targetY, (int) coordsH, igH); }
                    case 6 -> { cfg.clock.x = FluxRenderUtils.clampX(targetX, (int) clockW, igW); cfg.clock.y = FluxRenderUtils.clampY(targetY, (int) clockH, igH); }
                    case 7 -> { cfg.perfGraph.x = FluxRenderUtils.clampX(targetX, (int) perfW, igW); cfg.perfGraph.y = FluxRenderUtils.clampY(targetY, (int) perfH, igH); }
                    case 8 -> { cfg.potionEffects.x = FluxRenderUtils.clampX(targetX, (int) potW, igW); cfg.potionEffects.y = FluxRenderUtils.clampY(targetY, (int) potH, igH); }
                    case 9 -> { cfg.blockInspector.x = FluxRenderUtils.clampX(targetX, (int) blkW, igW); cfg.blockInspector.y = FluxRenderUtils.clampY(targetY, (int) blkH, igH); }
                    case 10 -> { cfg.sessionStats.x = FluxRenderUtils.clampX(targetX, (int) statsW, igW); cfg.sessionStats.y = FluxRenderUtils.clampY(targetY, (int) statsH, igH); }
                    case 11 -> { cfg.scoreboardTab.x = FluxRenderUtils.clampX(targetX, (int) sbW, igW); cfg.scoreboardTab.y = FluxRenderUtils.clampY(targetY, (int) sbH, igH); }
                    case 12 -> {
                        cfg.music.notchX = Math.abs((targetX + musicW / 2f) - guiW / 2f) <= 4f
                                ? -1f
                                : FluxRenderUtils.clampX(targetX, (int) musicW, igW);
                        cfg.music.notchY = FluxRenderUtils.clampY(targetY, (int) musicH, igH);
                    }
                }
                musicX = cfg.music.notchX < 0f ? (int) ((guiW - musicW) / 2f) : (int) cfg.music.notchX;
                musicY = cfg.music.notchY < 0f ? 10 : (int) cfg.music.notchY;
                clockX = cfg.clock.x <= 0 ? (int) guiW - 120 : cfg.clock.x;
                potX = cfg.potionEffects.x <= 0 ? (int) guiW - 110 : cfg.potionEffects.x;
                potY = cfg.potionEffects.y <= 0 ? 34 : cfg.potionEffects.y;
                perfX = cfg.perfGraph.x <= 0 ? (int) guiW - (int) perfW - 8 : cfg.perfGraph.x;
                perfY = cfg.perfGraph.y <= 0 ? (int) guiH - (int) perfH - 40 : cfg.perfGraph.y;
                statsX = cfg.sessionStats.x <= 0 ? (int) guiW - 142 : cfg.sessionStats.x;
                statsY = cfg.sessionStats.y <= 0 ? (int) guiH - 100 : cfg.sessionStats.y;
                sbX = cfg.scoreboardTab.x < 0 ? (int) guiW - (int) sbW - 10 : cfg.scoreboardTab.x;
                sbY = cfg.scoreboardTab.y < 0 ? (int) (guiH - sbH) / 2 : cfg.scoreboardTab.y;
            }

            // 5. Render Vector Smoked Glass HUD Module Previews
            if (cfg.fps.enabled) {
                float hov = updateModHover(0, mouseGuiX, mouseGuiY, cfg.fps.x, cfg.fps.y, fpsW, fpsH, dt);
                drawModuleBox(cfg.fps.x * guiScale, cfg.fps.y * guiScale, fpsW * guiScale, fpsH * guiScale, hov, guiScale);
                float[] sz = textSize("144 FPS", 5);
                float ty = cfg.fps.y * guiScale + (fpsH * guiScale - sz[1]) / 2f;
                text("144 FPS", cfg.fps.x * guiScale + 8f * guiScale, ty, 5, COLOR_TEXT_PRIMARY);
                text("| 6.9ms", cfg.fps.x * guiScale + 8f * guiScale + sz[0] + 4f * guiScale, ty, 5, COLOR_TEXT_MUTED);
            }

            if (cfg.cps.enabled) {
                float hov = updateModHover(1, mouseGuiX, mouseGuiY, cfg.cps.x, cfg.cps.y, cpsW, cpsH, dt);
                drawModuleBox(cfg.cps.x * guiScale, cfg.cps.y * guiScale, cpsW * guiScale, cpsH * guiScale, hov, guiScale);
                textBox("12 | 14 CPS", cfg.cps.x * guiScale, cfg.cps.y * guiScale, cpsW * guiScale, cpsH * guiScale, 5, COLOR_TEXT_PRIMARY, true, true);
            }

            if (cfg.ping.enabled) {
                float hov = updateModHover(2, mouseGuiX, mouseGuiY, cfg.ping.x, cfg.ping.y, pingW, pingH, dt);
                drawModuleBox(cfg.ping.x * guiScale, cfg.ping.y * guiScale, pingW * guiScale, pingH * guiScale, hov, guiScale);
                float[] sz = textSize("18ms", 5);
                float ty = cfg.ping.y * guiScale + (pingH * guiScale - sz[1]) / 2f;
                text("18ms", cfg.ping.x * guiScale + 8f * guiScale, ty, 5, COLOR_TEXT_PRIMARY);
                text("| World", cfg.ping.x * guiScale + 8f * guiScale + sz[0] + 4f * guiScale, ty, 5, COLOR_TEXT_MUTED);
            }

            if (cfg.coords.enabled) {
                float hov = updateModHover(5, mouseGuiX, mouseGuiY, cfg.coords.x, cfg.coords.y, coordsW, coordsH, dt);
                drawModuleBox(cfg.coords.x * guiScale, cfg.coords.y * guiScale, coordsW * guiScale, coordsH * guiScale, hov, guiScale);
                textBox("X: 124  Y: 64  Z: -82", cfg.coords.x * guiScale + 8f * guiScale, cfg.coords.y * guiScale, (coordsW - 16f) * guiScale, coordsH * guiScale, 5, COLOR_TEXT_PRIMARY, false, true);
            }

            if (cfg.armor.enabled) {
                float hov = updateModHover(3, mouseGuiX, mouseGuiY, cfg.armor.x, cfg.armor.y, armorW, armorH, dt);
                float ax = cfg.armor.x * guiScale, ay = cfg.armor.y * guiScale;
                drawModuleBox(ax, ay, armorW * guiScale, armorH * guiScale, hov, guiScale);
                String[] itemTex = {"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "totem_of_undying"};
                for (int i = 0; i < armorSlots; i++) {
                    float sx = cfg.armor.horizontal ? (ax + (4f + i * 25f) * guiScale) : (ax + 5f * guiScale);
                    float sy = cfg.armor.horizontal ? (ay + 4f * guiScale) : (ay + (4f + i * 22f) * guiScale);
                    float iconSz = 14f * guiScale;
                    int glTex = FluxTextureHelper.getPixelTextureId(Identifier.of("minecraft", "textures/item/" + itemTex[i] + ".png"));
                    if (glTex != 0 && dl != null) {
                        dl.addImage((long) glTex, sx, sy, sx + iconSz, sy + iconSz, 0f, 0f, 1f, 1f, col(WHITE));
                    }
                    if (!cfg.armor.horizontal) {
                        text("100%", sx + iconSz + 5f * guiScale, sy + 2f * guiScale, 4, COLOR_TEXT_PRIMARY);
                    }
                }
            }

            if (cfg.keystrokes.enabled) {
                float hov = updateModHover(4, mouseGuiX, mouseGuiY, cfg.keystrokes.x, cfg.keystrokes.y, keyW, keyH, dt);
                float kx = cfg.keystrokes.x * guiScale, ky = cfg.keystrokes.y * guiScale;
                drawModuleBox(kx, ky, keyW * guiScale, keyH * guiScale, hov, guiScale);
                float ks = 20f * guiScale, kg = 2f * guiScale;
                float padX = kx + 6f * guiScale, padY = ky + 6f * guiScale;
                drawKeycap(padX + ks + kg, padY, ks, ks, "W", guiScale);
                drawKeycap(padX, padY + ks + kg, ks, ks, "A", guiScale);
                drawKeycap(padX + ks + kg, padY + ks + kg, ks, ks, "S", guiScale);
                drawKeycap(padX + (ks + kg) * 2f, padY + ks + kg, ks, ks, "D", guiScale);
                float mbW = (ks * 3f + kg) / 2f;
                drawKeycap(padX, padY + (ks + kg) * 2f, mbW, 18f * guiScale, "LMB", guiScale);
                drawKeycap(padX + mbW + kg, padY + (ks + kg) * 2f, mbW, 18f * guiScale, "RMB", guiScale);
            }

            if (cfg.clock.enabled) {
                float hov = updateModHover(6, mouseGuiX, mouseGuiY, clockX, cfg.clock.y, clockW, clockH, dt);
                drawModuleBox(clockX * guiScale, cfg.clock.y * guiScale, clockW * guiScale, clockH * guiScale, hov, guiScale);
                textBox("12:00 PM (Day 1)", clockX * guiScale, cfg.clock.y * guiScale, clockW * guiScale, clockH * guiScale, 5, COLOR_TEXT_PRIMARY, true, true);
            }

            if (cfg.potionEffects.enabled) {
                float hov = updateModHover(8, mouseGuiX, mouseGuiY, potX, potY, potW, potH, dt);
                float px = potX * guiScale, py = potY * guiScale;
                drawModuleBox(px, py, potW * guiScale, potH * guiScale, hov, guiScale);
                drawGlassSurface(px + 5f * guiScale, py + 5f * guiScale, (potW - 10f) * guiScale, 23f * guiScale, 4f * guiScale, 0f, 0f);
                text("Speed II", px + 10f * guiScale, py + 7f * guiScale, 4, COLOR_TEXT_PRIMARY);
                text("3:00", px + 10f * guiScale, py + 17f * guiScale, 4, COLOR_TEXT_MUTED);
                drawGlassSurface(px + 5f * guiScale, py + 32f * guiScale, (potW - 10f) * guiScale, 23f * guiScale, 4f * guiScale, 0f, 0f);
                text("Strength II", px + 10f * guiScale, py + 34f * guiScale, 4, COLOR_TEXT_PRIMARY);
                text("1:30", px + 10f * guiScale, py + 44f * guiScale, 4, COLOR_TEXT_MUTED);
            }

            if (cfg.perfGraph.enabled) {
                float hov = updateModHover(7, mouseGuiX, mouseGuiY, perfX, perfY, perfW, perfH, dt);
                float px = perfX * guiScale, py = perfY * guiScale, pw = perfW * guiScale, ph = perfH * guiScale;
                drawModuleBox(px, py, pw, ph, hov, guiScale);
                text("PERF  144 FPS", px + 7f * guiScale, py + 4f * guiScale, 4, COLOR_TEXT_PRIMARY);
                if (dl != null) {
                    float gx = px + 6f * guiScale, gy = py + 17f * guiScale, gw = pw - 12f * guiScale, gh = ph - 22f * guiScale;
                    fillRect(gx, gy, gw, gh, 3f * guiScale, new float[]{0f, 0f, 0f, 0.28f});
                    dl.pathClear();
                    for (int i = 0; i <= 12; i++) {
                        float rx = gx + (i / 12f) * gw;
                        float ry = gy + gh * (0.45f + 0.25f * (float) Math.sin(i * 0.8f));
                        dl.pathLineTo(rx, ry);
                    }
                    dl.pathStroke(col(withAlpha(WHITE, 0.85f)), 0, Math.max(1.2f, 1.3f * guiScale));
                }
            }

            if (cfg.scoreboardTab.restyleScoreboard) {
                float hov = updateModHover(11, mouseGuiX, mouseGuiY, sbX, sbY, sbW, sbH, dt);
                float sx = sbX * guiScale, sy = sbY * guiScale, sw = sbW * guiScale, sh = sbH * guiScale;
                drawModuleBox(sx, sy, sw, sh, hov, guiScale);
                textBox("SCOREBOARD", sx, sy + 4f * guiScale, sw, 14f * guiScale, 4, COLOR_TEXT_PRIMARY, true, true);
                line(sx + 6f * guiScale, sy + 20f * guiScale, sx + sw - 6f * guiScale, sy + 20f * guiScale, 1f, withAlpha(WHITE, 0.14f));
                text("Kills: 12", sx + 8f * guiScale, sy + 26f * guiScale, 4, COLOR_TEXT_SECONDARY);
                text("Streak: 4", sx + 8f * guiScale, sy + 40f * guiScale, 4, COLOR_TEXT_SECONDARY);
                text("Ping: 18ms", sx + 8f * guiScale, sy + 54f * guiScale, 4, COLOR_TEXT_SECONDARY);
            }

            if (cfg.blockInspector.enabled) {
                float hov = updateModHover(9, mouseGuiX, mouseGuiY, cfg.blockInspector.x, cfg.blockInspector.y, blkW, blkH, dt);
                drawModuleBox(cfg.blockInspector.x * guiScale, cfg.blockInspector.y * guiScale, blkW * guiScale, blkH * guiScale, hov, guiScale);
                textBox("Block Inspector", cfg.blockInspector.x * guiScale, cfg.blockInspector.y * guiScale, blkW * guiScale, blkH * guiScale, 4, COLOR_TEXT_PRIMARY, true, true);
            }

            if (cfg.sessionStats.enabled && cfg.sessionStats.showInHud) {
                float hov = updateModHover(10, mouseGuiX, mouseGuiY, statsX, statsY, statsW, statsH, dt);
                drawModuleBox(statsX * guiScale, statsY * guiScale, statsW * guiScale, statsH * guiScale, hov, guiScale);
                textBox("Session Stats", statsX * guiScale, statsY * guiScale, statsW * guiScale, statsH * guiScale, 4, COLOR_TEXT_PRIMARY, true, true);
            }

            if (cfg.music.enabled && cfg.music.showNotch && (cfg.notch == null || !cfg.notch.enabled)) {
                float hov = updateModHover(12, mouseGuiX, mouseGuiY, musicX, musicY, musicW, musicH, dt);
                float mxPx = musicX * guiScale, myPx = musicY * guiScale, mwPx = musicW * guiScale, mhPx = musicH * guiScale;
                FluxVectorMusicNotch.renderPreview(mxPx, myPx, mwPx, mhPx, guiScale, resizingMusicNotch ? 1f : hov, musicScale);
                // Bottom-right resize handle + scale badge
                float gripSize = 8f * guiScale;
                float gx = mxPx + mwPx - gripSize - 2f * guiScale;
                float gy = myPx + mhPx - gripSize - 2f * guiScale;
                fillRect(gx, gy, gripSize, gripSize, 2f * guiScale, withAlpha(WHITE, (hov > 0.1f || resizingMusicNotch) ? 0.90f : 0.45f));
                if (hov > 0.1f || resizingMusicNotch) {
                    text(String.format("%.2fx", musicScale), mxPx + mwPx - 28f * guiScale, myPx - 12f * guiScale, 3, WHITE);
                }
            }
        } finally {
            hudFontScale = savedFontScale;
        }
    }

    private static void startDrag(int idx, float mx, float my, int modX, int modY) {
        draggingModule = idx;
        dragOffsetX = mx - modX;
        dragOffsetY = my - modY;
        FluxVectorInput.playClick();
    }

    private static float updateModHover(int idx, float mx, float my, float x, float y, float w, float h, float dt) {
        boolean active = (draggingModule == idx) || (draggingModule == -1 && hit(mx, my, x, y, w, h));
        hoverMods[idx] = smooth(hoverMods[idx], active ? 1f : 0f, dt, 18f);
        return hoverMods[idx];
    }

    private static void drawModuleBox(float x, float y, float w, float h, float hov, float guiScale) {
        drawGlassSurface(x, y, w, h, RADIUS_HUD_WIDGET * guiScale, hov, 0f);
    }

    private static void drawKeycap(float x, float y, float w, float h, String key, float guiScale) {
        drawGlassSurface(x, y, w, h, 4f * guiScale, 0f, 0f);
        textBox(key, x, y, w, h, 4, COLOR_TEXT_PRIMARY, true, true);
    }

    private static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void resetDefaults(FluxConfig cfg, int guiW, int guiH) {
        cfg.fps.x = 6; cfg.fps.y = 8;
        cfg.cps.x = 6; cfg.cps.y = 32;
        cfg.ping.x = 6; cfg.ping.y = 56;
        cfg.coords.x = 6; cfg.coords.y = 80;
        cfg.movement.indicatorX = 6; cfg.movement.indicatorY = 106;
        cfg.armor.x = 6; cfg.armor.y = 106;
        cfg.keystrokes.x = 68; cfg.keystrokes.y = 106;
        cfg.clock.x = Math.max(8, guiW - 120); cfg.clock.y = 8;
        cfg.perfGraph.x = -1; cfg.perfGraph.y = -1; cfg.perfGraph.enabled = false;
        cfg.potionEffects.x = Math.max(8, guiW - 110); cfg.potionEffects.y = 34;
        cfg.blockInspector.x = Math.max(8, (guiW - 120) / 2); cfg.blockInspector.y = guiH / 2 + 30; cfg.blockInspector.enabled = false;
        cfg.sessionStats.x = -1; cfg.sessionStats.y = -1; cfg.sessionStats.enabled = false;
        cfg.scoreboardTab.x = -1; cfg.scoreboardTab.y = -1;
        FluxConfigManager.save();
    }
}
