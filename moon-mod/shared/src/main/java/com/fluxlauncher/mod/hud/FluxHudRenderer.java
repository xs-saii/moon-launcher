package com.fluxlauncher.mod.hud;

import java.util.List;
import java.util.ArrayList;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.SessionStatsManager;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.time.LocalTime;
import java.util.Collection;
import java.util.Locale;

/**
 * Lunar-grade high-performance HUD rendering engine for Flux Mod.
 * Features:
 * - Color-coded coordinates (X: Red, Y: Green, Z: Cyan, Direction: Muted)
 * - Dynamic FPS with adaptive tier-based color coding
 * - 2-tier Keystrokes with dedicated LMB/RMB CPS meters and tactile press glow
 * - 6-slot Armor & Hand durability HUD with mini progress bars
 * - Server info with latency color coding (Green/Yellow/Red)
 * - Anti-aliased 9-slice cyber-glass pill badges and minimalist text modes
 */
public class FluxHudRenderer {

    private static final Identifier ICON_FPS      = FluxRenderUtils.id("textures/gui/icons/icon_fps.png");
    private static final Identifier ICON_CPS      = FluxRenderUtils.id("textures/gui/icons/icon_cps.png");
    private static final Identifier ICON_COORDS   = FluxRenderUtils.id("textures/gui/icons/icon_coords.png");
    private static final Identifier ICON_PING     = FluxRenderUtils.id("textures/gui/icons/icon_ping.png");
    private static final Identifier ICON_CLOCK    = FluxRenderUtils.id("textures/gui/icons/icon_clock.png");
    private static final Identifier ICON_GRAPH    = FluxRenderUtils.id("textures/gui/icons/icon_graph.png");
    private static final Identifier ICON_POTION   = FluxRenderUtils.id("textures/gui/icons/icon_potion.png");
    private static final Identifier ICON_BLOCK    = FluxRenderUtils.id("textures/gui/icons/icon_block.png");
    private static final Identifier ICON_STATS    = FluxRenderUtils.id("textures/gui/icons/icon_stats.png");
    private static final Identifier ICON_WAYPOINT = FluxRenderUtils.id("textures/gui/icons/icon_waypoint.png");

    private static long lastThrottleUpdate = 0L;
    private static final long THROTTLE_INTERVAL_MS = 250L; // 4Hz display refresh

    // Performance Graph Ring Buffer (120 frames)
    private static final int PERF_SAMPLES = 120;
    private static final float[] frameTimesMs = new float[PERF_SAMPLES];
    private static int perfSampleHead = 0;
    private static long lastPerfFrameNano = System.nanoTime();

    // Cached string and width buffers to prevent GC churn and redundant font measurement
    private static String cachedFpsStr = "0 FPS";
    private static int cachedFpsValue = 0;
    private static int cachedFpsWidth = 0;
    private static String cachedCpsStr = "0 CPS";
    private static int cachedCpsWidth = 0;
    private static String cachedServerAddr = "Singleplayer";
    private static int cachedPingMs = 0;
    private static String cachedPingFullStr = "Singleplayer";
    private static int cachedPingWidth = 0;
    private static int cachedAddrWidth = 0;

