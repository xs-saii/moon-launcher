package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FluxToastManager;
import com.fluxlauncher.mod.gui.FluxHudEditorScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Authentic Liquid Cyber-Glass Mod Menu Dashboard for Flux Client.
 * Directly ported from the ApertureMod / Star Client architecture.
 * 
 * Features:
 * - Real 2-pass hardware Gaussian backdrop blur with refractive chassis lip
 * - 7-pass low-opacity Gaussian ambient occlusion drop shadow
 * - Analytical 10-segment subpixel corner arcs with normal-fringe AA
 * - 1:1 Physical TrueType Plus Jakarta Sans typography with 1px micro-occlusion shadows
 * - Smooth kinetic momentum scrolling and iOS / Lunar sliding toggle switches
 */
public final class FluxVectorDashboard {
    private static float animOpen = 0f;
    private static float time = 0f;
    private static int selectedCategory = 0; // 0 = ALL, 1 = HUD, 2 = VISUAL, 3 = MECHANIC, 4 = UTILITY
    public static final String[] CATEGORIES = {"ALL", "HUD", "VISUAL", "MECHANIC", "UTILITY"};

    // Module model
    public static final class ModItem {
        public final String id;
        public final String name;
        public final String desc;
        public final int category; // 0=HUD, 1=VISUAL, 2=MECHANIC, 3=UTILITY
        public final Identifier icon;
        public final BooleanSupplier getter;
        public final Consumer<Boolean> setter;
        public float toggleAnim;
        public float hoverAnim;

        public ModItem(String id, String name, String desc, int category, Identifier icon,
                       BooleanSupplier getter, Consumer<Boolean> setter) {
            this.id = id;
            this.name = name;
            this.desc = desc;
            this.category = category;
            this.icon = icon;
            this.getter = getter;
            this.setter = setter;
            this.toggleAnim = getter.getAsBoolean() ? 1.0f : 0.0f;
            this.hoverAnim = 0.0f;
        }
    }

    private static final List<ModItem> ALL_MODS = new ArrayList<>();
    private static final List<ModItem> filteredMods = new ArrayList<>();
    private static String filteredQuery = null;
    private static int filteredCategory = -1;
    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");
    private static boolean listeningForMenuKey = false;
    private static String editingModId = null;
    private static float modalScroll = 0f;
    private static float modalScrollTarget = 0f;
    private static boolean renderingModalControls = false;
    private static float modalControlsTop = 0f;
    private static float modalControlsBottom = 0f;

    private FluxVectorDashboard() {}

    public static boolean isModalOpen() {
        return editingModId != null;
    }

    public static void closeModal() {
        editingModId = null;
        modalScroll = modalScrollTarget = 0f;
    }

    private static void openDedicatedSettings(String moduleId) {
        FluxVectorInput.playOpen();
        editingModId = moduleId;
        modalScroll = modalScrollTarget = 0f;
        FluxVectorInput.searchFocused = false;
    }

    public static void openSettings(String moduleId) {
        FluxVectorOverlay.open();
        openDedicatedSettings(moduleId);
    }

    public static void scrollModal(double dy) {
        modalScrollTarget = Math.max(0f, modalScrollTarget - (float) dy * 28f);
    }

    public static void onOpen() {
        animOpen = 0f;
        FluxVectorInput.searchFocused = false;
        FluxVectorInput.clearOneShot();
        listeningForMenuKey = false;
        editingModId = null;
        modalScroll = modalScrollTarget = 0f;
        ensureModsRegistered();
    }

