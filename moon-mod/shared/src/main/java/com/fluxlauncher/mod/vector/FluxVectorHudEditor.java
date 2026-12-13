package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxHudEditorScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/** Full-screen, GUI-scale-aware HUD layout editor in the Flux glass visual system. */
public final class FluxVectorHudEditor {
    private static final Identifier LOGO = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");
    private static float open = 0f;

    private FluxVectorHudEditor() {}

    public static void render(FluxHudEditorScreen screen, float dt, int fbW, int fbH,
                              double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || screen == null || dl == null) return;

        float guiScale = Math.max(1f, (float) mc.getWindow().getScaleFactor());
        float fontScale = guiScale;
        float prevOx = ox, prevOy = oy, prevScale = scale, prevAlpha = gAlpha;
        float prevAnimScale = animScale, prevAnimDy = animDY, prevHudFontScale = hudFontScale;
        try {
            ox = oy = 0f;
            scale = animScale = 1f;
            animDY = 0f;
            hudFontScale = fontScale;
            open = smooth(open, 1f, dt, 12f);
            gAlpha = clamp01(open);

            drawSafeFrame(fbW, fbH, guiScale);

            FluxConfig cfg = FluxConfigManager.get();
            drawModulePreviews(screen, cfg, fbW, fbH, guiScale, mouseX, mouseY);
            drawToolbar(screen, cfg, guiScale, mouseX, mouseY);
        } finally {
            ox = prevOx;
            oy = prevOy;
            scale = prevScale;
            animScale = prevAnimScale;
            animDY = prevAnimDy;
            gAlpha = prevAlpha;
            hudFontScale = prevHudFontScale;
        }
    }

    private static void drawSafeFrame(int fbW, int fbH, float guiScale) {
        float inset = 8f * guiScale;
        strokeRect(inset, inset, fbW - inset * 2f, fbH - inset * 2f,
                12f * guiScale, 1f, withAlpha(WHITE, 0.10f));
        float marker = 8f * guiScale;
        float[][] corners = {
                {inset + 14f * guiScale, inset + 14f * guiScale},
                {fbW - inset - 14f * guiScale, inset + 14f * guiScale},
                {inset + 14f * guiScale, fbH - inset - 14f * guiScale},
                {fbW - inset - 14f * guiScale, fbH - inset - 14f * guiScale}
        };
        for (float[] p : corners) {
            fillRect(p[0] - marker / 2f, p[1] - marker / 2f, marker, marker,
                    marker / 2f, withAlpha(new float[]{0.36f, 0.66f, 1f, 1f}, 0.72f));
        }
    }

    private static void drawToolbar(FluxHudEditorScreen screen, FluxConfig cfg, float guiScale,
                                    double mouseX, double mouseY) {
        float[] bar = toolbarBounds(screen.width, screen.height, cfg);
        float x = bar[0] * guiScale, y = bar[1] * guiScale;
        float w = bar[2] * guiScale, h = bar[3] * guiScale;
        float radius = 14f * guiScale;
        shadow(x, y, w, h, radius);
        panel(x, y, w, h, radius);

        int logo = FluxTextureHelper.getSmoothTextureId(LOGO);
        if (logo != 0) {
            float size = 22f * guiScale;
            dl.addImage((long) logo, x + 14f * guiScale, y + (h - size) / 2f,
                    x + 14f * guiScale + size, y + (h + size) / 2f,
                    0f, 0f, 1f, 1f, col(WHITE));
        }

        float leftX = x + 44f * guiScale;
        text("HUD EDITOR", leftX, y + 7f * guiScale, 5, WHITE);
        float subtitleWidth = Math.max(0f, w - (44f + 14f + 102f + 7f + 72f + 12f) * guiScale);
        if (subtitleWidth > 28f * guiScale) {
            textEllipsis("Drag to move · scroll to resize", leftX, y + 25f * guiScale, subtitleWidth, 4,
                    withAlpha(WHITE, 0.64f));
        }

        float btnH = 26f * guiScale;
        float gap = 7f * guiScale;
        float saveW = 102f * guiScale;
        float resetW = 72f * guiScale;
        float btnY = y + (h - btnH) / 2f;
        float saveX = x + w - 14f * guiScale - saveW;
        float resetX = saveX - gap - resetW;

        boolean resetHover = inside(mouseX * guiScale, mouseY * guiScale, resetX, btnY, resetW, btnH);
        boolean saveHover = inside(mouseX * guiScale, mouseY * guiScale, saveX, btnY, saveW, btnH);
        control(resetX, btnY, resetW, btnH, 8f * guiScale, resetHover, false);
        control(saveX, btnY, saveW, btnH, 8f * guiScale, saveHover, true);
        textBoxFit("RESET", resetX, btnY, resetW, btnH, 4, WHITE);
        textBoxFit("SAVE & EXIT", saveX, btnY, saveW, btnH, 4, DARK_TEXT);
    }

    private static void drawModulePreviews(FluxHudEditorScreen screen, FluxConfig cfg,
                                           int fbW, int fbH, float guiScale, double mouseX, double mouseY) {
        float mx = (float) (mouseX * guiScale), my = (float) (mouseY * guiScale);
        float[][] bounds = previewBounds(screen, cfg);
        if (bounds[0] != null) preview(screen, mx, my, 0, bounds[0], "FPS",
                cfg.fps.showFrameTime ? "144 FPS  ·  6.9 ms" : "144 FPS", guiScale);
        if (bounds[1] != null) preview(screen, mx, my, 1, bounds[1], "CLICKS", "LMB 4  ·  RMB 2", guiScale);
        if (bounds[2] != null) preview(screen, mx, my, 2, bounds[2], "LATENCY", "18 ms  ·  LOCAL", guiScale);
        if (bounds[3] != null) previewArmor(screen, mx, my, bounds[3], guiScale);
        if (bounds[4] != null) previewKeys(screen, mx, my, cfg, bounds[4], guiScale);
        if (bounds[5] != null) preview(screen, mx, my, 5, bounds[5], "COORDINATES", "X 128  ·  Y 72  ·  Z -42", guiScale);
        if (bounds[6] != null) preview(screen, mx, my, 6, bounds[6], "CLOCK", "09:41 PM", guiScale);
        if (bounds[7] != null) previewGraph(screen, mx, my, bounds[7], guiScale);
        if (bounds[8] != null) previewPotions(screen, mx, my, bounds[8], guiScale);
        if (bounds[9] != null) preview(screen, mx, my, 9, bounds[9],
                "BLOCK INSPECTOR", "Stone  ·  1.5 m", guiScale);
        if (bounds[10] != null) preview(screen, mx, my, 10, bounds[10],
                "SESSION", "PLAYTIME  00:42", guiScale);
        if (bounds[11] != null) preview(screen, mx, my, 11, bounds[11], "HEALTH", "HP 20 / 20", guiScale);
    }

    /**
     * Approximate the same collision-resolved positions used by the live HUD.
     * Keeping the editor preview and its hit targets on these bounds prevents
     * widgets from appearing at one position in the editor and another in-game.
     */
    public static float[][] previewBounds(FluxHudEditorScreen screen, FluxConfig cfg) {
        float[][] bounds = new float[12][];
        List<float[]> occupied = new ArrayList<>();
        float guiScale = Math.max(1f, (float) MinecraftClient.getInstance().getWindow().getScaleFactor());
        float gap = 7f / guiScale;
        float margin = 2f / guiScale;
        float vw = screen.width, vh = screen.height;

        if (cfg.fps.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 0,
                cfg.fps.x, cfg.fps.y, screen.getFpsPreviewWidth(cfg), 22, cfg.fps.scale, vw, vh, gap, margin);
        if (cfg.cps.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 1,
                cfg.cps.x, cfg.cps.y, 76, 22, cfg.cps.scale, vw, vh, gap, margin);
        if (cfg.coords.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 5,
                cfg.coords.x, cfg.coords.y, 140, 22, cfg.coords.scale, vw, vh, gap, margin);
        if (cfg.ping.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 2,
                cfg.ping.x, cfg.ping.y, 100, 22, cfg.ping.scale, vw, vh, gap, margin);

        if (cfg.keystrokes.enabled) {
            float widgetScale = widgetScale(cfg.keystrokes.scale);
            float key = Math.min(22f * widgetScale,
                    Math.min((vh - 28f / guiScale) / 4f,
                            (vw - 28f / guiScale) / 3.5f));
            float keyGap = key * 3f / 22f;
            float width = 3f * key + 2f * keyGap;
            float height = 3f * key + 2f * keyGap
                    + (cfg.keystrokes.showSpace ? keyGap + key * 13f / 22f : 0f);
            int x = FluxHudLayout.resolveX(cfg, cfg.keystrokes.x, Math.round(width), screen.width);
            int y = FluxHudLayout.resolveY(cfg, cfg.keystrokes.y, Math.round(height), screen.height);
            claimPreview(screen, bounds, occupied, 4, x, y, width, height, vw, vh, gap, margin);
        }

        int clockX = screen.getResolvedClockX(cfg);
        if (cfg.clock.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 6,
                clockX, cfg.clock.y, 116, 22, cfg.clock.scale, vw, vh, gap, margin);
        if (cfg.healthIndicator.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 11,
                cfg.healthIndicator.x, cfg.healthIndicator.y, 92, 22, cfg.healthIndicator.scale, vw, vh, gap, margin);
        if (cfg.armor.enabled) {
            int slotCount = 4;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                int equipped = 0;
                for (var slot : net.minecraft.entity.EquipmentSlot.values()) {
                    if (slot.getType() == net.minecraft.entity.EquipmentSlot.Type.HUMANOID_ARMOR) {
                        if (!mc.player.getEquippedStack(slot).isEmpty()) equipped++;
                    }
                }
                if (equipped > 0) slotCount = equipped;
            }
            float armorW = cfg.armor.horizontal
                    ? (slotCount * 26 + 8)
                    : (cfg.armor.showDurabilityText ? 64 : 28);
            float armorH = cfg.armor.horizontal
                    ? (cfg.armor.showDurabilityText ? 32 : 25)
                    : (slotCount * 23 + 6);
            claimConfiguredPreview(screen, cfg, bounds, occupied, 3,
                    cfg.armor.x, cfg.armor.y, armorW, armorH, cfg.armor.scale, vw, vh, gap, margin);
        }
        if (cfg.potionEffects.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 8,
                screen.getResolvedPotionX(cfg), screen.getResolvedPotionY(cfg), 100, 60, cfg.potionEffects.scale, vw, vh, gap, margin);
        if (cfg.perfGraph.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 7,
                screen.getResolvedPerfX(cfg), screen.getResolvedPerfY(cfg),
                Math.max(80, cfg.perfGraph.width), Math.max(30, cfg.perfGraph.height),
                cfg.perfGraph.scale, vw, vh, gap, margin);
        if (cfg.blockInspector.enabled) claimConfiguredPreview(screen, cfg, bounds, occupied, 9,
                cfg.blockInspector.x, cfg.blockInspector.y, 120, 30, cfg.blockInspector.scale, vw, vh, gap, margin);
        if (cfg.sessionStats.enabled && cfg.sessionStats.showInHud) claimConfiguredPreview(screen, cfg, bounds, occupied, 10,
                screen.getResolvedStatsX(cfg), screen.getResolvedStatsY(cfg), 134, 22,
                cfg.sessionStats.scale, vw, vh, gap, margin);
        return bounds;
    }

    private static void claimConfiguredPreview(FluxHudEditorScreen screen, FluxConfig cfg,
                                               float[][] bounds, List<float[]> occupied, int index,
                                               int x, int y, float w, float h, float size,
                                               float vw, float vh, float gap, float margin) {
        float scaleFactor = Math.max(0.6f, Math.min(2.5f, size));
        w *= scaleFactor;
        h *= scaleFactor;
        boolean autoX = (index == 6 && cfg.clock.x <= 0)
                || (index == 7 && cfg.perfGraph.x <= 0)
                || (index == 8 && cfg.potionEffects.x <= 0)
                || (index == 10 && cfg.sessionStats.x <= 0);
        boolean autoY = (index == 7 && cfg.perfGraph.y <= 0)
                || (index == 8 && cfg.potionEffects.y <= 0)
                || (index == 10 && cfg.sessionStats.y <= 0);
        if (!autoX) x = FluxHudLayout.resolveX(cfg, x, Math.max(1, Math.round(w)), screen.width);
        if (!autoY) y = FluxHudLayout.resolveY(cfg, y, Math.max(1, Math.round(h)), screen.height);
        claimPreview(screen, bounds, occupied, index, x, y, w, h, vw, vh, gap, margin);
    }

    private static float widgetScale(float configuredScale) {
        return 1.25f * Math.max(0.6f, Math.min(2.5f, configuredScale));
    }

    private static void claimPreview(FluxHudEditorScreen screen, float[][] bounds, List<float[]> occupied, int index,
                                     float x, float y, float w, float h, float vw, float vh,
                                     float gap, float margin) {
        x = Math.max(margin, Math.min(x, vw - w - margin));
        y = Math.max(margin, Math.min(y, vh - h - margin));

        if (screen != null && screen.draggingModuleIndex() == index) {
            // When actively dragging this module, it follows the cursor directly and must NEVER be displaced!
            float[] rect = {x, y, w, h};
            occupied.add(rect);
            bounds[index] = rect;
            return;
        }

        for (int pass = 0; pass <= occupied.size(); pass++) {
            boolean moved = false;
            for (float[] rect : occupied) {
                if (x < rect[0] + rect[2] + gap && x + w + gap > rect[0]
                        && y < rect[1] + rect[3] + gap && y + h + gap > rect[1]) {
                    float below = rect[1] + rect[3] + gap;
                    float above = rect[1] - h - gap;
                    if (below + h <= vh - margin) y = below;
                    else if (above >= margin) y = above;
                    moved = true;
                    break;
                }
            }
            if (!moved) break;
        }
        float[] rect = {x, y, w, h};
        occupied.add(rect);
        bounds[index] = rect;
    }

    private static void preview(FluxHudEditorScreen screen, float mx, float my, int index,
                                float[] bounds, String label, String value, float guiScale) {
        float x = bounds[0] * guiScale, y = bounds[1] * guiScale;
        float w = bounds[2] * guiScale, h = bounds[3] * guiScale;
        boolean active = screen.draggingModuleIndex() == index;
        boolean hover = inside(mx, my, x, y, w, h);
        drawPreviewCard(x, y, w, h, active, hover, guiScale);
        if (h < 34f * guiScale) {
            textBoxFit(value, x + 6f * guiScale, y + 1f * guiScale,
                    w - 12f * guiScale, h - 2f * guiScale, 4,
                    active ? WHITE : withAlpha(WHITE, 0.91f));
        } else {
            text(label, x + 8f * guiScale, y + 5f * guiScale, 4,
                    active ? WHITE : withAlpha(WHITE, 0.72f));
            textBoxFit(value, x + 8f * guiScale, y + 20f * guiScale,
                    w - 16f * guiScale, h - 24f * guiScale, 5, WHITE);
        }
        drawDragHandle(x, y, w, active, guiScale);
    }

    private static void previewArmor(FluxHudEditorScreen screen, float mx, float my, float[] bounds, float guiScale) {
        int index = 3;
        float x = bounds[0] * guiScale, y = bounds[1] * guiScale;
        float w = bounds[2] * guiScale, h = bounds[3] * guiScale;
        boolean active = screen.draggingModuleIndex() == index;
        drawPreviewCard(x, y, w, h, active, inside(mx, my, x, y, w, h), guiScale);

        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.armor.horizontal) {
            int count = Math.max(1, Math.min(6, Math.round((bounds[2] - 8) / 26f)));
            for (int i = 0; i < count; i++) {
                float slotX = x + (5f + i * 26f) * guiScale;
                // Item icon indicator (Diamond helmet cyan)
                fillRect(slotX, y + 3f * guiScale, 16f * guiScale, 16f * guiScale, 3f * guiScale, new float[]{0.18f, 0.80f, 0.78f, 0.90f});
                // Durability bar underneath
                fillRect(slotX, y + 20f * guiScale, 16f * guiScale, 2f * guiScale, 1f * guiScale, new float[]{0.0f, 0.0f, 0.0f, 0.6f});
                fillRect(slotX, y + 20f * guiScale, 16f * guiScale, 2f * guiScale, 1f * guiScale, new float[]{0.22f, 0.85f, 0.40f, 1.0f});
                // Durability text underneath
                if (cfg.armor.showDurabilityText) {
                    textBoxFit("100%", slotX - 4f * guiScale, y + 23f * guiScale, 24f * guiScale, 9f * guiScale, 6, new float[]{0.22f, 0.85f, 0.40f, 1.0f});
                }
            }
        } else {
            int count = Math.max(1, Math.min(6, Math.round((bounds[3] - 6) / 23f)));
            for (int i = 0; i < count; i++) {
                float rowY = y + (4f + i * 23f) * guiScale;
                // Item icon indicator
                fillRect(x + 5f * guiScale, rowY, 16f * guiScale, 16f * guiScale, 3f * guiScale, new float[]{0.18f, 0.80f, 0.78f, 0.90f});
                // Durability bar underneath
                fillRect(x + 5f * guiScale, rowY + 17f * guiScale, 16f * guiScale, 2f * guiScale, 1f * guiScale, new float[]{0.0f, 0.0f, 0.0f, 0.6f});
                fillRect(x + 5f * guiScale, rowY + 17f * guiScale, 16f * guiScale, 2f * guiScale, 1f * guiScale, new float[]{0.22f, 0.85f, 0.40f, 1.0f});
                // Durability text to the right
                if (cfg.armor.showDurabilityText) {
                    text("100%", x + 25f * guiScale, rowY + 4f * guiScale, 6, new float[]{0.22f, 0.85f, 0.40f, 1.0f});
                }
            }
        }
        drawDragHandle(x, y, w, active, guiScale);
    }

    private static void previewKeys(FluxHudEditorScreen screen, float mx, float my, FluxConfig cfg,
                                    float[] bounds, float guiScale) {
        int index = 4;
        float x = bounds[0] * guiScale, y = bounds[1] * guiScale;
        float w = bounds[2] * guiScale, h = bounds[3] * guiScale;
        boolean active = screen.draggingModuleIndex() == index;
        float keyW = Math.min(22f * guiScale * widgetScale(cfg.keystrokes.scale), w / 3.27f);
        float keyH = keyW;
        float gap = keyW * 3f / 22f;
        float row1X = x + (w - keyW) / 2f;
        drawKey(row1X, y, keyW, keyH, "W", guiScale);
        float rowY = y + keyH + gap;
        float rowX = x + (w - (3f * keyW + 2f * gap)) / 2f;
        String[] keys = {"A", "S", "D"};
        for (int i = 0; i < keys.length; i++) drawKey(rowX + i * (keyW + gap), rowY, keyW, keyH, keys[i], guiScale);
        float mouseY = rowY + keyH + gap;
        float mouseW = (3f * keyW + 2f * gap - gap) / 2f;
        String left = cfg.keystrokes.showCps ? "0 CPS" : "LMB";
        String right = cfg.keystrokes.showCps ? "0 CPS" : "RMB";
        drawKey(rowX, mouseY, mouseW, keyH, left, guiScale);
        drawKey(rowX + mouseW + gap, mouseY, mouseW, keyH, right, guiScale);
        if (cfg.keystrokes.showSpace) {
            float spaceY = mouseY + keyH + gap;
            fillRect(x, spaceY, w, keyH * 13f / 22f,
                    4f * guiScale, withAlpha(WHITE, 0.14f));
        }
        if (active) drawDragHandle(x, y, w, true, guiScale);
    }

    private static void previewGraph(FluxHudEditorScreen screen, float mx, float my, float[] bounds, float guiScale) {
        float x = bounds[0] * guiScale, y = bounds[1] * guiScale;
        float w = bounds[2] * guiScale, h = bounds[3] * guiScale;
        boolean active = screen.draggingModuleIndex() == 7;
        drawPreviewCard(x, y, w, h, active, inside(mx, my, x, y, w, h), guiScale);
        text("PERFORMANCE", x + 8f * guiScale, y + 5f * guiScale, 4,
                active ? WHITE : withAlpha(WHITE, 0.72f));
        float chartTop = y + 22f * guiScale, chartBottom = y + h - 8f * guiScale;
        float[] values = {0.72f, 0.48f, 0.59f, 0.34f, 0.52f, 0.24f, 0.40f, 0.18f};
        for (int i = 0; i < values.length - 1; i++) {
            float ax = x + 8f * guiScale + i * (w - 16f * guiScale) / (values.length - 1);
            float bx = x + 8f * guiScale + (i + 1) * (w - 16f * guiScale) / (values.length - 1);
            float ay = chartBottom - values[i] * Math.max(1f, chartBottom - chartTop);
            float by = chartBottom - values[i + 1] * Math.max(1f, chartBottom - chartTop);
            line(ax, ay, bx, by, 1.5f * guiScale, withAlpha(new float[]{0.38f, 0.68f, 1f, 1f}, 0.90f));
        }
        drawDragHandle(x, y, w, active, guiScale);
    }

    private static void previewPotions(FluxHudEditorScreen screen, float mx, float my,
                                      float[] bounds, float guiScale) {
        float x = bounds[0] * guiScale, y = bounds[1] * guiScale;
        float w = bounds[2] * guiScale, h = bounds[3] * guiScale;
        boolean active = screen.draggingModuleIndex() == 8;
        drawPreviewCard(x, y, w, h, active, inside(mx, my, x, y, w, h), guiScale);
        text("EFFECTS", x + 8f * guiScale, y + 6f * guiScale, 4, withAlpha(WHITE, 0.72f));
        for (int i = 0; i < 2; i++) {
            float rowY = y + (25f + i * 15f) * guiScale;
            fillRect(x + 8f * guiScale, rowY, 7f * guiScale, 7f * guiScale,
                    3.5f * guiScale, withAlpha(new float[]{0.46f, 0.70f, 1f, 1f}, 0.9f));
            text(i == 0 ? "SPEED  1:24" : "HASTE  0:52",
                    x + 20f * guiScale, rowY - 3f * guiScale, 4, WHITE);
        }
        drawDragHandle(x, y, w, active, guiScale);
    }

    private static void drawKey(float x, float y, float w, float h, String key, float guiScale) {
        fillRect(x, y, w, h, 4f * guiScale, withAlpha(WHITE, 0.10f));
        strokeRect(x, y, w, h, 4f * guiScale, 0.8f * guiScale, withAlpha(WHITE, 0.20f));
        textBoxFit(key, x, y, w, h, 4, WHITE);
    }

    private static void drawPreviewCard(float x, float y, float w, float h,
                                        boolean active, boolean hover, float guiScale) {
        float radius = Math.min(10f * guiScale, h / 2f);
        // Multi-tier diffused ambient shadow (matching in-game HUD widgets)
        fillRect(x - 3f * guiScale, y + 1f * guiScale, w + 6f * guiScale, h + 5f * guiScale, radius + 3f * guiScale, new float[]{0.01f, 0.02f, 0.04f, 0.14f});
        fillRect(x - 2f * guiScale, y + 2f * guiScale, w + 4f * guiScale, h + 4f * guiScale, radius + 2f * guiScale, new float[]{0.01f, 0.02f, 0.04f, 0.22f});
        fillRect(x - 1f * guiScale, y + 2f * guiScale, w + 2f * guiScale, h + 2f * guiScale, radius + 1f * guiScale, new float[]{0.01f, 0.02f, 0.04f, 0.32f});

        if (active) {
            fillRect(x, y, w, h, radius, new float[]{0.045f, 0.065f, 0.10f, 0.94f});
            strokeRect(x, y, w, h, radius, 1.5f * guiScale,
                    new float[]{0.40f, 0.70f, 1f, 0.95f});
        } else {
            fillRect(x, y, w, h, radius, new float[]{0.045f, 0.065f, 0.10f, hover ? 0.92f : 0.82f});
            strokeRect(x, y, w, h, radius, 1f * guiScale,
                    withAlpha(WHITE, hover ? 0.42f : 0.22f));
        }
    }

    private static void drawDragHandle(float x, float y, float w, boolean active, float guiScale) {
        float colorAlpha = active ? 0.95f : 0.54f;
        float cx = x + w - 7f * guiScale;
        float cy = y + 7f * guiScale;
        float dot = Math.max(1.5f, 1.5f * guiScale);
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                circleFilled(cx + col * 3.5f * guiScale, cy + row * 3.5f * guiScale,
                        dot, withAlpha(new float[]{0.52f, 0.75f, 1f, 1f}, colorAlpha));
            }
        }
    }

    public static boolean handleToolbarClick(FluxHudEditorScreen screen, double mouseX, double mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return false;
        FluxConfig cfg = FluxConfigManager.get();
        float[] bar = toolbarBounds(screen.width, screen.height, cfg);
        float btnH = 26f;
        float gap = 7f;
        float saveW = 102f, resetW = 72f;
        float saveX = bar[0] + bar[2] - 14f - saveW;
        float resetX = saveX - gap - resetW;
        float btnY = bar[1] + (bar[3] - btnH) / 2f;
        if (inside(mouseX, mouseY, resetX, btnY, resetW, btnH)) {
            screen.resetDefaults();
            return true;
        }
        if (inside(mouseX, mouseY, saveX, btnY, saveW, btnH)) {
            FluxConfigManager.save();
            screen.close();
            return true;
        }
        return false;
    }

    public static boolean resizeAt(FluxHudEditorScreen screen, double mouseX, double mouseY, double scroll) {
        if (screen == null || scroll == 0) return false;
        FluxConfig cfg = FluxConfigManager.get();
        float[][] bounds = previewBounds(screen, cfg);
        int[] resizeable = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        for (int index : resizeable) {
            float[] rect = bounds[index];
            if (rect != null && inside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3])) {
                float next = Math.max(0.6f, Math.min(2.5f, getWidgetScale(cfg, index) + (scroll > 0 ? 0.1f : -0.1f)));
                setWidgetScale(cfg, index, Math.round(next * 10f) / 10f);
                FluxConfigManager.save();
                return true;
            }
        }
        return false;
    }

    private static float getWidgetScale(FluxConfig c, int index) {
        return switch (index) {
            case 0 -> c.fps.scale;
            case 1 -> c.cps.scale;
            case 2 -> c.ping.scale;
            case 3 -> c.armor.scale;
            case 4 -> c.keystrokes.scale;
            case 5 -> c.coords.scale;
            case 6 -> c.clock.scale;
            case 7 -> c.perfGraph.scale;
            case 8 -> c.potionEffects.scale;
            case 9 -> c.blockInspector.scale;
            case 10 -> c.sessionStats.scale;
            case 11 -> c.healthIndicator.scale;
            default -> 1f;
        };
    }

    private static void setWidgetScale(FluxConfig c, int index, float scale) {
        switch (index) {
            case 0 -> c.fps.scale = scale;
            case 1 -> c.cps.scale = scale;
            case 2 -> c.ping.scale = scale;
            case 3 -> c.armor.scale = scale;
            case 4 -> c.keystrokes.scale = scale;
            case 5 -> c.coords.scale = scale;
            case 6 -> c.clock.scale = scale;
            case 7 -> c.perfGraph.scale = scale;
            case 8 -> c.potionEffects.scale = scale;
            case 9 -> c.blockInspector.scale = scale;
            case 10 -> c.sessionStats.scale = scale;
            case 11 -> c.healthIndicator.scale = scale;
        }
    }

    private static float[] toolbarBounds(int screenW, int screenH, FluxConfig cfg) {
        float w = Math.min(360f, Math.max(250f, screenW - 20f));
        float h = 42f;
        float centerX = (screenW - w) / 2f;
        float centerY = (screenH - h) / 2f;
        float[][] candidates = {
                {centerX, 8f}, {centerX, screenH - h - 8f},
                {centerX, centerY}, {8f, centerY}, {screenW - w - 8f, centerY}
        };
        float bestScore = Float.MAX_VALUE;
        float[] best = candidates[2];
        for (float[] candidate : candidates) {
            float score = toolbarCollision(candidate[0], candidate[1], w, h, screenW, screenH, cfg);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return new float[]{best[0], best[1], w, h};
    }

    private static float toolbarCollision(float x, float y, float w, float h,
                                          int screenW, int screenH, FluxConfig c) {
        List<float[]> boxes = new ArrayList<>();
        if (c.fps.enabled) boxes.add(new float[]{c.fps.x, c.fps.y, 130, 22});
        if (c.cps.enabled) boxes.add(new float[]{c.cps.x, c.cps.y, 76, 22});
        if (c.ping.enabled) boxes.add(new float[]{c.ping.x, c.ping.y, 88, 22});
        if (c.healthIndicator.enabled) boxes.add(new float[]{c.healthIndicator.x, c.healthIndicator.y, 92, 22});
        if (c.armor.enabled) boxes.add(new float[]{c.armor.x, c.armor.y, 56, 94});
        if (c.keystrokes.enabled) boxes.add(new float[]{c.keystrokes.x, c.keystrokes.y, 82, 106});
        if (c.coords.enabled) boxes.add(new float[]{c.coords.x, c.coords.y, 140, 22});
        if (c.clock.enabled) boxes.add(new float[]{c.clock.x <= 0 ? screenW - 124 : c.clock.x, c.clock.y, 116, 22});
        if (c.perfGraph.enabled) boxes.add(new float[]{c.perfGraph.x <= 0 ? screenW - Math.max(80, c.perfGraph.width) - 8 : c.perfGraph.x,
                c.perfGraph.y <= 0 ? screenH - Math.max(30, c.perfGraph.height) - 8 : c.perfGraph.y,
                Math.max(80, c.perfGraph.width), Math.max(30, c.perfGraph.height)});
        if (c.potionEffects.enabled) boxes.add(new float[]{c.potionEffects.x <= 0 ? screenW - 110 : c.potionEffects.x,
                c.potionEffects.y <= 0 ? 8 : c.potionEffects.y, 100, 60});
        if (c.blockInspector.enabled) boxes.add(new float[]{c.blockInspector.x, c.blockInspector.y, 120, 30});
        if (c.sessionStats.enabled && c.sessionStats.showInHud) boxes.add(new float[]{c.sessionStats.x <= 0 ? screenW - 134 : c.sessionStats.x,
                c.sessionStats.y <= 0 ? screenH - 100 : c.sessionStats.y, 134, 22});

        float score = 0f;
        for (float[] b : boxes) {
            float overlapW = Math.max(0f, Math.min(x + w, b[0] + b[2]) - Math.max(x, b[0]));
            float overlapH = Math.max(0f, Math.min(y + h, b[1] + b[3]) - Math.max(y, b[1]));
            score += overlapW * overlapH;
        }
        return score;
    }

    private static boolean inside(double px, double py, float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h;
    }
}
