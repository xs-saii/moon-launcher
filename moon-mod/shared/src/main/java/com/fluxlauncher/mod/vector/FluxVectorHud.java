package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.hud.CpsTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.Window;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI In-Game Vector HUD for Flux Client.
 * Renders live gameplay statistics directly to the framebuffer with:
 * - TrueType Plus Jakarta Sans typography
 * - Translucent obsidian badges with micro-ambient drop shadows
 * - Tactile animated keystrokes with smooth porcelain press glow
 * - Collision prevention and automatic in-menu hiding
 */
public final class FluxVectorHud {
    private FluxVectorHud() {}

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");
    private static final float HUD_COMPACT_SCALE = 1.35f;
    private static final float HUD_WIDGET_GAP = 7f;

    // Tactile keystroke animation states (0.0 = idle, 1.0 = pressed)
    private static float animW = 0f, animA = 0f, animS = 0f, animD = 0f;
    private static float animLmb = 0f, animRmb = 0f, animSpace = 0f;
    private static final List<float[]> occupied = new ArrayList<>();
    private static int viewportW, viewportH;

    public static void render(float dt, int fbW, int fbH) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.options.hudHidden) return;
        // Never render in-game HUD over menus/screens (only in gameplay or chat)
        if (mc.currentScreen != null && !(mc.currentScreen instanceof ChatScreen)) return;
        // Hide when F3 debug overlay is active
        if (mc.getDebugHud() != null && mc.getDebugHud().shouldShowDebugHud()) return;

        FluxConfig cfg = FluxConfigManager.get();
        Window w = mc.getWindow();
        if (w == null) return;
        if (!cfg.masterEnabled) return;

        float guiScale = (float) w.getScaleFactor();
        if (guiScale < 1f) guiScale = 1f;

        float savedOx = ox;
        float savedOy = oy;
        float savedScale = scale;
        float savedAnimScale = animScale;
        float savedAnimDY = animDY;
        float savedGAlpha = gAlpha;
        float savedHudFontScale = hudFontScale;

        try {
            occupied.clear();
            viewportW = fbW;
            viewportH = fbH;
            hudFontScale = Math.min(2f, Math.max(1f, guiScale / 2f));
            ox = 0;
            oy = 0;
            scale = 1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = 1f;

            // 1. Live FPS & Frametime Counter
            if (cfg.fps.enabled) {
                renderFps(mc, cfg.fps, guiScale);
            }

            // 2. CPS Counter (LMB / RMB)
            if (cfg.cps.enabled) {
                renderCps(cfg.cps, guiScale);
            }

            // 3. Coordinates & Direction
            if (cfg.coords.enabled) {
                renderCoords(mc.player, cfg.coords, guiScale);
            }

            // 4. Ping & Server Latency
            if (cfg.ping.enabled) {
                renderPing(mc, cfg.ping, guiScale);
            }

            // 5. Tactile Keystrokes HUD
            if (cfg.keystrokes.enabled) {
                renderKeystrokes(mc, cfg.keystrokes, guiScale, dt);
            }

            // 6. Clock HUD (Centered at top or separate from FPS to prevent overlap)
            if (cfg.clock.enabled) {
                renderClock(cfg.clock, cfg.fps, guiScale, fbW);
            }

            // 7. Health & absorption
            if (cfg.healthIndicator.enabled) {
                renderHealth(mc.player, cfg.healthIndicator, guiScale);
            }

            // 8. Armor HUD vector typography (Matching the exact Plus Jakarta Sans font as all other widgets)
            if (cfg.armor.enabled) {
                renderArmorVector(guiScale);
            }

            // 9. Active Potion Effects
            if (cfg.potionEffects.enabled) {
                renderPotions(mc.player, cfg.potionEffects, guiScale);
            }
        } finally {
            ox = savedOx;
            oy = savedOy;
            scale = savedScale;
            animScale = savedAnimScale;
            animDY = savedAnimDY;
            gAlpha = savedGAlpha;
            hudFontScale = savedHudFontScale;
        }
    }

    private static void renderFps(MinecraftClient mc, FluxConfig.FpsConfig fpsCfg, float guiScale) {
        float x = layoutX(fpsCfg.x, fpsCfg.showFrameTime ? 130 : 78, 22, fpsCfg.scale, guiScale);
        float y = layoutY(fpsCfg.y, 22, fpsCfg.scale, guiScale);
        int fps = mc.getCurrentFps();
        String text = fps + " FPS";
        if (fpsCfg.showFrameTime && fps > 0) {
            float ms = 1000.0f / fps;
            text += String.format(" | %.1fms", ms);
        }
        drawHudPill(x, y, text, 6, 6f * guiScale, 3.5f * guiScale, fpsCfg.scale);
    }

    private static void renderCps(FluxConfig.CpsConfig cpsCfg, float guiScale) {
        float x = layoutX(cpsCfg.x, 76, 22, cpsCfg.scale, guiScale);
        float y = layoutY(cpsCfg.y, 22, cpsCfg.scale, guiScale);
        int lmb = CpsTracker.getLeftCps();
        int rmb = CpsTracker.getRightCps();
        String text = cpsCfg.showRmb ? (lmb + " | " + rmb + " CPS") : (lmb + " CPS");
        drawHudPill(x, y, text, 6, 6f * guiScale, 3.5f * guiScale, cpsCfg.scale);
    }

    private static void renderCoords(ClientPlayerEntity player, FluxConfig.CoordsConfig cCfg, float guiScale) {
        float x = layoutX(cCfg.x, 140, 22, cCfg.scale, guiScale);
        float y = layoutY(cCfg.y, 22, cCfg.scale, guiScale);
        int px = MathHelper.floor(player.getX());
        int py = MathHelper.floor(player.getY());
        int pz = MathHelper.floor(player.getZ());
        String text = "X: " + px + "  Y: " + py + "  Z: " + pz;
        if (cCfg.showDirection) {
            String dir = player.getHorizontalFacing().asString().toUpperCase();
            text += " | " + dir;
        }
        drawHudPill(x, y, text, 6, 6f * guiScale, 3.5f * guiScale, cCfg.scale);
    }

    private static void renderPing(MinecraftClient mc, FluxConfig.PingConfig pCfg, float guiScale) {
        float x = layoutX(pCfg.x, 100, 22, pCfg.scale, guiScale);
        float y = layoutY(pCfg.y, 22, pCfg.scale, guiScale);
        int ping = 0;
        try {
            if (mc.getNetworkHandler() != null && mc.player != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                if (entry != null) ping = Math.max(0, entry.getLatency());
            }
        } catch (Throwable ignored) {}

        ServerInfo sInfo = mc.getCurrentServerEntry();
        String sName = sInfo != null ? sInfo.name : "Singleplayer";
        String text = (ping > 0 ? ping + "ms | " : "") + sName;
        drawHudPill(x, y, text, 6, 6f * guiScale, 3.5f * guiScale, pCfg.scale);
    }

    private static void renderHealth(ClientPlayerEntity player, FluxConfig.HealthIndicatorConfig cfg, float guiScale) {
        float health = Math.max(0f, player.getHealth());
        float maxHealth = Math.max(1f, player.getMaxHealth());
        String value = String.format(java.util.Locale.ROOT, "HP %.0f / %.0f", health, maxHealth);
        float absorption = Math.max(0f, player.getAbsorptionAmount());
        if (cfg.showAbsorption && absorption > 0.05f) {
            value += String.format(java.util.Locale.ROOT, "  +%.0f", absorption);
        }
        drawHudPill(layoutX(cfg.x, 92, 22, cfg.scale, guiScale),
                layoutY(cfg.y, 22, cfg.scale, guiScale), value, 6,
                6f * guiScale, 3.5f * guiScale, cfg.scale);
    }

    private static void renderArmorVector(float guiScale) {
        com.fluxlauncher.mod.hud.FluxHudRenderer.PendingArmorCard card = com.fluxlauncher.mod.hud.FluxHudRenderer.PENDING_ARMOR_CARD;
        if (card != null) {
            float cx = card.x * guiScale;
            float cy = card.y * guiScale;
            float cw = card.w * guiScale;
            float ch = card.h * guiScale;
            float cr = card.r * guiScale;

            // Multi-tier diffused ambient drop shadow (matching other widgets 1:1)
            fillRect(cx - 3f, cy + 1f, cw + 6f, ch + 5f, cr + 3f, new float[]{0.01f, 0.02f, 0.04f, 0.14f});
            fillRect(cx - 2f, cy + 2f, cw + 4f, ch + 4f, cr + 2f, new float[]{0.01f, 0.02f, 0.04f, 0.22f});
            fillRect(cx - 1f, cy + 2f, cw + 2f, ch + 2f, cr + 1f, new float[]{0.01f, 0.02f, 0.04f, 0.32f});
            // Obsidian Cyber-Glass background (matching Scoreboard: 0xB80B1019)
            fillRect(cx, cy, cw, ch, cr, new float[]{0.045f, 0.065f, 0.10f, 0.82f});
            // Specular hairline border (matching other widgets: 0x22FFFFFF)
            strokeRect(cx, cy, cw, ch, cr, 1.0f, withAlpha(WHITE, 0.22f));
        }

        java.util.List<com.fluxlauncher.mod.hud.FluxHudRenderer.PendingArmorText> list = com.fluxlauncher.mod.hud.FluxHudRenderer.PENDING_ARMOR_TEXTS;
        if (list.isEmpty()) return;

        FluxConfig cfg = FluxConfigManager.get();
        float previousFontScale = hudFontScale;
        float armorScale = (cfg != null && cfg.armor != null && cfg.armor.scale > 0.2f && cfg.armor.scale < 3.0f) ? cfg.armor.scale : 1.0f;
        hudFontScale *= armorScale;
        try {
            for (int i = 0; i < list.size(); i++) {
                com.fluxlauncher.mod.hud.FluxHudRenderer.PendingArmorText item = list.get(i);
                float px = item.x * guiScale;
                float py = item.y * guiScale;
                int fontIdx = item.centered ? 10 : 6;
                if (item.centered) {
                    float[] sz = textSize(item.text, fontIdx);
                    text(item.text, px - sz[0] / 2f + 1f, py + 1f, fontIdx, new float[]{0.01f, 0.02f, 0.04f, 0.40f});
                    text(item.text, px - sz[0] / 2f, py, fontIdx, item.color);
                } else {
                    text(item.text, px + 1f, py + 1f, fontIdx, new float[]{0.01f, 0.02f, 0.04f, 0.40f});
                    text(item.text, px, py, fontIdx, item.color);
                }
            }
        } finally {
            hudFontScale = previousFontScale;
        }
    }

    private static void renderClock(FluxConfig.ClockConfig clkCfg, FluxConfig.FpsConfig fpsCfg, float guiScale, int fbW) {
        String timeStr = LocalTime.now().format(TIME_FMT);
        float padX = 6f * guiScale;
        float padY = 3.5f * guiScale;
        float[] sz = textSize(timeStr, 6);
        float pillW = (sz[0] + padX * 2f) * widgetScale(clkCfg.scale);

        float x;
        float y;
        // Keep the default clock away from Minecraft's top-center toast/voice
        // notifications. drawHudPill will still run it through the shared HUD
        // collision placer in case another Flux widget occupies the top-right.
        if (clkCfg.x <= 0 || (fpsCfg != null && fpsCfg.enabled && Math.abs(clkCfg.x - fpsCfg.x) < 130 && Math.abs(clkCfg.y - fpsCfg.y) < 35)) {
            x = fbW - pillW - 8f * guiScale;
            y = 8f * guiScale;
        } else {
            x = layoutX(clkCfg.x, 116, 22, clkCfg.scale, guiScale);
            y = layoutY(clkCfg.y, 22, clkCfg.scale, guiScale);
        }

        drawHudPill(x, y, timeStr, 6, padX, padY, clkCfg.scale);
    }

    private static void renderPotions(ClientPlayerEntity player, FluxConfig.PotionEffectsConfig pCfg, float guiScale) {
        float x = layoutX(pCfg.x, 110, 60, pCfg.scale, guiScale);
        float y = layoutY(pCfg.y, 60, pCfg.scale, guiScale);
        Collection<StatusEffectInstance> effects = player.getStatusEffects();
        if (effects.isEmpty()) return;

        float widgetScale = widgetScale(pCfg.scale);
        float curY = y;
        for (StatusEffectInstance eff : effects) {
            int duration = eff.getDuration();
            int seconds = (duration / 20) % 60;
            int minutes = (duration / 20) / 60;
            String timeStr = String.format("%d:%02d", minutes, seconds);
            String name = eff.getEffectType().value().getName().getString();
            int amp = eff.getAmplifier();
            if (amp > 0) name += " " + (amp + 1);
            String text = name + " | " + timeStr;
            drawHudPill(x, curY, text, 6, 6f * guiScale, 3.5f * guiScale, pCfg.scale);
            curY += 26f * guiScale * widgetScale;
        }
    }

    private static void renderKeystrokes(MinecraftClient mc, FluxConfig.KeystrokesConfig ksCfg, float guiScale, float dt) {
        float widgetScale = widgetScale(ksCfg.scale);
        float previousFontScale = hudFontScale;
        hudFontScale *= widgetScale;

        try {
        boolean pressedW = isInputDown(mc, mc.options.forwardKey);
        boolean pressedA = isInputDown(mc, mc.options.leftKey);
        boolean pressedS = isInputDown(mc, mc.options.backKey);
        boolean pressedD = isInputDown(mc, mc.options.rightKey);
        boolean pressedLmb = isInputDown(mc, mc.options.attackKey);
        boolean pressedRmb = isInputDown(mc, mc.options.useKey);
        boolean pressedSpace = isInputDown(mc, mc.options.jumpKey);

        animW = smooth(animW, pressedW ? 1f : 0f, dt, 24f);
        animA = smooth(animA, pressedA ? 1f : 0f, dt, 24f);
        animS = smooth(animS, pressedS ? 1f : 0f, dt, 24f);
        animD = smooth(animD, pressedD ? 1f : 0f, dt, 24f);
        animLmb = smooth(animLmb, pressedLmb ? 1f : 0f, dt, 24f);
        animRmb = smooth(animRmb, pressedRmb ? 1f : 0f, dt, 24f);
        animSpace = smooth(animSpace, pressedSpace ? 1f : 0f, dt, 24f);

        float keySize = Math.min(26f * guiScale * widgetScale,
                Math.min((viewportH - 28f) / 4f, (viewportW - 28f) / 3.5f));
        float gap = keySize * 3f / 26f;
        float round = 6f * guiScale * widgetScale;
        float totalW = keySize * 3f + gap * 2f;
        float keyRowsH = keySize * 3f + gap * 2f + (ksCfg.showSpace ? gap + keySize * 14f / 26f : 0f);
        float x = layoutX(ksCfg.x, totalW / guiScale, keyRowsH / guiScale, 1f, guiScale);
        float y = layoutY(ksCfg.y, keyRowsH / guiScale, 1f, guiScale);
        float[] position = claimRect(x, y, totalW, keyRowsH);
        x = position[0];
        y = position[1];

        // Row 1: [W]
        drawKeyCap(x + keySize + gap, y, keySize, keySize, round, "W", animW);

        // Row 2: [A] [S] [D]
        float r2Y = y + keySize + gap;
        drawKeyCap(x, r2Y, keySize, keySize, round, "A", animA);
        drawKeyCap(x + keySize + gap, r2Y, keySize, keySize, round, "S", animS);
        drawKeyCap(x + (keySize + gap) * 2f, r2Y, keySize, keySize, round, "D", animD);

        // Row 3: [LMB] [RMB]
        float r3Y = r2Y + keySize + gap;
        float mouseBtnW = (keySize * 3f + gap * 2f - gap) / 2f;
        int lCps = CpsTracker.getLeftCps();
        int rCps = CpsTracker.getRightCps();
        drawKeyCap(x, r3Y, mouseBtnW, keySize, round, ksCfg.showCps ? (lCps + " CPS") : "LMB", animLmb);
        drawKeyCap(x + mouseBtnW + gap, r3Y, mouseBtnW, keySize, round, ksCfg.showCps ? (rCps + " CPS") : "RMB", animRmb);

        // Row 4: [SPACE]
        if (ksCfg.showSpace) {
            float r4Y = r3Y + keySize + gap;
            drawKeyCap(x, r4Y, totalW, keySize * 14f / 26f, round * 2f / 3f, "", animSpace);
        }
        } finally {
            hudFontScale = previousFontScale;
        }
    }

    /**
     * Read Minecraft's action state first, then fall back to GLFW's physical
     * state for the action's current binding. This keeps the keystrokes widget
     * accurate when another input handler clears KeyBinding's pressed flag.
     */
    private static boolean isInputDown(MinecraftClient mc, KeyBinding binding) {
        if (binding.isPressed()) return true;
        if (mc.getWindow() == null) return false;

        long window = mc.getWindow().getHandle();
        if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) return false;

        InputUtil.Key boundKey = InputUtil.fromTranslationKey(binding.getBoundKeyTranslationKey());
        if (boundKey == null || boundKey == InputUtil.UNKNOWN_KEY) return false;

        if (boundKey.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, boundKey.getCode()) == GLFW.GLFW_PRESS;
        }
        return GLFW.glfwGetKey(window, boundKey.getCode()) == GLFW.GLFW_PRESS;
    }

    private static void drawKeyCap(float x, float y, float w, float h, float r, String label, float anim) {
        float p = clamp01(anim);

        // Micro drop shadow
        fillRect(x - 2f, y + 2f, w + 4f, h + 4f, r + 2f, new float[]{0.01f, 0.02f, 0.04f, 0.28f});

        float[] bg = lerp(new float[]{0.045f, 0.065f, 0.10f, 0.82f}, WHITE, p);
        float[] border = lerp(withAlpha(WHITE, 0.22f), WHITE, p);
        float[] textCol = lerp(WHITE, DARK_TEXT, p);

        fillRect(x, y, w, h, r, bg);
        strokeRect(x, y, w, h, r, 1.0f, border);
        if (label == null || label.isEmpty() || label.equals("—")) {
            // Draw clean porcelain horizontal vector bar for Spacebar (zero question marks)
            float barW = Math.max(16f, w * 0.45f);
            float barH = Math.max(2f, 2.5f * (h / 14f));
            float barX = x + (w - barW) / 2f;
            float barY = y + (h - barH) / 2f;
            fillRect(barX, barY, barW, barH, barH / 2f, textCol);
        } else {
            textBox(label, x, y, w, h, 6, textCol, true, true);
        }
    }

    private static void drawHudPill(float x, float y, String text, int fontIdx, float padX, float padY, float configuredScale) {
        float previousFontScale = hudFontScale;
        float compactScale = widgetScale(configuredScale);
        hudFontScale *= compactScale;
        try {
            padX = Math.max(padX * compactScale, 10f * compactScale);
            padY = Math.max(padY * compactScale, 5f * compactScale);
            float[] sz = textSize(text, fontIdx);
            float w = sz[0] + padX * 2f;
            float h = sz[1] + padY * 2f;
            float r = Math.min(7f * compactScale, h / 3f);

            float[] position = claimRect(x, y, w, h);
            x = position[0];
            y = position[1];

            // Multi-tier diffused ambient drop shadow (matching Scoreboard & HUD cards)
            fillRect(x - 3f, y + 1f, w + 6f, h + 5f, r + 3f, new float[]{0.01f, 0.02f, 0.04f, 0.14f});
            fillRect(x - 2f, y + 2f, w + 4f, h + 4f, r + 2f, new float[]{0.01f, 0.02f, 0.04f, 0.22f});
            fillRect(x - 1f, y + 2f, w + 2f, h + 2f, r + 1f, new float[]{0.01f, 0.02f, 0.04f, 0.32f});
            // Obsidian Cyber-Glass background (matching Scoreboard: 0xB80B1019)
            fillRect(x, y, w, h, r, new float[]{0.045f, 0.065f, 0.10f, 0.82f});
            // Specular hairline border (matching Scoreboard: 0x22FFFFFF)
            strokeRect(x, y, w, h, r, 1.0f, withAlpha(WHITE, 0.22f));
            text(text, x + padX, y + padY, fontIdx, WHITE);
        } finally {
            hudFontScale = previousFontScale;
        }
    }

    private static float widgetScale(float configuredScale) {
        return HUD_COMPACT_SCALE * Math.max(0.6f, Math.min(2.5f, configuredScale));
    }

    private static float layoutX(int configuredX, float itemWidth, float itemHeight,
                                 float configuredScale, float guiScale) {
        int width = Math.round(viewportW / guiScale);
        float dimensionScale = widgetScale(configuredScale) / widgetScale(1f);
        return FluxHudLayout.resolveX(FluxConfigManager.get(), configuredX,
                Math.max(1, Math.round(itemWidth * dimensionScale)), width) * guiScale;
    }

    private static float layoutY(int configuredY, float itemHeight, float configuredScale, float guiScale) {
        int height = Math.round(viewportH / guiScale);
        float dimensionScale = widgetScale(configuredScale) / widgetScale(1f);
        return FluxHudLayout.resolveY(FluxConfigManager.get(), configuredY,
                Math.max(1, Math.round(itemHeight * dimensionScale)), height) * guiScale;
    }

    private static float[] claimRect(float x, float y, float w, float h) {
        x = Math.max(2f, Math.min(x, viewportW - w - 2f));
        y = Math.max(2f, Math.min(y, viewportH - h - 2f));
        // Preserve a visible gap between badges; prefer moving downward, or upward
        // if a badge near the bottom has no room.
        for (int pass = 0; pass <= occupied.size(); pass++) {
            boolean moved = false;
            for (float[] rect : occupied) {
                if (x < rect[0] + rect[2] + HUD_WIDGET_GAP && x + w + HUD_WIDGET_GAP > rect[0]
                        && y < rect[1] + rect[3] + HUD_WIDGET_GAP && y + h + HUD_WIDGET_GAP > rect[1]) {
                    float below = rect[1] + rect[3] + HUD_WIDGET_GAP;
                    float above = rect[1] - h - HUD_WIDGET_GAP;
                    if (below + h <= viewportH - 2f) {
                        y = below;
                    } else if (above >= 2f) {
                        y = above;
                    }
                    moved = true;
                    break;
                }
            }
            if (!moved) break;
        }
        occupied.add(new float[]{x, y, w, h});
        return new float[]{x, y};
    }
}