    private static void ensureModsRegistered() {
        if (!ALL_MODS.isEmpty()) return;
        FluxConfig cfg = FluxConfigManager.get();

        // Category 0: HUD
        ALL_MODS.add(new ModItem("fps", "FPS Display", "Live Frame Counter & Frametimes", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_fps.png"),
                () -> cfg.fps.enabled, v -> { cfg.fps.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("cps", "CPS Counter", "LMB + RMB Speed Tracker", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_cps.png"),
                () -> cfg.cps.enabled, v -> { cfg.cps.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("keystrokes", "Key Strokes", "Tactile WASD & Mouse HUD", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_keystrokes.png"),
                () -> cfg.keystrokes.enabled, v -> { cfg.keystrokes.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("coords", "Coordinates", "Position, Biome & Direction", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_coords.png"),
                () -> cfg.coords.enabled, v -> { cfg.coords.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("ping", "Ping & Server", "Real-Time Latency & TPS", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_ping.png"),
                () -> cfg.ping.enabled, v -> { cfg.ping.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("armor", "Armor Status", "Equipped Durability Tracker", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_armor.png"),
                () -> cfg.armor.enabled, v -> { cfg.armor.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("clock", "Clock HUD", "Real-World & In-Game Time", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_clock.png"),
                () -> cfg.clock.enabled, v -> { cfg.clock.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("healthIndicator", "Health Indicator", "Live Health & Absorption", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_armor.png"),
                () -> cfg.healthIndicator.enabled, v -> { cfg.healthIndicator.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("perfGraph", "Perf Graph", "Real-time Frame-Time Graph", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_graph.png"),
                () -> cfg.perfGraph.enabled, v -> { cfg.perfGraph.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("potionEffects", "Potion Effects", "Active Status Effect Timers", 0,
                Identifier.of("fluxmod", "textures/gui/icons/icon_potion.png"),
                () -> cfg.potionEffects.enabled, v -> { cfg.potionEffects.enabled = v; FluxConfigManager.save(); }));

        // Category 1: VISUAL
        ALL_MODS.add(new ModItem("animations", "Animations", "1.7 Classic Sword Blocking", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_animations.png"),
                () -> cfg.animations.enabled, v -> { cfg.animations.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("crosshair", "Custom Crosshair", "Reticle Shape & Dynamic Colors", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_crosshair.png"),
                () -> cfg.crosshair.enabled, v -> { cfg.crosshair.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("zoom", "Cinematic Zoom", "Smooth Camera Zoom & Easing", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_zoom.png"),
                () -> cfg.zoom.enabled, v -> { cfg.zoom.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("scoreboardTab", "Scoreboard", "Sleek Cyber Glass Overlays", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_scoreboard.png"),
                () -> cfg.scoreboardTab.restyleScoreboard, v -> {
                    cfg.scoreboardTab.restyleScoreboard = v;
                    cfg.scoreboardTab.restyleTabList = v;
                    FluxConfigManager.save();
                }));

        ALL_MODS.add(new ModItem("motionblur", "Motion Blur", "Photorealistic Shutter Dilation", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_motionblur.png"),
                () -> cfg.motionBlur.enabled, v -> { cfg.motionBlur.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("smoothhud", "Smooth Scrolling", "Fluid Inventory Scrolling", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_scoreboard.png"),
                () -> cfg.smoothHud.enabled, v -> { cfg.smoothHud.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("worldControls", "Time & Weather", "World Time and Weather Presets", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_clock.png"),
                () -> cfg.worldControls.enabled, v -> { cfg.worldControls.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("fullbright", "Fullbright", "Night Vision Gamma Boost", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_fullbright.png"),
                () -> cfg.fullbright.enabled, v -> { cfg.fullbright.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("betterGrass", "Better Grass", "Clean Block Texture Sides", 1,
                Identifier.of("fluxmod", "textures/gui/icons/icon_block.png"),
                () -> cfg.betterGrass.enabled, v -> { cfg.betterGrass.enabled = v; FluxConfigManager.save(); }));

        // Category 2: MECHANIC
        ALL_MODS.add(new ModItem("freelook", "Freelook 360", "Perspective Orbit Camera", 2,
                Identifier.of("fluxmod", "textures/gui/icons/icon_freelook.png"),
                () -> cfg.freelook.enabled, v -> { cfg.freelook.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toggleSprint", "Toggle Sprint", "One-Tap Persistent Sprint", 2,
                Identifier.of("fluxmod", "textures/gui/icons/icon_movement.png"),
                () -> cfg.movement.toggleSprint, v -> { cfg.movement.toggleSprint = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toggleSneak", "Toggle Sneak", "One-Tap Persistent Sneak", 2,
                Identifier.of("fluxmod", "textures/gui/icons/icon_movement.png"),
                () -> cfg.movement.toggleSneak, v -> { cfg.movement.toggleSneak = v; FluxConfigManager.save(); }));

        // Category 3: UTILITY
        ALL_MODS.add(new ModItem("blockInspector", "Block Inspector", "Target Block Metadata & ID", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_block.png"),
                () -> cfg.blockInspector.enabled, v -> { cfg.blockInspector.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("waypoints", "Waypoints", "Spatial In-World Markers", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_waypoint.png"),
                () -> cfg.waypoints.enabled, v -> { cfg.waypoints.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toasts", "Clean Toasts", "Minimalist Achievement Badges", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_toast.png"),
                () -> cfg.toasts.enabled, v -> { cfg.toasts.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("sessionStats", "Session Stats", "Live Playtime & K/D Tracker", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_stats.png"),
                () -> cfg.sessionStats.enabled, v -> { cfg.sessionStats.enabled = v; FluxConfigManager.save(); }));
    }

    private static boolean hit(float x, float y, float w, float h) {
        float mx = FluxVectorInput.mx;
        float my = FluxVectorInput.my;
        if (renderingModalControls && (my < modalControlsTop || my > modalControlsBottom)) return false;
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static boolean clicked(float x, float y, float w, float h) {
        return FluxVectorInput.clicked && hit(x, y, w, h);
    }

    public static void draw(float dt, int blurTex, int fbW, int fbH) {
        ensureModsRegistered();
        time += Math.max(0f, dt);
        animOpen = smooth(animOpen, 1f, dt, 14f);
        float ease = easeOutCubic(clamp01(animOpen));
        animScale = 0.96f + 0.04f * ease;
        animDY = 14f * (1f - ease);
        gAlpha = clamp01(animOpen * 1.5f);
        hudFontScale = 1f;
        syncCanvasMouse(FluxVectorOverlay.mousePxX, FluxVectorOverlay.mousePxY);

        // Blur and softly dim the live scene across the whole viewport while
        // the Right Shift dashboard is open, not only inside its glass chassis.
        if (dl != null && blurTex != 0 && fbW > 0 && fbH > 0) {
            dl.addImage((long) blurTex, 0f, 0f, fbW, fbH,
                    0f, 1f, 1f, 0f, col(WHITE));
            dl.addRectFilled(0f, 0f, fbW, fbH,
                    col(new float[]{0.008f, 0.012f, 0.022f, 0.28f}));
        }

        // Settings replace the dashboard rather than covering its module cards.
        if (editingModId != null) {
            optionsModal(dt);
            return;
        }

        // 1. Chassis Pass
        chassis(blurTex, fbW, fbH);

        // 2. Header & Branding
        header();
        if (!FluxVectorOverlay.visible) return;

        // 3. Category Tabs & Search Capsule
        navigation();

        // 4. Mod Grid with Subpixel AA Cards & Smooth Sliders
        modGrid(dt);

    }

    private static void chassis(int blurTex, int fbW, int fbH) {
        // 7-Pass Gaussian Ambient Shadow
        shadow(0, 0, CANVAS_W, CANVAS_H, 24f);

        float[] a = pt(0, 0), b = pt(CANVAS_W, CANVAS_H);
        if (dl != null && blurTex != 0 && fbW > 0 && fbH > 0) {
            // Real hardware backdrop blur with refractive lip
            dl.addImageRounded((long) blurTex, a[0], a[1], b[0], b[1],
                    clamp01(a[0] / fbW + 0.006f), 1f - clamp01(a[1] / fbH + 0.006f),
                    clamp01(b[0] / fbW - 0.006f), 1f - clamp01(b[1] / fbH - 0.006f),
                    col(WHITE), 24f * scale * animScale);

            float[] insetA = pt(2.5f, 2.5f), insetB = pt(CANVAS_W - 2.5f, CANVAS_H - 2.5f);
            dl.addImageRounded((long) blurTex, insetA[0], insetA[1], insetB[0], insetB[1],
                    clamp01(insetA[0] / fbW), 1f - clamp01(insetA[1] / fbH),
                    clamp01(insetB[0] / fbW), 1f - clamp01(insetB[1] / fbH),
                    col(WHITE), 21.5f * scale * animScale);
        }

        // Obsidian acrylic chassis bed
        fillRect(0, 0, CANVAS_W, CANVAS_H, 24f, new float[]{0.025f, 0.035f, 0.055f, 0.82f});

        // Analytical subpixel normal-fringe gradient mesh
        gradient(0, 0, CANVAS_W, CANVAS_H, 24f,
                new float[]{0.85f, 0.92f, 1f, 0.08f}, new float[]{0.05f, 0.05f, 0.08f, 0.03f});

        // Outer perimeter stroke (1.0px hairline)
        strokeRect(0.5f, 0.5f, CANVAS_W - 1f, CANVAS_H - 1f, 24f, 1f, withAlpha(WHITE, 0.22f));

        // Inset optical refraction stroke (offset 1.5px, 0.6px thickness)
        strokeRect(2f, 2f, CANVAS_W - 4f, CANVAS_H - 4f, 22f, 0.7f, withAlpha(WHITE, 0.05f));
    }

    private static void header() {
        // Draw Crescent Logo Icon
        int texId = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        if (texId != 0 && dl != null) {
            float[] lp1 = pt(28, 22);
            float[] lp2 = pt(28 + 26, 22 + 26);
            dl.addImage((long) texId, lp1[0], lp1[1], lp2[0], lp2[1], 0f, 0f, 1f, 1f, col(WHITE));
        }

        // Brand Typography in Plus Jakarta Sans
        text("FLUX CLIENT", 64, 20, 0, WHITE);

        // Header Action: HUD Editor Pill Button
        float hudBtnX = CANVAS_W - 250;
        float hudBtnY = 20;
        float hudBtnW = 96;
        float hudBtnH = 28;
        boolean hudHov = hit(hudBtnX, hudBtnY, hudBtnW, hudBtnH);
        control(hudBtnX, hudBtnY, hudBtnW, hudBtnH, 14f, hudHov, false);
        textBox("HUD Editor", hudBtnX, hudBtnY, hudBtnW, hudBtnH, 5, WHITE, true, true);
        if (clicked(hudBtnX, hudBtnY, hudBtnW, hudBtnH)) {
            FluxVectorInput.playClick();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null) {
                net.minecraft.client.gui.screen.Screen parent = mc.currentScreen;
                FluxVectorOverlay.close();
                mc.setScreen(new FluxHudEditorScreen(parent, true));
            }
        }

        // Header Action: Rebind Menu Key Pill Button
        float keyBtnX = CANVAS_W - 146;
        float keyBtnY = 20;
        float keyBtnW = 86;
        float keyBtnH = 28;
        boolean keyHov = hit(keyBtnX, keyBtnY, keyBtnW, keyBtnH);
        String keyLabel = listeningForMenuKey ? "> Key <" : "Key: RSHIFT";
        control(keyBtnX, keyBtnY, keyBtnW, keyBtnH, 14f, keyHov, listeningForMenuKey);
        textBox(keyLabel, keyBtnX, keyBtnY, keyBtnW, keyBtnH, 5, listeningForMenuKey ? DARK_TEXT : WHITE, true, true);
        if (clicked(keyBtnX, keyBtnY, keyBtnW, keyBtnH)) {
            listeningForMenuKey = !listeningForMenuKey;
            FluxVectorInput.playClick();
        }

        // Header Action: Close Button [✕]
        float closeX = CANVAS_W - 52;
        float closeY = 20;
        float closeSize = 28;
        boolean closeHov = hit(closeX, closeY, closeSize, closeSize);
        control(closeX, closeY, closeSize, closeSize, 14f, closeHov, false);
        line(closeX + 9, closeY + 9, closeX + closeSize - 9, closeY + closeSize - 9, 1.8f, WHITE);
        line(closeX + closeSize - 9, closeY + 9, closeX + 9, closeY + closeSize - 9, 1.8f, WHITE);
        if (clicked(closeX, closeY, closeSize, closeSize)) {
            FluxVectorInput.playClick();
            FluxVectorOverlay.close();
        }

        // Header Divider Line
        line(28, 62, CANVAS_W - 28, 62, 1f, withAlpha(WHITE, 0.08f));
    }

    private static void navigation() {
        // Category Pills on Row 2
        float navX = FluxMenuLayout.MARGIN;
        float navY = FluxMenuLayout.NAV_TOP;
        float pillH = FluxMenuLayout.NAV_HEIGHT;

        for (int c = 0; c < CATEGORIES.length; c++) {
            String cat = CATEGORIES[c];
            float[] sz = textSize(cat, 5);
            float pillW = sz[0] + 28f;
            boolean isSel = (selectedCategory == c) && FluxVectorInput.searchBuffer.isEmpty();
            boolean isHov = hit(navX, navY, pillW, pillH);

            control(navX, navY, pillW, pillH, pillH / 2f, isHov, isSel);
            textBox(cat, navX, navY, pillW, pillH, 5, isSel ? DARK_TEXT : WHITE, true, true);

            if (clicked(navX, navY, pillW, pillH)) {
                selectedCategory = c;
                FluxVectorInput.searchBuffer = "";
                FluxVectorInput.searchFocused = false;
                FluxVectorInput.scrollTarget = 0f;
                FluxVectorInput.playClick();
            }

            navX += pillW + 8f;
        }

        // Search Capsule Pill on Right
        float searchW = 200;
        float searchH = 26;
        float searchX = CANVAS_W - 28 - searchW;
        float searchY = 76;
        boolean searchHov = hit(searchX, searchY, searchW, searchH);
        boolean searchFoc = FluxVectorInput.searchFocused;

        control(searchX, searchY, searchW, searchH, searchH / 2f, searchHov, searchFoc);

        String displaySearch = FluxVectorInput.searchBuffer.isEmpty() ? "Search mods..." : FluxVectorInput.searchBuffer;
        float[] textColor = FluxVectorInput.searchBuffer.isEmpty() ? withAlpha(WHITE, 0.85f) : (searchFoc ? DARK_TEXT : WHITE);
        pushClip(searchX + 12f, searchY + 2f, searchW - 24f, searchH - 4f);
        float queryWidth = textSize(FluxVectorInput.searchBuffer, 4)[0];
        float searchOffset = searchFoc ? Math.max(0f, queryWidth - (searchW - 36f)) : 0f;
        text(displaySearch, searchX + 16 - searchOffset, searchY + 6, 4, textColor);

        // Blinking cursor when focused
        if (searchFoc && ((int) (FluxVectorInput.cursorTimer * 2f) % 2 == 0)) {
            float[] querySz = textSize(FluxVectorInput.searchBuffer, 4);
            float curX = searchX + 16 + querySz[0] + 2f - searchOffset;
            line(curX, searchY + 6, curX, searchY + searchH - 6, 1.5f, DARK_TEXT);
        }
        popClip();

        if (clicked(searchX, searchY, searchW, searchH)) {
            FluxVectorInput.searchFocused = true;
            FluxVectorInput.playClick();
        }
    }

    private static void modGrid(float dt) {
        float gridX = FluxMenuLayout.MARGIN;
        float gridY = FluxMenuLayout.GRID_TOP;
        float cardInset = FluxMenuLayout.GRID_INSET;
        float gridW = CANVAS_W - 2f * gridX;
        float gridH = CANVAS_H - gridY - 20;

        // Clip grid viewport
        pushClip(gridX - 4f, gridY, gridW + 8f, gridH);

        // Filter mods
        String q = FluxVectorInput.searchBuffer.trim().toLowerCase(Locale.ROOT);
        if (!q.equals(filteredQuery) || selectedCategory != filteredCategory) {
            filteredMods.clear();
            for (ModItem m : ALL_MODS) {
                if (selectedCategory > 0 && m.category != selectedCategory - 1) continue;
                if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT).contains(q)
                        && !m.desc.toLowerCase(Locale.ROOT).contains(q)) continue;
                filteredMods.add(m);
            }
            filteredQuery = q;
            filteredCategory = selectedCategory;
            FluxVectorInput.scrollTarget = FluxVectorInput.scrollY = 0f;
        }
        List<ModItem> filtered = filteredMods;

        // The dashboard keeps a deliberate three-column rhythm at every GUI scale.
        int numCols = 3;
        float colGap = FluxMenuLayout.GAP;
        float rowGap = FluxMenuLayout.GAP;
        float cardW = (gridW - (numCols - 1) * colGap) / numCols;
        float cardH = FluxMenuLayout.CARD_HEIGHT;

        int totalRows = (filtered.size() + numCols - 1) / numCols;
        float totalContentH = Math.max(0f, totalRows * (cardH + rowGap) - rowGap) + cardInset * 2f;
        float maxScroll = FluxMenuLayout.scrollLimit(totalRows, cardH, rowGap, cardInset, gridH);
        FluxVectorInput.scrollTarget = Math.max(0f, Math.min(maxScroll, FluxVectorInput.scrollTarget));
        FluxVectorInput.scrollY = Math.max(0f, Math.min(maxScroll, FluxVectorInput.scrollY));

        float curScroll = FluxVectorInput.scrollY;
        if (filtered.isEmpty()) {
            textBox("No matching modules", gridX, gridY + 24f, gridW, 32f, 2, WHITE, true, true);
        }

        for (int i = 0; i < filtered.size(); i++) {
            ModItem mod = filtered.get(i);
            int row = i / numCols;
            int col = i % numCols;

            float cardX = gridX + col * (cardW + colGap);
            float cardY = gridY + cardInset + row * (cardH + rowGap) - curScroll;

            // Frustum cull cards outside viewport
            if (cardY + cardH < gridY || cardY > gridY + gridH) {
                continue;
            }

            boolean isHover = hit(cardX, cardY, cardW, cardH)
                    && FluxVectorInput.my >= gridY && FluxVectorInput.my <= gridY + gridH;
            boolean active = mod.getter.getAsBoolean();

            // Smooth animations
            mod.toggleAnim = smooth(mod.toggleAnim, active ? 1f : 0f, dt, 18f);
            mod.hoverAnim = smooth(mod.hoverAnim, isHover ? 1f : 0f, dt, 16f);

            // Draw Squircle Card with 10-segment normal-fringe AA
            card(cardX, cardY, cardW, cardH, 12f, isHover, active);

            // Compact icon and text keep each module readable without dominating the grid.
            int tex = getTextureId(mod.icon);
            float cardPad = 13f;
            float iconSize = 24f;
            if (tex != 0 && dl != null) {
                float[] ip1 = pt(cardX + cardPad, cardY + 9);
                float[] ip2 = pt(cardX + cardPad + iconSize, cardY + 9 + iconSize);
                int iconColor = col(WHITE);
                dl.addImage((long) tex, ip1[0], ip1[1], ip2[0], ip2[1], 0f, 0f, 1f, 1f, iconColor);
            }

            // Ellipsize both lines inside the card so narrower responsive columns never overlap.
            float textStartX = cardX + cardPad + iconSize + 8;
            float textW = Math.max(24f, cardW - (textStartX - cardX) - cardPad);
            textEllipsis(mod.name, textStartX, cardY + 10, textW, 2, WHITE);
            textEllipsis(mod.desc, textStartX, cardY + 31, textW, 4, withAlpha(WHITE, 0.78f));

            // Card Footer: Options Button on Left, Toggle Switch on Right
            float footerY = cardY + cardH - 23;

            // Options Button Pill
            float optBtnW = Math.min(76f, cardW * 0.46f);
            float optBtnH = 18f;
            float optBtnX = cardX + cardPad;
            boolean optHov = isHover && hit(optBtnX, footerY, optBtnW, optBtnH);
            control(optBtnX, footerY, optBtnW, optBtnH, 8.5f, optHov, false);
            textBox("OPTIONS", optBtnX, footerY, optBtnW, optBtnH, 5, WHITE, true, true);

            if (optHov && FluxVectorInput.clicked && editingModId == null) {
                openDedicatedSettings(mod.id);
            }

            // Right-click opens module settings on a dedicated screen, not over the grid.
            if (isHover && FluxVectorInput.rightClicked && editingModId == null) {
                openDedicatedSettings(mod.id);
            }

            // Toggle Switch Slider on Right
            float swW = 36;
            float swH = 18;
            float swX = cardX + cardW - swW - cardPad;
            float swY = footerY;
            boolean swHov = hit(swX, swY, swW, swH);

            drawToggleSwitch(swX, swY, swW, swH, active, mod.toggleAnim);

            // Clicking switch or card body (outside options button) toggles the mod!
            if (isHover && FluxVectorInput.clicked && !optHov && editingModId == null) {
                boolean next = !active;
                mod.setter.accept(next);
                FluxVectorInput.playToggle(next);
            }
        }

        popClip();

        // Scrollbar Track & Thumb
        if (totalContentH > gridH && gridH > 20f) {
            float trackX = gridX + gridW + 10;
            float trackY = gridY;
            float trackH = gridH;
            float ratio = gridH / totalContentH;
            float thumbH = Math.max(28f, trackH * ratio);
            float thumbY = trackY + (curScroll / maxScroll) * (trackH - thumbH);

            fillRect(trackX, trackY, 3f, trackH, 1.5f, new float[]{1f, 1f, 1f, 0.05f});
            fillRect(trackX, thumbY, 3f, thumbH, 1.5f, new float[]{1f, 1f, 1f, 0.35f});
        }
    }

    private static void optionsModal(float dt) {
        float modalW = 560;
        float rowH = FluxMenuLayout.ROW_HEIGHT;
        float rowGap = FluxMenuLayout.ROW_GAP;
        float contentH = estimatedControlHeight(editingModId, rowH, rowGap);
        float modalH = Math.min(400f, Math.max(150f, 82f + contentH + 20f));
        float modalX = (CANVAS_W - modalW) / 2f;
        float modalY = (CANVAS_H - modalH) / 2f;

        // Modal Chassis with 7-pass shadow and specular top hairline
        shadow(modalX, modalY, modalW, modalH, 20f);
        panel(modalX, modalY, modalW, modalH, 20f);

        ModItem mod = null;
        for (ModItem m : ALL_MODS) {
            if (m.id.equals(editingModId)) {
                mod = m;
                break;
            }
        }
        String modName = mod != null ? mod.name : "Module Settings";
        String modDesc = mod != null ? mod.desc : "";

        // Header Icon
        if (mod != null) {
            int tex = getTextureId(mod.icon);
            if (tex != 0 && dl != null) {
                float[] ip1 = pt(modalX + 24, modalY + 22);
                float[] ip2 = pt(modalX + 24 + 28, modalY + 22 + 28);
                dl.addImage((long) tex, ip1[0], ip1[1], ip2[0], ip2[1], 0f, 0f, 1f, 1f, col(WHITE));
            }
        }

        float headerTextW = modalW - 190f;
        textEllipsis(modName, modalX + 62, modalY + 20, headerTextW, 6, WHITE);
        textEllipsis(modDesc, modalX + 62, modalY + 44, headerTextW, 4, withAlpha(WHITE, 0.70f));

        // Master Toggle on top right
        if (mod != null) {
            float swW = 38;
            float swH = 20;
            float swX = modalX + modalW - swW - 68;
            float swY = modalY + 24;
            boolean active = mod.getter.getAsBoolean();
            drawToggleSwitch(swX, swY, swW, swH, active, mod.toggleAnim);
            if (clicked(swX, swY, swW, swH)) {
                boolean next = !active;
                mod.setter.accept(next);
                FluxVectorInput.playToggle(next);
            }
        }

        // Close Button [✕]
        float closeX = modalX + modalW - 44;
        float closeY = modalY + 20;
        float closeSize = 28;
        boolean closeHov = hit(closeX, closeY, closeSize, closeSize);
        control(closeX, closeY, closeSize, closeSize, 14f, closeHov, false);
        line(closeX + 9, closeY + 9, closeX + closeSize - 9, closeY + closeSize - 9, 1.8f, WHITE);
        line(closeX + closeSize - 9, closeY + 9, closeX + 9, closeY + closeSize - 9, 1.8f, WHITE);
        if (clicked(closeX, closeY, closeSize, closeSize)) {
            FluxVectorInput.playClick();
            editingModId = null;
            return;
        }

        // Divider
        line(modalX + 24, modalY + 70, modalX + modalW - 24, modalY + 70, 1f, withAlpha(WHITE, 0.08f));

        // Render Options for the module
        float optX = modalX + 24;
        float optY = modalY + 82;
        float optW = modalW - 48;
        float visibleH = Math.max(1f, modalH - 82f - 14f);
        float maxScroll = Math.max(0f, contentH - visibleH);
        modalScrollTarget = Math.max(0f, Math.min(maxScroll, modalScrollTarget));
        modalScroll = Math.max(0f, Math.min(maxScroll, modalScroll));
        modalScroll = smooth(modalScroll, modalScrollTarget, dt, 18f);
        float viewBottom = optY + visibleH;
        pushClip(modalX + 12, optY - 3f, modalW - 24, visibleH + 3f);
        renderingModalControls = true;
        modalControlsTop = optY;
        modalControlsBottom = viewBottom;
        try {
            renderModuleControls(editingModId, optX, optY - modalScroll, optW, rowH, rowGap, dt);
        } finally {
            renderingModalControls = false;
            popClip();
        }

        if (maxScroll > 0f) {
            float trackX = modalX + modalW - 10f;
            float thumbH = Math.max(24f, visibleH * visibleH / contentH);
            float thumbY = optY + (visibleH - thumbH) * (modalScroll / maxScroll);
            fillRect(trackX, optY, 2.5f, visibleH, 1.25f, withAlpha(WHITE, 0.10f));
            fillRect(trackX, thumbY, 2.5f, thumbH, 1.25f, withAlpha(WHITE, 0.52f));
        }
    }

    private static float estimatedControlHeight(String id, float rowH, float rowGap) {
        int rows = switch (id) {
            case "fps", "cps", "keystrokes", "coords", "animations", "zoom" -> 3;
            case "crosshair" -> 8;
            case "ping", "clock", "worldControls", "healthIndicator", "potionEffects", "freelook" -> 2;
            case "motionblur" -> 5;
            case "smoothhud" -> 2;
            case "scoreboardTab", "armor" -> 4;
            case "toasts" -> 5;
            case "perfGraph", "blockInspector", "toggleSprint", "toggleSneak" -> 3;
            default -> 1;
        };
        if ("crosshair".equals(id)) {
            return 64f + rowGap + 7 * rowH + 6 * rowGap;
        }
        return rows * rowH + Math.max(0, rows - 1) * rowGap;
    }

    private static void renderModuleControls(String id, float x, float y, float w, float rowH, float rowGap, float dt) {
        FluxConfig cfg = FluxConfigManager.get();
        float curY = y;

        switch (id) {
            case "fps" -> {
                drawToggleRow("Show Frametimes", "Display milliseconds latency per frame", cfg.fps.showFrameTime, v -> {
                    cfg.fps.showFrameTime = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Background Badge", "Render translucent cyber-glass badge behind text", cfg.fps.background, v -> {
                    cfg.fps.background = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawScaleRow("HUD Scale", cfg.fps.scale, v -> {
                    cfg.fps.scale = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "cps" -> {
                drawToggleRow("Show Right-Click (RMB)", "Display separate clicks-per-second for right mouse button", cfg.cps.showRmb, v -> {
                    cfg.cps.showRmb = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Background Badge", "Render translucent cyber-glass badge behind text", cfg.cps.background, v -> {
                    cfg.cps.background = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawScaleRow("HUD Scale", cfg.cps.scale, v -> {
                    cfg.cps.scale = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "keystrokes" -> {
                drawToggleRow("Show Spacebar", "Render wide tactile spacebar indicator", cfg.keystrokes.showSpace, v -> {
                    cfg.keystrokes.showSpace = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Show Mouse Buttons", "Render LMB and RMB with live CPS values", cfg.keystrokes.showMouseButtons, v -> {
                    cfg.keystrokes.showMouseButtons = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawScaleRow("Keystrokes Scale", cfg.keystrokes.scale, v -> {
                    cfg.keystrokes.scale = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "coords" -> {
                drawToggleRow("Show Direction & Facing", "Display compass cardinal direction (NORTH, SOUTH, etc.)", cfg.coords.showDirection, v -> {
                    cfg.coords.showDirection = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Show Nether Coordinates", "Calculate corresponding Nether / Overworld portal coordinates", cfg.coords.showNetherCoords, v -> {
                    cfg.coords.showNetherCoords = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Color-Coded Coordinate Axes", "Highlight X, Y, Z coordinates with distinct contrast", cfg.coords.colorCodedAxes, v -> {
                    cfg.coords.colorCodedAxes = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "ping" -> {
                drawToggleRow("Show Server Address", "Display connected server domain or IP address", cfg.ping.showServerAddress, v -> {
                    cfg.ping.showServerAddress = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Background Badge", "Render translucent cyber-glass badge behind text", cfg.ping.background, v -> {
                    cfg.ping.background = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "clock" -> {
                drawToggleRow("24-Hour Time Format", "Switch between 12-hour (AM/PM) and 24-hour military clock", cfg.clock.use24Hour, v -> {
                    cfg.clock.use24Hour = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Show Day of Week", "Display current weekday abbreviation (Mon, Tue, etc.)", cfg.clock.showDay, v -> {
                    cfg.clock.showDay = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "healthIndicator" -> {
                drawToggleRow("Show Absorption", "Include golden-heart absorption in the readout", cfg.healthIndicator.showAbsorption, v -> {
                    cfg.healthIndicator.showAbsorption = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawScaleRow("HUD Scale", cfg.healthIndicator.scale, v -> {
                    cfg.healthIndicator.scale = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "worldControls" -> {
                drawSelectorRow("Time of Day", new String[]{"DAWN", "NOON", "SUNSET", "MIDNIGHT"},
                        cfg.worldControls.timePreset, v -> {
                            cfg.worldControls.timePreset = v;
                            sendWorldCommand("time set " + switch (v) {
                                case "DAWN" -> "0";
                                case "SUNSET" -> "12000";
                                case "MIDNIGHT" -> "18000";
                                default -> "6000";
                            });
                        }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawSelectorRow("Weather", new String[]{"CLEAR", "RAIN", "THUNDER"},
                        cfg.worldControls.weatherPreset, v -> {
                            cfg.worldControls.weatherPreset = v;
                            sendWorldCommand("weather " + v.toLowerCase());
                        }, x, curY, w, rowH);
            }
            case "crosshair" -> {
                // Dedicated full-width live crosshair preview card at top
                float prevH = 64f;
                card(x, curY, w, prevH, 12f, false, false);
                strokeRect(x, curY, w, prevH, 12f, 0.8f, withAlpha(WHITE, 0.16f));

                text("Live Reticle Simulation", x + 18, curY + 14, 5, WHITE);
                text("Real-time preview of shape, scale, outline & gap", x + 18, curY + 34, 4, withAlpha(WHITE, 0.65f));

                float targetBoxW = 100f;
                float targetX = x + w - targetBoxW - 14f;
                float targetY = curY + 8f;
                float targetH = prevH - 16f;
                fillRect(targetX, targetY, targetBoxW, targetH, 8f, new float[]{0.04f, 0.06f, 0.10f, 0.80f});
                strokeRect(targetX, targetY, targetBoxW, targetH, 8f, 0.8f, withAlpha(WHITE, 0.14f));

                float previewCenterX = targetX + targetBoxW / 2f;
                float previewCenterY = targetY + targetH / 2f;
                line(targetX + 12f, previewCenterY, targetX + targetBoxW - 12f, previewCenterY, 0.8f, withAlpha(WHITE, 0.12f));
                line(previewCenterX, targetY + 6f, previewCenterX, targetY + targetH - 6f, 0.8f, withAlpha(WHITE, 0.12f));
                drawLiveCrosshairPreview(previewCenterX, previewCenterY, cfg.crosshair);
                curY += prevH + rowGap;

                String[] shapes = {"CROSS", "DOT", "CIRCLE", "ARROW", "T_SHAPE", "SQUARE"};
                drawSelectorRow("Reticle Shape", shapes, cfg.crosshair.shape, v -> {
                    cfg.crosshair.shape = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("High-Contrast Outline", "Render dark drop shadow perimeter for bright terrain & snow visibility", cfg.crosshair.outline, v -> {
                    cfg.crosshair.outline = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Center Reticle Dot", "Display dedicated focal point pixel in crosshair center", cfg.crosshair.dot, v -> {
                    cfg.crosshair.dot = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Dynamic Cooldown Bloom", "Expand crosshair gap during weapon swing cooldown", cfg.crosshair.dynamic, v -> {
                    cfg.crosshair.dynamic = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawIntRangeRow("Arm Length", cfg.crosshair.size, 1, 24, v -> {
                    cfg.crosshair.size = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawIntRangeRow("Line Thickness", cfg.crosshair.thickness, 1, 12, v -> {
                    cfg.crosshair.thickness = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawIntRangeRow("Center Gap", cfg.crosshair.gap, 0, 20, v -> {
                    cfg.crosshair.gap = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "animations" -> {
                String[] modes = {"1.7 Classic", "Smooth Slide", "1.7 Blockhit"};
                int currentMode = Math.max(0, Math.min(2, cfg.animations.mode - 1));
                drawSelectorRow("Combat Style", modes, modes[currentMode], v -> {
                    int idx = 1;
                    if (v.equals("Smooth Slide")) idx = 2;
                    else if (v.equals("1.7 Blockhit")) idx = 3;
                    cfg.animations.mode = idx;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Old 1.7 Sword Blocking", "Enable classic 1.7 left+right click defensive posture", cfg.animations.swordBlocking, v -> {
                    cfg.animations.swordBlocking = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Old Re-equip Dip", "Restore classic 1.7 item switch height transition", cfg.animations.oldReequip, v -> {
                    cfg.animations.oldReequip = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "zoom" -> {
                drawToggleRow("Smooth Cinematic Interpolation", "Ultra-smooth fluid camera zoom easing curve", cfg.zoom.smoothInterpolation, v -> {
                    cfg.zoom.smoothInterpolation = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Scroll Wheel Variable Zoom", "Adjust magnification factor dynamically with mouse wheel", cfg.zoom.scrollZoom, v -> {
                    cfg.zoom.scrollZoom = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Sensitivity Reduction", "Lower camera look sensitivity proportionately while zooming", cfg.zoom.reduceMouseSensitivity, v -> {
                    cfg.zoom.reduceMouseSensitivity = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "scoreboardTab" -> {
                drawToggleRow("Cyber-Glass Scoreboard", "Render sleek obsidian panel instead of vanilla red numbers", cfg.scoreboardTab.restyleScoreboard, v -> {
                    cfg.scoreboardTab.restyleScoreboard = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Hide Red Number Scores", "Hide vanilla scoreboard numeric column for clean readability", cfg.scoreboardTab.hideNumbers, v -> {
                    cfg.scoreboardTab.hideNumbers = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Cyber-Glass Tab List", "Modernize player list with rounded cards and ping badges", cfg.scoreboardTab.restyleTabList, v -> {
                    cfg.scoreboardTab.restyleTabList = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Custom Flux Font", "Use Plus Jakarta Sans vector typography across scoreboard", cfg.scoreboardTab.customFont, v -> {
                    cfg.scoreboardTab.customFont = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "motionblur" -> {
                drawToggleRow("Motion Blur", "FPS-independent temporal accumulation; HUD text stays 100% crisp", cfg.motionBlur.enabled, v -> {
                    cfg.motionBlur.enabled = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                int currentLevel = Math.clamp(Math.round(cfg.motionBlur.blurStrength * 10f), 1, 10);
                drawIntRangeRow("Blur Strength (1 - 10)", currentLevel, 1, 10, lvl -> {
                    cfg.motionBlur.blurStrength = lvl / 10f;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                String currentQualityStr = switch (cfg.motionBlur.quality) {
                    case 0 -> "Performance";
                    case 2 -> "Quality";
                    default -> "Balanced";
                };
                drawSelectorRow("Quality Mode", new String[]{"Performance", "Balanced", "Quality"}, currentQualityStr, opt -> {
                    cfg.motionBlur.quality = switch (opt) {
                        case "Performance" -> 0;
                        case "Quality" -> 2;
                        default -> 1;
                    };
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("Adaptive Blur", "Attenuate smear during rapid camera snaps and flicks", cfg.motionBlur.adaptiveBlur, v -> {
                    cfg.motionBlur.adaptiveBlur = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawToggleRow("FPS Safety Limit", "Automatically pause blur below the selected FPS limit", cfg.motionBlur.autoDisableBelowFps > 0, v -> {
                    cfg.motionBlur.autoDisableBelowFps = v ? 60 : 0;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "smoothhud" -> {
                drawToggleRow("Smooth Scrolling", "Fluid, interpolated inventory scrolling", cfg.smoothHud.enabled, v -> {
                    cfg.smoothHud.enabled = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
                curY += rowH + rowGap;

                drawIntRangeRow("Scroll Smoothness (1 - 10)", cfg.smoothHud.scrollSpeed, 1, 10, v -> {
                    cfg.smoothHud.scrollSpeed = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "armor" -> {
                drawToggleRow("Horizontal Layout", "Arrange armor in a row", cfg.armor.horizontal, v -> { cfg.armor.horizontal = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Durability Text", "Show remaining durability", cfg.armor.showDurabilityText, v -> { cfg.armor.showDurabilityText = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Durability Bar", "Show durability progress", cfg.armor.showDurabilityBar, v -> { cfg.armor.showDurabilityBar = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Offhand Equipment", "Include the offhand slot", cfg.armor.showOffhand, v -> { cfg.armor.showOffhand = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "perfGraph" -> {
                drawIntRangeRow("Graph Width", cfg.perfGraph.width, 80, 240, v -> { cfg.perfGraph.width = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawIntRangeRow("Graph Height", cfg.perfGraph.height, 30, 80, v -> { cfg.perfGraph.height = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Background", "Show a glass panel behind the graph", cfg.perfGraph.background, v -> { cfg.perfGraph.background = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "potionEffects" -> {
                drawToggleRow("Expiring Effects", "Flash when an effect is about to expire", cfg.potionEffects.blinkExpiring, v -> { cfg.potionEffects.blinkExpiring = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Background", "Show a panel behind effects", cfg.potionEffects.background, v -> { cfg.potionEffects.background = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "freelook" -> {
                drawToggleRow("Invert Pitch", "Invert vertical camera movement", cfg.freelook.invertPitch, v -> { cfg.freelook.invertPitch = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawRangeRow("Camera Sensitivity", cfg.freelook.sensitivity, 0.5f, 2.5f, 0.1f, v -> { cfg.freelook.sensitivity = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "toggleSprint", "toggleSneak" -> {
                drawToggleRow("Toggle Sprint", "Keep sprint active after releasing the key", cfg.movement.toggleSprint, v -> { cfg.movement.toggleSprint = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Toggle Sneak", "Keep sneak active after releasing the key", cfg.movement.toggleSneak, v -> { cfg.movement.toggleSneak = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("HUD Indicator", "Show movement state on the HUD", cfg.movement.showHudIndicator, v -> { cfg.movement.showHudIndicator = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "blockInspector" -> {
                drawToggleRow("Block Hardness", "Show the targeted block's hardness", cfg.blockInspector.showHardness, v -> { cfg.blockInspector.showHardness = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Harvest Tool", "Show the required tool", cfg.blockInspector.showHarvestTool, v -> { cfg.blockInspector.showHarvestTool = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Background", "Show a panel behind block information", cfg.blockInspector.background, v -> { cfg.blockInspector.background = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            }
            case "toasts" -> {
                drawToggleRow("Durability Alerts", "Warn when equipment durability is low", cfg.toasts.lowDurability, v -> { cfg.toasts.lowDurability = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Health Alerts", "Warn when health is low", cfg.toasts.lowHealth, v -> { cfg.toasts.lowHealth = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Hunger Alerts", "Warn when hunger is low", cfg.toasts.lowHunger, v -> { cfg.toasts.lowHunger = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;
                drawToggleRow("Alert Sounds", "Play a sound with notifications", cfg.toasts.sound, v -> { cfg.toasts.sound = v; FluxConfigManager.save(); }, x, curY, w, rowH);
                curY += rowH + rowGap;

                // Send test toast notification card
                boolean testHov = hit(x, curY, w, rowH);
                card(x, curY, w, rowH, 12f, testHov, false);
                text("Trigger Test Notification", x + 16, curY + 8, 2, WHITE);
                text("Preview the custom cyber-glass toast alert & sound", x + 16, curY + 26, 4, withAlpha(WHITE, 0.65f));
                float btnW = 96f;
                float btnH = 22f;
                float btnX = x + w - btnW - 16f;
                float btnY = curY + (rowH - btnH) / 2f;
                boolean bHov = hit(btnX, btnY, btnW, btnH);
                control(btnX, btnY, btnW, btnH, 8f, bHov, false);
                textBox("SEND TOAST", btnX, btnY, btnW, btnH, 5, WHITE, true, true);
                if (clicked(x, curY, w, rowH)) {
                    FluxToastManager.show("Test Notification", "Flux Cyber-Glass toast alerts active!");
                    FluxVectorInput.playClick();
                }
            }
            case "waypoints" -> drawToggleRow("Distance Indicator", "Show distance to saved waypoints", cfg.waypoints.showDistance, v -> { cfg.waypoints.showDistance = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            case "sessionStats" -> drawToggleRow("HUD Indicator", "Show session statistics on the HUD", cfg.sessionStats.showInHud, v -> { cfg.sessionStats.showInHud = v; FluxConfigManager.save(); }, x, curY, w, rowH);
            case "betterGrass" -> {
                drawToggleRow("Full Block Side Grass", "Extend grass texture down block sides for clean terrain", cfg.betterGrass.enabled, v -> {
                    cfg.betterGrass.enabled = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            case "fullbright" -> {
                drawToggleRow("Night Vision Gamma Boost", "Maximum brightness across dark caves, nights, and dimensions", cfg.fullbright.enabled, v -> {
                    cfg.fullbright.enabled = v;
                    FluxConfigManager.save();
                }, x, curY, w, rowH);
            }
            default -> {
                text("No additional options for this module.", x + 12, curY + 12, 4, withAlpha(WHITE, 0.7f));
            }
        }
    }

    private static void drawToggleRow(String title, String desc, boolean val, Consumer<Boolean> setter, float x, float y, float w, float h) {
        boolean hov = hit(x, y, w, h);
        card(x, y, w, h, 12f, hov, false);
        textEllipsis(title, x + 16, y + 8, w - 90f, 2, WHITE);
        textEllipsis(desc, x + 16, y + 26, w - 90f, 4, withAlpha(WHITE, 0.65f));

        float swW = 38;
        float swH = 20;
        float swX = x + w - swW - 16;
        float swY = y + (h - swH) / 2f;
        drawToggleSwitch(swX, swY, swW, swH, val, val ? 1f : 0f);

        if (clicked(x, y, w, h)) {
            boolean next = !val;
            setter.accept(next);
            FluxVectorInput.playToggle(next);
        }
    }

    private static void drawScaleRow(String title, float val, Consumer<Float> setter, float x, float y, float w, float h) {
        boolean hov = hit(x, y, w, h);
        card(x, y, w, h, 12f, hov, false);
        text(title, x + 16, y + 8, 2, WHITE);
        text(String.format("Scale: %.1fx", val), x + 16, y + 26, 4, withAlpha(WHITE, 0.65f));

        float btnSize = 24;
        float btnMinusX = x + w - btnSize * 2 - 24;
        float btnPlusX = x + w - btnSize - 16;
        float btnY = y + (h - btnSize) / 2f;

        boolean minusHov = hit(btnMinusX, btnY, btnSize, btnSize);
        control(btnMinusX, btnY, btnSize, btnSize, 12f, minusHov, false);
        textBox("-", btnMinusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(btnMinusX, btnY, btnSize, btnSize)) {
            float next = Math.max(0.6f, Math.round((val - 0.1f) * 10f) / 10f);
            setter.accept(next);
            FluxVectorInput.playClick();
        }

        boolean plusHov = hit(btnPlusX, btnY, btnSize, btnSize);
        control(btnPlusX, btnY, btnSize, btnSize, 12f, plusHov, false);
        textBox("+", btnPlusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(btnPlusX, btnY, btnSize, btnSize)) {
            float next = Math.min(2.0f, Math.round((val + 0.1f) * 10f) / 10f);
            setter.accept(next);
            FluxVectorInput.playClick();
        }
    }

    private static void drawRangeRow(String title, float val, float min, float max, float step,
                                     Consumer<Float> setter, float x, float y, float w, float h) {
        boolean hov = hit(x, y, w, h);
        card(x, y, w, h, 12f, hov, false);
        text(title, x + 16, y + 8, 2, WHITE);
        text(String.format(java.util.Locale.ROOT, "%.1f", val), x + 16, y + 26, 4, withAlpha(WHITE, 0.65f));
        float btnSize = 24f;
        float minusX = x + w - btnSize * 2f - 24f;
        float plusX = x + w - btnSize - 16f;
        float btnY = y + (h - btnSize) / 2f;
        boolean minusHover = hit(minusX, btnY, btnSize, btnSize);
        control(minusX, btnY, btnSize, btnSize, 12f, minusHover, false);
        textBox("-", minusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(minusX, btnY, btnSize, btnSize)) {
            float next = (float)(Math.round((val - step) * 100.0) / 100.0);
            setter.accept(Math.max(min, next));
            FluxVectorInput.playClick();
        }
        boolean plusHover = hit(plusX, btnY, btnSize, btnSize);
        control(plusX, btnY, btnSize, btnSize, 12f, plusHover, false);
        textBox("+", plusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(plusX, btnY, btnSize, btnSize)) {
            float next = (float)(Math.round((val + step) * 100.0) / 100.0);
            setter.accept(Math.min(max, next));
            FluxVectorInput.playClick();
        }
    }

    private static void drawIntRangeRow(String title, int val, int min, int max,
                                        Consumer<Integer> setter, float x, float y, float w, float h) {
        boolean hov = hit(x, y, w, h);
        card(x, y, w, h, 12f, hov, false);
        text(title, x + 16, y + 8, 2, WHITE);
        text(Integer.toString(val), x + 16, y + 26, 4, withAlpha(WHITE, 0.65f));
        float btnSize = 24f;
        float minusX = x + w - btnSize * 2f - 24f;
        float plusX = x + w - btnSize - 16f;
        float btnY = y + (h - btnSize) / 2f;
        boolean minusHover = hit(minusX, btnY, btnSize, btnSize);
        control(minusX, btnY, btnSize, btnSize, 12f, minusHover, false);
        textBox("-", minusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(minusX, btnY, btnSize, btnSize)) {
            setter.accept(Math.max(min, val - 1));
            FluxVectorInput.playClick();
        }
        boolean plusHover = hit(plusX, btnY, btnSize, btnSize);
        control(plusX, btnY, btnSize, btnSize, 12f, plusHover, false);
        textBox("+", plusX, btnY, btnSize, btnSize, 5, WHITE, true, true);
        if (clicked(plusX, btnY, btnSize, btnSize)) {
            setter.accept(Math.min(max, val + 1));
            FluxVectorInput.playClick();
        }
    }

    private static void drawSelectorRow(String title, String[] options, String selected, Consumer<String> setter, float x, float y, float w, float h) {
        boolean hov = hit(x, y, w, h);
        card(x, y, w, h, 12f, hov, false);
        text(title, x + 16, y + 6, 5, WHITE);

        float pillH = 19;
        float pillY = y + 23;
        float curPillX = x + 16;
        float available = Math.max(1f, w - 32f - 6f * (options.length - 1));
        float naturalWidth = 0f;
        for (String option : options) naturalWidth += textSize(option, 4)[0] + 16f;
        float widthScale = Math.min(1f, available / Math.max(1f, naturalWidth));

        for (String opt : options) {
            float[] sz = textSize(opt, 4);
            float pillW = (sz[0] + 16f) * widthScale;
            boolean isSel = opt.equalsIgnoreCase(selected);
            boolean pHov = hit(curPillX, pillY, pillW, pillH);

            control(curPillX, pillY, pillW, pillH, pillH / 2f, pHov, isSel);
            textBoxFit(opt, curPillX, pillY, pillW, pillH, 4, isSel ? DARK_TEXT : WHITE);

            if (clicked(curPillX, pillY, pillW, pillH)) {
                setter.accept(opt);
                FluxVectorInput.playClick();
            }

            curPillX += pillW + 6f;
        }
    }

    private static void drawLiveCrosshairPreview(float cx, float cy, FluxConfig.CrosshairConfig cfg) {
        if (dl == null || cfg == null) return;
        String shape = cfg.shape != null ? cfg.shape.toUpperCase() : "CROSS";
        float[] col = WHITE;
        float[] outlineCol = new float[]{0f, 0f, 0f, 0.90f};
        float[] ambientCol = new float[]{0f, 0f, 0f, 0.40f};
        boolean outline = cfg.outline;
        float size = Math.max(3f, Math.min(16f, (float) cfg.size));
        float thick = Math.max(1.5f, Math.min(6f, (float) cfg.thickness));
        float halfThick = thick / 2f;
        float gap = Math.max(1f, Math.min(14f, (float) cfg.gap));

        switch (shape) {
            case "DOT" -> {
                float dotR = Math.max(2.0f, cfg.dotSize * 1.2f);
                if (outline) circleFilled(cx, cy, dotR + 1.2f, outlineCol);
                else circleFilled(cx, cy, dotR + 0.8f, ambientCol);
                circleFilled(cx, cy, dotR, col);
            }
            case "CIRCLE" -> {
                float r = gap + size;
                if (outline) circle(cx, cy, r, outlineCol, thick + 1.6f);
                else circle(cx, cy, r, ambientCol, thick + 0.8f);
                circle(cx, cy, r, col, thick);
                if (cfg.dot) circleFilled(cx, cy, Math.max(1.8f, cfg.dotSize * 0.9f), col);
            }
            case "ARROW" -> {
                float aw = gap + size;
                float ah = (gap + size) * 0.7f;
                if (outline) {
                    line(cx - aw, cy - ah / 2f, cx, cy + ah / 2f, thick + 1.6f, outlineCol);
                    line(cx, cy + ah / 2f, cx + aw, cy - ah / 2f, thick + 1.6f, outlineCol);
                } else {
                    line(cx - aw, cy - ah / 2f, cx, cy + ah / 2f, thick + 0.8f, ambientCol);
                    line(cx, cy + ah / 2f, cx + aw, cy - ah / 2f, thick + 0.8f, ambientCol);
                }
                line(cx - aw, cy - ah / 2f, cx, cy + ah / 2f, thick, col);
                line(cx, cy + ah / 2f, cx + aw, cy - ah / 2f, thick, col);
                if (cfg.dot) circleFilled(cx, cy, Math.max(1.8f, cfg.dotSize * 0.9f), col);
            }
            case "T_SHAPE" -> {
                if (outline) {
                    fillRect(cx - gap - size - 1, cy - halfThick - 1, size + 2, thick + 2, 0f, outlineCol);
                    fillRect(cx + gap - 1, cy - halfThick - 1, size + 2, thick + 2, 0f, outlineCol);
                    fillRect(cx - halfThick - 1, cy + gap - 1, thick + 2, size + 2, 0f, outlineCol);
                } else {
                    fillRect(cx - gap - size - 0.5f, cy - halfThick - 0.5f, size + 1, thick + 1, 0f, ambientCol);
                    fillRect(cx + gap - 0.5f, cy - halfThick - 0.5f, size + 1, thick + 1, 0f, ambientCol);
                    fillRect(cx - halfThick - 0.5f, cy + gap - 0.5f, thick + 1, size + 1, 0f, ambientCol);
                }
                fillRect(cx - gap - size, cy - halfThick, size, thick, 0f, col);
                fillRect(cx + gap, cy - halfThick, size, thick, 0f, col);
                fillRect(cx - halfThick, cy + gap, thick, size, 0f, col);
                if (cfg.dot) circleFilled(cx, cy, Math.max(1.8f, cfg.dotSize * 0.9f), col);
            }
            case "SQUARE" -> {
                float s = gap + size;
                if (outline) {
                    strokeRect(cx - s - 1, cy - s - 1, (s + 1) * 2, (s + 1) * 2, 0f, thick + 1.5f, outlineCol);
                } else {
                    strokeRect(cx - s - 0.5f, cy - s - 0.5f, (s + 0.5f) * 2, (s + 0.5f) * 2, 0f, thick + 0.8f, ambientCol);
                }
                strokeRect(cx - s, cy - s, s * 2, s * 2, 0f, thick, col);
                if (cfg.dot) circleFilled(cx, cy, Math.max(1.8f, cfg.dotSize * 0.9f), col);
            }
            default -> { // "CROSS"
                if (outline) {
                    fillRect(cx - gap - size - 1, cy - halfThick - 1, size + 2, thick + 2, 0f, outlineCol);
                    fillRect(cx + gap - 1, cy - halfThick - 1, size + 2, thick + 2, 0f, outlineCol);
                    fillRect(cx - halfThick - 1, cy - gap - size - 1, thick + 2, size + 2, 0f, outlineCol);
                    fillRect(cx - halfThick - 1, cy + gap - 1, thick + 2, size + 2, 0f, outlineCol);
                } else {
                    fillRect(cx - gap - size - 0.5f, cy - halfThick - 0.5f, size + 1, thick + 1, 0f, ambientCol);
                    fillRect(cx + gap - 0.5f, cy - halfThick - 0.5f, size + 1, thick + 1, 0f, ambientCol);
                    fillRect(cx - halfThick - 0.5f, cy - gap - size - 0.5f, thick + 1, size + 1, 0f, ambientCol);
                    fillRect(cx - halfThick - 0.5f, cy + gap - 0.5f, thick + 1, size + 1, 0f, ambientCol);
                }
                fillRect(cx - gap - size, cy - halfThick, size, thick, 0f, col);
                fillRect(cx + gap, cy - halfThick, size, thick, 0f, col);
                fillRect(cx - halfThick, cy - gap - size, thick, size, 0f, col);
                fillRect(cx - halfThick, cy + gap, thick, size, 0f, col);
                if (cfg.dot) circleFilled(cx, cy, Math.max(1.8f, cfg.dotSize * 0.9f), col);
            }
        }
    }

    private static void sendWorldCommand(String command) {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        if (client == null || client.player == null || client.getNetworkHandler() == null) {
            FluxVectorInput.playClick();
            return;
        }
        // Time/weather changes are server-authoritative. This works in worlds
        // with cheats enabled and on servers where the player has permission.
        client.getNetworkHandler().sendChatCommand(command);
        FluxVectorInput.playClick();
    }

    private static int getTextureId(Identifier id) {
        return FluxTextureHelper.getSmoothTextureId(id);
    }
}
