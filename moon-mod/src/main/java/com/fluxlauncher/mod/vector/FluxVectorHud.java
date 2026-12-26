package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.SessionStatsManager;
import com.fluxlauncher.mod.hud.CpsTracker;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.Window;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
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

    // Tactile keystroke animation states (0.0 = idle, 1.0 = pressed)
    private static float animW = 0f, animA = 0f, animS = 0f, animD = 0f;
    private static float animLmb = 0f, animRmb = 0f, animSpace = 0f;
    private static final List<float[]> occupied = new ArrayList<>();
    private static int viewportW, viewportH;

    // Performance Graph Ring Buffer
    private static final int PERF_SAMPLES = 80;
    private static final float[] perfFrameMs = new float[PERF_SAMPLES];
    private static int perfHead = 0;

    // Cached resolved item icon Identifiers to avoid per-frame ResourceManager lookups
    private static final java.util.Map<String, Identifier> ITEM_ICON_TEX_CACHE = new java.util.HashMap<>();
    private static final Identifier MISSING_ICON_SENTINEL = Identifier.of("fluxmod", "__missing__");

    public static void render(float dt, int fbW, int fbH) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.options.hudHidden) return;
        // Never render in-game HUD over menus/screens (only in gameplay or chat)
        if (mc.currentScreen != null && !(mc.currentScreen instanceof ChatScreen)) return;
        // Hide only when the F3 debug text screen is open (keep HUD visible for F3+B hitboxes, etc.)
        if (mc.debugHudEntryList != null && mc.debugHudEntryList.isF3Enabled()) return;

        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled) return;

        Window w = mc.getWindow();
        if (w == null) return;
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
            float dtMs = Math.max(0.1f, Math.min(100f, dt * 1000f));
            perfFrameMs[perfHead] = dtMs;
            perfHead = (perfHead + 1) % PERF_SAMPLES;

            hudFontScale = Math.min(2.4f, Math.max(0.90f, guiScale * 0.55f));
            ox = 0;
            oy = 0;
            scale = 1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = 1f;

            // 1. Live FPS & Frametime Counter
            if (cfg.fps.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.fps.scale) / 2f));
                renderFps(mc, cfg.fps, guiScale);
            }

            // 2. CPS Counter (LMB / RMB)
            if (cfg.cps.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.cps.scale) / 2f));
                renderCps(cfg.cps, guiScale);
            }

            // 3. Coordinates & Direction
            if (cfg.coords.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.coords.scale) / 2f));
                renderCoords(mc.player, cfg.coords, guiScale);
            }

            // 4. Ping & Server Latency
            if (cfg.ping.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.ping.scale) / 2f));
                renderPing(mc, cfg.ping, guiScale);
            }

            // 5. Tactile Keystrokes HUD
            if (cfg.keystrokes.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.keystrokes.scale) / 2f));
                renderKeystrokes(mc, cfg.keystrokes, guiScale, dt);
            }

            // 6. Unified Dynamic-Island Notch (Time, Timer, Alerts & Music handoff)
            if (cfg.notch != null && cfg.notch.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.notch.scale) / 2f));
                FluxVectorNotch.render(mc, guiScale, fbW, dt);
            } else if (cfg.clock.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.clock.scale) / 2f));
                renderClock(cfg.clock, cfg.fps, guiScale, fbW);
            }

            // 7. Armor & Durability Status (Actual Item Icons)
            if (cfg.armor.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.armor.scale) / 2f));
                renderArmor(mc.player, cfg.armor, guiScale);
            }

            // 8. Active Potion Effects
            if (cfg.potionEffects.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.potionEffects.scale) / 2f));
                renderPotions(mc.player, cfg.potionEffects, guiScale);
            }

            // 8b. Smoked-Glass Performance Graph
            if (cfg.perfGraph != null && cfg.perfGraph.enabled) {
                hudFontScale = Math.min(2.4f, Math.max(0.85f, guiScale * clampModScale(cfg.perfGraph.scale) / 2f));
                renderPerfGraph(mc, cfg.perfGraph, guiScale, fbW, fbH);
            }

            // 8c. Toggle Sprint / Sneak Indicator
            if (cfg.movement.showHudIndicator && ((cfg.movement.toggleSprint && cfg.movement.sprintActive)
                    || (cfg.movement.toggleSneak && cfg.movement.sneakActive))) {
                hudFontScale = Math.min(2.4f, Math.max(0.85f, guiScale * 0.55f));
                renderMovementIndicator(cfg.movement, guiScale);
            }

            // 8e. Block Inspector
            if (cfg.blockInspector != null && cfg.blockInspector.enabled) {
                hudFontScale = Math.min(2.4f, Math.max(0.85f, guiScale * 0.55f));
                renderBlockInspector(mc, cfg.blockInspector, guiScale);
            }

            // 8f. Session Stats
            if (cfg.sessionStats != null && cfg.sessionStats.enabled && cfg.sessionStats.showInHud) {
                hudFontScale = Math.min(2.4f, Math.max(0.85f, guiScale * 0.55f));
                renderSessionStats(cfg.sessionStats, guiScale, fbW, fbH);
            }

            // 8g. Waypoints 2D Markers
            if (cfg.waypoints != null && cfg.waypoints.enabled) {
                hudFontScale = Math.min(2.2f, Math.max(0.85f, guiScale * 0.5f));
                renderWaypoints(mc.player, cfg.waypoints, guiScale, fbW, fbH);
            }

            // 8h. Combo Counter
            if (cfg.combo != null && cfg.combo.enabled) {
                int c = com.fluxlauncher.mod.feature.CombatStatsManager.getCombo();
                if (c > 0) {
                    hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.combo.scale) / 2f));
                    drawHudPill(cfg.combo.x * guiScale, cfg.combo.y * guiScale, c + "x Combo", 2, 5f * guiScale, 3f * guiScale);
                }
            }

            // 8i. Reach Display
            if (cfg.reach != null && cfg.reach.enabled && com.fluxlauncher.mod.feature.CombatStatsManager.hasRecentReach()) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.reach.scale) / 2f));
                String rTxt = String.format(java.util.Locale.US, "%.2f blocks", com.fluxlauncher.mod.feature.CombatStatsManager.getLastReach());
                drawHudPill(cfg.reach.x * guiScale, cfg.reach.y * guiScale, rTxt, 2, 5f * guiScale, 3f * guiScale);
            }

            // 8j. Speed / BPS Meter
            if (cfg.bps != null && cfg.bps.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.bps.scale) / 2f));
                double speed = com.fluxlauncher.mod.feature.CombatStatsManager.getSpeedBps(mc, cfg.bps.includeVertical);
                String sTxt = String.format(java.util.Locale.US, "%.2f BPS", speed);
                drawHudPill(cfg.bps.x * guiScale, cfg.bps.y * guiScale, sTxt, 2, 5f * guiScale, 3f * guiScale);
            }

            // 8k. Biome Badge
            if (cfg.biome != null && cfg.biome.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.biome.scale) / 2f));
                String bTxt = com.fluxlauncher.mod.feature.CombatStatsManager.getCurrentBiomeName(mc);
                drawHudPill(cfg.biome.x * guiScale, cfg.biome.y * guiScale, bTxt, 2, 5f * guiScale, 3f * guiScale);
            }

            // 8l. Arrow / Pearl / Totem Item Counter
            if (cfg.itemCounter != null && cfg.itemCounter.enabled) {
                hudFontScale = Math.min(2.8f, Math.max(0.85f, guiScale * clampModScale(cfg.itemCounter.scale) / 2f));
                renderItemCounter(mc.player, cfg.itemCounter, guiScale);
            }

            // 9. Crisp Hardware Vector Crosshair (always visible in 1st person, F5 third person, and Freelook)
            boolean freelookActive = com.fluxlauncher.mod.feature.FreelookManager.isActive();
            if (cfg.crosshair != null && (cfg.crosshair.enabled || freelookActive)
                    && mc.currentScreen == null && !FluxVectorOverlay.visible && !FluxVectorNotch.isExpanded()) {
                renderVectorCrosshair(mc, cfg.crosshair, fbW, fbH, guiScale, dt);
            }

            // 10. High-DPI Smooth Vector Notification Toasts (shown in Notch when Notch is enabled)
            if (cfg.notch == null || !cfg.notch.enabled) {
                renderVectorToasts(guiScale, fbW);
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

    private static void renderVectorToasts(float guiScale, int fbW) {
        com.fluxlauncher.mod.feature.FluxToastManager.ToastItem toast = com.fluxlauncher.mod.feature.FluxToastManager.getCurrentToast();
        if (toast == null) return;

        long elapsed = System.currentTimeMillis() - toast.createdAt;
        if (elapsed >= toast.durationMs) return;

        // Smooth quintic ease-out enter (280ms) & smooth ease-in-out exit (240ms)
        float anim = 1.0f;
        if (elapsed < 280L) {
            float t = elapsed / 280.0f;
            float inv = 1.0f - t;
            anim = 1.0f - inv * inv * inv * inv * inv;
        } else if (elapsed > toast.durationMs - 240L) {
            float t = Math.max(0.0f, (toast.durationMs - elapsed) / 240.0f);
            anim = t * t * (3.0f - 2.0f * t);
        }

        float savedAlpha = gAlpha;
        float savedFontScale = hudFontScale;
        try {
            gAlpha = clamp01(anim);
            hudFontScale = Math.min(2.6f, Math.max(0.95f, guiScale * 0.56f));

            float[] titleSz = textSize(toast.title, 4);
            float[] subSz = textSize(toast.subtitle, 2);
            float contentW = Math.max(titleSz[0], subSz[0]);
            float padX = 12f * guiScale;
            float iconSize = 18f * guiScale;
            float toastW = Math.min(fbW - 24f * guiScale, Math.max(190f * guiScale, contentW + iconSize + padX * 2.6f));
            float toastH = 42f * guiScale;

            float targetX = fbW - toastW - 14f * guiScale;
            float startX = fbW + 24f * guiScale;
            float x = startX + (targetX - startX) * anim;
            float y = 14f * guiScale + (1.0f - anim) * 4f * guiScale;

            drawGlassSurface(x, y, toastW, toastH, 8f * guiScale, 0f, 0f);

            float ix = x + padX;
            float iy = y + (toastH - iconSize) * 0.5f - 1f * guiScale;
            if (toast.title != null && toast.title.contains("Moon Coins") && dl != null) {
                float r = iconSize * 0.5f;
                float cxCoin = ix + r;
                float cyCoin = iy + r;
                dl.addCircleFilled(cxCoin, cyCoin, r, col(new float[]{0.96f, 0.78f, 0.22f, 0.96f}), 24);
                dl.addCircle(cxCoin, cyCoin, r * 0.78f, col(new float[]{1.0f, 0.92f, 0.55f, 0.90f}), 24, Math.max(1f, 1.4f * guiScale));
                dl.addCircleFilled(cxCoin + r * 0.08f, cyCoin, r * 0.36f, col(new float[]{0.14f, 0.11f, 0.05f, 0.85f}), 16);
                dl.addCircleFilled(cxCoin + r * 0.22f, cyCoin, r * 0.28f, col(new float[]{0.96f, 0.78f, 0.22f, 0.96f}), 16);
            } else {
                int iconTex = FluxTextureHelper.getSmoothTextureId(toast.icon);
                if (iconTex != 0 && dl != null) {
                    dl.addImage((long) iconTex, ix, iy, ix + iconSize, iy + iconSize, 0f, 0f, 1f, 1f, col(withAlpha(WHITE, 0.95f)));
                }
            }

            float tx = x + padX + iconSize + 9f * guiScale;
            text(toast.title, tx, y + 7.5f * guiScale, 4, COLOR_TEXT_PRIMARY);
            text(toast.subtitle, tx, y + 22.5f * guiScale, 2, COLOR_TEXT_SECONDARY);

            // Sleek rounded duration bar along bottom
            float progress = Math.max(0.0f, 1.0f - ((float) elapsed / (float) toast.durationMs));
            if (progress > 0.01f) {
                float barX = x + padX;
                float barY = y + toastH - 4.5f * guiScale;
                float barMaxW = toastW - padX * 2f;
                fillRect(barX, barY, barMaxW, 2f * guiScale, 1f * guiScale, withAlpha(WHITE, 0.10f));
                fillRect(barX, barY, Math.max(2f, barMaxW * progress), 2f * guiScale, 1f * guiScale, withAlpha(WHITE, 0.65f));
            }
        } finally {
            gAlpha = savedAlpha;
            hudFontScale = savedFontScale;
        }
    }

    private static float clampModScale(float s) {
        return Float.isNaN(s) || s <= 0f ? 1.0f : Math.max(0.6f, Math.min(1.8f, s));
    }

    private static void renderFps(MinecraftClient mc, FluxConfig.FpsConfig fpsCfg, float guiScale) {
        float x = fpsCfg.x * guiScale;
        float y = fpsCfg.y * guiScale;
        int fps = mc.getCurrentFps();
        String text = fps + " FPS";
        if (fpsCfg.showFrameTime && fps > 0) {
            float ms = 1000.0f / fps;
            text += String.format(" | %.1fms", ms);
        }
        drawHudPill(x, y, text, 2, 5f * guiScale, 3f * guiScale);
    }

    private static void renderCps(FluxConfig.CpsConfig cpsCfg, float guiScale) {
        float x = cpsCfg.x * guiScale;
        float y = cpsCfg.y * guiScale;
        int lmb = CpsTracker.getLeftCps();
        int rmb = CpsTracker.getRightCps();
        String text = cpsCfg.showRmb ? (lmb + " | " + rmb + " CPS") : (lmb + " CPS");
        drawHudPill(x, y, text, 2, 5f * guiScale, 3f * guiScale);
    }

    private static void renderCoords(ClientPlayerEntity player, FluxConfig.CoordsConfig cCfg, float guiScale) {
        float x = cCfg.x * guiScale;
        float y = cCfg.y * guiScale;
        int px = MathHelper.floor(player.getX());
        int py = MathHelper.floor(player.getY());
        int pz = MathHelper.floor(player.getZ());
        String text = "X: " + px + "  Y: " + py + "  Z: " + pz;
        if (cCfg.showDirection) {
            String dir = player.getHorizontalFacing().asString().toUpperCase();
            text += " | " + dir;
        }
        drawHudPill(x, y, text, 2, 5f * guiScale, 3f * guiScale);
    }

    private static void renderPing(MinecraftClient mc, FluxConfig.PingConfig pCfg, float guiScale) {
        float x = pCfg.x * guiScale;
        float y = pCfg.y * guiScale;
        int ping = 0;
        try {
            if (mc.getNetworkHandler() != null && mc.player != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                if (entry != null) ping = Math.max(0, entry.getLatency());
            }
        } catch (Throwable ignored) {}

        ServerInfo sInfo = mc.getCurrentServerEntry();
        String sName = resolveServerLabel(sInfo);
        String text = (ping > 0 ? ping + "ms | " : "") + sName;
        drawHudPill(x, y, text, 2, 5f * guiScale, 3f * guiScale);
    }

    public static String resolveServerLabel(ServerInfo sInfo) {
        if (sInfo == null) return "Singleplayer";
        String name = sInfo.name != null ? sInfo.name.trim() : "";
        if (name.isEmpty() || "Minecraft Server".equalsIgnoreCase(name)) {
            String addr = sInfo.address != null ? sInfo.address.trim() : "";
            if (addr.endsWith(":25565")) addr = addr.substring(0, addr.length() - 6);
            return addr.isEmpty() ? "Multiplayer" : addr;
        }
        return name;
    }

    private static void renderClock(FluxConfig.ClockConfig clkCfg, FluxConfig.FpsConfig fpsCfg, float guiScale, int fbW) {
        // When Music Notch is active, let it expand in place of the idle Notch pill
        if (com.fluxlauncher.mod.music.FluxMusicManager.isPlaying()
                || com.fluxlauncher.mod.music.FluxMusicManager.isPaused()
                || com.fluxlauncher.mod.music.FluxMusicManager.isLoading()) {
            return;
        }
        // When a toast notification is active, show it inside the expanded top-center Notch instead of duplicating
        if (com.fluxlauncher.mod.feature.FluxToastManager.getCurrentToast() != null) {
            return;
        }
        String timeStr = LocalTime.now().format(TIME_FMT);
        float padX = 8f * guiScale;
        float padY = 3.5f * guiScale;
        float[] sz = textSize(timeStr, 2);
        float pillW = sz[0] + padX * 2f;

        float x = (fbW - pillW) * 0.5f;
        float y = 8f * guiScale;
        drawHudPill(x, y, timeStr, 2, padX, padY);
    }

    private static void renderArmor(ClientPlayerEntity player, FluxConfig.ArmorConfig aCfg, float guiScale) {
        float effScale = Math.max(1.25f, guiScale * clampModScale(aCfg.scale));
        float x = aCfg.x * guiScale;
        float y = aCfg.y * guiScale;

        List<ItemStack> items = new ArrayList<>(5);
        EquipmentSlot[] slots = {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };
        for (EquipmentSlot slot : slots) {
            ItemStack st = player.getEquippedStack(slot);
            if (!st.isEmpty()) items.add(st);
        }
        if (aCfg.showOffhand) {
            ItemStack off = player.getOffHandStack();
            if (!off.isEmpty()) items.add(off);
        }
        if (items.isEmpty()) return;

        float iconSize = 14f * effScale;
        float pad = 5f * effScale;
        float rowH = iconSize + pad * 1.4f;
        float gap = 4f * effScale;

        if (aCfg.horizontal) {
            float slotW = iconSize + pad * 2f;
            float totalW = items.size() * slotW + (items.size() - 1) * gap;
            float totalH = rowH + (aCfg.showDurabilityText ? 10f * effScale : 0f);
            float[] pos = claimRect(x, y, totalW, totalH);
            float curX = pos[0];
            for (ItemStack st : items) {
                float r = Math.min(RADIUS_HUD_WIDGET * effScale, totalH * 0.35f);
                drawGlassSurface(curX, pos[1], slotW, totalH, r, 0f, 0f);
                drawItemIcon(st, curX + pad, pos[1] + pad * 0.7f, iconSize);
                if (st.isDamageable()) {
                    float ratio = Math.max(0f, Math.min(1f, (st.getMaxDamage() - st.getDamage()) / (float) st.getMaxDamage()));
                    if (aCfg.showDurabilityText) {
                        textBox(Math.round(ratio * 100f) + "%", curX, pos[1] + iconSize + pad, slotW, 10f * effScale, 2, COLOR_TEXT_PRIMARY, true, true);
                    }
                    float barW = slotW - pad * 1.6f;
                    fillRect(curX + pad * 0.8f, pos[1] + totalH - 3f, barW, 2f, 1f, new float[]{0f, 0f, 0f, 0.45f});
                    fillRect(curX + pad * 0.8f, pos[1] + totalH - 3f, barW * ratio, 2f, 1f, durabilityColor(ratio));
                } else if (aCfg.showDurabilityText) {
                    textBox("x" + st.getCount(), curX, pos[1] + iconSize + pad, slotW, 10f * effScale, 2, COLOR_TEXT_PRIMARY, true, true);
                }
                curX += slotW + gap;
            }
        } else {
            float boxW = iconSize + pad * 2f + (aCfg.showDurabilityText ? 34f * effScale : 0f);
            float totalH = items.size() * rowH + (items.size() - 1) * gap;
            float[] pos = claimRect(x, y, boxW, totalH);
            float curY = pos[1];
            for (ItemStack st : items) {
                float r = Math.min(RADIUS_HUD_WIDGET * effScale, rowH * 0.35f);
                drawGlassSurface(pos[0], curY, boxW, rowH, r, 0f, 0f);
                drawItemIcon(st, pos[0] + pad, curY + (rowH - iconSize) * 0.5f, iconSize);
                if (st.isDamageable()) {
                    float ratio = Math.max(0f, Math.min(1f, (st.getMaxDamage() - st.getDamage()) / (float) st.getMaxDamage()));
                    if (aCfg.showDurabilityText) {
                        textBox(Math.round(ratio * 100f) + "%", pos[0] + iconSize + pad * 1.4f, curY, boxW - iconSize - pad * 2f, rowH, 2, COLOR_TEXT_PRIMARY, false, true);
                    }
                    float barX = pos[0] + iconSize + pad * 1.4f;
                    float barW = boxW - (barX - pos[0]) - pad;
                    if (barW > 6f) {
                        fillRect(barX, curY + rowH - 4f, barW, 2f, 1f, new float[]{0f, 0f, 0f, 0.45f});
                        fillRect(barX, curY + rowH - 4f, barW * ratio, 2f, 1f, durabilityColor(ratio));
                    }
                } else if (aCfg.showDurabilityText) {
                    textBox("x" + st.getCount(), pos[0] + iconSize + pad * 1.4f, curY, boxW - iconSize - pad * 2f, rowH, 2, COLOR_TEXT_PRIMARY, false, true);
                }
                curY += rowH + gap;
            }
        }
    }

    private static void drawItemIcon(ItemStack stack, float x, float y, float size) {
        if (dl == null || stack == null || stack.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        Identifier itemId = Registries.ITEM.getId(stack.getItem());
        String path = itemId.getPath();

        if ("shield".equals(path)) {
            // Crisp vector shield icon (since shield uses a 3D entity model, not textures/item/shield.png)
            float cx = x + size * 0.5f;
            float top = y + size * 0.12f;
            float mid = y + size * 0.56f;
            float bot = y + size * 0.90f;
            float hw = size * 0.36f;
            dl.addQuadFilled(cx - hw, top, cx + hw, top, cx + hw * 0.85f, mid, cx - hw * 0.85f, mid, col(new float[]{0.55f, 0.58f, 0.64f, 0.95f}));
            dl.addTriangleFilled(cx - hw * 0.85f, mid, cx + hw * 0.85f, mid, cx, bot, col(new float[]{0.45f, 0.48f, 0.54f, 0.95f}));
            dl.addLine(cx - hw, top, cx + hw, top, col(WHITE), 1.3f);
            dl.addLine(cx + hw, top, cx + hw * 0.85f, mid, col(WHITE), 1.3f);
            dl.addLine(cx + hw * 0.85f, mid, cx, bot, col(WHITE), 1.3f);
            dl.addLine(cx, bot, cx - hw * 0.85f, mid, col(WHITE), 1.3f);
            dl.addLine(cx - hw * 0.85f, mid, cx - hw, top, col(WHITE), 1.3f);
            return;
        }

        String texName = switch (path) {
            case "crossbow" -> "crossbow_standby";
            case "compass" -> "compass_16";
            case "clock" -> "clock_00";
            default -> path;
        };

        Identifier resolved = ITEM_ICON_TEX_CACHE.get(path);
        if (resolved == null && mc != null && mc.getResourceManager() != null) {
            Identifier itemTex = Identifier.of(itemId.getNamespace(), "textures/item/" + texName + ".png");
            Identifier blockTex = Identifier.of(itemId.getNamespace(), "textures/block/" + path + ".png");
            if (mc.getResourceManager().getResource(itemTex).isPresent()) {
                resolved = itemTex;
            } else if (mc.getResourceManager().getResource(blockTex).isPresent()) {
                resolved = blockTex;
            } else {
                resolved = MISSING_ICON_SENTINEL;
            }
            ITEM_ICON_TEX_CACHE.put(path, resolved);
        }
        int glTex = (resolved != null && resolved != MISSING_ICON_SENTINEL) ? FluxTextureHelper.getPixelTextureId(resolved) : 0;
        if (glTex != 0) {
            dl.addImage((long) glTex, x, y, x + size, y + size, 0f, 0f, 1f, 1f, col(WHITE));
        } else {
            fillRect(x + 1.5f, y + 1.5f, size - 3f, size - 3f, 3f, new float[]{1f, 1f, 1f, 0.10f});
            strokeRect(x + 1.5f, y + 1.5f, size - 3f, size - 3f, 3f, 1.2f, COLOR_TEXT_PRIMARY);
            String tag = path.length() >= 2 ? path.substring(0, 2).toUpperCase() : path.toUpperCase();
            textBox(tag, x, y, size, size, 2, COLOR_TEXT_PRIMARY, true, true);
        }
    }

    private static float[] durabilityColor(float ratio) {
        if (ratio > 0.55f) return new float[]{0.88f, 0.92f, 0.95f, 0.95f};
        if (ratio > 0.25f) return new float[]{0.95f, 0.78f, 0.35f, 0.95f};
        return new float[]{0.95f, 0.38f, 0.38f, 0.95f};
    }

    private static void renderPerfGraph(MinecraftClient mc, FluxConfig.PerformanceGraphConfig pCfg, float guiScale, int fbW, int fbH) {
        float eff = Math.max(1.25f, guiScale * clampModScale(pCfg.scale));
        float w = 138f * eff;
        float h = 58f * eff;
        float x = pCfg.x > 0 ? pCfg.x * guiScale : (fbW - w - 10f * eff);
        float y = pCfg.y > 0 ? pCfg.y * guiScale : (fbH - h - 10f * eff);
        float[] pos = claimRect(x, y, w, h);
        x = pos[0];
        y = pos[1];

        drawGlassSurface(x, y, w, h, 7f, 0f, 0f);
        int fps = mc.getCurrentFps();
        float lastMs = perfFrameMs[(perfHead - 1 + PERF_SAMPLES) % PERF_SAMPLES];
        String hdr = String.format("PERF  %d FPS  %.1fms", fps, lastMs);
        text(hdr, x + 8f * eff, y + 5f * eff, 2, COLOR_TEXT_PRIMARY);

        float gx = x + 6f * eff;
        float gy = y + 20f * eff;
        float gw = w - 12f * eff;
        float gh = h - 26f * eff;
        fillRect(gx, gy, gw, gh, 4f, new float[]{0f, 0f, 0f, 0.28f});
        line(gx, gy + gh * 0.5f, gx + gw, gy + gh * 0.5f, 1f, withAlpha(WHITE, 0.08f));

        if (dl != null && gw > 10f && gh > 8f) {
            dl.pathClear();
            float maxMs = 33.3f;
            for (int i = 0; i < PERF_SAMPLES; i++) {
                int idx = (perfHead + i) % PERF_SAMPLES;
                float ms = Math.min(maxMs, Math.max(1f, perfFrameMs[idx]));
                float px = gx + (i / (float) (PERF_SAMPLES - 1)) * gw;
                float py = gy + gh - (ms / maxMs) * (gh - 4f) - 2f;
                dl.pathLineTo(px, py);
            }
            dl.pathStroke(col(withAlpha(WHITE, 0.88f)), 0, Math.max(1.2f, 1.4f * (eff * 0.7f)));
        }
    }

    private static void renderScoreboard(MinecraftClient mc, FluxConfig.ScoreboardTabConfig sCfg, float guiScale, int fbW, int fbH) {
        if (mc.world == null) return;
        Scoreboard sb = mc.world.getScoreboard();
        ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (obj == null) return;

        List<ScoreboardEntry> entries = sb.getScoreboardEntries(obj).stream()
                .filter(e -> !e.hidden())
                .sorted(Comparator.comparingInt(ScoreboardEntry::value).reversed()
                        .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER))
                .limit(15)
                .toList();
        if (entries.isEmpty()) return;

        String title = stripMcFormatting(obj.getDisplayName().getString());
        float eff = Math.max(1.2f, guiScale * 0.85f);
        float padX = 10f * eff;
        float rowH = 14f * eff;
        float maxRowW = textSize(title, 4)[0];

        List<String> names = new ArrayList<>(entries.size());
        List<String> scores = new ArrayList<>(entries.size());
        for (ScoreboardEntry e : entries) {
            Team team = sb.getScoreHolderTeam(e.owner());
            String name = stripMcFormatting(Team.decorateName(team, e.name()).getString());
            String score = sCfg.hideNumbers ? "" : String.valueOf(e.value());
            names.add(name);
            scores.add(score);
            float w = textSize(name, 2)[0] + (score.isEmpty() ? 0f : textSize("  " + score, 2)[0]);
            if (w > maxRowW) maxRowW = w;
        }

        float boxW = Math.max(120f * eff, maxRowW + padX * 2f);
        float headerH = 20f * eff;
        float boxH = headerH + entries.size() * rowH + 6f * eff;
        float x = sCfg.x >= 0 ? sCfg.x * guiScale : (fbW - boxW - 10f * eff);
        float y = sCfg.y >= 0 ? sCfg.y * guiScale : (fbH - boxH) * 0.5f;
        x = Math.max(2f, Math.min(x, fbW - boxW - 2f));
        y = Math.max(2f, Math.min(y, fbH - boxH - 2f));

        drawGlassSurface(x, y, boxW, boxH, 8f, 0f, 0f);
        textBox(title, x, y + 2f * eff, boxW, headerH, 4, COLOR_TEXT_PRIMARY, true, true);
        line(x + 6f * eff, y + headerH, x + boxW - 6f * eff, y + headerH, 1f, withAlpha(WHITE, 0.14f));

        float curY = y + headerH + 3f * eff;
        for (int i = 0; i < names.size(); i++) {
            text(names.get(i), x + padX, curY, 2, COLOR_TEXT_SECONDARY);
            if (!scores.get(i).isEmpty()) {
                String sc = scores.get(i);
                float sw = textSize(sc, 2)[0];
                text(sc, x + boxW - padX - sw, curY, 2, COLOR_TEXT_PRIMARY);
            }
            curY += rowH;
        }
    }

    private static String stripMcFormatting(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replaceAll("§[0-9a-fA-Fk-oK-OrRxX]", "").trim();
    }

    private static void renderMovementIndicator(FluxConfig.MovementConfig mCfg, float guiScale) {
        float x = mCfg.indicatorX * guiScale;
        float y = mCfg.indicatorY * guiScale;
        float padX = 6f * guiScale;
        float padY = 3f * guiScale;
        if (mCfg.toggleSprint && mCfg.sprintActive) {
            String txt = "Sprint: Toggled";
            float[] sz = textSize(txt, 2);
            float[] pos = claimRect(x, y, sz[0] + padX * 2f, sz[1] + padY * 2f);
            drawHudPill(pos[0], pos[1], txt, 2, padX, padY);
            y = pos[1] + sz[1] + padY * 2f + 4f * guiScale;
        }
        if (mCfg.toggleSneak && mCfg.sneakActive) {
            String txt = "Sneak: Toggled";
            float[] sz = textSize(txt, 2);
            float[] pos = claimRect(x, y, sz[0] + padX * 2f, sz[1] + padY * 2f);
            drawHudPill(pos[0], pos[1], txt, 2, padX, padY);
        }
    }

    private static void renderBlockInspector(MinecraftClient mc, FluxConfig.BlockInspectorConfig bCfg, float guiScale) {
        if (mc.world == null || !(mc.crosshairTarget instanceof BlockHitResult bhr) || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = bhr.getBlockPos();
        BlockState state = mc.world.getBlockState(pos);
        if (state.isAir()) return;

        String name = state.getBlock().getName().getString();
        String sub = String.format("Hardness: %.1f", state.getHardness(mc.world, pos));
        float[] nameSz = textSize(name, 4);
        float[] subSz = textSize(sub, 2);
        float padX = 8f * guiScale;
        float padY = 4f * guiScale;
        float w = Math.max(nameSz[0], subSz[0]) + padX * 2f;
        float h = bCfg.showHardness ? (nameSz[1] + subSz[1] + padY * 2.5f) : (nameSz[1] + padY * 2f);
        float[] placed = claimRect(bCfg.x * guiScale, bCfg.y * guiScale, w, h);

        drawGlassSurface(placed[0], placed[1], w, h, 7f, 0f, 0f);
        text(name, placed[0] + padX, placed[1] + padY, 4, COLOR_TEXT_PRIMARY);
        if (bCfg.showHardness) {
            text(sub, placed[0] + padX, placed[1] + padY + nameSz[1] + 2f * guiScale, 2, COLOR_TEXT_MUTED);
        }
    }

    private static void renderSessionStats(FluxConfig.SessionStatsConfig sCfg, float guiScale, int fbW, int fbH) {
        String text = SessionStatsManager.getPlaytimeFormatted() + " | "
                + SessionStatsManager.getBlocksBroken() + " mined | "
                + SessionStatsManager.getDistanceFormatted();
        float padX = 6f * guiScale;
        float padY = 3f * guiScale;
        float[] sz = textSize(text, 2);
        float w = sz[0] + padX * 2f;
        float x = sCfg.x <= 0 ? (fbW - w - 8f * guiScale) : sCfg.x * guiScale;
        float y = sCfg.y <= 0 ? (fbH - 100f * guiScale) : sCfg.y * guiScale;
        drawHudPill(x, y, text, 2, padX, padY);
    }

    private static void renderWaypoints(ClientPlayerEntity player, FluxConfig.WaypointsConfig wCfg, float guiScale, int fbW, int fbH) {
        if (wCfg.list == null || wCfg.list.isEmpty()) return;
        double px = player.getX();
        double py = player.getY() + player.getStandingEyeHeight();
        double pz = player.getZ();
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        float cx = fbW * 0.5f;
        float cy = fbH * 0.5f;

        for (FluxConfig.Waypoint wp : wCfg.list) {
            if (!wp.visible) continue;
            double dx = wp.x - px;
            double dy = wp.y - py;
            double dz = wp.z - pz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            double targetYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double diffYaw = MathHelper.wrapDegrees(targetYaw - yaw);
            double horiz = Math.hypot(dx, dz);
            double targetPitch = -Math.toDegrees(Math.atan2(dy, horiz));
            double diffPitch = MathHelper.wrapDegrees(targetPitch - pitch);

            if (Math.abs(diffYaw) < 50 && Math.abs(diffPitch) < 40) {
                float sx = (float) (cx + (diffYaw / 50.0) * (cx - 60f * guiScale));
                float sy = (float) (cy + (diffPitch / 40.0) * (cy - 45f * guiScale));
                String distStr = dist >= 1000 ? String.format("%.1fkm", dist / 1000.0) : String.format("%.0fm", dist);
                String tag = wCfg.showDistance ? (wp.name + " (" + distStr + ")") : wp.name;
                float padX = 6f * guiScale;
                float padY = 3f * guiScale;
                float[] sz = textSize(tag, 2);
                float tw = sz[0] + padX * 2f;
                float th = sz[1] + padY * 2f;
                drawGlassSurface(sx - tw * 0.5f, sy - th * 0.5f, tw, th, th * 0.5f, 0f, 0f);
                textBox(tag, sx - tw * 0.5f, sy - th * 0.5f, tw, th, 2, COLOR_TEXT_PRIMARY, true, true);
            }
        }
    }

    private static void renderPotions(ClientPlayerEntity player, FluxConfig.PotionEffectsConfig pCfg, float guiScale) {
        float x = pCfg.x * guiScale;
        float y = pCfg.y * guiScale;
        Collection<StatusEffectInstance> effects = player.getStatusEffects();
        if (effects.isEmpty()) return;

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
            drawHudPill(x, curY, text, 4, 5f * guiScale, 3f * guiScale);
            curY += 26f * guiScale;
        }
    }

    private static void renderKeystrokes(MinecraftClient mc, FluxConfig.KeystrokesConfig ksCfg, float guiScale, float dt) {
        float x = ksCfg.x * guiScale;
        float y = ksCfg.y * guiScale;

        boolean pressedW = mc.options.forwardKey.isPressed();
        boolean pressedA = mc.options.leftKey.isPressed();
        boolean pressedS = mc.options.backKey.isPressed();
        boolean pressedD = mc.options.rightKey.isPressed();
        boolean pressedLmb = mc.options.attackKey.isPressed();
        boolean pressedRmb = mc.options.useKey.isPressed();
        boolean pressedSpace = mc.options.jumpKey.isPressed();

        animW = smooth(animW, pressedW ? 1f : 0f, dt, 24f);
        animA = smooth(animA, pressedA ? 1f : 0f, dt, 24f);
        animS = smooth(animS, pressedS ? 1f : 0f, dt, 24f);
        animD = smooth(animD, pressedD ? 1f : 0f, dt, 24f);
        animLmb = smooth(animLmb, pressedLmb ? 1f : 0f, dt, 24f);
        animRmb = smooth(animRmb, pressedRmb ? 1f : 0f, dt, 24f);
        animSpace = smooth(animSpace, pressedSpace ? 1f : 0f, dt, 24f);

        float keySize = Math.min(26f * guiScale,
                Math.min((viewportH - 28f) / 4f, (viewportW - 28f) / 3.5f));
        float gap = keySize * 3f / 26f;
        float round = Math.min(RADIUS_HUD_WIDGET * guiScale, keySize * 0.32f);
        float totalW = keySize * 3f + gap * 2f;
        float totalH = keySize * 3f + gap * 2f + (ksCfg.showSpace ? gap + keySize * 16f / 26f : 0f);
        float[] position = claimRect(x, y, totalW, totalH);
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
            float spaceH = keySize * 16f / 26f;
            drawKeyCap(x, r4Y, totalW, spaceH, Math.min(round, spaceH * 0.35f), "", animSpace);
        }
    }

    private static void drawKeyCap(float x, float y, float w, float h, float r, String label, float anim) {
        float p = clamp01(anim);

        if (p < 0.99f) {
            drawGlassSurface(x, y, w, h, r, 0f, 0f);
        }
        if (p > 0.01f) {
            fillRect(x, y, w, h, r, withAlpha(COLOR_ACCENT, p));
            strokeRect(x, y, w, h, r, 1.0f, withAlpha(WHITE, p));
        }

        float[] textCol = lerp(COLOR_TEXT_PRIMARY, COLOR_TEXT_DARK, p);
        if (label == null || label.isEmpty() || label.equals("—") || label.equals("â€”")) {
            // Draw clean porcelain horizontal vector bar for Spacebar
            float barW = Math.max(16f, w * 0.45f);
            float barH = Math.max(2f, 2.5f * (h / 14f));
            float barX = x + (w - barW) / 2f;
            float barY = y + (h - barH) / 2f;
            fillRect(barX, barY, barW, barH, barH / 2f, textCol);
        } else {
            textBox(label, x, y, w, h, 2, textCol, true, true);
        }
    }

    private static void drawHudPill(float x, float y, String text, int fontIdx, float padX, float padY) {
        float[] sz = textSize(text, fontIdx);
        float w = sz[0] + padX * 2f;
        float h = sz[1] + padY * 2f;
        float guiScale = Math.max(1f, padX / 5f);
        float r = Math.min(RADIUS_HUD_WIDGET * guiScale, h * 0.35f);

        float[] position = claimRect(x, y, w, h);
        x = position[0];
        y = position[1];

        // Smoked obsidian glass surface matching Main/Pause menu UI
        drawGlassSurface(x, y, w, h, r, 0f, 0f);

        // Subpixel vector typography
        text(text, x + padX, y + padY, fontIdx, COLOR_TEXT_PRIMARY);
    }

    private static float[] claimRect(float x, float y, float w, float h) {
        x = Math.max(2f, Math.min(x, viewportW - w - 2f));
        y = Math.max(2f, Math.min(y, viewportH - h - 2f));
        // Prefer moving downward, or upward if a badge near the bottom has no room.
        for (int pass = 0; pass <= occupied.size(); pass++) {
            boolean moved = false;
            for (float[] rect : occupied) {
                if (x < rect[0] + rect[2] + 3f && x + w + 3f > rect[0]
                        && y < rect[1] + rect[3] + 3f && y + h + 3f > rect[1]) {
                    float below = rect[1] + rect[3] + 4f;
                    float above = rect[1] - h - 4f;
                    if (below + h <= viewportH - 2f) {
                        y = below;
                    } else if (above >= 2f) {
                        y = above;
                    } else {
                        // No vertical slot: use the opposite side of the viewport.
                        x = x < viewportW / 2f ? Math.max(2f, viewportW - w - 2f) : 2f;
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

    private static float crosshairBloom = 0f;

    private static void renderVectorCrosshair(MinecraftClient mc, FluxConfig.CrosshairConfig cfg, int fbW, int fbH, float guiScale, float dt) {
        float cx = fbW * 0.5f;
        float cy = fbH * 0.5f;
        float targetBloom = 0f;
        if (cfg.dynamic && mc.player != null) {
            float progress = mc.player.getAttackCooldownProgress(0.5f);
            if (progress < 0.99f) {
                targetBloom = easeOutCubic(1.0f - progress) * 3.5f;
            }
        }
        crosshairBloom = smooth(crosshairBloom, targetBloom, dt, 24f);
        drawCrosshairInternal(cfg, cx, cy, Math.max(1.0f, guiScale * 0.55f), crosshairBloom);
    }

    public static void drawCrosshairPreview(FluxConfig.CrosshairConfig cfg, float cx, float cy, float scaleFactor) {
        if (cfg == null) return;
        drawCrosshairInternal(cfg, cx, cy, scaleFactor, 0f);
    }

    private static void drawCrosshairInternal(FluxConfig.CrosshairConfig cfg, float cx, float cy, float s, float extraGap) {
        if (dl == null) return;
        float alpha = Math.max(0.1f, Math.min(1.0f, cfg.opacity));
        int argb = cfg.color;
        float[] fg = new float[]{
                ((argb >> 16) & 0xFF) / 255f,
                ((argb >> 8) & 0xFF) / 255f,
                (argb & 0xFF) / 255f,
                alpha
        };
        int oArgb = cfg.outlineColor;
        float[] out = new float[]{
                ((oArgb >> 16) & 0xFF) / 255f,
                ((oArgb >> 8) & 0xFF) / 255f,
                (oArgb & 0xFF) / 255f,
                alpha * 0.90f
        };

        float thick = Math.max(1f, Math.round(Math.max(1f, cfg.thickness) * s));
        float size = Math.max(1f, Math.round(Math.max(1f, cfg.size) * s));
        float gap = Math.max(0f, Math.round((Math.max(0f, cfg.gap) + extraGap) * s));
        float ot = cfg.outline ? Math.max(1f, Math.round(Math.max(1f, cfg.outlineThickness) * s * 0.65f)) : 0f;
        cx = Math.round(cx - thick * 0.5f) + thick * 0.5f;
        cy = Math.round(cy - thick * 0.5f) + thick * 0.5f;
        String shape = cfg.shape != null ? cfg.shape.toUpperCase() : "CROSS";

        switch (shape) {
            case "DOT" -> drawCrosshairDot(cx, cy, Math.max(2f, cfg.dotSize) * s, ot, fg, out);
            case "CIRCLE" -> {
                float r = Math.max(4f * s, gap + size * 0.8f);
                if (ot > 0f) {
                    dl.addCircle(cx, cy, r, col(out), 28, thick + ot * 2f);
                }
                dl.addCircle(cx, cy, r, col(fg), 28, thick);
                if (cfg.dot) drawCrosshairDot(cx, cy, Math.max(1.5f, cfg.dotSize) * s, ot, fg, out);
            }
            case "T_SHAPE" -> {
                drawCrosshairArm(cx - gap - size, cy - thick * 0.5f, size, thick, ot, fg, out);
                drawCrosshairArm(cx + gap, cy - thick * 0.5f, size, thick, ot, fg, out);
                drawCrosshairArm(cx - thick * 0.5f, cy + gap, thick, size, ot, fg, out);
                if (cfg.dot) drawCrosshairDot(cx, cy, Math.max(1.5f, cfg.dotSize) * s, ot, fg, out);
            }
            case "SQUARE" -> {
                float half = Math.max(3f * s, gap + size * 0.65f);
                if (ot > 0f) {
                    dl.addRect(cx - half, cy - half, cx + half, cy + half, col(out), 0f, 0, thick + ot * 2f);
                }
                dl.addRect(cx - half, cy - half, cx + half, cy + half, col(fg), 0f, 0, thick);
                if (cfg.dot) drawCrosshairDot(cx, cy, Math.max(1.5f, cfg.dotSize) * s, ot, fg, out);
            }
            case "ARROW", "CHEVRON" -> {
                float wing = gap + size;
                float drop = size * 0.85f;
                if (ot > 0f) {
                    dl.addLine(cx - wing, cy + drop * 0.5f, cx, cy - drop * 0.5f, col(out), thick + ot * 2f);
                    dl.addLine(cx, cy - drop * 0.5f, cx + wing, cy + drop * 0.5f, col(out), thick + ot * 2f);
                }
                dl.addLine(cx - wing, cy + drop * 0.5f, cx, cy - drop * 0.5f, col(fg), thick);
                dl.addLine(cx, cy - drop * 0.5f, cx + wing, cy + drop * 0.5f, col(fg), thick);
                if (cfg.dot) drawCrosshairDot(cx, cy, Math.max(1.5f, cfg.dotSize) * s, ot, fg, out);
            }
            case "HOLLOW_CROSS" -> {
                float hGap = gap + 3f * s;
                drawCrosshairArm(cx - thick * 0.5f, cy - hGap - size, thick, size, ot, fg, out);
                drawCrosshairArm(cx - thick * 0.5f, cy + hGap, thick, size, ot, fg, out);
                drawCrosshairArm(cx - hGap - size, cy - thick * 0.5f, size, thick, ot, fg, out);
                drawCrosshairArm(cx + hGap, cy - thick * 0.5f, size, thick, ot, fg, out);
            }
            default -> { // CROSS
                drawCrosshairArm(cx - thick * 0.5f, cy - gap - size, thick, size, ot, fg, out);
                drawCrosshairArm(cx - thick * 0.5f, cy + gap, thick, size, ot, fg, out);
                drawCrosshairArm(cx - gap - size, cy - thick * 0.5f, size, thick, ot, fg, out);
                drawCrosshairArm(cx + gap, cy - thick * 0.5f, size, thick, ot, fg, out);
                if (cfg.dot) drawCrosshairDot(cx, cy, Math.max(1.5f, cfg.dotSize) * s, ot, fg, out);
            }
        }
    }

    private static void drawCrosshairArm(float x, float y, float w, float h, float ot, float[] fg, float[] out) {
        float x0 = Math.round(x);
        float y0 = Math.round(y);
        float x1 = Math.round(x0 + w);
        float y1 = Math.round(y0 + h);
        if (ot > 0f) {
            float o = Math.max(1f, Math.round(ot));
            dl.addRectFilled(x0 - o, y0 - o, x1 + o, y1 + o, col(out));
        }
        dl.addRectFilled(x0, y0, x1, y1, col(fg));
    }

    private static void renderItemCounter(ClientPlayerEntity player, FluxConfig.ItemCounterConfig ic, float guiScale) {
        int arrows = 0, pearls = 0, totems = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            if (st.isEmpty()) continue;
            String id = Registries.ITEM.getId(st.getItem()).getPath();
            if ("arrow".equals(id) || "spectral_arrow".equals(id) || "tipped_arrow".equals(id)) arrows += st.getCount();
            else if ("ender_pearl".equals(id)) pearls += st.getCount();
            else if ("totem_of_undying".equals(id)) totems += st.getCount();
        }
        StringBuilder sb = new StringBuilder();
        if (ic.showArrows) sb.append(arrows).append(" Arrows");
        if (ic.showPearls) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(pearls).append(" Pearls");
        }
        if (ic.showTotems) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(totems).append(" Totems");
        }
        if (sb.length() > 0) {
            drawHudPill(ic.x * guiScale, ic.y * guiScale, sb.toString(), 2, 5f * guiScale, 3f * guiScale);
        }
    }

    private static void drawCrosshairDot(float cx, float cy, float d, float ot, float[] fg, float[] out) {
        float r = Math.max(1.5f, d * 0.5f);
        if (ot > 0f) {
            dl.addCircleFilled(cx, cy, r + ot, col(out), 16);
        }
        dl.addCircleFilled(cx, cy, r, col(fg), 16);
    }
}