    // Reusable array for armor slots (Head, Chest, Legs, Feet, Main Hand, Off Hand)
    private static final ItemStack[] ARMOR_ITEMS = new ItemStack[6];

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        FluxConfig config = FluxConfigManager.get();
        if (!config.masterEnabled) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.getDebugHud().shouldShowDebugHud()) {
            return;
        }

        // Measure frame time for Performance Graph
        long nowNano = System.nanoTime();
        float dtMs = (nowNano - lastPerfFrameNano) / 1_000_000.0f;
        lastPerfFrameNano = nowNano;
        if (dtMs > 0 && dtMs < 200.0f) {
            frameTimesMs[perfSampleHead] = dtMs;
            perfSampleHead = (perfSampleHead + 1) % PERF_SAMPLES;
        }

        TextRenderer tr = client.textRenderer;

        long now = System.currentTimeMillis();
        if (now - lastThrottleUpdate >= THROTTLE_INTERVAL_MS) {
            updateThrottledData(client, player, config, tr);
            lastThrottleUpdate = now;
        }

        // 1. FPS Module
        if (config.fps.enabled) {
            renderFps(context, tr, config.fps);
        }

        // 2. CPS Module
        if (config.cps.enabled) {
            renderCps(context, tr, config.cps);
        }

        // 3. Ping & Server Module
        if (config.ping.enabled) {
            renderPing(context, tr, config.ping);
        }

        // 4. Enhanced Coordinates & Facing Module
        if (config.coords.enabled) {
            renderCoords(context, tr, player, config.coords);
        }

        // 5. Lunar-grade Armor & Durability Module
        if (config.armor.enabled) {
            renderArmor(context, tr, player, config.armor);
        }

        // 6. Tactile Keystrokes Module
        if (config.keystrokes.enabled) {
            renderKeystrokes(context, tr, client.options, config.keystrokes);
        }

        // 7. Toggle Sprint / Sneak Indicator
        if (config.movement.showHudIndicator && (config.movement.sprintActive || config.movement.sneakActive)) {
            renderMovementIndicator(context, tr, config.movement);
        }

        // 8. Clock HUD Module (In-game & Real-time)
        if (config.clock.enabled) {
            renderClock(context, tr, client.world, config.clock);
        }

        // 9. Performance Graph Module
        if (config.perfGraph.enabled) {
            renderPerformanceGraph(context, tr, config.perfGraph);
        }

        // 10. Potion Effects HUD Module
        if (config.potionEffects.enabled) {
            renderPotionEffects(context, tr, player, config.potionEffects);
        }

        // 11. Block Inspector Module
        if (config.blockInspector.enabled) {
            renderBlockInspector(context, tr, client, config.blockInspector);
        }

        // 12. Waypoints 2D In-Game Markers
        if (config.waypoints.enabled) {
            renderWaypoints(context, tr, player, config.waypoints);
        }

        // 13. Session Stats HUD Module
        if (config.sessionStats.enabled && config.sessionStats.showInHud) {
            renderSessionStats(context, tr, config.sessionStats);
        }
    }

    private static void updateThrottledData(MinecraftClient client, ClientPlayerEntity player, FluxConfig config, TextRenderer tr) {
        // FPS
        cachedFpsValue = client.getCurrentFps();
        StringBuilder sb = new StringBuilder(24);
        sb.append(cachedFpsValue).append(" FPS");
        if (config.fps.showFrameTime) {
            float ms = (cachedFpsValue > 0) ? (1000.0f / cachedFpsValue) : 0.0f;
            sb.append(" (").append(String.format(java.util.Locale.US, "%.1f", ms)).append("ms)");
        }
        cachedFpsStr = sb.toString();
        cachedFpsWidth = FluxFont.getWidth(tr, cachedFpsStr, true);

        // CPS
        int leftCps = CpsTracker.getLeftCps();
        int rightCps = CpsTracker.getRightCps();
        if (config.cps.showRmb) {
            cachedCpsStr = leftCps + " | " + rightCps + " CPS";
        } else {
            cachedCpsStr = leftCps + " CPS";
        }
        cachedCpsWidth = FluxFont.getWidth(tr, cachedCpsStr, true);

        // Server & Ping
        ServerInfo serverEntry = client.getCurrentServerEntry();
        if (serverEntry != null) {
            String rawAddr = Formatting.strip(serverEntry.address);
            if (rawAddr != null) {
                if (rawAddr.length() > 20) {
                    rawAddr = rawAddr.substring(0, 18) + "..";
                }
                cachedServerAddr = rawAddr;
            } else {
                cachedServerAddr = "Multiplayer";
            }
            if (client.getNetworkHandler() != null) {
                PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(player.getUuid());
                cachedPingMs = (entry != null) ? entry.getLatency() : 0;
            } else {
                cachedPingMs = 0;
            }
        } else {
            cachedServerAddr = "Singleplayer";
            cachedPingMs = 0;
        }

        String pingValueStr = (cachedServerAddr.equals("Singleplayer")) ? "" : ("  " + cachedPingMs + "ms");
        cachedPingFullStr = cachedServerAddr + pingValueStr;
        cachedAddrWidth = FluxFont.getWidth(tr, cachedServerAddr, true);
        cachedPingWidth = FluxFont.getWidth(tr, cachedPingFullStr, true);
    }

    private static void drawHudText(DrawContext context, TextRenderer tr, String text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            FluxFont.drawWithShadow(context, tr, text, x, y, color, true);
        } else {
            FluxFont.draw(context, tr, text, x, y, color, true);
        }
    }

    private static void renderFps(DrawContext context, TextRenderer tr, FluxConfig.FpsConfig cfg) {
        int textWidth = (cachedFpsWidth > 0) ? cachedFpsWidth : FluxFont.getWidth(tr, cachedFpsStr, true);
        int totalWidth = textWidth + 24;
        int height = 20;

        // Dynamic color coding based on framerate
        int textColor;
        if (cfg.textColor != 0xFFFFFFFF && cfg.textColor != -1) {
            textColor = cfg.textColor;
        } else if (cachedFpsValue >= 120) {
            textColor = 0xFFFFFFFF; // Pure Crisp White
        } else if (cachedFpsValue >= 60) {
            textColor = 0xFF4ADE80; // Lunar Emerald
        } else if (cachedFpsValue >= 30) {
            textColor = 0xFFFBBF24; // Amber Gold
        } else {
            textColor = 0xFFF87171; // Danger Red
        }

        int textX = cfg.x + (totalWidth - textWidth) / 2;
        int textY = cfg.y + (height - 8) / 2;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, cfg.x, cfg.y, totalWidth, height);
            FluxFont.draw(context, tr, cachedFpsStr, textX, textY, textColor, true);
        } else {
            FluxFont.drawWithShadow(context, tr, cachedFpsStr, textX, textY, textColor, true);
        }
    }

    private static void renderCps(DrawContext context, TextRenderer tr, FluxConfig.CpsConfig cfg) {
        int textWidth = (cachedCpsWidth > 0) ? cachedCpsWidth : FluxFont.getWidth(tr, cachedCpsStr, true);
        int totalWidth = textWidth + 24;
        int height = 20;

        int textX = cfg.x + (totalWidth - textWidth) / 2;
        int textY = cfg.y + (height - 8) / 2;

        int textColor = (cfg.textColor != -1) ? cfg.textColor : 0xFFFFFFFF;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, cfg.x, cfg.y, totalWidth, height);
            FluxFont.draw(context, tr, cachedCpsStr, textX, textY, textColor, true);
        } else {
            FluxFont.drawWithShadow(context, tr, cachedCpsStr, textX, textY, textColor, true);
        }
    }

    private static void renderPing(DrawContext context, TextRenderer tr, FluxConfig.PingConfig cfg) {
        String pingValueStr = (cachedServerAddr.equals("Singleplayer")) ? "" : ("  " + cachedPingMs + "ms");
        int addrW = (cachedAddrWidth > 0) ? cachedAddrWidth : FluxFont.getWidth(tr, cachedServerAddr, true);
        int pingW = pingValueStr.isEmpty() ? 0 : FluxFont.getWidth(tr, pingValueStr, true);
        int contentW = addrW + pingW;
        int totalWidth = contentW + 24;
        int height = 20;

        // Proper latency tier coloring
        int pingColor;
        if (cachedPingMs < 80) {
            pingColor = 0xFF4ADE80; // Emerald Green
        } else if (cachedPingMs < 160) {
            pingColor = 0xFFFBBF24; // Amber Gold
        } else {
            pingColor = 0xFFF87171; // Danger Red
        }

        int textStartX = cfg.x + (totalWidth - contentW) / 2;
        int textY = cfg.y + (height - 8) / 2;
        int addrColor = (cfg.textColor != -1) ? cfg.textColor : 0xFFFFFFFF;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, cfg.x, cfg.y, totalWidth, height);
            FluxFont.draw(context, tr, cachedServerAddr, textStartX, textY, addrColor, true);
            if (!pingValueStr.isEmpty()) {
                FluxFont.draw(context, tr, pingValueStr, textStartX + addrW, textY, pingColor, true);
            }
        } else {
            FluxFont.drawWithShadow(context, tr, cachedServerAddr, textStartX, textY, addrColor, true);
            if (!pingValueStr.isEmpty()) {
                FluxFont.drawWithShadow(context, tr, pingValueStr, textStartX + addrW, textY, pingColor, true);
            }
        }
    }

    /**
     * Enhanced Lunar-style Coordinates with individual axis color-coding:
     * X: (Red) 124  Y: (Green) 65  Z: (Cyan) -89  (East)
     */
        private static void renderCoords(DrawContext context, TextRenderer tr, ClientPlayerEntity player, FluxConfig.CoordsConfig cfg) {
        FluxConfig config = FluxConfigManager.get();
        boolean useCache = config.fpsBoost.enabled && config.fpsBoost.hudCaching;
        World world = MinecraftClient.getInstance().world;

        FluxHudCache.CoordsCacheData cache = FluxHudCache.coordsCache;
        if (useCache) {
            if (cache.isValid(player, cfg, world)) {
                FluxHudCache.recordHit();
            } else {
                FluxHudCache.recordMiss();
                cache.update(player, cfg, world, tr);
            }
        } else {
            cache.update(player, cfg, world, tr);
        }

        int height = 18;
        int totalWidth = cache.totalWidth;
        int contentW = cache.totalContentWidth;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, cfg.x, cfg.y, totalWidth, height);
        }

        int curX = cfg.x + (totalWidth - contentW) / 2;
        int textY = cfg.y + (height - 8) / 2;
        boolean shadow = !cfg.background;

        if (cfg.colorCodedAxes) {
            // X Axis (Soft Red)
            drawHudText(context, tr, "X: ", curX, textY, 0xFFF87171, shadow);
            curX += cache.xLabelW;
            drawHudText(context, tr, cache.xValSpaced, curX, textY, 0xFFFFFFFF, shadow);
            curX += cache.xValW;

            // Y Axis (Soft Green)
            drawHudText(context, tr, "Y: ", curX, textY, 0xFF4ADE80, shadow);
            curX += cache.yLabelW;
            drawHudText(context, tr, cache.yValSpaced, curX, textY, 0xFFFFFFFF, shadow);
            curX += cache.yValW;

            // Z Axis (Soft Cyan)
            drawHudText(context, tr, "Z: ", curX, textY, 0xFF38BDF8, shadow);
            curX += cache.zLabelW;
            drawHudText(context, tr, cache.zVal, curX, textY, 0xFFFFFFFF, shadow);
            curX += cache.zValW;

            // Facing Direction
            if (!cache.facing.isEmpty()) {
                drawHudText(context, tr, cache.facing, curX, textY, FluxTheme.TEXT_MUTED, shadow);
                curX += cache.facingW;
            }

            // Nether Coordinates
            if (!cache.netherStr.isEmpty()) {
                drawHudText(context, tr, cache.netherStr, curX, textY, 0xFFFBBF24, shadow);
                curX += cache.netherW;
            }

            // Chunk Coordinates
            if (!cache.chunkStr.isEmpty()) {
                drawHudText(context, tr, cache.chunkStr, curX, textY, FluxTheme.TEXT_DIM, shadow);
            }
        } else {
            drawHudText(context, tr, cache.fullPlainStr, curX, textY, cfg.textColor != -1 ? cfg.textColor : 0xFFFFFFFF, shadow);
        }
    }

    public static final class PendingArmorText {
        public final float x, y;
        public final String text;
        public final float[] color;
        public final boolean centered;

        public PendingArmorText(float x, float y, String text, float[] color, boolean centered) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
            this.centered = centered;
        }
    }

    public static class PendingArmorCard {
        public final float x;
        public final float y;
        public final float w;
        public final float h;
        public final float r;

        public PendingArmorCard(float x, float y, float w, float h, float r) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.r = r;
        }
    }

    public static final List<PendingArmorText> PENDING_ARMOR_TEXTS = new ArrayList<>();
    public static volatile PendingArmorCard PENDING_ARMOR_CARD = null;

    public static float[] colorToRgba(int argb) {
        float a = ((argb >> 24) & 0xFF) / 255.0f;
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float g = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        if (a <= 0.01f) a = 1.0f;
        return new float[]{r, g, b, a};
    }

    /**
     * Enhanced Lunar-grade Armor & Hand Equipment HUD:
     * Supports Head, Chest, Legs, Feet, Main Hand, and Off Hand.
     * Features 3D item models, numeric durability, and sleek 2px status progress bars.
     */
    public static void renderArmor(DrawContext context, RenderTickCounter tickCounter) {
        FluxConfig config = FluxConfigManager.get();
        if (!config.masterEnabled || config.armor == null || !config.armor.enabled) {
            PENDING_ARMOR_TEXTS.clear();
            PENDING_ARMOR_CARD = null;
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.options.hudHidden) {
            PENDING_ARMOR_TEXTS.clear();
            PENDING_ARMOR_CARD = null;
            return;
        }
        if (client.currentScreen != null && !(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)) {
            PENDING_ARMOR_TEXTS.clear();
            PENDING_ARMOR_CARD = null;
            return;
        }
        if (client.getDebugHud() != null && client.getDebugHud().shouldShowDebugHud()) {
            PENDING_ARMOR_TEXTS.clear();
            PENDING_ARMOR_CARD = null;
            return;
        }
        renderArmor(context, client.textRenderer, player, config.armor);
    }

    private static void renderArmor(DrawContext context, TextRenderer tr, ClientPlayerEntity player, FluxConfig.ArmorConfig cfg) {
        PENDING_ARMOR_TEXTS.clear();
        PENDING_ARMOR_CARD = null;
        ARMOR_ITEMS[0] = player.getEquippedStack(EquipmentSlot.HEAD);
        ARMOR_ITEMS[1] = player.getEquippedStack(EquipmentSlot.CHEST);
        ARMOR_ITEMS[2] = player.getEquippedStack(EquipmentSlot.LEGS);
        ARMOR_ITEMS[3] = player.getEquippedStack(EquipmentSlot.FEET);
        ARMOR_ITEMS[4] = player.getEquippedStack(EquipmentSlot.MAINHAND);
        ARMOR_ITEMS[5] = cfg.showOffhand ? player.getEquippedStack(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;

        FluxConfig config = FluxConfigManager.get();
        boolean useCache = config.fpsBoost.enabled && config.fpsBoost.hudCaching;
        FluxHudCache.ArmorCacheData aCache = FluxHudCache.armorCache;
        if (useCache) {
            if (aCache.isValid(ARMOR_ITEMS, cfg)) {
                FluxHudCache.recordHit();
            } else {
                FluxHudCache.recordMiss();
                aCache.update(ARMOR_ITEMS, cfg);
            }
        } else {
            aCache.update(ARMOR_ITEMS, cfg);
        }

        int validCount = aCache.validCount;
        if (validCount == 0) {
            return;
        }

        float scale = (cfg.scale > 0.2f && cfg.scale < 3.0f) ? cfg.scale : 1.0f;
        context.getMatrices().pushMatrix();
        if (scale != 1.0f) {
            context.getMatrices().scale(scale, scale);
        }

        int x = (int) (cfg.x / scale);
        int y = (int) (cfg.y / scale);

        if (cfg.horizontal) {
            // Horizontal row layout: items side by side
            int itemSpacing = 26;
            int cardWidth = validCount * itemSpacing + 8;
            int cardHeight = cfg.showDurabilityText ? 32 : 25;
            float r = Math.min(7f, cardHeight / 3f);

            if (cfg.background) {
                // Multi-tier diffused ambient shadow (matching other widgets 1:1)
                FluxRenderUtils.drawSquircle(context, x - 2, y + 1, cardWidth + 4, cardHeight + 4, (int) r + 2, 0x18000000, 0);
                FluxRenderUtils.drawSquircle(context, x - 1, y + 2, cardWidth + 2, cardHeight + 2, (int) r + 1, 0x24000000, 0);
                FluxRenderUtils.drawSquircle(context, x, y + 2, cardWidth, cardHeight, (int) r, 0x38000000, 0);
                FluxRenderUtils.drawSquircle(context, x, y, cardWidth, cardHeight, (int) r, 0xB80B1019, 0x22FFFFFF);
                PENDING_ARMOR_CARD = null;
            } else {
                PENDING_ARMOR_CARD = null;
            }

            int curX = x + 5;
            for (int i = 0; i < ARMOR_ITEMS.length; i++) {
                ItemStack stack = ARMOR_ITEMS[i];
                FluxHudCache.ArmorSlotCache slot = aCache.slots[i];
                if (slot.empty || stack == null || stack.isEmpty()) continue;

                // 1. Draw authentic 3D Minecraft item icon
                context.drawItem(stack, curX, y + 3);

                // 2. Draw sleek durability bar underneath icon
                if (stack.isDamageable() && cfg.showDurabilityBar) {
                    int barW = 16;
                    int barH = 2;
                    int barX = curX;
                    int barY = y + 20;
                    context.fill(barX, barY, barX + barW, barY + barH, 0x90000000);
                    int fillW = Math.max(1, Math.round(slot.pct * barW));
                    context.fill(barX, barY, barX + fillW, barY + barH, slot.barColor);

                    // Critical durability flash warning (< 10%)
                    if (slot.pct < 0.10f && (System.currentTimeMillis() / 300) % 2 == 0) {
                        context.fill(barX, barY - 1, barX + barW, barY + barH + 1, 0xFFFF3333);
                    }
                }

                // 3. Optional durability text or count underneath (Queued for TrueType vector font pass)
                if (cfg.showDurabilityText && !slot.textStr.isEmpty()) {
                    PENDING_ARMOR_TEXTS.add(new PendingArmorText((curX + 8) * scale, (y + 23) * scale, slot.textStr, colorToRgba(slot.barColor), true));
                } else if (slot.count > 1) {
                    PENDING_ARMOR_TEXTS.add(new PendingArmorText((curX + 10) * scale, (y + 9) * scale, String.valueOf(slot.count), new float[]{1f, 1f, 1f, 1f}, false));
                }

                curX += itemSpacing;
            }
        } else {
            // Vertical column layout: sleek card with icon on left, durability bar underneath, and text on right
            int rowHeight = 23;
            int cardWidth = cfg.showDurabilityText ? 64 : 28;
            int cardHeight = validCount * rowHeight + 6;
            float r = Math.min(7f, cardHeight / 3f);

            if (cfg.background) {
                // Multi-tier diffused ambient shadow (matching other widgets 1:1)
                FluxRenderUtils.drawSquircle(context, x - 2, y + 1, cardWidth + 4, cardHeight + 4, (int) r + 2, 0x18000000, 0);
                FluxRenderUtils.drawSquircle(context, x - 1, y + 2, cardWidth + 2, cardHeight + 2, (int) r + 1, 0x24000000, 0);
                FluxRenderUtils.drawSquircle(context, x, y + 2, cardWidth, cardHeight, (int) r, 0x38000000, 0);
                FluxRenderUtils.drawSquircle(context, x, y, cardWidth, cardHeight, (int) r, 0xB80B1019, 0x22FFFFFF);
                PENDING_ARMOR_CARD = null;
            } else {
                PENDING_ARMOR_CARD = null;
            }

            int currentY = y + 4;
            for (int i = 0; i < ARMOR_ITEMS.length; i++) {
                ItemStack stack = ARMOR_ITEMS[i];
                FluxHudCache.ArmorSlotCache slot = aCache.slots[i];
                if (slot.empty || stack == null || stack.isEmpty()) continue;

                // 1. Draw authentic 3D Minecraft item icon
                context.drawItem(stack, x + 5, currentY);

                // 2. Draw sleek durability bar UNDERNEATH icon
                if (stack.isDamageable() && cfg.showDurabilityBar) {
                    int barW = 16;
                    int barH = 2;
                    int barX = x + 5;
                    int barY = currentY + 17;
                    context.fill(barX, barY, barX + barW, barY + barH, 0x90000000);
                    int fillW = Math.max(1, Math.round(slot.pct * barW));
                    context.fill(barX, barY, barX + fillW, barY + barH, slot.barColor);

                    // Critical durability flash warning (< 10%)
                    if (slot.pct < 0.10f && (System.currentTimeMillis() / 300) % 2 == 0) {
                        context.fill(barX, barY - 1, barX + barW, barY + barH + 1, 0xFFFF3333);
                    }
                }

                // 3. Durability text or count to the right of icon (Queued for TrueType vector font pass)
                int textX = x + 25;
                int textY = currentY + 4;
                if (stack.isDamageable()) {
                    if (cfg.showDurabilityText && !slot.textStr.isEmpty()) {
                        PENDING_ARMOR_TEXTS.add(new PendingArmorText(textX * scale, textY * scale, slot.textStr, colorToRgba(slot.barColor), false));
                    }
                } else if (slot.count > 1) {
                    PENDING_ARMOR_TEXTS.add(new PendingArmorText(textX * scale, textY * scale, "x" + slot.count, new float[]{1f, 1f, 1f, 1f}, false));
                } else if (cfg.showDurabilityText) {
                    PENDING_ARMOR_TEXTS.add(new PendingArmorText(textX * scale, textY * scale, "100%", new float[]{0.29f, 0.87f, 0.50f, 1f}, false));
                }

                currentY += rowHeight;
            }
        }

        context.getMatrices().popMatrix();
    }

    /**
     * Module 12: Clock HUD (In-game day/time + Real-world local system time)
     */
        private static void renderClock(DrawContext context, TextRenderer tr, World world, FluxConfig.ClockConfig cfg) {
        FluxConfig config = FluxConfigManager.get();
        boolean useCache = config.fpsBoost.enabled && config.fpsBoost.hudCaching;
        FluxHudCache.ClockCacheData cCache = FluxHudCache.clockCache;
        if (useCache) {
            if (cCache.isValid(world, cfg)) {
                FluxHudCache.recordHit();
            } else {
                FluxHudCache.recordMiss();
                cCache.update(world, cfg, tr);
            }
        } else {
            cCache.update(world, cfg, tr);
        }

        if (cCache.cachedClockStr.isEmpty()) return;

        int h = 20;
        int textW = cCache.cachedTextW;
        int totalW = textW + 24;

        int clockX = (cfg.x <= 0) ? (context.getScaledWindowWidth() - totalW) / 2 : cfg.x;
        int clockY = (cfg.x <= 0) ? 6 : cfg.y;

        int textX = clockX + (totalW - textW) / 2;
        int textY = clockY + (h - 8) / 2;
        int textColor = (cfg.textColor != -1) ? cfg.textColor : 0xFFFFFFFF;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, clockX, clockY, totalW, h);
            FluxFont.draw(context, tr, cCache.cachedClockStr, textX, textY, textColor, true);
        } else {
            FluxFont.drawWithShadow(context, tr, cCache.cachedClockStr, textX, textY, textColor, true);
        }
    }

    /**
     * Module 18: Performance Graph (Rolling 120-frame line graph with live min/avg/max ms)
     */
    private static void renderPerformanceGraph(DrawContext context, TextRenderer tr, FluxConfig.PerformanceGraphConfig cfg) {
        int w = Math.max(80, cfg.width);
        int h = Math.max(30, cfg.height);
        int x = (cfg.x <= 0) ? context.getScaledWindowWidth() - w - 8 : cfg.x;
        int y = (cfg.y <= 0) ? context.getScaledWindowHeight() - h - 8 : cfg.y;

        if (cfg.background) {
            FluxRenderUtils.drawNineSliceTexture(context, FluxRenderUtils.TEX_SMOOTH_CARD, x, y, w, h, 6, 16, 256, 256);
        }

        // Calculate min, max, avg
        float min = Float.MAX_VALUE;
        float max = 0.0f;
        float sum = 0.0f;
        for (float v : frameTimesMs) {
            if (v <= 0.0f) continue;
            if (v < min) min = v;
            if (v > max) max = v;
            sum += v;
        }
        float avg = (sum > 0) ? (sum / PERF_SAMPLES) : 16.6f;
        if (min == Float.MAX_VALUE) min = 16.6f;

        // Header text
        String title = "FPS: " + cachedFpsValue + " (" + String.format(Locale.US, "%.1f", avg) + "ms)";
        FluxFont.drawWithShadow(context, tr, title, x + 5, y + 4, FluxTheme.ACCENT_SKY);

        // Guide line for target 60 FPS (16.6ms)
        float maxScale = Math.max(33.3f, Math.min(100.0f, max * 1.15f));
        int graphTop = y + 14;
        int graphH = h - 18;
        if (graphH <= 4) return;

        int guide60Y = graphTop + graphH - (int) ((16.6f / maxScale) * graphH);
        if (guide60Y >= graphTop && guide60Y <= graphTop + graphH) {
            context.fill(x + 4, guide60Y, x + w - 4, guide60Y + 1, 0x40FFFFFF);
        }

        // Draw rolling vertical frame bars
        int barCount = Math.min(w - 8, PERF_SAMPLES);
        for (int i = 0; i < barCount; i++) {
            int bufIdx = (perfSampleHead - barCount + i + PERF_SAMPLES) % PERF_SAMPLES;
            float ms = frameTimesMs[bufIdx];
            int barH = Math.min(graphH, (int) ((ms / maxScale) * graphH));
            if (barH <= 0) barH = 1;

            int barX = x + 4 + i * (w - 8) / barCount;
            int barColor = (ms <= 16.7f) ? FluxTheme.ACCENT_CYAN : (ms <= 33.3f) ? FluxTheme.STATUS_WARNING : FluxTheme.STATUS_DANGER;
            context.fill(barX, graphTop + graphH - barH, barX + 1, graphTop + graphH, barColor);
        }
    }

    /**
     * Module 11: Potion Effects HUD (Active status effects with icons, name, amplifier, countdown)
     */
    private static void renderPotionEffects(DrawContext context, TextRenderer tr, ClientPlayerEntity player, FluxConfig.PotionEffectsConfig cfg) {
        Collection<StatusEffectInstance> effects = player.getStatusEffects();
        if (effects.isEmpty()) return;

        FluxConfig config = FluxConfigManager.get();
        boolean useCache = config.fpsBoost.enabled && config.fpsBoost.hudCaching;
        FluxHudCache.PotionCacheData pCache = FluxHudCache.potionCache;
        if (useCache) {
            if (pCache.isValid(effects)) {
                FluxHudCache.recordHit();
            } else {
                FluxHudCache.recordMiss();
                pCache.update(effects, tr);
            }
        } else {
            pCache.update(effects, tr);
        }

        int curY = (cfg.y <= 0) ? 8 : cfg.y;
        long nowMs = System.currentTimeMillis();
        for (FluxHudCache.PotionItemCache item : pCache.items) {
            boolean blinking = (item.totalSecs <= 10 && (nowMs / 300) % 2 == 0);
            int textColor = blinking ? FluxTheme.STATUS_DANGER : FluxTheme.TEXT_TITLE;
            int pillH = 16;
            int posX = (cfg.x <= 0) ? context.getScaledWindowWidth() - item.pillW - 8 : cfg.x;

            if (cfg.background) {
                FluxRenderUtils.drawSmoothPill(context, posX, curY, item.pillW, pillH);
            }

            // Draw vanilla effect sprite texture
            Identifier tex = InGameHud.getEffectTexture(item.effectInstance.getEffectType());
            if (tex != null) {
                context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, tex, posX + 3, curY + 2, 12, 12);
            }

            if (cfg.background) {
                FluxFont.draw(context, tr, item.effectName, posX + 18, curY + 4, textColor);
                FluxFont.draw(context, tr, item.timeStr, posX + 22 + item.nameW, curY + 4, FluxTheme.ACCENT_CYAN);
            } else {
                FluxFont.drawWithShadow(context, tr, item.effectName, posX + 18, curY + 4, textColor);
                FluxFont.drawWithShadow(context, tr, item.timeStr, posX + 22 + item.nameW, curY + 4, FluxTheme.ACCENT_CYAN);
            }

            curY += pillH + 2;
        }
    }

    /**
     * Module 17: Block Inspector (Standard line-of-sight raycast targeting)
     */
    private static void renderBlockInspector(DrawContext context, TextRenderer tr, MinecraftClient client, FluxConfig.BlockInspectorConfig cfg) {
        HitResult hit = client.crosshairTarget;
        World world = client.world;
        if (hit == null || world == null) return;

        FluxConfig config = FluxConfigManager.get();
        boolean useCache = config.fpsBoost.enabled && config.fpsBoost.hudCaching;
        FluxHudCache.BlockInspectorCacheData biCache = FluxHudCache.blockInspectorCache;
        if (useCache) {
            if (biCache.isValid(hit, world)) {
                FluxHudCache.recordHit();
            } else {
                FluxHudCache.recordMiss();
                biCache.update(hit, world, tr);
            }
        } else {
            biCache.update(hit, world, tr);
        }

        if (!biCache.hasTarget) return;

        int w = biCache.cachedWidth;
        int h = cfg.showHardness ? 36 : 22;

        if (cfg.background) {
            FluxRenderUtils.drawNineSliceTexture(context, FluxRenderUtils.TEX_SMOOTH_CARD, cfg.x, cfg.y, w, h, 6, 16, 256, 256);
        }

        // 3D Block item or 16x16 icon
        int iconX = cfg.x + 6;
        int iconY = cfg.y + (h - 16) / 2;
        if (biCache.cachedItem != null && !biCache.cachedItem.isEmpty()) {
            context.drawItem(biCache.cachedItem, iconX, iconY);
        } else {
            FluxRenderUtils.drawIcon(context, ICON_BLOCK, iconX + 1, iconY + 1, 14);
        }

        int textStartX = cfg.x + 26;
        if (cfg.showHardness) {
            // Row 1: Title (Block Name)
            FluxFont.drawWithShadow(context, tr, biCache.cachedBlockName, textStartX, cfg.y + 5, FluxTheme.TEXT_TITLE);
            // Row 2: Subtitle (Hardness & Tool)
            String sub = biCache.cachedHardnessStr + "  ·  " + biCache.cachedHarvestTool;
            FluxFont.drawWithShadow(context, tr, sub, textStartX, cfg.y + 19, FluxTheme.TEXT_MUTED);
        } else {
            FluxFont.drawWithShadow(context, tr, biCache.cachedBlockName, textStartX, cfg.y + 7, FluxTheme.TEXT_TITLE);
        }
    }

    /**
     * Module 15: Waypoints (2D in-game on-screen directional markers for player-created waypoints)
     */
    private static void renderWaypoints(DrawContext context, TextRenderer tr, ClientPlayerEntity player, FluxConfig.WaypointsConfig cfg) {
        if (cfg.list == null || cfg.list.isEmpty()) return;

        double px = player.getX();
        double py = player.getY() + player.getStandingEyeHeight();
        double pz = player.getZ();
        float yaw = player.getYaw();
        float pitch = player.getPitch();

        int screenW = context.getScaledWindowWidth();
        int screenH = context.getScaledWindowHeight();
        int centerX = screenW / 2;
        int centerY = screenH / 2;

        for (FluxConfig.Waypoint wp : cfg.list) {
            if (!wp.visible) continue;

            double dx = wp.x - px;
            double dy = wp.y - py;
            double dz = wp.z - pz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            double targetYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double diffYaw = MathHelper.wrapDegrees(targetYaw - yaw);
            double horizontalDist = Math.hypot(dx, dz);
            double targetPitch = -Math.toDegrees(Math.atan2(dy, horizontalDist));
            double diffPitch = MathHelper.wrapDegrees(targetPitch - pitch);

            // Display within 50 deg horizontal and 40 deg vertical FOV
            if (Math.abs(diffYaw) < 50 && Math.abs(diffPitch) < 40) {
                int sx = (int) (centerX + (diffYaw / 50.0) * (centerX - 40));
                int sy = (int) (centerY + (diffPitch / 40.0) * (centerY - 30));

                String distStr = (dist >= 1000) ? String.format(Locale.US, "%.1fkm", dist / 1000.0) : String.format(Locale.US, "%.0fm", dist);
                String tag = wp.name + " (" + distStr + ")";

                int tagW = FluxFont.getWidth(tr, tag) + 16;
                int tagH = 14;
                FluxRenderUtils.drawSmoothPill(context, sx - tagW / 2, sy - tagH / 2, tagW, tagH);
                FluxRenderUtils.drawIcon(context, ICON_WAYPOINT, sx - tagW / 2 + 3, sy - tagH / 2 + 2, 10);
                FluxFont.drawWithShadow(context, tr, tag, sx - tagW / 2 + 15, sy - tagH / 2 + 3, wp.color);
            }
        }
    }

    /**
     * Module 20: Session Stats Tracker (Compact HUD Widget)
     */
    private static void renderSessionStats(DrawContext context, TextRenderer tr, FluxConfig.SessionStatsConfig cfg) {
        String statsStr = SessionStatsManager.getPlaytimeFormatted() + " | " + SessionStatsManager.getBlocksBroken() + " mined | " + SessionStatsManager.getDistanceFormatted();
        int textW = FluxFont.getWidth(tr, statsStr);
        int totalW = textW + 12;
        int h = 16;
        int x = (cfg.x <= 0) ? context.getScaledWindowWidth() - totalW - 8 : cfg.x;
        int y = (cfg.y <= 0) ? context.getScaledWindowHeight() - 100 : cfg.y;

        if (cfg.background) {
            FluxRenderUtils.drawSmoothPill(context, x, y, totalW, h);
            FluxFont.draw(context, tr, statsStr, x + 6, y + 4, cfg.textColor);
        } else {
            FluxFont.drawWithShadow(context, tr, statsStr, x + 6, y + 4, cfg.textColor);
        }
    }

    /**
     * Enhanced Keystrokes with responsive 2-tier mouse buttons and tactile press glow.
     */
    private static void renderKeystrokes(DrawContext context, TextRenderer tr, GameOptions options, FluxConfig.KeystrokesConfig cfg) {
        int keySize = 26;
        int spacing = 3;
        int x = cfg.x;
        int y = cfg.y;

        // W key
        renderSingleKey(context, tr, x + keySize + spacing, y, keySize, keySize, "W", options.forwardKey.isPressed(), cfg);

        // A, S, D keys
        int row2Y = y + keySize + spacing;
        renderSingleKey(context, tr, x, row2Y, keySize, keySize, "A", options.leftKey.isPressed(), cfg);
        renderSingleKey(context, tr, x + keySize + spacing, row2Y, keySize, keySize, "S", options.backKey.isPressed(), cfg);
        renderSingleKey(context, tr, x + (keySize + spacing) * 2, row2Y, keySize, keySize, "D", options.rightKey.isPressed(), cfg);

        int currentY = row2Y + keySize + spacing;
        int totalRowWidth = keySize * 3 + spacing * 2;

        // 2-Tier Mouse Buttons (LMB / RMB + CPS meter)
        if (cfg.showMouseButtons) {
            int mouseWidth = (totalRowWidth - spacing) / 2;
            boolean lmbPressed = options.attackKey.isPressed();
            boolean rmbPressed = options.useKey.isPressed();

            int leftCps = CpsTracker.getLeftCps();
            int rightCps = CpsTracker.getRightCps();

            renderMouseKey(context, tr, x, currentY, mouseWidth, keySize, "LMB", leftCps, lmbPressed, cfg);
            renderMouseKey(context, tr, x + mouseWidth + spacing, currentY, mouseWidth, keySize, "RMB", rightCps, rmbPressed, cfg);

            currentY += keySize + spacing;
        }

        // Space bar with clean smooth indicator line
        if (cfg.showSpace) {
            boolean jumpPressed = options.jumpKey.isPressed();
            FluxRenderUtils.drawKeycap(context, x, currentY, totalRowWidth, 14, jumpPressed);

            int lineW = 44;
            int lineX = x + (totalRowWidth - lineW) / 2;
            int lineY = currentY + 6;
            int barColor = jumpPressed ? 0xFF030712 : FluxTheme.ACCENT_SKY;
            context.fill(lineX, lineY, lineX + lineW, lineY + 2, barColor);
        }
    }

    private static void renderSingleKey(DrawContext context, TextRenderer tr, int x, int y, int w, int h, String letter, boolean pressed, FluxConfig.KeystrokesConfig cfg) {
        int text = pressed ? 0xFF030712 : cfg.normalColor;

        FluxRenderUtils.drawKeycap(context, x, y, w, h, pressed);
        int textX = x + (w - FluxFont.getWidth(tr, letter, true)) / 2;
        int textY = y + (h - 8) / 2;
        FluxFont.draw(context, tr, letter, textX, textY, text, true);
    }

    private static void renderMouseKey(DrawContext context, TextRenderer tr, int x, int y, int w, int h, String btnName, int cps, boolean pressed, FluxConfig.KeystrokesConfig cfg) {
        int titleColor = pressed ? 0xFF030712 : cfg.normalColor;
        int cpsColor = pressed ? 0xFF0F172A : FluxTheme.TEXT_MUTED;

        FluxRenderUtils.drawKeycap(context, x, y, w, h, pressed);

        if (cfg.showCps) {
            // 2-Tier Layout: button name on top, CPS on bottom
            int nameX = x + (w - FluxFont.getWidth(tr, btnName, true)) / 2;
            FluxFont.draw(context, tr, btnName, nameX, y + 3, titleColor, true);

            String cpsStr = cps + " CPS";
            int cpsX = x + (w - FluxFont.getWidth(tr, cpsStr, true)) / 2;
            FluxFont.draw(context, tr, cpsStr, cpsX, y + 13, cpsColor, true);
        } else {
            int nameX = x + (w - FluxFont.getWidth(tr, btnName, true)) / 2;
            FluxFont.draw(context, tr, btnName, nameX, y + (h - 8) / 2, titleColor, true);
        }
    }

        private static void renderMovementIndicator(DrawContext context, TextRenderer tr, FluxConfig.MovementConfig cfg) {
        int x = cfg.indicatorX;
        int y = cfg.indicatorY;
        int pillH = 18;

        if (cfg.sprintActive) {
            String text = "[Sprint: On]";
            int textW = FluxFont.getWidth(tr, text);
            int pillW = textW + 18;
            int textX = x + (pillW - textW) / 2;
            int textY = y + (pillH - 8) / 2;
            FluxRenderUtils.drawSmoothPill(context, x, y, pillW, pillH);
            FluxFont.draw(context, tr, text, textX, textY, 0xFF4ADE80);
            y += pillH + 4;
        }

        if (cfg.sneakActive) {
            String text = "[Sneak: On]";
            int textW = FluxFont.getWidth(tr, text);
            int pillW = textW + 18;
            int textX = x + (pillW - textW) / 2;
            int textY = y + (pillH - 8) / 2;
            FluxRenderUtils.drawSmoothPill(context, x, y, pillW, pillH);
            FluxFont.draw(context, tr, text, textX, textY, 0xFFFBBF24);
        }
    }
}
