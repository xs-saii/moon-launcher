package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FluxCapeManager;
import com.fluxlauncher.mod.feature.FluxSkinManager;
import com.fluxlauncher.mod.util.MoonCoinsManager;
import com.fluxlauncher.mod.util.MoonObjMesh;
import com.fluxlauncher.mod.gui.FluxHudEditorScreen;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Premium Monochrome Native Module Dashboard for Flux Client.
 * Matches the official design mockup:
 * - Centered 80-85% viewport charcoal window (#121214 @ 90% opacity) with 12px squircle rounding
 * - Persistent Left Sidebar (#18181B @ 94% opacity) with CLIENT, CUSTOMIZATION, SETTINGS, and Player Card
 * - Top Navigation Bar with Back/Forward buttons, "Modules" title, Search input, and Close button
 * - Clean Category Filter Pills (All, Favorites, Performance, Visuals, HUD, Utility, Quality of Life)
 * - 4-Column Module Grid with centered monochrome icons, top-right animated toggle switches,
 *   and full-width bottom label strips (silver-white when enabled, dark charcoal when disabled)
 * - Full interactive module options modal drawer with sliders, toggles, and color settings
 */
public final class FluxVectorDashboard {

    public static final float DASHBOARD_W = 960f;
    public static final float DASHBOARD_H = 540f;
    public static final float SIDEBAR_W   = 195f;

    private static float animOpen = 0f;
    private static float time = 0f;
    private static int selectedCategory = 0; // 0 = ALL, 1 = FAVORITES, 2 = PERFORMANCE, 3 = VISUALS, 4 = HUD, 5 = UTILITY, 6 = QUALITY_OF_LIFE
    public static final String[] CATEGORIES = {
            "All", "Favorites", "Performance", "Visuals", "HUD", "Utility", "Quality of Life"
    };

    // Sidebar Active Item (0=Modules, 1=Edit HUD, 2=Profiles, 3=Keybinds, etc.)
    private static int activeSidebarItem = 0;

    // Module model
    public static final class ModItem {
        public final String id;
        public final String name;
        public final String desc;
        public final int category; // 2=Performance, 3=Visuals, 4=HUD, 5=Utility, 6=Quality of Life
        public final Identifier icon;
        public final BooleanSupplier getter;
        public final Consumer<Boolean> setter;
        public float toggleAnim;
        public float hoverAnim;
        public boolean isFavorite;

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
            this.isFavorite = false;
        }
    }

    private static final List<ModItem> ALL_MODS = new ArrayList<>();
    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");
    private static final Identifier CREDITS_LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");
    private static final Gson PROFILE_GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String[] TAB_TITLES = {
            "Modules", "Profiles", "Keybinds", "Cosmetics", "Preferences", "Music"
    };
    private static String musicSourceFilter = "HYBRID";
    private static String musicLengthFilter = "ANY";
    private static boolean musicPrevEnterDown = false;
    private static boolean musicVolumeDragging = false;
    private static boolean musicTimelineDragging = false;
    private static float musicTimelineDragRatio = 0f;
    private static String editingModId = null;

    // Tab navigation history
    private static final List<Integer> tabHistory = new ArrayList<>();
    private static int tabHistoryIdx = -1;

    // Keybinds state
    private static int listeningKeyIndex = -1;

    // Cosmetics 3D preview state
    private static float cosmeticYaw = 212f; // 3/4 back view showing both skin and animated 3D cape
    private static float cosmeticPitch = 10f;
    private static boolean cosmeticDragging = false;
    private static boolean cosmeticAutoSpin = false;
    private static float cosmeticLastDragX = 0f;
    private static float cosmeticLastDragY = 0f;
    private static String cosmeticsStatusMsg = "";
    private static float cosmeticsStatusTimer = 0f;

    // Profiles state
    private static String profileStatusMsg = "";
    private static float profileStatusTimer = 0f;

    // UI micro-animation state
    private static final Map<String, Float> MODAL_TOGGLE_ANIMS = new HashMap<>();
    private static final Map<String, Float> MODAL_SLIDER_FOCUS = new HashMap<>();
    private static float currentFrameDt = 0.016f;
    private static float sidebarIndicatorY = -1f;
    private static float sidebarTargetY = -1f;
    private static float modalSlideAnim = 0f;
    private static boolean justOpened = false;

    private FluxVectorDashboard() {}

    public static boolean isMusicTabActive() {
        return activeSidebarItem == 5;
    }

    public static void triggerMusicSearch() {
        FluxVectorInput.playClick();
        com.fluxlauncher.mod.music.FluxMusicManager.searchAsync(FluxVectorInput.searchBuffer, musicSourceFilter, musicLengthFilter);
    }

    public static boolean isModalOpen() {
        return editingModId != null;
    }

    public static void closeModal() {
        editingModId = null;
        modalSlideAnim = 0f;
        MODAL_TOGGLE_ANIMS.clear();
        MODAL_SLIDER_FOCUS.clear();
        FluxVectorInput.modalScrollTarget = 0f;
        FluxVectorInput.modalScrollY = 0f;
    }

    public static boolean isListeningKey() {
        return listeningKeyIndex >= 0;
    }

    public static void openCosmetics() {
        activeSidebarItem = 3;
        editingModId = null;
        FluxVectorOverlay.open();
    }

    public static void handleKey(int keyCode) {
        if (listeningKeyIndex < 0) return;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            listeningKeyIndex = -1;
            FluxVectorInput.playClick();
            return;
        }
        KeyBinding[] binds = getFluxKeyBindings();
        if (listeningKeyIndex >= 0 && listeningKeyIndex < binds.length) {
            KeyBinding kb = binds[listeningKeyIndex];
            if (kb != null) {
                InputUtil.Key newKey = InputUtil.Type.KEYSYM.createFromCode(keyCode);
                kb.setBoundKey(newKey);
                KeyBinding.updateKeysByCode();
                if (kb == FluxKeyBinds.menuKey) {
                    FluxKeyBinds.updateMenuKey(newKey);
                    FluxConfigManager.get().menuKeyName = newKey.getTranslationKey();
                    FluxConfigManager.save();
                }
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null && mc.options != null) {
                    mc.options.write();
                }
                FluxVectorInput.playToggle(true);
            }
        }
        listeningKeyIndex = -1;
    }

    private static KeyBinding[] getFluxKeyBindings() {
        return new KeyBinding[]{
                FluxKeyBinds.menuKey,
                FluxKeyBinds.zoomKey,
                FluxKeyBinds.freelookKey,
                FluxKeyBinds.toggleSprintKey,
                FluxKeyBinds.toggleSneakKey,
                FluxKeyBinds.inspectKey,
                FluxKeyBinds.notchKey
        };
    }

    private static void switchTab(int newTab) {
        if (newTab == activeSidebarItem) return;
        while (tabHistory.size() > tabHistoryIdx + 1) {
            tabHistory.remove(tabHistory.size() - 1);
        }
        tabHistory.add(newTab);
        tabHistoryIdx = tabHistory.size() - 1;
        activeSidebarItem = newTab;
        editingModId = null;
        listeningKeyIndex = -1;
        FluxVectorInput.searchFocused = false;
        FluxVectorInput.scrollTarget = 0f;
        FluxVectorInput.scrollY = 0f;
        FluxVectorInput.modalScrollTarget = 0f;
        FluxVectorInput.modalScrollY = 0f;
    }

    public static void onOpen() {
        animOpen = 0f;
        justOpened = true;
        FluxVectorInput.searchFocused = false;
        FluxVectorInput.clearOneShot();
        listeningKeyIndex = -1;
        editingModId = null;
        cosmeticDragging = false;
        cachedProfileFiles = null;
        if (tabHistory.isEmpty()) {
            tabHistory.add(activeSidebarItem);
            tabHistoryIdx = 0;
        }
        ensureModsRegistered();
    }

    private static void ensureModsRegistered() {
        if (!ALL_MODS.isEmpty()) return;
        FluxConfig cfg = FluxConfigManager.get();

        // Category 4: HUD
        ALL_MODS.add(new ModItem("fps", "FPS Display", "Live Frame Counter & Frametimes", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_fps.png"),
                () -> cfg.fps.enabled, v -> { cfg.fps.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("cps", "CPS Counter", "LMB + RMB Speed Tracker", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_cps.png"),
                () -> cfg.cps.enabled, v -> { cfg.cps.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("keystrokes", "Keystrokes", "Tactile WASD & Mouse HUD", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_keystrokes.png"),
                () -> cfg.keystrokes.enabled, v -> { cfg.keystrokes.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("armor", "Armor HUD", "Equipped Durability Tracker", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_armor.png"),
                () -> cfg.armor.enabled, v -> { cfg.armor.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("coords", "Coordinates", "Position, Biome & Direction", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_coords.png"),
                () -> cfg.coords.enabled, v -> { cfg.coords.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("ping", "Ping Display", "Real-Time Latency & TPS", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_ping.png"),
                () -> cfg.ping.enabled, v -> { cfg.ping.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("clock", "Notch", "Dynamic Island, Clock & Alerts", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_clock.png"),
                () -> cfg.notch.enabled, v -> { cfg.notch.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("potionEffects", "Potion Effects", "Active Status Effect Timers", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_potion.png"),
                () -> cfg.potionEffects.enabled, v -> { cfg.potionEffects.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("combo", "Combo Counter", "Live Hit Combo Tracker", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_cps.png"),
                () -> cfg.combo.enabled, v -> { cfg.combo.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("reach", "Reach Display", "Last Melee Hit Distance", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_crosshair.png"),
                () -> cfg.reach.enabled, v -> { cfg.reach.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("bps", "Speed Meter", "Live Movement Speed (BPS)", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_fps.png"),
                () -> cfg.bps.enabled, v -> { cfg.bps.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("biome", "Biome Badge", "Current Biome Indicator", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_coords.png"),
                () -> cfg.biome.enabled, v -> { cfg.biome.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("itemCounter", "Item Counter", "Arrows, Pearls & Totems", 4,
                Identifier.of("fluxmod", "textures/gui/icons/icon_armor.png"),
                () -> cfg.itemCounter.enabled, v -> { cfg.itemCounter.enabled = v; FluxConfigManager.save(); }));

        // Category 2: Performance
        ALL_MODS.add(new ModItem("perfGraph", "Perf Graph", "Real-time Frame-Time Graph", 2,
                Identifier.of("fluxmod", "textures/gui/icons/icon_graph.png"),
                () -> cfg.perfGraph.enabled, v -> { cfg.perfGraph.enabled = v; FluxConfigManager.save(); }));

        // Category 3: Visuals
        ALL_MODS.add(new ModItem("animations", "Item Animations", "Viewmodel, Inspection & Combat", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_animations.png"),
                () -> cfg.animations.enabled, v -> { cfg.animations.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("hitEffects", "Hit Effects", "Stylized Slash & Impact Particles", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_animations.png"),
                () -> cfg.hitEffects.enabled, v -> { cfg.hitEffects.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("elytraEffects", "Elytra Effects", "Wingtip Contrails & Glow Particles", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_motionblur.png"),
                () -> cfg.elytraEffects.enabled, v -> { cfg.elytraEffects.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("motionblur", "Motion Blur", "Photorealistic Shutter Dilation", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_motionblur.png"),
                () -> cfg.motionBlur.enabled, v -> { cfg.motionBlur.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("crosshair", "Crosshair", "Custom Reticle & Dynamic Colors", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_crosshair.png"),
                () -> cfg.crosshair.enabled, v -> { cfg.crosshair.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("zoom", "Zoom", "Smooth Camera Zoom & Easing", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_zoom.png"),
                () -> cfg.zoom.enabled, v -> { cfg.zoom.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("fullbright", "Fullbright", "Night Vision Gamma Boost", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_fullbright.png"),
                () -> cfg.fullbright.enabled, v -> { cfg.fullbright.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("scoreboardTab", "Scoreboard & Tab", "Clean Monochrome Scoreboard & Tablist", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_scoreboard.png"),
                () -> cfg.scoreboardTab.restyleScoreboard, v -> { cfg.scoreboardTab.restyleScoreboard = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("betterGrass", "Better Grass", "Clean Block Texture Sides", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_block.png"),
                () -> cfg.betterGrass.enabled, v -> { cfg.betterGrass.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("blockOutline", "Block Outline", "Smooth Animated Selection Box", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_block.png"),
                () -> cfg.blockOutline.enabled, v -> { cfg.blockOutline.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("smoothhud", "Smooth HUD", "Fluid Hotbar & Inventory Scroll", 3,
                Identifier.of("fluxmod", "textures/gui/icons/icon_scoreboard.png"),
                () -> cfg.smoothHud.enabled, v -> { cfg.smoothHud.enabled = v; FluxConfigManager.save(); }));

        // Category 6: Quality of Life
        ALL_MODS.add(new ModItem("freelook", "Freelook 360", "Perspective Orbit Camera", 6,
                Identifier.of("fluxmod", "textures/gui/icons/icon_freelook.png"),
                () -> cfg.freelook.enabled, v -> { cfg.freelook.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toggleSprint", "Toggle Sprint", "One-Tap Persistent Sprint", 6,
                Identifier.of("fluxmod", "textures/gui/icons/icon_movement.png"),
                () -> cfg.movement.toggleSprint, v -> { cfg.movement.toggleSprint = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toggleSneak", "Toggle Sneak", "One-Tap Persistent Sneak", 6,
                Identifier.of("fluxmod", "textures/gui/icons/icon_movement.png"),
                () -> cfg.movement.toggleSneak, v -> { cfg.movement.toggleSneak = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("toasts", "Clean Toasts", "Minimalist Achievement Badges", 6,
                Identifier.of("fluxmod", "textures/gui/icons/icon_toast.png"),
                () -> cfg.toasts.enabled, v -> { cfg.toasts.enabled = v; FluxConfigManager.save(); }));

        // Category 5: Utility
        ALL_MODS.add(new ModItem("blockInspector", "Block Inspector", "Target Block Metadata & ID", 5,
                Identifier.of("fluxmod", "textures/gui/icons/icon_block.png"),
                () -> cfg.blockInspector.enabled, v -> { cfg.blockInspector.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("waypoints", "Waypoints", "Spatial In-World Markers", 5,
                Identifier.of("fluxmod", "textures/gui/icons/icon_waypoint.png"),
                () -> cfg.waypoints.enabled, v -> { cfg.waypoints.enabled = v; FluxConfigManager.save(); }));

        ALL_MODS.add(new ModItem("sessionStats", "Session Stats", "Live Playtime & K/D Tracker", 5,
                Identifier.of("fluxmod", "textures/gui/icons/icon_stats.png"),
                () -> cfg.sessionStats.enabled, v -> { cfg.sessionStats.enabled = v; FluxConfigManager.save(); }));

        if (cfg.favoriteModules != null) {
            for (ModItem m : ALL_MODS) {
                m.isFavorite = cfg.favoriteModules.contains(m.id);
            }
        }
    }

    private static void saveFavoriteState(ModItem mod) {
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.favoriteModules == null) {
            cfg.favoriteModules = new ArrayList<>();
        }
        if (mod.isFavorite) {
            if (!cfg.favoriteModules.contains(mod.id)) cfg.favoriteModules.add(mod.id);
        } else {
            cfg.favoriteModules.remove(mod.id);
        }
        FluxConfigManager.save();
    }

    private static float clipMinY = -1e6f;
    private static float clipMaxY = 1e6f;
    private static File[] cachedProfileFiles = null;

    private static boolean hit(float x, float y, float w, float h) {
        float mx = FluxVectorInput.mx;
        float my = FluxVectorInput.my;
        return my >= clipMinY && my <= clipMaxY && mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static boolean clicked(float x, float y, float w, float h) {
        return FluxVectorInput.clicked && hit(x, y, w, h);
    }

    public static void draw(float dt, int blurTex, int fbW, int fbH) {
        float savedHudFontScale = FluxVectorLib.hudFontScale;
        FluxVectorLib.hudFontScale = 1f;
        try {
        ensureModsRegistered();
        currentFrameDt = Math.max(0f, dt);
        time += currentFrameDt;
        if (justOpened) {
            justOpened = false;
        } else {
            animOpen = FluxMenuMotion.stepValue(animOpen, 1f, dt, 14f);
        }
        float ease = easeOutCubic(clamp01(animOpen));
        animScale = 0.97f + 0.03f * ease;
        animDY = 10f * (1f - ease);
        gAlpha = clamp01(animOpen * 1.5f);

        // 0. Fullscreen Frosted Gaussian Backdrop Blur + Neutral Charcoal Dimming
        if (dl != null && blurTex != 0) {
            dl.addImage((long) blurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(withAlpha(WHITE, animOpen)));
            dl.addRectFilled(0, 0, fbW, fbH, col(new float[]{0.015f, 0.015f, 0.020f, 0.45f * animOpen}));
        } else if (dl != null) {
            dl.addRectFilled(0, 0, fbW, fbH, col(new float[]{0.015f, 0.015f, 0.020f, 0.70f * animOpen}));
        }

        // 1. Chassis Pass: Centered Window with Backdrop Blur
        chassis(blurTex, fbW, fbH);

        // 2. Persistent Left Sidebar
        sidebar(dt);

        // 3. Top Navigation Header & Search
        topHeader();

        if (cosmeticsStatusTimer > 0f) cosmeticsStatusTimer = Math.max(0f, cosmeticsStatusTimer - Math.max(0f, dt));
        if (profileStatusTimer > 0f) profileStatusTimer = Math.max(0f, profileStatusTimer - Math.max(0f, dt));
        if (starPopAnim > 0f) starPopAnim = Math.max(0f, starPopAnim - Math.max(0f, dt) * 3.6f);

        // 4. Active Page Content (Lunar-style inline module settings when editingModId != null)
        if (activeSidebarItem > 5) activeSidebarItem = 0;
        switch (activeSidebarItem) {
            case 1 -> renderProfilesTab(dt);
            case 2 -> renderKeybindsTab(dt);
            case 3 -> renderCosmeticsTab(dt);
            case 4 -> renderPreferencesTab(dt);
            case 5 -> renderMusicTab(dt);
            default -> {
                if (editingModId != null) {
                    optionsModal(dt);
                } else {
                    categoryTabs();
                    modGrid(dt);
                }
            }
        }
        } finally {
            FluxVectorLib.hudFontScale = savedHudFontScale;
        }
    }

    private static void chassis(int blurTex, int fbW, int fbH) {
        float[] a = pt(0, 0), b = pt(DASHBOARD_W, DASHBOARD_H);
        if (dl != null && blurTex != 0 && fbW > 0 && fbH > 0) {
            dl.addImageRounded((long) blurTex, a[0], a[1], b[0], b[1],
                    clamp01(a[0] / fbW), 1f - clamp01(a[1] / fbH),
                    clamp01(b[0] / fbW), 1f - clamp01(b[1] / fbH),
                    col(WHITE), RADIUS_MAIN_WINDOW * scale * animScale);
        }

        // Window background: Deep obsidian smoked glass
        fillRect(0, 0, DASHBOARD_W, DASHBOARD_H, RADIUS_MAIN_WINDOW, COLOR_MAIN_BG);

        // Thin outer border: 16% white outline
        strokeRect(0, 0, DASHBOARD_W, DASHBOARD_H, RADIUS_MAIN_WINDOW, 1.0f, withAlpha(WHITE, OUTLINE_DEFAULT_ALPHA));

        // Specular upper-edge highlight
        if (dl != null) {
            float rad = RADIUS_MAIN_WINDOW * scale * animScale;
            dl.pathClear();
            dl.pathArcTo(a[0] + rad, a[1] + rad, rad, (float) Math.PI, (float) (1.5 * Math.PI), 12);
            dl.pathLineTo(b[0] - rad, a[1]);
            dl.pathArcTo(b[0] - rad, a[1] + rad, rad, (float) (1.5 * Math.PI), (float) (2.0 * Math.PI), 12);
            dl.pathStroke(col(withAlpha(WHITE, SPECULAR_DEFAULT_ALPHA)), 0, 1.0f);
        }
    }

    private static void sidebar(float dt) {
        // Sidebar background: #18181B @ 94% opacity
        fillRect(0, 0, SIDEBAR_W, DASHBOARD_H, RADIUS_MAIN_WINDOW, COLOR_SIDEBAR);

        // Vertical divider between sidebar and content area
        line(SIDEBAR_W, 0, SIDEBAR_W, DASHBOARD_H, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        // 1. Sidebar Top Branding
        int texId = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        float logoSize = 24f;
        if (texId != 0 && dl != null) {
            float[] lp1 = pt(16, 18);
            float[] lp2 = pt(16 + logoSize, 18 + logoSize);
            dl.addImage((long) texId, lp1[0], lp1[1], lp2[0], lp2[1], 0f, 0f, 1f, 1f, col(WHITE));
        }

        float brandX = 46f;
        text("MOON CLIENT", brandX, 23f, 4, COLOR_TEXT_PRIMARY);
        float[] brandSz = textSize("MOON CLIENT", 4);

        // Version pill badge
        float pillX = brandX + brandSz[0] + 6f;
        float pillY = 23f;
        float pillW = 34f;
        float pillH = 14f;
        fillRect(pillX, pillY, pillW, pillH, 3f, COLOR_INPUT);
        strokeRect(pillX, pillY, pillW, pillH, 3f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        textBox("v3.2.0", pillX, pillY, pillW, pillH, 4, COLOR_TEXT_MUTED, true, true);

        // 2. Navigation Sections
        if (sidebarTargetY >= 0f) {
            if (sidebarIndicatorY < 0f) sidebarIndicatorY = sidebarTargetY;
            sidebarIndicatorY = FluxMenuMotion.stepValue(sidebarIndicatorY, sidebarTargetY, dt, 20f);
            fillRect(14f, sidebarIndicatorY, SIDEBAR_W - 28f, 28f, RADIUS_SIDEBAR_ITEM, COLOR_SELECTED);
            strokeRect(14f, sidebarIndicatorY, SIDEBAR_W - 28f, 28f, RADIUS_SIDEBAR_ITEM, 1.0f, withAlpha(WHITE, BORDER_HOVER_ALPHA));
        }

        float curY = 64f;

        // SECTION: CLIENT
        curY = drawSectionHeader("CLIENT", curY);
        curY = drawSidebarItem("Edit HUD", 1, curY, false, () -> {
            FluxVectorOverlay.close();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null) mc.setScreen(new FluxHudEditorScreen(null));
        });
        curY = drawSidebarItem("Modules", 0, curY, activeSidebarItem == 0, () -> switchTab(0));
        curY = drawSidebarItem("Profiles", 2, curY, activeSidebarItem == 1, () -> switchTab(1));
        curY = drawSidebarItem("Keybinds", 3, curY, activeSidebarItem == 2, () -> switchTab(2));

        // SECTION: CUSTOMIZATION
        curY += 10f;
        curY = drawSectionHeader("CUSTOMIZATION", curY);
        curY = drawSidebarItem("Cosmetics", 4, curY, activeSidebarItem == 3, () -> switchTab(3));
        curY = drawSidebarItem("Music", 5, curY, activeSidebarItem == 5, () -> switchTab(5));

        // SECTION: SETTINGS
        curY += 10f;
        curY = drawSectionHeader("SETTINGS", curY);
        curY = drawSidebarItem("Preferences", 6, curY, activeSidebarItem == 4, () -> switchTab(4));

        // 3. Bottom Player Card in Sidebar
        drawSidebarPlayerCard();
    }

    private static float drawSectionHeader(String title, float y) {
        text(title, 20, y, 4, COLOR_TEXT_MUTED);
        return y + 18f;
    }

    private static float drawSidebarItem(String label, int iconType, float y, boolean active, Runnable onClick) {
        float itemX = 14f;
        float itemW = SIDEBAR_W - 28f;
        float itemH = 28f;
        boolean hov = hit(itemX, y, itemW, itemH);

        if (active) {
            sidebarTargetY = y;
        } else if (hov) {
            fillRect(itemX, y, itemW, itemH, RADIUS_SIDEBAR_ITEM, COLOR_HOVER);
            strokeRect(itemX, y, itemW, itemH, RADIUS_SIDEBAR_ITEM, 1.0f, withAlpha(WHITE, BORDER_INTERACTIVE_ALPHA));
        }

        // Item Icon
        float iconCenterX = itemX + 16f;
        float iconCenterY = y + itemH / 2f;
        float[] iconCol = active ? COLOR_TEXT_PRIMARY : (hov ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);

        drawSidebarIcon(iconType, iconCenterX, iconCenterY, 13f, iconCol);

        // Item Label
        int font = active ? 5 : 4;
        float[] textCol = active ? COLOR_TEXT_PRIMARY : (hov ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);
        text(label, itemX + 32f, y + 6f, font, textCol);

        if (clicked(itemX, y, itemW, itemH)) {
            FluxVectorInput.playClick();
            if (onClick != null) onClick.run();
        }

        return y + itemH + 3f;
    }

    private static void drawSidebarIcon(int type, float cx, float cy, float s, float[] col) {
        switch (type) {
            case 0 -> FluxVectorMainMenu.drawCubeIcon(cx, cy, s, col); // Modules
            case 1 -> { // Edit HUD (Lucide LayoutGrid)
                float g = s * 0.10f;
                float b = s * 0.36f;
                strokeRect(cx - b - g, cy - b - g, b, b, 1.5f, 1.25f, col);
                strokeRect(cx + g, cy - b - g, b, b, 1.5f, 1.25f, col);
                strokeRect(cx - b - g, cy + g, b, b, 1.5f, 1.25f, col);
                strokeRect(cx + g, cy + g, b, b, 1.5f, 1.25f, col);
            }
            case 2 -> { // Profiles (Lucide User)
                circle(cx, cy - s * 0.22f, s * 0.20f, 1.25f, col);
                if (dl != null) {
                    float[] c = pt(cx, cy + s * 0.42f);
                    dl.pathClear();
                    dl.pathArcTo(c[0], c[1], s * 0.38f * scale * animScale, (float) Math.PI * 1.15f, (float) Math.PI * 1.85f, 12);
                    dl.pathStroke(col(col), 0, Math.max(1f, 1.25f * scale * animScale));
                }
            }
            case 3 -> { // Keybinds (Lucide Keyboard)
                strokeRect(cx - s * 0.48f, cy - s * 0.32f, s * 0.96f, s * 0.64f, 2f, 1.25f, col);
                float ky = cy - s * 0.10f;
                for (int k = -1; k <= 1; k++) {
                    circleFilled(cx + k * s * 0.22f, ky, 0.9f, col);
                }
                line(cx - s * 0.26f, cy + s * 0.12f, cx + s * 0.26f, cy + s * 0.12f, 1.25f, col);
            }
            case 4 -> { // Cosmetics (Lucide Sparkles)
                drawSparkle(cx - s * 0.12f, cy - s * 0.08f, s * 0.68f, col);
                drawSparkle(cx + s * 0.28f, cy + s * 0.24f, s * 0.34f, withAlpha(col, 0.78f));
            }
            case 5 -> { // Music (Lucide Music Note)
                circleFilled(cx - s * 0.20f, cy + s * 0.22f, s * 0.16f, col);
                circleFilled(cx + s * 0.22f, cy + s * 0.14f, s * 0.16f, col);
                line(cx - s * 0.06f, cy + s * 0.22f, cx - s * 0.06f, cy - s * 0.28f, 1.35f, col);
                line(cx + s * 0.36f, cy + s * 0.14f, cx + s * 0.36f, cy - s * 0.34f, 1.35f, col);
                line(cx - s * 0.06f, cy - s * 0.28f, cx + s * 0.36f, cy - s * 0.34f, 1.6f, col);
            }
            case 6 -> FluxVectorMainMenu.drawSlidersIcon(cx, cy, s, col); // Preferences
        }
    }

    private static void drawSidebarPlayerCard() {
        float cardX = 14f;
        float cardY = DASHBOARD_H - 48f;
        float cardW = SIDEBAR_W - 28f;
        float cardH = 36f;

        drawGlassSurface(cardX, cardY, cardW, cardH, RADIUS_BUTTON, 0f, 0f);

        MinecraftClient mc = MinecraftClient.getInstance();
        float avSize = 24f;
        float avX = cardX + 6f;
        float avY = cardY + 6f;

        fillRect(avX, avY, avSize, avSize, 3f, COLOR_INPUT);
        try {
            Identifier skin = null;
            if (mc.getSkinProvider() != null && mc.getGameProfile() != null) {
                var supplier = mc.getSkinProvider().supplySkinTextures(mc.getGameProfile(), true);
                if (supplier != null && supplier.get() != null && supplier.get().body() != null) {
                    skin = supplier.get().body().id();
                }
            }
            if (skin == null && mc.getGameProfile() != null) {
                SkinTextures textures = DefaultSkinHelper.getSkinTextures(mc.getGameProfile());
                if (textures != null && textures.body() != null) skin = textures.body().id();
            }
            if (skin != null) {
                int texId = FluxTextureHelper.getPixelTextureId(skin);
                if (texId != 0 && dl != null) {
                    float[] p1 = pt(avX, avY), p2 = pt(avX + avSize, avY + avSize);
                    dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.125f, 0.125f, 0.25f, 0.25f, col(WHITE), 3f);
                    dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.625f, 0.125f, 0.75f, 0.25f, col(WHITE), 3f);
                }
            }
        } catch (Throwable ignored) {}

        String username = mc.getSession() != null && mc.getSession().getUsername() != null
                ? mc.getSession().getUsername() : "Moon User";
        text(username, avX + avSize + 8f, avY + 1f, 4, COLOR_TEXT_PRIMARY);
        text("Moon User", avX + avSize + 8f, avY + 12f, 4, COLOR_TEXT_MUTED);

        // Settings gear on right
        float gearX = cardX + cardW - 16f;
        float gearY = cardY + cardH / 2f;
        FluxVectorMainMenu.drawGearIcon(gearX, gearY, 11f, COLOR_TEXT_MUTED);
    }

    private static void topHeader() {
        float contentX = SIDEBAR_W + 18f;
        float headerY = 16f;

        // Navigation Arrows (<- and ->)
        float navBtnSize = 24f;
        boolean hovBack = hit(contentX, headerY, navBtnSize, navBtnSize);
        control(contentX, headerY, navBtnSize, navBtnSize, 4f, hovBack, false);
        line(contentX + 15, headerY + 7, contentX + 9, headerY + 12, 1.4f, COLOR_TEXT_PRIMARY);
        line(contentX + 9, headerY + 12, contentX + 15, headerY + 17, 1.4f, COLOR_TEXT_PRIMARY);
        if (clicked(contentX, headerY, navBtnSize, navBtnSize)) {
            if (activeSidebarItem == 0 && editingModId != null) {
                closeModal();
                FluxVectorInput.playClick();
            } else if (tabHistoryIdx > 0) {
                tabHistoryIdx--;
                activeSidebarItem = tabHistory.get(tabHistoryIdx);
                editingModId = null;
                listeningKeyIndex = -1;
                FluxVectorInput.scrollTarget = 0f;
                FluxVectorInput.scrollY = 0f;
                FluxVectorInput.playClick();
            }
        }

        float forwX = contentX + 30f;
        boolean hovForw = hit(forwX, headerY, navBtnSize, navBtnSize);
        control(forwX, headerY, navBtnSize, navBtnSize, 4f, hovForw, false);
        line(forwX + 10, headerY + 7, forwX + 16, headerY + 12, 1.4f, COLOR_TEXT_PRIMARY);
        line(forwX + 16, headerY + 12, forwX + 10, headerY + 17, 1.4f, COLOR_TEXT_PRIMARY);
        if (clicked(forwX, headerY, navBtnSize, navBtnSize) && tabHistoryIdx + 1 < tabHistory.size()) {
            tabHistoryIdx++;
            activeSidebarItem = tabHistory.get(tabHistoryIdx);
            editingModId = null;
            listeningKeyIndex = -1;
            FluxVectorInput.scrollTarget = 0f;
            FluxVectorInput.scrollY = 0f;
            FluxVectorInput.playClick();
        }

        // Top-Right Close Button [X]
        float closeSize = 24f;
        float closeX = DASHBOARD_W - 38f;
        float closeY = headerY;

        // Page Title (clipped cleanly before search bar or close button so it never overlaps)
        String pageTitle = TAB_TITLES[Math.max(0, Math.min(TAB_TITLES.length - 1, activeSidebarItem))];
        if (activeSidebarItem == 0 && editingModId != null) {
            for (ModItem m : ALL_MODS) {
                if (m.id.equals(editingModId)) {
                    pageTitle = m.name;
                    break;
                }
            }
        }
        float titleX = contentX + 66f;
        boolean showSearchBar = activeSidebarItem == 0 && editingModId == null;
        float titleRightLimit = showSearchBar ? (closeX - 12f - 210f - 14f) : (closeX - 14f);
        float maxTitleW = Math.max(40f, titleRightLimit - titleX);
        pushClip(titleX, headerY, maxTitleW, navBtnSize + 4f);
        text(pageTitle, titleX, headerY + 1f, 6, COLOR_TEXT_PRIMARY);
        popClip();

        boolean closeHov = hit(closeX, closeY, closeSize, closeSize);
        control(closeX, closeY, closeSize, closeSize, 4f, closeHov, false);
        line(closeX + 8, closeY + 8, closeX + closeSize - 8, closeY + closeSize - 8, 1.5f, COLOR_TEXT_PRIMARY);
        line(closeX + closeSize - 8, closeY + 8, closeX + 8, closeY + closeSize - 8, 1.5f, COLOR_TEXT_PRIMARY);
        if (clicked(closeX, closeY, closeSize, closeSize)) {
            FluxVectorInput.playClick();
            FluxVectorOverlay.close();
        }

        // Search Input Field (only on Modules grid, hidden in inline module settings)
        if (activeSidebarItem == 0 && editingModId == null) {
            float searchW = 210f;
            float searchH = 26f;
            float searchX = closeX - 12f - searchW;
            float searchY = headerY;
            boolean searchHov = hit(searchX, searchY, searchW, searchH);
            boolean searchFoc = FluxVectorInput.searchFocused;

            drawGlassSurface(searchX, searchY, searchW, searchH, RADIUS_SEARCH_FIELD, searchHov ? 1f : 0f, 0f);
            if (searchFoc) {
                strokeRect(searchX, searchY, searchW, searchH, RADIUS_SEARCH_FIELD, 1.0f, withAlpha(WHITE, BORDER_HOVER_ALPHA));
            }

            // Magnifying glass icon on left
            float mgX = searchX + 12f;
            float mgY = searchY + searchH / 2f;
            circle(mgX, mgY - 1f, 4f, 1.2f, COLOR_TEXT_MUTED);
            line(mgX + 3f, mgY + 2f, mgX + 6f, mgY + 5f, 1.4f, COLOR_TEXT_MUTED);

            boolean hasQuery = !FluxVectorInput.searchBuffer.isEmpty();
            float textClipW = searchW - (hasQuery ? 44f : 28f);
            pushClip(searchX + 22f, searchY, textClipW, searchH);
            String displaySearch = !hasQuery ? "Search modules..." : FluxVectorInput.searchBuffer;
            float[] textColor = !hasQuery ? COLOR_TEXT_MUTED : COLOR_TEXT_PRIMARY;
            float[] querySz = hasQuery ? textSize(FluxVectorInput.searchBuffer, 4) : new float[]{0f, 0f};
            float scrollOffset = hasQuery ? Math.max(0f, querySz[0] - (textClipW - 6f)) : 0f;
            float textX = searchX + 24f - scrollOffset;
            float textY = searchY + (searchH - textSize("Ag", 4)[1]) * 0.5f;
            text(displaySearch, textX, textY, 4, textColor);

            // Blinking cursor when focused
            if (searchFoc && ((int) (FluxVectorInput.cursorTimer * 2f) % 2 == 0)) {
                float curX = textX + querySz[0] + 1f;
                line(curX, searchY + 5f, curX, searchY + searchH - 5f, 1.5f, COLOR_TEXT_PRIMARY);
            }
            popClip();

            // Clear [x] button when search has text
            float clrSz = 16f;
            float clrX = searchX + searchW - clrSz - 6f;
            float clrY = searchY + (searchH - clrSz) / 2f;
            boolean clrHit = hasQuery && hit(clrX, clrY, clrSz, clrSz);
            if (hasQuery) {
                float[] xCol = clrHit ? COLOR_TEXT_PRIMARY : COLOR_TEXT_MUTED;
                line(clrX + 4f, clrY + 4f, clrX + clrSz - 4f, clrY + clrSz - 4f, 1.3f, xCol);
                line(clrX + clrSz - 4f, clrY + 4f, clrX + 4f, clrY + clrSz - 4f, 1.3f, xCol);
            }

            if (clrHit && FluxVectorInput.clicked) {
                FluxVectorInput.searchBuffer = "";
                FluxVectorInput.searchFocused = true;
                FluxVectorInput.scrollTarget = 0f;
                FluxVectorInput.playClick();
            } else if (clicked(searchX, searchY, searchW, searchH)) {
                FluxVectorInput.searchFocused = true;
                FluxVectorInput.playClick();
            } else if (FluxVectorInput.clicked && !searchHov) {
                FluxVectorInput.searchFocused = false;
            }
        }
    }

    private static void categoryTabs() {
        float contentX = SIDEBAR_W + 18f;
        float catY = 54f;
        float pillH = 24f;
        float curX = contentX;

        for (int c = 0; c < CATEGORIES.length; c++) {
            String name = CATEGORIES[c];
            float[] sz = textSize(name, 4);
            float pillW = sz[0] + (c == 0 ? 22f : 32f);
            boolean isSel = (selectedCategory == c) && FluxVectorInput.searchBuffer.isEmpty();
            boolean isHov = hit(curX, catY, pillW, pillH);

            float[] textCol = isSel ? COLOR_TEXT_DARK : (isHov ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);

            if (isSel) {
                fillRect(curX, catY, pillW, pillH, RADIUS_CATEGORY_TAB, COLOR_ACCENT);
                strokeRect(curX, catY, pillW, pillH, RADIUS_CATEGORY_TAB, 1.0f, withAlpha(WHITE, BORDER_SELECTED_ALPHA));
            } else {
                drawGlassSurface(curX, catY, pillW, pillH, RADIUS_CATEGORY_TAB, isHov ? 1.0f : 0.0f, 0f);
            }

            if (c == 0) {
                textBox(name, curX, catY, pillW, pillH, 4, textCol, true, true);
            } else {
                float iconX = curX + 12f;
                float iconY = catY + pillH / 2f;
                drawCategoryIcon(c, iconX, iconY, 10f, textCol);
                text(name, curX + 21f, catY + 5f, 4, textCol);
            }

            if (clicked(curX, catY, pillW, pillH)) {
                selectedCategory = c;
                FluxVectorInput.searchBuffer = "";
                FluxVectorInput.searchFocused = false;
                FluxVectorInput.scrollTarget = 0f;
                FluxVectorInput.playClick();
            }

            curX += pillW + 6f;
        }
    }

    private static void drawCategoryIcon(int cat, float cx, float cy, float s, float[] col) {
        switch (cat) {
            case 0 -> {}
            case 1 -> { // Favorites (Lucide Star outline)
                float rOut = s * 0.48f, rIn = s * 0.21f;
                for (int i = 0; i < 10; i++) {
                    double a0 = -Math.PI / 2.0 + i * Math.PI / 5.0;
                    double a1 = -Math.PI / 2.0 + (i + 1) * Math.PI / 5.0;
                    float r0 = (i % 2 == 0) ? rOut : rIn;
                    float r1 = (i % 2 == 0) ? rIn : rOut;
                    line(cx + (float) Math.cos(a0) * r0, cy + (float) Math.sin(a0) * r0,
                            cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1, 1.15f, col);
                }
            }
            case 2 -> { // Performance (Lucide Zap)
                line(cx + s * 0.08f, cy - s * 0.45f, cx - s * 0.28f, cy + s * 0.04f, 1.2f, col);
                line(cx - s * 0.28f, cy + s * 0.04f, cx + s * 0.06f, cy + s * 0.04f, 1.2f, col);
                line(cx + s * 0.06f, cy + s * 0.04f, cx - s * 0.08f, cy + s * 0.45f, 1.2f, col);
                line(cx - s * 0.08f, cy + s * 0.45f, cx + s * 0.28f, cy - s * 0.04f, 1.2f, col);
                line(cx + s * 0.28f, cy - s * 0.04f, cx - s * 0.06f, cy - s * 0.04f, 1.2f, col);
                line(cx - s * 0.06f, cy - s * 0.04f, cx + s * 0.08f, cy - s * 0.45f, 1.2f, col);
            }
            case 3 -> { // Visuals (Lucide Eye)
                circle(cx, cy, s * 0.16f, 1.2f, col);
                line(cx - s * 0.46f, cy, cx - s * 0.18f, cy - s * 0.28f, 1.15f, col);
                line(cx - s * 0.18f, cy - s * 0.28f, cx + s * 0.18f, cy - s * 0.28f, 1.15f, col);
                line(cx + s * 0.18f, cy - s * 0.28f, cx + s * 0.46f, cy, 1.15f, col);
                line(cx - s * 0.46f, cy, cx - s * 0.18f, cy + s * 0.28f, 1.15f, col);
                line(cx - s * 0.18f, cy + s * 0.28f, cx + s * 0.18f, cy + s * 0.28f, 1.15f, col);
                line(cx + s * 0.18f, cy + s * 0.28f, cx + s * 0.46f, cy, 1.15f, col);
            }
            case 4 -> { // HUD (Lucide Monitor)
                strokeRect(cx - s * 0.45f, cy - s * 0.36f, s * 0.90f, s * 0.62f, 1.5f, 1.15f, col);
                line(cx, cy + s * 0.26f, cx, cy + s * 0.42f, 1.15f, col);
                line(cx - s * 0.24f, cy + s * 0.42f, cx + s * 0.24f, cy + s * 0.42f, 1.15f, col);
            }
            case 5 -> { // Utility (Lucide Compass / Tool)
                circle(cx, cy, s * 0.44f, 1.15f, col);
                line(cx - s * 0.16f, cy + s * 0.16f, cx + s * 0.18f, cy - s * 0.18f, 1.25f, col);
            }
            case 6 -> { // Quality of Life (Lucide Sliders)
                line(cx - s * 0.40f, cy - s * 0.20f, cx + s * 0.40f, cy - s * 0.20f, 1.15f, col);
                circleFilled(cx - s * 0.14f, cy - s * 0.20f, 1.4f, col);
                line(cx - s * 0.40f, cy + s * 0.20f, cx + s * 0.40f, cy + s * 0.20f, 1.15f, col);
                circleFilled(cx + s * 0.14f, cy + s * 0.20f, 1.4f, col);
            }
        }
    }

    private static void modGrid(float dt) {
        float gridX = SIDEBAR_W + 18f;
        float gridY = 92f;
        float gridW = DASHBOARD_W - SIDEBAR_W - 36f;
        float gridH = DASHBOARD_H - gridY - 14f;

        // Clip grid viewport
        pushClip(gridX, gridY, gridW, gridH);
        clipMinY = gridY;
        clipMaxY = gridY + gridH;

        // Filter mods (when searching, search across all categories)
        List<ModItem> filtered = new ArrayList<>();
        String q = FluxVectorInput.searchBuffer.trim().toLowerCase();
        for (ModItem m : ALL_MODS) {
            if (q.isEmpty()) {
                if (selectedCategory == 1 && !m.isFavorite) {
                    continue;
                } else if (selectedCategory > 1 && m.category != selectedCategory) {
                    continue;
                }
            } else if (!m.name.toLowerCase().contains(q) && !m.desc.toLowerCase().contains(q)) {
                continue;
            }
            filtered.add(m);
        }

        // 4 Columns Layout
        int numCols = 4;
        float colGap = 10f;
        float rowGap = 10f;
        float cardW = (gridW - (numCols - 1) * colGap) / numCols;
        float cardH = 96f;

        int totalRows = (filtered.size() + numCols - 1) / numCols;
        float totalContentH = totalRows * (cardH + rowGap) - rowGap;
        float maxScroll = Math.max(0f, totalContentH - gridH);
        FluxVectorInput.scrollTarget = Math.max(0f, Math.min(maxScroll, FluxVectorInput.scrollTarget));

        float curScroll = FluxVectorInput.scrollY;

        for (int i = 0; i < filtered.size(); i++) {
            ModItem mod = filtered.get(i);
            int row = i / numCols;
            int col = i % numCols;

            float cardX = gridX + col * (cardW + colGap);
            float cardY = gridY + 2f + row * (cardH + rowGap) - curScroll;

            // Frustum cull
            if (cardY + cardH < gridY || cardY > gridY + gridH) {
                continue;
            }

            boolean isHover = hit(cardX, cardY, cardW, cardH);
            boolean active = mod.getter.getAsBoolean();

            // Smooth animations
            mod.toggleAnim = smooth(mod.toggleAnim, active ? 1f : 0f, dt, 18f);
            mod.hoverAnim = smooth(mod.hoverAnim, isHover ? 1f : 0f, dt, 16f);

            // Card Body (Solid Charcoal Surface #29292C @ 85%)
            float[] bg = lerp(COLOR_CARD, COLOR_HOVER, mod.hoverAnim);
            float borderAlpha = lerp(BORDER_DEFAULT_ALPHA, BORDER_HOVER_ALPHA, mod.hoverAnim);
            fillRect(cardX, cardY, cardW, cardH, RADIUS_MODULE_CARD, bg);
            strokeRect(cardX, cardY, cardW, cardH, RADIUS_MODULE_CARD, 1.0f, withAlpha(WHITE, borderAlpha));

            // Top-Left Favorite Star Button (animated yellow pop)
            float favSz = 16f;
            float favX = cardX + 7f;
            float favY = cardY + 6f;
            boolean favHov = hit(favX - 2f, favY - 2f, favSz + 4f, favSz + 4f);
            float favAlpha = mod.isFavorite ? 1.0f : (isHover ? (favHov ? 0.90f : 0.45f) : 0.0f);
            if (favAlpha > 0.02f) {
                float pop = (mod.id.equals(lastStarModId) && starPopAnim > 0f)
                        ? (1.0f + (float) Math.sin(starPopAnim * Math.PI) * 0.42f) : 1.0f;
                float[] fCol = mod.isFavorite
                        ? new float[]{1.0f, 0.84f, 0.20f, favAlpha}
                        : withAlpha(WHITE, favAlpha);
                drawFavoriteStar(favX + favSz * 0.5f, favY + favSz * 0.5f, 5.4f * pop, mod.isFavorite, fCol);
            }
            if (clicked(favX - 2f, favY - 2f, favSz + 4f, favSz + 4f)) {
                mod.isFavorite = !mod.isFavorite;
                lastStarModId = mod.id;
                starPopAnim = 1.0f;
                saveFavoriteState(mod);
                FluxVectorInput.playToggle(mod.isFavorite);
            }

            // Top-Right Toggle Switch
            float swW = 24f;
            float swH = 12f;
            float swX = cardX + cardW - swW - 8f;
            float swY = cardY + 7f;
            drawToggleSwitch(swX, swY, swW, swH, active, mod.toggleAnim);

            if (clicked(swX - 2f, swY - 2f, swW + 4f, swH + 4f)) {
                mod.setter.accept(!active);
                FluxVectorInput.playClick();
            }

            // Centered Monochrome Icon
            float iconSize = 28f;
            float iconX = cardX + (cardW - iconSize) / 2f;
            float iconY = cardY + 22f;
            drawModuleMonochromeIcon(mod, iconX, iconY, iconSize);

            // Bottom Label Strip (Silver-Grey when enabled, Dark Charcoal when disabled)
            float stripH = 24f;
            float stripY = cardY + cardH - stripH;
            float[] stripBg = lerp(COLOR_SURFACE_SEC, COLOR_ACCENT, mod.toggleAnim);
            float[] stripTextCol = lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_DARK, mod.toggleAnim);

            fillRectFlags(cardX, stripY, cardW, stripH, RADIUS_MODULE_CARD, imgui.flag.ImDrawFlags.RoundCornersBottom, stripBg);
            // Re-apply bottom border
            line(cardX, stripY, cardX + cardW, stripY, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
            strokeRect(cardX, cardY, cardW, cardH, RADIUS_MODULE_CARD, 1.0f, withAlpha(WHITE, borderAlpha));

            // Module Title in Strip
            int font = 4;
            textBox(mod.name, cardX, stripY, cardW, stripH, font, stripTextCol, true, true);

            // Interactions: Click card to toggle or right-click to open settings
            if (isHover && FluxVectorInput.rightClicked && editingModId == null) {
                FluxVectorInput.playOpen();
                editingModId = mod.id;
                modalSlideAnim = 0f;
            } else if (clicked(cardX, cardY, cardW, cardH)
                    && !hit(swX - 2f, swY - 2f, swW + 4f, swH + 4f)
                    && !hit(favX - 2f, favY - 2f, favSz + 4f, favSz + 4f)) {
                mod.setter.accept(!active);
                FluxVectorInput.playClick();
            }
        }

        clipMinY = -1e6f;
        clipMaxY = 1e6f;
        popClip();

        // Right Scrollbar
        if (totalContentH > gridH && gridH > 0) {
            float sbW = 3f;
            float sbX = gridX + gridW + 4f;
            float thumbH = Math.max(20f, gridH * (gridH / totalContentH));
            float thumbY = gridY + (curScroll / maxScroll) * (gridH - thumbH);
            fillRect(sbX, thumbY, sbW, thumbH, 2f, withAlpha(WHITE, BORDER_INTERACTIVE_ALPHA));
        }
    }

    private static void drawModuleMonochromeIcon(ModItem mod, float x, float y, float size) {
        float cx = x + size / 2f;
        float cy = y + size / 2f;
        float[] whiteCol = COLOR_TEXT_PRIMARY;

        // Custom High-DPI Vector Module Icons (Anti-Aliased Paths + Subtle Glass Fill)
        float st = 1.45f;
        float pxSt = Math.max(1.2f, st * scale * animScale);
        int wCol = col(whiteCol);
        int fillCol = col(withAlpha(WHITE, 0.14f));
        switch (mod.id) {
            case "fps" -> { // Speedometer Gauge
                if (dl != null) {
                    float[] c = pt(cx, cy + 2f);
                    float r = 9.5f * scale * animScale;
                    dl.pathClear();
                    dl.pathArcTo(c[0], c[1], r, (float) (Math.PI * 0.85), (float) (Math.PI * 2.15), 24);
                    dl.pathStroke(wCol, 0, pxSt);
                }
                line(cx, cy + 2f, cx + 5.5f, cy - 3.5f, st, whiteCol);
                circleFilled(cx, cy + 2f, 2.0f, whiteCol);
            }
            case "cps" -> { // Mouse with Click Highlight
                fillRect(cx - 6.5f, cy - 10f, 13f, 20f, 6.5f, withAlpha(WHITE, 0.08f));
                strokeRect(cx - 6.5f, cy - 10f, 13f, 20f, 6.5f, st, whiteCol);
                line(cx - 6.5f, cy - 1.5f, cx + 6.5f, cy - 1.5f, 1.2f, withAlpha(WHITE, 0.55f));
                line(cx, cy - 10f, cx, cy - 1.5f, 1.2f, withAlpha(WHITE, 0.55f));
                line(cx, cy - 6.5f, cx, cy - 3.0f, 1.8f, whiteCol);
            }
            case "keystrokes" -> { // WASD Keycaps
                fillRect(cx - 3.8f, cy - 10f, 7.6f, 7.6f, 2.0f, withAlpha(WHITE, 0.16f));
                strokeRect(cx - 3.8f, cy - 10f, 7.6f, 7.6f, 2.0f, st, whiteCol);
                strokeRect(cx - 11.5f, cy - 1.2f, 7.6f, 7.6f, 2.0f, st, whiteCol);
                strokeRect(cx - 3.8f, cy - 1.2f, 7.6f, 7.6f, 2.0f, st, whiteCol);
                strokeRect(cx + 3.9f, cy - 1.2f, 7.6f, 7.6f, 2.0f, st, whiteCol);
                fillRect(cx - 9f, cy + 8.2f, 18f, 2.2f, 1.1f, withAlpha(WHITE, 0.7f));
            }
            case "armor" -> { // Shield with Glass Fill
                if (dl != null) {
                    float[][] pts = {
                        pt(cx, cy - 10.5f), pt(cx + 8.5f, cy - 6.5f), pt(cx + 7.5f, cy + 2.5f),
                        pt(cx, cy + 10.5f), pt(cx - 7.5f, cy + 2.5f), pt(cx - 8.5f, cy - 6.5f)
                    };
                    dl.pathClear();
                    for (float[] p : pts) dl.pathLineTo(p[0], p[1]);
                    dl.pathFillConvex(fillCol);
                    dl.pathClear();
                    for (float[] p : pts) dl.pathLineTo(p[0], p[1]);
                    dl.pathStroke(wCol, imgui.flag.ImDrawFlags.Closed, pxSt);
                }
            }
            case "coords" -> { // Smooth MapPin
                if (dl != null) {
                    float[] dome = pt(cx, cy - 2.5f);
                    float r = 6.5f * scale * animScale;
                    float[] tip = pt(cx, cy + 10.5f);
                    dl.pathClear();
                    dl.pathArcTo(dome[0], dome[1], r, (float) (Math.PI * 0.88), (float) (Math.PI * 2.12), 20);
                    dl.pathLineTo(tip[0], tip[1]);
                    dl.pathFillConvex(fillCol);
                    dl.pathClear();
                    dl.pathArcTo(dome[0], dome[1], r, (float) (Math.PI * 0.88), (float) (Math.PI * 2.12), 20);
                    dl.pathLineTo(tip[0], tip[1]);
                    dl.pathStroke(wCol, imgui.flag.ImDrawFlags.Closed, pxSt);
                }
                circleFilled(cx, cy - 2.5f, 2.2f, whiteCol);
            }
            case "ping" -> { // Rounded Signal Bars
                fillRect(cx - 9f, cy + 3f, 3.2f, 5.5f, 1.2f, whiteCol);
                fillRect(cx - 4f, cy - 1f, 3.2f, 9.5f, 1.2f, whiteCol);
                fillRect(cx + 1f, cy - 5f, 3.2f, 13.5f, 1.2f, whiteCol);
                fillRect(cx + 6f, cy - 9f, 3.2f, 17.5f, 1.2f, withAlpha(WHITE, 0.38f));
            }
            case "potionEffects" -> { // Conical Flask with Liquid
                if (dl != null) {
                    float[] l1 = pt(cx - 5.5f, cy + 3.0f), l2 = pt(cx + 5.5f, cy + 3.0f);
                    float[] b2 = pt(cx + 8.5f, cy + 8.5f), b1 = pt(cx - 8.5f, cy + 8.5f);
                    dl.addQuadFilled(l1[0], l1[1], l2[0], l2[1], b2[0], b2[1], b1[0], b1[1], col(withAlpha(WHITE, 0.24f)));
                }
                line(cx - 3.8f, cy - 10f, cx + 3.8f, cy - 10f, st, whiteCol);
                line(cx - 2.2f, cy - 10f, cx - 2.2f, cy - 4f, st, whiteCol);
                line(cx + 2.2f, cy - 10f, cx + 2.2f, cy - 4f, st, whiteCol);
                line(cx - 2.2f, cy - 4f, cx - 8.5f, cy + 8.5f, st, whiteCol);
                line(cx + 2.2f, cy - 4f, cx + 8.5f, cy + 8.5f, st, whiteCol);
                line(cx - 8.5f, cy + 8.5f, cx + 8.5f, cy + 8.5f, st, whiteCol);
            }
            case "animations", "hitEffects" -> { // Crossed Blades
                line(cx - 8.5f, cy + 8.5f, cx + 8.5f, cy - 8.5f, 1.6f, whiteCol);
                line(cx - 7f, cy + 2f, cx - 2f, cy + 7f, 1.6f, whiteCol);
                line(cx - 8.5f, cy - 8.5f, cx + 8.5f, cy + 8.5f, 1.6f, withAlpha(WHITE, 0.65f));
                line(cx + 2f, cy + 7f, cx + 7f, cy + 2f, 1.6f, withAlpha(WHITE, 0.65f));
            }
            case "scoreboardTab" -> { // Sidebar Card
                fillRect(cx - 10f, cy - 8.5f, 20f, 5.5f, 2.0f, withAlpha(WHITE, 0.16f));
                strokeRect(cx - 10f, cy - 8.5f, 20f, 17f, 2.5f, st, whiteCol);
                line(cx - 10f, cy - 2.5f, cx + 10f, cy - 2.5f, 1.2f, withAlpha(WHITE, 0.55f));
                line(cx - 6.5f, cy + 1.8f, cx + 6.5f, cy + 1.8f, st, whiteCol);
                line(cx - 6.5f, cy + 5.5f, cx + 2.5f, cy + 5.5f, st, withAlpha(WHITE, 0.6f));
            }
            case "betterGrass" -> { // Grass Block (Top Cap Highlight)
                if (dl != null) {
                    float s = size * 0.36f;
                    float dx = s * 0.866f, dy = s * 0.5f;
                    float[] t = pt(cx, cy - s), r = pt(cx + dx, cy - dy), b = pt(cx, cy), l = pt(cx - dx, cy - dy);
                    dl.addQuadFilled(t[0], t[1], r[0], r[1], b[0], b[1], l[0], l[1], col(withAlpha(WHITE, 0.24f)));
                }
                FluxVectorMainMenu.drawCubeIcon(cx, cy, size * 0.78f, whiteCol);
            }
            case "smoothhud" -> { // Smooth Bezier Curve
                strokeRect(cx - 10f, cy - 8.5f, 20f, 17f, 3f, st, withAlpha(WHITE, 0.45f));
                if (dl != null) {
                    float[] p0 = pt(cx - 7f, cy + 4.5f), p1 = pt(cx - 1f, cy + 4.5f);
                    float[] p2 = pt(cx + 1f, cy - 4.5f), p3 = pt(cx + 7f, cy - 4.5f);
                    dl.pathClear();
                    dl.pathLineTo(p0[0], p0[1]);
                    dl.pathBezierCubicCurveTo(p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], 18);
                    dl.pathStroke(wCol, 0, pxSt);
                }
            }
            case "elytraEffects" -> { // Twin Elytra Wings + Contrail Ribbon
                if (dl != null) {
                    float[] l0 = pt(cx - 2f, cy - 6.5f), l1 = pt(cx - 10.5f, cy - 2f), l2 = pt(cx - 8f, cy + 7.5f), l3 = pt(cx - 1.5f, cy + 2.5f);
                    dl.pathClear();
                    dl.pathLineTo(l0[0], l0[1]);
                    dl.pathBezierCubicCurveTo(l1[0], l1[1], l2[0], l2[1], l3[0], l3[1], 14);
                    dl.pathStroke(wCol, 0, pxSt);
                    float[] r0 = pt(cx + 2f, cy - 6.5f), r1 = pt(cx + 10.5f, cy - 2f), r2 = pt(cx + 8f, cy + 7.5f), r3 = pt(cx + 1.5f, cy + 2.5f);
                    dl.pathClear();
                    dl.pathLineTo(r0[0], r0[1]);
                    dl.pathBezierCubicCurveTo(r1[0], r1[1], r2[0], r2[1], r3[0], r3[1], 14);
                    dl.pathStroke(wCol, 0, pxSt);
                }
            }
            case "freelook" -> { // Curved Almond Eye
                if (dl != null) {
                    float[] left = pt(cx - 10.5f, cy), right = pt(cx + 10.5f, cy);
                    float[] topL = pt(cx - 4.5f, cy - 7.5f), topR = pt(cx + 4.5f, cy - 7.5f);
                    float[] botR = pt(cx + 4.5f, cy + 7.5f), botL = pt(cx - 4.5f, cy + 7.5f);
                    dl.pathClear();
                    dl.pathLineTo(left[0], left[1]);
                    dl.pathBezierCubicCurveTo(topL[0], topL[1], topR[0], topR[1], right[0], right[1], 16);
                    dl.pathBezierCubicCurveTo(botR[0], botR[1], botL[0], botL[1], left[0], left[1], 16);
                    dl.pathStroke(wCol, imgui.flag.ImDrawFlags.Closed, pxSt);
                }
                circle(cx, cy, 3.4f, st, whiteCol);
                circleFilled(cx, cy, 1.5f, whiteCol);
            }
            case "toggleSprint" -> { // Double Chevrons Right
                line(cx - 7.5f, cy - 6f, cx - 1.5f, cy, 1.6f, whiteCol);
                line(cx - 1.5f, cy, cx - 7.5f, cy + 6f, 1.6f, whiteCol);
                line(cx + 1.0f, cy - 6f, cx + 7.0f, cy, 1.6f, withAlpha(WHITE, 0.72f));
                line(cx + 7.0f, cy, cx + 1.0f, cy + 6f, 1.6f, withAlpha(WHITE, 0.72f));
            }
            case "toggleSneak" -> { // Double Chevrons Down
                line(cx - 6f, cy - 6f, cx, cy, 1.6f, whiteCol);
                line(cx, cy, cx + 6f, cy - 6f, 1.6f, whiteCol);
                line(cx - 6f, cy + 1f, cx, cy + 7f, 1.6f, withAlpha(WHITE, 0.72f));
                line(cx, cy + 7f, cx + 6f, cy + 1f, 1.6f, withAlpha(WHITE, 0.72f));
            }
            case "toasts" -> { // Smooth Bell
                if (dl != null) {
                    float[] c = pt(cx, cy - 2f);
                    float r = 6.0f * scale * animScale;
                    float[] br = pt(cx + 8.5f, cy + 5.5f), bl = pt(cx - 8.5f, cy + 5.5f);
                    dl.pathClear();
                    dl.pathArcTo(c[0], c[1], r, (float) Math.PI, (float) (Math.PI * 2.0), 16);
                    dl.pathLineTo(br[0], br[1]);
                    dl.pathLineTo(bl[0], bl[1]);
                    dl.pathStroke(wCol, imgui.flag.ImDrawFlags.Closed, pxSt);
                }
                circleFilled(cx, cy + 8.2f, 1.8f, whiteCol);
            }
            case "blockInspector" -> { // Cube + Focus Brackets
                FluxVectorMainMenu.drawCubeIcon(cx, cy, size * 0.68f, whiteCol);
                line(cx - 11f, cy - 7f, cx - 11f, cy - 10.5f, 1.2f, withAlpha(WHITE, 0.6f));
                line(cx - 11f, cy - 10.5f, cx - 7.5f, cy - 10.5f, 1.2f, withAlpha(WHITE, 0.6f));
                line(cx + 7.5f, cy + 10.5f, cx + 11f, cy + 10.5f, 1.2f, withAlpha(WHITE, 0.6f));
                line(cx + 11f, cy + 10.5f, cx + 11f, cy + 7f, 1.2f, withAlpha(WHITE, 0.6f));
            }
            case "waypoints" -> { // Flag with Filled Pennant
                if (dl != null) {
                    float[] p1 = pt(cx - 6f, cy - 9f), p2 = pt(cx + 7.5f, cy - 5f), p3 = pt(cx - 6f, cy - 1f);
                    dl.addTriangleFilled(p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], col(withAlpha(WHITE, 0.25f)));
                }
                line(cx - 6f, cy - 9f, cx - 6f, cy + 9.5f, st, whiteCol);
                line(cx - 6f, cy - 9f, cx + 7.5f, cy - 5f, st, whiteCol);
                line(cx + 7.5f, cy - 5f, cx - 6f, cy - 1f, st, whiteCol);
            }
            case "sessionStats" -> { // Rounded Bar Chart
                fillRect(cx - 8f, cy + 1f, 3.8f, 7.5f, 1.4f, withAlpha(WHITE, 0.72f));
                fillRect(cx - 1.9f, cy - 7.5f, 3.8f, 16f, 1.4f, whiteCol);
                fillRect(cx + 4.2f, cy - 2.5f, 3.8f, 11f, 1.4f, withAlpha(WHITE, 0.85f));
            }
            case "crosshair" -> { // Precision Reticle
                circle(cx, cy, 6.5f, st, withAlpha(WHITE, 0.75f));
                line(cx - 10.5f, cy, cx - 4f, cy, st, whiteCol);
                line(cx + 4f, cy, cx + 10.5f, cy, st, whiteCol);
                line(cx, cy - 10.5f, cx, cy - 4f, st, whiteCol);
                line(cx, cy + 4f, cx, cy + 10.5f, st, whiteCol);
                circleFilled(cx, cy, 1.5f, whiteCol);
            }
            case "zoom" -> { // Magnifying Glass + Plus
                circleFilled(cx - 2f, cy - 2f, 6.5f, withAlpha(WHITE, 0.12f));
                circle(cx - 2f, cy - 2f, 6.8f, st, whiteCol);
                line(cx + 3f, cy + 3f, cx + 9f, cy + 9f, 1.7f, whiteCol);
                line(cx - 2f, cy - 5f, cx - 2f, cy + 1f, 1.3f, whiteCol);
                line(cx - 5f, cy - 2f, cx + 1f, cy - 2f, 1.3f, whiteCol);
            }
            case "fullbright" -> { // Glowing Sun
                circleFilled(cx, cy, 5.0f, withAlpha(WHITE, 0.22f));
                circle(cx, cy, 5.0f, st, whiteCol);
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI / 4.0;
                    float cos = (float) Math.cos(angle);
                    float sin = (float) Math.sin(angle);
                    line(cx + cos * 7.5f, cy + sin * 7.5f, cx + cos * 10.2f, cy + sin * 10.2f, st, whiteCol);
                }
            }
            case "motionblur" -> { // Flowing Wind Waves
                if (dl != null) {
                    float[] a1 = pt(cx - 9.5f, cy - 4.5f), a2 = pt(cx - 2f, cy - 7f), a3 = pt(cx + 3f, cy - 2f), a4 = pt(cx + 9.5f, cy - 4.5f);
                    dl.pathClear();
                    dl.pathLineTo(a1[0], a1[1]);
                    dl.pathBezierCubicCurveTo(a2[0], a2[1], a3[0], a3[1], a4[0], a4[1], 14);
                    dl.pathStroke(wCol, 0, pxSt);

                    float[] b1 = pt(cx - 10f, cy + 0.5f), b2 = pt(cx - 3f, cy - 2f), b3 = pt(cx + 2f, cy + 3f), b4 = pt(cx + 8f, cy + 0.5f);
                    dl.pathClear();
                    dl.pathLineTo(b1[0], b1[1]);
                    dl.pathBezierCubicCurveTo(b2[0], b2[1], b3[0], b3[1], b4[0], b4[1], 14);
                    dl.pathStroke(col(withAlpha(WHITE, 0.78f)), 0, pxSt);

                    float[] c1 = pt(cx - 7.5f, cy + 5.5f), c2 = pt(cx - 1f, cy + 3f), c3 = pt(cx + 3f, cy + 8f), c4 = pt(cx + 9.5f, cy + 5.5f);
                    dl.pathClear();
                    dl.pathLineTo(c1[0], c1[1]);
                    dl.pathBezierCubicCurveTo(c2[0], c2[1], c3[0], c3[1], c4[0], c4[1], 14);
                    dl.pathStroke(col(withAlpha(WHITE, 0.55f)), 0, pxSt);
                }
            }
            case "perfGraph" -> { // Area Chart Card
                strokeRect(cx - 10f, cy - 8.5f, 20f, 17f, 3f, st, withAlpha(WHITE, 0.45f));
                line(cx - 7f, cy + 4f, cx - 2f, cy - 1f, st, whiteCol);
                line(cx - 2f, cy - 1f, cx + 1.5f, cy + 2f, st, whiteCol);
                line(cx + 1.5f, cy + 2f, cx + 7f, cy - 4.5f, st, whiteCol);
                circleFilled(cx + 7f, cy - 4.5f, 1.6f, whiteCol);
            }
            case "clock" -> { // Dynamic Island Notch Capsule Icon
                float nw = 20f;
                float nh = 9.5f;
                float nx = cx - nw * 0.5f;
                float ny = cy - nh * 0.5f;
                fillRect(nx, ny, nw, nh, nh * 0.5f, new float[]{0.03f, 0.03f, 0.04f, 0.92f});
                strokeRect(nx, ny, nw, nh, nh * 0.5f, st, whiteCol);
                // Left mini bar (time/label)
                line(nx + 3.6f, cy, nx + 7.2f, cy, 1.5f, withAlpha(WHITE, 0.85f));
                // Mini waveform bars + amber notification dot on right
                line(nx + 10.4f, cy - 1.5f, nx + 10.4f, cy + 1.5f, 1.2f, withAlpha(WHITE, 0.72f));
                line(nx + 12.6f, cy - 2.4f, nx + 12.6f, cy + 2.4f, 1.2f, withAlpha(WHITE, 0.92f));
                circleFilled(nx + 16.0f, cy, 1.65f, new float[]{1.0f, 0.62f, 0.08f, 1.0f});
            }
            case "combo" -> { // Crossed Lightning / Burst
                line(cx - 7f, cy + 6f, cx + 6f, cy - 7f, st, whiteCol);
                line(cx - 6f, cy - 6f, cx + 7f, cy + 7f, st, withAlpha(WHITE, 0.65f));
                circleFilled(cx, cy, 2.2f, whiteCol);
            }
            case "reach" -> { // Measurement Ruler Line
                line(cx - 9f, cy, cx + 9f, cy, st, whiteCol);
                line(cx - 9f, cy - 4.5f, cx - 9f, cy + 4.5f, st, whiteCol);
                line(cx + 9f, cy - 4.5f, cx + 9f, cy + 4.5f, st, whiteCol);
                line(cx - 3f, cy - 2.5f, cx - 3f, cy + 2.5f, 1.2f, withAlpha(WHITE, 0.65f));
                line(cx + 3f, cy - 2.5f, cx + 3f, cy + 2.5f, 1.2f, withAlpha(WHITE, 0.65f));
            }
            case "bps" -> { // Speedometer Gauge Arc
                strokeRect(cx - 9f, cy - 6f, 18f, 12f, 6f, st, withAlpha(WHITE, 0.45f));
                line(cx, cy + 3f, cx + 5.5f, cy - 3.5f, 1.7f, whiteCol);
                circleFilled(cx, cy + 3f, 2.0f, whiteCol);
            }
            case "biome" -> { // Pine Tree / Landscape
                line(cx, cy - 8f, cx - 6f, cy + 3f, st, whiteCol);
                line(cx, cy - 8f, cx + 6f, cy + 3f, st, whiteCol);
                line(cx - 6f, cy + 3f, cx + 6f, cy + 3f, st, whiteCol);
                line(cx, cy + 3f, cx, cy + 8f, st, whiteCol);
            }
            case "itemCounter" -> { // Stacked Inventory Slots
                strokeRect(cx - 8f, cy - 6f, 16f, 12f, 3f, st, whiteCol);
                line(cx - 2.5f, cy - 6f, cx - 2.5f, cy + 6f, 1.1f, withAlpha(WHITE, 0.55f));
                line(cx + 2.5f, cy - 6f, cx + 2.5f, cy + 6f, 1.1f, withAlpha(WHITE, 0.55f));
                circleFilled(cx, cy, 1.7f, whiteCol);
            }
            case "blockOutline" -> { // Wireframe Selection Cube
                strokeRect(cx - 7.5f, cy - 7.5f, 15f, 15f, 2f, st, whiteCol);
                strokeRect(cx - 4.5f, cy - 4.5f, 9f, 9f, 1.5f, 1.1f, withAlpha(WHITE, 0.45f));
            }
            default -> FluxVectorMainMenu.drawCubeIcon(cx, cy, size * 0.8f, whiteCol);
        }
    }

    private static void drawSparkle(float cx, float cy, float s, float[] col) {
        float half = s * 0.5f;
        line(cx, cy - half, cx, cy + half, 1.4f, col);
        line(cx - half, cy, cx + half, cy, 1.4f, col);
    }

    private static float starPopAnim = 0f;
    private static String lastStarModId = null;

    private static void drawFavoriteStar(float cx, float cy, float outerR, boolean filled, float[] color) {
        if (dl == null) return;
        float innerR = outerR * 0.44f;
        float[] px = new float[10];
        float[] py = new float[10];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI * 0.5 + i * (Math.PI / 5.0);
            float r = (i % 2 == 0) ? outerR : innerR;
            float[] p = pt(cx + (float) Math.cos(angle) * r, cy + (float) Math.sin(angle) * r);
            px[i] = p[0];
            py[i] = p[1];
        }
        int c = col(color);
        if (filled) {
            float[] center = pt(cx, cy);
            for (int i = 0; i < 10; i++) {
                int j = (i + 1) % 10;
                dl.addTriangleFilled(center[0], center[1], px[i], py[i], px[j], py[j], c);
            }
        }
        dl.pathClear();
        for (int i = 0; i < 10; i++) {
            dl.pathLineTo(px[i], py[i]);
        }
        dl.pathStroke(c, 1, Math.max(1.2f, 1.45f * scale));
    }

    private static void optionsModal(float dt) {
        ModItem target = null;
        for (ModItem m : ALL_MODS) {
            if (m.id.equals(editingModId)) {
                target = m;
                break;
            }
        }
        if (target == null) {
            closeModal();
            return;
        }

        // Lunar-style inline module settings inside main content pane
        modalSlideAnim = FluxMenuMotion.stepValue(modalSlideAnim, 1f, dt, 18f);
        float slideX = (1f - easeOutCubic(clamp01(modalSlideAnim))) * 22f;
        float x = SIDEBAR_W + 18f + slideX;
        float y = 54f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;
        float h = DASHBOARD_H - y - 16f;

        // Top Bar: [< Back to Modules] + Module Info + Animated Star Favorite + Master Toggle
        float barH = 58f;
        drawGlassSurface(x, y, w, barH, 8f, 0f, 0f);
        strokeRect(x, y, w, barH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        String backLabel = "< Back to Modules";
        float backW = Math.max(136f, textSize(backLabel, 4)[0] + 24f);
        float backH = 28f;
        float backX = x + 12f, backY = y + (barH - backH) / 2f;
        boolean backHov = hit(backX, backY, backW, backH);
        control(backX, backY, backW, backH, 5f, backHov, false);
        textBox(backLabel, backX, backY, backW, backH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(backX, backY, backW, backH)) {
            FluxVectorInput.playClick();
            closeModal();
            return;
        }

        final ModItem modTarget = target;
        boolean active = modTarget.getter.getAsBoolean();
        modTarget.toggleAnim = FluxMenuMotion.stepValue(modTarget.toggleAnim, active ? 1f : 0f, dt, 18f);
        float swW = 36f, swH = 18f;
        float swX = x + w - swW - 18f;
        float swY = y + (barH - swH) / 2f;

        // Animated Star Favorite button to the left of the master toggle
        if (!modTarget.id.equals(lastStarModId)) {
            lastStarModId = modTarget.id;
            starPopAnim = 0f;
        }
        if (starPopAnim > 0f) {
            starPopAnim = Math.max(0f, starPopAnim - dt * 3.6f);
        }
        float starSize = 28f;
        float starX = swX - starSize - 12f;
        float starY = y + (barH - starSize) / 2f;
        boolean starHov = hit(starX, starY, starSize, starSize);
        if (clicked(starX, starY, starSize, starSize)) {
            modTarget.isFavorite = !modTarget.isFavorite;
            starPopAnim = 1.0f;
            saveFavoriteState(modTarget);
            FluxVectorInput.playToggle(modTarget.isFavorite);
        }
        // Smooth spring pop scale curve: 1.0 -> 1.42 -> 1.0
        float popScale = 1.0f + (float) Math.sin(starPopAnim * Math.PI) * (modTarget.isFavorite ? 0.42f : 0.20f);
        float[] starBg = modTarget.isFavorite
                ? new float[]{1.0f, 0.82f, 0.22f, starHov ? 0.20f : 0.12f}
                : new float[]{1f, 1f, 1f, starHov ? 0.10f : 0.04f};
        float[] starBorder = modTarget.isFavorite
                ? new float[]{1.0f, 0.82f, 0.22f, starHov ? 0.65f : 0.42f}
                : withAlpha(WHITE, starHov ? 0.28f : 0.12f);
        fillRect(starX, starY, starSize, starSize, 7f, starBg);
        strokeRect(starX, starY, starSize, starSize, 7f, 1f, starBorder);
        float[] starColor = modTarget.isFavorite
                ? new float[]{1.0f, 0.84f, 0.20f, 1.0f}
                : (starHov ? WHITE : COLOR_TEXT_MUTED);
        drawFavoriteStar(starX + starSize * 0.5f, starY + starSize * 0.5f, 7.2f * popScale, modTarget.isFavorite, starColor);

        float infoX = backX + backW + 16f;
        float infoW = Math.max(20f, starX - 12f - infoX);
        pushClip(infoX, y + 4f, infoW, barH - 8f);
        text(target.name, infoX, y + 12f, 5, COLOR_TEXT_PRIMARY);
        text(target.desc, infoX, y + 33f, 3, COLOR_TEXT_MUTED);
        popClip();

        drawToggleSwitch(swX, swY, swW, swH, active, modTarget.toggleAnim);
        if (clicked(swX - 6f, y, x + w - (swX - 6f) - 2f, barH)) {
            boolean next = !active;
            modTarget.setter.accept(next);
            FluxVectorInput.playToggle(next);
        }

        // Scrollable Settings Body
        float bodyTop = y + barH + 12f;
        float viewH = (y + h) - bodyTop;
        float rowX = x;
        float rowW = w - 10f;
        float rowH = 40f;
        float rowGap = 8f;
        float startY = bodyTop - FluxVectorInput.modalScrollY;
        float curY = startY;

        pushClip(x - 2f, bodyTop, w + 4f, viewH);
        clipMinY = bodyTop;
        clipMaxY = bodyTop + viewH;

        FluxConfig cfg = FluxConfigManager.get();
        switch (modTarget.id) {
            case "crosshair" -> {
                // Live Crosshair Preview Card
                float prevH = 84f;
                fillRect(rowX, curY, rowW, prevH, 8f, COLOR_INPUT);
                strokeRect(rowX, curY, rowW, prevH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
                text("LIVE CROSSHAIR PREVIEW", rowX + 14f, curY + 12f, 3, COLOR_TEXT_MUTED);
                text("Shape: " + (cfg.crosshair.shape != null ? cfg.crosshair.shape : "CROSS"), rowX + 14f, curY + 32f, 4, COLOR_TEXT_PRIMARY);
                float pcx = rowX + rowW - 84f;
                float pcy = curY + prevH * 0.5f;
                fillRect(pcx - 56f, curY + 10f, 112f, prevH - 20f, 6f, new float[]{0.12f, 0.14f, 0.17f, 0.9f});
                strokeRect(pcx - 56f, curY + 10f, 112f, prevH - 20f, 6f, 1f, withAlpha(WHITE, 0.12f));
                float[] prevPt = pt(pcx, pcy);
                FluxVectorHud.drawCrosshairPreview(cfg.crosshair, prevPt[0], prevPt[1], 1.8f * scale);
                curY += prevH + rowGap;

                curY = drawModalChoice("Shape", new String[]{"CROSS", "DOT", "CIRCLE", "T_SHAPE", "ARROW", "SQUARE", "HOLLOW_CROSS"}, cfg.crosshair.shape, v -> { cfg.crosshair.shape = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH + 10f, rowGap);
                curY = drawCrosshairColorRow("Reticle Color", cfg.crosshair.color, colArgb -> { cfg.crosshair.color = colArgb; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Arm Size", cfg.crosshair.size, 1, 20, v -> { cfg.crosshair.size = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Thickness", cfg.crosshair.thickness, 1, 8, v -> { cfg.crosshair.thickness = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Center Gap", cfg.crosshair.gap, 0, 16, v -> { cfg.crosshair.gap = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Outline", cfg.crosshair.outline, v -> { cfg.crosshair.outline = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Center Dot", cfg.crosshair.dot, v -> { cfg.crosshair.dot = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Dot Size", cfg.crosshair.dotSize, 1, 8, v -> { cfg.crosshair.dotSize = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Dynamic Attack Bloom", cfg.crosshair.dynamic, v -> { cfg.crosshair.dynamic = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Opacity (%)", Math.round(cfg.crosshair.opacity * 100f), 10, 100, v -> { cfg.crosshair.opacity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "motionblur" -> {
                int lvl = Math.max(1, Math.min(10, Math.round(cfg.motionBlur.blurStrength * 10f)));
                curY = drawModalIntRange("Blur Strength", lvl, 1, 10, v -> { cfg.motionBlur.blurStrength = v / 10f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                String qStr = switch (cfg.motionBlur.quality) { case 0 -> "Performance"; case 2 -> "Quality"; default -> "Balanced"; };
                curY = drawModalChoice("Quality Mode", new String[]{"Performance", "Balanced", "Quality"}, qStr, opt -> {
                    cfg.motionBlur.quality = switch (opt) { case "Performance" -> 0; case "Quality" -> 2; default -> 1; };
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);
                curY = drawModalToggle("Adaptive Blur", cfg.motionBlur.adaptiveBlur, v -> { cfg.motionBlur.adaptiveBlur = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("FPS Safety Limit (< 30 FPS)", cfg.motionBlur.autoDisableBelowFps > 0, v -> { cfg.motionBlur.autoDisableBelowFps = v ? 30 : 0; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "smoothhud" -> {
                curY = drawModalIntRange("Scroll Smoothness", cfg.smoothHud.scrollSpeed, 1, 10, v -> { cfg.smoothHud.scrollSpeed = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "fps" -> {
                curY = drawModalScale("Widget Scale", cfg.fps.scale, v -> { cfg.fps.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Frame Time (ms)", cfg.fps.showFrameTime, v -> { cfg.fps.showFrameTime = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "cps" -> {
                curY = drawModalScale("Widget Scale", cfg.cps.scale, v -> { cfg.cps.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Right Click CPS", cfg.cps.showRmb, v -> { cfg.cps.showRmb = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "ping" -> {
                curY = drawModalScale("Widget Scale", cfg.ping.scale, v -> { cfg.ping.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "clock" -> {
                curY = drawModalSectionHeader("DISPLAY", rowX, curY, rowW);
                curY = drawModalScale("Widget Scale", cfg.notch.scale, v -> { cfg.notch.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Clock Time", cfg.notch.showTime, v -> { cfg.notch.showTime = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Music & Waveform", cfg.notch.showMusic, v -> { cfg.notch.showMusic = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Countdown Timer", cfg.notch.showTimer, v -> { cfg.notch.showTimer = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);

                curY = drawModalSectionHeader("ALERTS & NOTIFICATIONS", rowX, curY, rowW);
                curY = drawModalToggle("Damage Alerts", cfg.notch.showDamageAlerts, v -> { cfg.notch.showDamageAlerts = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Caps Lock Indicator", cfg.notch.showCapsLockAlerts, v -> { cfg.notch.showCapsLockAlerts = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Low Durability Alert", cfg.notch.showDurabilityAlerts, v -> { cfg.notch.showDurabilityAlerts = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Screenshot Saved Alert", cfg.notch.showScreenshotAlerts, v -> { cfg.notch.showScreenshotAlerts = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Discord Unread Alert", cfg.notch.showDiscordAlerts, v -> { cfg.notch.showDiscordAlerts = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "coords" -> {
                curY = drawModalScale("Widget Scale", cfg.coords.scale, v -> { cfg.coords.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Facing Direction", cfg.coords.showDirection, v -> { cfg.coords.showDirection = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "keystrokes" -> {
                curY = drawModalScale("Widget Scale", cfg.keystrokes.scale, v -> { cfg.keystrokes.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Spacebar", cfg.keystrokes.showSpace, v -> { cfg.keystrokes.showSpace = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show CPS in Mouse Keys", cfg.keystrokes.showCps, v -> { cfg.keystrokes.showCps = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "armor" -> {
                curY = drawModalScale("Widget Scale", cfg.armor.scale, v -> { cfg.armor.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Horizontal Layout", cfg.armor.horizontal, v -> { cfg.armor.horizontal = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Durability Text", cfg.armor.showDurabilityText, v -> { cfg.armor.showDurabilityText = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Offhand Slot", cfg.armor.showOffhand, v -> { cfg.armor.showOffhand = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "potionEffects" -> {
                curY = drawModalScale("Widget Scale", cfg.potionEffects.scale, v -> { cfg.potionEffects.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "perfGraph" -> {
                curY = drawModalScale("Widget Scale", cfg.perfGraph.scale, v -> { cfg.perfGraph.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "zoom" -> {
                curY = drawModalToggle("Smooth Interpolation", cfg.zoom.smoothInterpolation, v -> { cfg.zoom.smoothInterpolation = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Scroll Variable Zoom", cfg.zoom.scrollZoom, v -> { cfg.zoom.scrollZoom = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Scroll Sensitivity (%)", Math.round(cfg.zoom.scrollSensitivity * 100f), 50, 250, v -> { cfg.zoom.scrollSensitivity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Remember Last Zoom", cfg.zoom.rememberLastZoom, v -> { cfg.zoom.rememberLastZoom = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Reduce Mouse Sensitivity", cfg.zoom.reduceMouseSensitivity, v -> { cfg.zoom.reduceMouseSensitivity = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "animations" -> {
                var a = cfg.animations;

                // 1. Presets
                curY = drawModalSectionHeader("PRESETS", rowX, curY, rowW);
                String[] animPresets = {"Competitive", "Modern", "Cinematic", "Classic"};
                String curPresetLabel = switch (a.preset != null ? a.preset : "CUSTOM") {
                    case "COMPETITIVE" -> "Competitive";
                    case "MODERN" -> "Modern";
                    case "CINEMATIC" -> "Cinematic";
                    case "CLASSIC" -> "Classic";
                    default -> "Custom";
                };
                curY = drawModalChoice("Animation Preset", animPresets, curPresetLabel, v -> {
                    a.applyPreset(v);
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);

                // 2. Viewmodel & Combat
                curY = drawModalSectionHeader("VIEWMODEL & COMBAT", rowX, curY, rowW);
                String[] sizeOpts = {"Compact", "Balanced", "Standard"};
                String curSize = a.mainScale <= 0.82f ? "Compact" : (a.mainScale <= 0.90f ? "Balanced" : "Standard");
                curY = drawModalChoice("Hand Size", sizeOpts, curSize, v -> {
                    float s = switch (v) { case "Compact" -> 0.78f; case "Standard" -> 0.94f; default -> 0.88f; };
                    a.mainScale = s;
                    a.offScale = s;
                    a.preset = "CUSTOM";
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);

                String[] modes = {"1.7 Classic", "Smooth Slide", "1.7 Blockhit", "Spin Slash", "Crisp Jab", "Heavy Cleave"};
                int cm = Math.max(0, Math.min(modes.length - 1, a.mode - 1));
                curY = drawModalChoice("Combat Style", modes, modes[cm], v -> {
                    a.mode = switch (v) {
                        case "Smooth Slide" -> 2;
                        case "1.7 Blockhit" -> 3;
                        case "Spin Slash" -> 4;
                        case "Crisp Jab" -> 5;
                        case "Heavy Cleave" -> 6;
                        default -> 1;
                    };
                    a.preset = "CUSTOM";
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 34f, rowGap);
                curY = drawModalToggle("1.7 Sword Blocking", a.swordBlocking, v -> { a.swordBlocking = v; a.preset = "CUSTOM"; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Old Re-equip Dip", a.oldReequip, v -> { a.oldReequip = v; a.preset = "CUSTOM"; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);

                // 3. Movement & Inertia
                curY = drawModalSectionHeader("MOVEMENT & INERTIA", rowX, curY, rowW);
                curY = drawModalToggle("Smooth Equip & Switch", a.smoothEquip, v -> { a.smoothEquip = v; a.preset = "CUSTOM"; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                String[] motionOpts = {"Off", "Subtle", "Balanced", "Expressive"};
                String curMotion = a.swayIntensity <= 0.05f ? "Off" : (a.swayIntensity <= 0.50f ? "Subtle" : (a.swayIntensity <= 0.90f ? "Balanced" : "Expressive"));
                curY = drawModalChoice("Movement & Sway", motionOpts, curMotion, v -> {
                    float val = switch (v) { case "Off" -> 0f; case "Subtle" -> 0.45f; case "Expressive" -> 1.15f; default -> 0.75f; };
                    a.swayIntensity = val;
                    a.movementIntensity = val;
                    a.preset = "CUSTOM";
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);

                String[] inertiaOpts = {"Off", "Subtle", "Smooth", "Dynamic"};
                String curInertia = a.inertiaIntensity <= 0.05f ? "Off" : (a.inertiaIntensity <= 0.55f ? "Subtle" : (a.inertiaIntensity <= 0.95f ? "Smooth" : "Dynamic"));
                curY = drawModalChoice("Camera Inertia", inertiaOpts, curInertia, v -> {
                    a.inertiaIntensity = switch (v) { case "Off" -> 0f; case "Subtle" -> 0.45f; case "Dynamic" -> 1.20f; default -> 0.85f; };
                    a.preset = "CUSTOM";
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);

                // 4. Inspection
                curY = drawModalSectionHeader("INSPECTION", rowX, curY, rowW);
                curY = drawModalToggle("Weapon Inspection", a.inspectionEnabled, v -> { a.inspectionEnabled = v; a.preset = "CUSTOM"; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalKeybind("Inspect Keybind", 5, FluxKeyBinds.inspectKey, rowX, curY, rowW, rowH, rowGap);
            }
            case "hitEffects" -> {
                String[] presets = {"Rengoku", "Sukuna", "Thunder", "Frost", "Void", "Bloom"};
                String curPreset = com.fluxlauncher.mod.feature.hiteffects.HitEffectsManager.getPreset().title;
                curY = drawModalChoice("Preset", presets, curPreset, v -> {
                    cfg.hitEffects.preset = v.toUpperCase(java.util.Locale.ROOT);
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);
                curY = drawModalToggle("Critical Hits Only", cfg.hitEffects.criticalOnly, v -> { cfg.hitEffects.criticalOnly = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Scale (%)", Math.round(cfg.hitEffects.scale * 100f), 40, 200, v -> { cfg.hitEffects.scale = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Speed (%)", Math.round(cfg.hitEffects.speed * 100f), 50, 200, v -> { cfg.hitEffects.speed = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Opacity (%)", Math.round(cfg.hitEffects.opacity * 100f), 0, 100, v -> { cfg.hitEffects.opacity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Density (%)", Math.round(cfg.hitEffects.density * 100f), 0, 100, v -> { cfg.hitEffects.density = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "elytraEffects" -> {
                curY = drawModalToggle("Rainbow Trail", cfg.elytraEffects.rainbow, v -> { cfg.elytraEffects.rainbow = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Glow Particles", cfg.elytraEffects.glowParticles, v -> { cfg.elytraEffects.glowParticles = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Trail Length", cfg.elytraEffects.trailLength, 4, 80, v -> { cfg.elytraEffects.trailLength = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Opacity (%)", Math.round(cfg.elytraEffects.opacity * 100f), 0, 100, v -> { cfg.elytraEffects.opacity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "freelook" -> {
                curY = drawModalToggle("Invert Pitch", cfg.freelook.invertPitch, v -> { cfg.freelook.invertPitch = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Sensitivity (%)", Math.round(cfg.freelook.sensitivity * 100f), 50, 250, v -> { cfg.freelook.sensitivity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "toggleSprint", "toggleSneak" -> {
                curY = drawModalToggle("Toggle Sprint Enabled", cfg.movement.toggleSprint, v -> {
                    cfg.movement.toggleSprint = v;
                    if (!v) cfg.movement.sprintActive = false;
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Toggle Sneak Enabled", cfg.movement.toggleSneak, v -> {
                    cfg.movement.toggleSneak = v;
                    if (!v) cfg.movement.sneakActive = false;
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("HUD Indicator", cfg.movement.showHudIndicator, v -> { cfg.movement.showHudIndicator = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalKeybind("Toggle Sprint Key", 3, FluxKeyBinds.toggleSprintKey, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalKeybind("Toggle Sneak Key", 4, FluxKeyBinds.toggleSneakKey, rowX, curY, rowW, rowH, rowGap);
            }
            case "scoreboardTab" -> {
                curY = drawModalToggle("Hide Scoreboard Numbers", cfg.scoreboardTab.hideNumbers, v -> { cfg.scoreboardTab.hideNumbers = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Restyle Tab List", cfg.scoreboardTab.restyleTabList, v -> { cfg.scoreboardTab.restyleTabList = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "waypoints" -> {
                curY = drawModalToggle("Show Distance", cfg.waypoints.showDistance, v -> { cfg.waypoints.showDistance = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "combo" -> {
                curY = drawModalScale("Widget Scale", cfg.combo.scale, v -> { cfg.combo.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Reset Timeout (s)", Math.max(1, cfg.combo.resetMs / 1000), 1, 8, v -> { cfg.combo.resetMs = v * 1000; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "reach" -> {
                curY = drawModalScale("Widget Scale", cfg.reach.scale, v -> { cfg.reach.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "bps" -> {
                curY = drawModalScale("Widget Scale", cfg.bps.scale, v -> { cfg.bps.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Include Vertical Speed", cfg.bps.includeVertical, v -> { cfg.bps.includeVertical = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "biome" -> {
                curY = drawModalScale("Widget Scale", cfg.biome.scale, v -> { cfg.biome.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "itemCounter" -> {
                curY = drawModalScale("Widget Scale", cfg.itemCounter.scale, v -> { cfg.itemCounter.scale = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Arrows", cfg.itemCounter.showArrows, v -> { cfg.itemCounter.showArrows = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Ender Pearls", cfg.itemCounter.showPearls, v -> { cfg.itemCounter.showPearls = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalToggle("Show Totems", cfg.itemCounter.showTotems, v -> { cfg.itemCounter.showTotems = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            case "blockOutline" -> {
                String[] cOpts = {"Soft White", "Ice Cyan", "Emerald", "Amber"};
                String curC = switch (cfg.blockOutline.color & 0xFFFFFF) {
                    case 0x9EE7F5 -> "Ice Cyan";
                    case 0x6EE7B7 -> "Emerald";
                    case 0xFCD34D -> "Amber";
                    default -> "Soft White";
                };
                curY = drawModalChoice("Outline Color", cOpts, curC, v -> {
                    cfg.blockOutline.color = switch (v) {
                        case "Ice Cyan" -> 0x9EE7F5;
                        case "Emerald" -> 0x6EE7B7;
                        case "Amber" -> 0xFCD34D;
                        default -> 0xD8DFE8;
                    };
                    FluxConfigManager.save();
                }, rowX, curY, rowW, rowH + 10f, rowGap);
                curY = drawModalIntRange("Opacity (%)", Math.round(cfg.blockOutline.opacity * 100f), 10, 100, v -> { cfg.blockOutline.opacity = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Line Width (%)", Math.round(cfg.blockOutline.width * 100f), 100, 400, v -> { cfg.blockOutline.width = v / 100f; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
                curY = drawModalIntRange("Fade-In Speed (ms)", cfg.blockOutline.fadeMs, 0, 500, v -> { cfg.blockOutline.fadeMs = v; FluxConfigManager.save(); }, rowX, curY, rowW, rowH, rowGap);
            }
            default -> {}
        }

        clipMinY = -1e6f;
        clipMaxY = 1e6f;
        popClip();

        // Scrollbar & Scroll Clamping
        float contentH = curY - startY;
        float maxModalScroll = Math.max(0f, contentH - viewH);
        if (FluxVectorInput.modalScrollTarget > maxModalScroll) FluxVectorInput.modalScrollTarget = maxModalScroll;
        if (maxModalScroll > 1f) {
            float sbX = x + w - 4f;
            float thumbH = Math.max(24f, viewH * (viewH / contentH));
            float thumbY = bodyTop + (viewH - thumbH) * clamp01(FluxVectorInput.modalScrollY / maxModalScroll);
            fillRect(sbX, bodyTop, 3f, viewH, 1.5f, new float[]{0.05f, 0.05f, 0.07f, 0.4f});
            fillRect(sbX, thumbY, 3f, thumbH, 1.5f, withAlpha(WHITE, 0.45f));
        }
    }

    private static float drawModalScale(String label, float val, Consumer<Float> setter,
                                        float x, float y, float w, float h, float gap) {
        int pct = Math.max(60, Math.min(180, Math.round(val * 100f)));
        return drawModalIntRange(label, pct, 60, 180, "%", p -> {
            float snapped = Math.round((p / 100f) * 10f) / 10f;
            setter.accept(Math.max(0.6f, Math.min(1.8f, snapped)));
        }, x, y, w, h, gap);
    }

    private static float drawModalToggle(String label, boolean val, Consumer<Boolean> setter,
                                         float x, float y, float w, float h, float gap) {
        boolean hov = hit(x, y, w, h);
        fillRect(x, y, w, h, 6f, hov ? COLOR_HOVER : COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, hov ? BORDER_INTERACTIVE_ALPHA : BORDER_DEFAULT_ALPHA));
        text(label, x + 12f, y + (h - 14f) / 2f, 4, COLOR_TEXT_PRIMARY);
        float swW = 28f, swH = 14f;
        float swX = x + w - swW - 12f;
        float swY = y + (h - swH) / 2f;
        float targetAnim = val ? 1f : 0f;
        float curAnim = MODAL_TOGGLE_ANIMS.getOrDefault(label, targetAnim);
        float nextAnim = FluxMenuMotion.stepValue(curAnim, targetAnim, currentFrameDt, 18f);
        MODAL_TOGGLE_ANIMS.put(label, nextAnim);
        drawToggleSwitch(swX, swY, swW, swH, val, nextAnim);
        if (clicked(x, y, w, h)) {
            boolean next = !val;
            setter.accept(next);
            FluxVectorInput.playToggle(next);
        }
        return y + h + gap;
    }

    private static float drawModalIntRange(String label, int val, int min, int max, Consumer<Integer> setter,
                                           float x, float y, float w, float h, float gap) {
        return drawModalIntRange(label, val, min, max, "", setter, x, y, w, h, gap);
    }

    private static float drawModalIntRange(String label, int val, int min, int max, String suffix, Consumer<Integer> setter,
                                           float x, float y, float w, float h, float gap) {
        fillRect(x, y, w, h, 6f, COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        float btnSz = 22f;
        float valW = suffix.isEmpty() ? 38f : 48f;
        float ctrlGap = 6f;
        float plusX = x + w - btnSz - 12f;
        float valX = plusX - valW - ctrlGap;
        float minusX = valX - btnSz - ctrlGap;
        float by = y + (h - btnSz) / 2f;

        float maxLabelW = Math.max(60f, minusX - (x + 12f) - 8f);
        pushClip(x + 12f, y, maxLabelW, h);
        text(label, x + 12f, y + (h - 14f) / 2f, 4, COLOR_TEXT_PRIMARY);
        popClip();

        control(minusX, by, btnSz, btnSz, 5f, hit(minusX, by, btnSz, btnSz), false);
        textBox("-", minusX, by, btnSz, btnSz, 5, WHITE, true, true);
        if (clicked(minusX, by, btnSz, btnSz)) {
            setter.accept(Math.max(min, val - 1));
            FluxVectorInput.playClick();
        }

        textBox(val + suffix, valX, by, valW, btnSz, 4, WHITE, true, true);

        control(plusX, by, btnSz, btnSz, 5f, hit(plusX, by, btnSz, btnSz), false);
        textBox("+", plusX, by, btnSz, btnSz, 5, WHITE, true, true);
        if (clicked(plusX, by, btnSz, btnSz)) {
            setter.accept(Math.min(max, val + 1));
            FluxVectorInput.playClick();
        }
        return y + h + gap;
    }

    private static float drawModalSectionHeader(String title, float x, float y, float w) {
        text(title, x + 4f, y + 4f, 3, COLOR_TEXT_MUTED);
        fillRect(x + 4f, y + 18f, w - 8f, 1f, 0f, withAlpha(WHITE, 0.08f));
        return y + 24f;
    }

    private static float drawModalSlider(String label, float val, float min, float max,
                                         String suffix, float displayScale, Consumer<Float> setter,
                                         float x, float y, float w, float h, float gap) {
        fillRect(x, y, w, h, 6f, COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        int disp = Math.round(val * displayScale);
        String valStr = disp + suffix;
        text(label, x + 12f, y + 6f, 4, COLOR_TEXT_PRIMARY);
        float[] vsz = textSize(valStr, 4);
        text(valStr, x + w - 12f - vsz[0], y + 6f, 4, COLOR_TEXT_SECONDARY);

        float trackX = x + 12f;
        float trackW = w - 24f;
        float trackH = 4f;
        float trackY = y + h - 10f;
        float norm = clamp01((val - min) / Math.max(0.0001f, max - min));
        boolean trackHit = hit(trackX - 6f, y + 14f, trackW + 12f, h - 12f);
        boolean activeDrag = FluxVectorInput.down && trackHit;
        float curFocus = MODAL_SLIDER_FOCUS.getOrDefault(label, 0f);
        float focus = FluxMenuMotion.stepValue(curFocus, (trackHit || activeDrag) ? 1f : 0f, currentFrameDt, 18f);
        MODAL_SLIDER_FOCUS.put(label, focus);

        fillRect(trackX, trackY, trackW, trackH, 2f, withAlpha(WHITE, 0.14f + 0.08f * focus));
        if (norm > 0.005f) {
            fillRect(trackX, trackY, Math.max(4f, trackW * norm), trackH, 2f, withAlpha(WHITE, 0.85f + 0.15f * focus));
        }
        float knobX = trackX + trackW * norm;
        circleFilled(knobX, trackY + trackH / 2f, 4.5f + 1.5f * focus, WHITE);

        if (activeDrag) {
            float newNorm = clamp01((FluxVectorInput.mx - trackX) / Math.max(1f, trackW));
            float raw = min + newNorm * (max - min);
            setter.accept(raw);
        }
        return y + h + gap;
    }

    private static float drawModalKeybind(String label, int bindIndex, KeyBinding kb,
                                          float x, float y, float w, float h, float gap) {
        fillRect(x, y, w, h, 6f, COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        text(label, x + 12f, y + (h - 14f) / 2f, 4, COLOR_TEXT_PRIMARY);

        boolean listening = (listeningKeyIndex == bindIndex);
        String keyLabel = listening ? "Press Key..." : (kb != null ? kb.getBoundKeyLocalizedText().getString() : "H");
        float[] ksz = textSize(keyLabel, 4);
        float pillW = Math.max(64f, ksz[0] + 18f);
        float pillH = 22f;
        float pillX = x + w - pillW - 10f;
        float pillY = y + (h - pillH) / 2f;
        boolean hov = hit(pillX, pillY, pillW, pillH);
        control(pillX, pillY, pillW, pillH, 5f, hov, listening);
        textBox(keyLabel, pillX, pillY, pillW, pillH, 4, listening ? COLOR_TEXT_DARK : WHITE, true, true);
        if (clicked(pillX, pillY, pillW, pillH)) {
            listeningKeyIndex = listening ? -1 : bindIndex;
            FluxVectorInput.playClick();
        }
        return y + h + gap;
    }

    private static float drawModalChoice(String label, String[] options, String selected, Consumer<String> setter,
                                         float x, float y, float w, float h, float gap) {
        fillRect(x, y, w, h, 6f, COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        text(label, x + 12f, y + 6f, 4, COLOR_TEXT_SECONDARY);

        float pillH = 18f;
        float curX = x + 12f;
        float curY = y + 24f;
        float maxRight = x + w - 12f;
        for (String opt : options) {
            float[] sz = textSize(opt, 4);
            float pw = sz[0] + 14f;
            if (curX + pw > maxRight && curX > x + 12f) {
                curX = x + 12f;
                curY += pillH + 5f;
            }
            boolean isSel = opt.equalsIgnoreCase(selected);
            boolean hov = hit(curX, curY, pw, pillH);
            control(curX, curY, pw, pillH, 4f, hov, isSel);
            textBox(opt, curX, curY, pw, pillH, 4, isSel ? COLOR_TEXT_DARK : COLOR_TEXT_PRIMARY, true, true);
            if (clicked(curX, curY, pw, pillH)) {
                setter.accept(opt);
                FluxVectorInput.playClick();
            }
            curX += pw + 6f;
        }
        return y + h + gap;
    }

    private static float drawCrosshairColorRow(String label, int currentArgb, Consumer<Integer> setter,
                                               float x, float y, float w, float h, float gap) {
        fillRect(x, y, w, h, 6f, COLOR_INPUT);
        strokeRect(x, y, w, h, 6f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        text(label, x + 12f, y + (h - 14f) / 2f, 4, COLOR_TEXT_PRIMARY);

        int[] palette = {
                0xFFFFFFFF, 0xFFE4E4E7, 0xFF38BDF8, 0xFF4ADE80,
                0xFFFBBF24, 0xFFF87171, 0xFFA78BFA, 0xFFF472B6
        };
        float swSz = 20f;
        float swGap = 6f;
        float totalSwW = palette.length * swSz + (palette.length - 1) * swGap;
        float curX = x + w - 12f - totalSwW;
        float swY = y + (h - swSz) / 2f;

        for (int c : palette) {
            boolean isSel = (currentArgb & 0x00FFFFFF) == (c & 0x00FFFFFF);
            boolean hov = hit(curX, swY, swSz, swSz);
            float[] cf = new float[]{
                    ((c >> 16) & 0xFF) / 255f,
                    ((c >> 8) & 0xFF) / 255f,
                    (c & 0xFF) / 255f,
                    1.0f
            };
            fillRect(curX, swY, swSz, swSz, 4f, cf);
            strokeRect(curX, swY, swSz, swSz, 4f, isSel ? 2.0f : 1.0f,
                    withAlpha(WHITE, isSel ? 0.95f : (hov ? 0.65f : 0.22f)));
            if (clicked(curX, swY, swSz, swSz)) {
                setter.accept(c);
                FluxVectorInput.playClick();
            }
            curX += swSz + swGap;
        }
        return y + h + gap;
    }

    // ==================== PROFILES TAB ====================
    private static void renderProfilesTab(float dt) {
        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;
        float h = DASHBOARD_H - y - 16f;

        text("Manage saved client configurations and presets", x, y, 4, COLOR_TEXT_MUTED);
        float curY = y + 24f;

        // Top action bar
        float btnH = 28f;
        float saveW = 170f;
        boolean saveHov = hit(x, curY, saveW, btnH);
        control(x, curY, saveW, btnH, 6f, saveHov, true);
        textBox("Save Current Profile", x, curY, saveW, btnH, 4, COLOR_TEXT_DARK, true, true);
        if (clicked(x, curY, saveW, btnH)) {
            saveNewProfile();
            FluxVectorInput.playToggle(true);
        }

        float resetW = 135f;
        float resetX = x + saveW + 10f;
        boolean resetHov = hit(resetX, curY, resetW, btnH);
        control(resetX, curY, resetW, btnH, 6f, resetHov, false);
        textBox("Reset Defaults", resetX, curY, resetW, btnH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(resetX, curY, resetW, btnH)) {
            FluxConfigManager.resetToDefaults();
            syncModStates();
            profileStatusMsg = "Restored default settings";
            profileStatusTimer = 3.0f;
            FluxVectorInput.playClick();
        }

        if (profileStatusTimer > 0f && !profileStatusMsg.isEmpty()) {
            text(profileStatusMsg, resetX + resetW + 14f, curY + 7f, 4, COLOR_TEXT_PRIMARY);
        }

        curY += btnH + 14f;
        float listTop = curY;
        float listH = (y + h) - listTop;
        pushClip(x - 2f, listTop, w + 4f, listH);
        clipMinY = listTop;
        clipMaxY = listTop + listH;

        float scrollY = FluxVectorInput.scrollY;
        float drawY = listTop - scrollY;
        float startY = drawY;

        // Built-in Presets
        text("BUILTIN PRESETS", x, drawY, 3, COLOR_TEXT_MUTED);
        drawY += 18f;
        drawY = drawPresetRow("PvP Competitive", "FPS, CPS, Keystrokes, 1.7 Animations, Toggle Sprint", x, drawY, w, () -> applyPreset("pvp"));
        drawY = drawPresetRow("Minimalist HUD", "Clean FPS, Coords, Motion Blur, Custom Crosshair", x, drawY, w, () -> applyPreset("minimal"));
        drawY = drawPresetRow("Vanilla+ Clean", "Better Grass, Smooth HUD, Clean Toasts, Scoreboard", x, drawY, w, () -> applyPreset("vanilla"));

        drawY += 10f;
        text("SAVED PROFILES", x, drawY, 3, COLOR_TEXT_MUTED);
        drawY += 18f;

        if (cachedProfileFiles == null) {
            File dir = getProfilesDir();
            cachedProfileFiles = dir.listFiles((d, name) -> name.endsWith(".json"));
            if (cachedProfileFiles != null) {
                Arrays.sort(cachedProfileFiles, Comparator.comparing(File::getName));
            }
        }
        File[] files = cachedProfileFiles;
        if (files == null || files.length == 0) {
            fillRect(x, drawY, w, 46f, 8f, COLOR_INPUT);
            strokeRect(x, drawY, w, 46f, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
            textBox("No custom profiles saved yet. Click 'Save Current Profile' above.", x, drawY, w, 46f, 4, COLOR_TEXT_MUTED, true, true);
            drawY += 54f;
        } else {
            for (File f : files) {
                String pName = f.getName().replace(".json", "");
                float rowH = 48f;
                fillRect(x, drawY, w, rowH, 8f, COLOR_INPUT);
                strokeRect(x, drawY, w, rowH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
                text(pName, x + 14f, drawY + 15f, 5, COLOR_TEXT_PRIMARY);

                float delW = 68f;
                float loadW = 74f;
                float delX = x + w - delW - 10f;
                float loadX = delX - loadW - 8f;
                float by = drawY + 11f;
                float bh = 26f;

                boolean loadHov = hit(loadX, by, loadW, bh);
                control(loadX, by, loadW, bh, 5f, loadHov, true);
                textBox("Load", loadX, by, loadW, bh, 4, COLOR_TEXT_DARK, true, true);
                if (clicked(loadX, by, loadW, bh)) {
                    loadProfileFile(f);
                }

                boolean delHov = hit(delX, by, delW, bh);
                control(delX, by, delW, bh, 5f, delHov, false);
                textBox("Delete", delX, by, delW, bh, 4, COLOR_TEXT_PRIMARY, true, true);
                if (clicked(delX, by, delW, bh)) {
                    if (f.delete()) {
                        cachedProfileFiles = null;
                        profileStatusMsg = "Deleted " + pName;
                        profileStatusTimer = 2.5f;
                    }
                    FluxVectorInput.playClick();
                }
                drawY += rowH + 8f;
            }
        }

        clipMinY = -1e6f;
        clipMaxY = 1e6f;
        popClip();
        float totalH = drawY - startY;
        float maxScroll = Math.max(0f, totalH - listH);
        if (FluxVectorInput.scrollTarget > maxScroll) FluxVectorInput.scrollTarget = maxScroll;
    }

    private static float drawPresetRow(String title, String desc, float x, float y, float w, Runnable onApply) {
        float rowH = 50f;
        fillRect(x, y, w, rowH, 8f, COLOR_INPUT);
        strokeRect(x, y, w, rowH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        text(title, x + 14f, y + 9f, 5, COLOR_TEXT_PRIMARY);
        text(desc, x + 14f, y + 27f, 3, COLOR_TEXT_MUTED);
        float btnW = 78f, btnH = 26f;
        float bx = x + w - btnW - 12f, by = y + 12f;
        boolean hov = hit(bx, by, btnW, btnH);
        control(bx, by, btnW, btnH, 5f, hov, false);
        textBox("Apply", bx, by, btnW, btnH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(bx, by, btnW, btnH)) {
            onApply.run();
            FluxVectorInput.playToggle(true);
        }
        return y + rowH + 8f;
    }

    private static File getProfilesDir() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Path base = (mc != null && mc.runDirectory != null) ? mc.runDirectory.toPath() : Path.of(".");
        File dir = base.resolve("config").resolve("fluxmod").resolve("profiles").toFile();
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static void saveNewProfile() {
        try {
            File dir = getProfilesDir();
            int idx = 1;
            File out;
            do {
                out = new File(dir, "Profile_" + idx + ".json");
                idx++;
            } while (out.exists());
            try (FileWriter fw = new FileWriter(out, StandardCharsets.UTF_8)) {
                PROFILE_GSON.toJson(FluxConfigManager.get(), fw);
            }
            cachedProfileFiles = null;
            profileStatusMsg = "Saved " + out.getName().replace(".json", "");
            profileStatusTimer = 3.0f;
        } catch (Exception e) {
            profileStatusMsg = "Save failed";
            profileStatusTimer = 3.0f;
        }
    }

    private static void loadProfileFile(File f) {
        try (FileReader fr = new FileReader(f, StandardCharsets.UTF_8)) {
            FluxConfig loaded = PROFILE_GSON.fromJson(fr, FluxConfig.class);
            if (loaded != null) {
                FluxConfigManager.setConfig(loaded);
                FluxConfigManager.save();
                syncModStates();
                profileStatusMsg = "Loaded " + f.getName().replace(".json", "");
                profileStatusTimer = 3.0f;
                FluxVectorInput.playToggle(true);
            }
        } catch (Exception e) {
            profileStatusMsg = "Failed to load profile";
            profileStatusTimer = 3.0f;
        }
    }

    private static void applyPreset(String preset) {
        FluxConfig cfg = FluxConfigManager.get();
        switch (preset) {
            case "pvp" -> {
                cfg.fps.enabled = true;
                cfg.cps.enabled = true;
                cfg.keystrokes.enabled = true;
                cfg.armor.enabled = true;
                cfg.animations.enabled = true;
                cfg.movement.toggleSprint = true;
                cfg.zoom.enabled = true;
                cfg.crosshair.enabled = true;
                cfg.scoreboardTab.restyleScoreboard = true;
                profileStatusMsg = "Applied PvP Competitive preset";
            }
            case "minimal" -> {
                cfg.fps.enabled = true;
                cfg.cps.enabled = false;
                cfg.keystrokes.enabled = false;
                cfg.armor.enabled = false;
                cfg.coords.enabled = true;
                cfg.motionBlur.enabled = true;
                cfg.crosshair.enabled = true;
                profileStatusMsg = "Applied Minimalist HUD preset";
            }
            case "vanilla" -> {
                cfg.fps.enabled = false;
                cfg.cps.enabled = false;
                cfg.keystrokes.enabled = false;
                cfg.betterGrass.enabled = true;
                cfg.smoothHud.enabled = true;
                cfg.toasts.enabled = true;
                cfg.scoreboardTab.restyleScoreboard = true;
                profileStatusMsg = "Applied Vanilla+ Clean preset";
            }
        }
        FluxConfigManager.save();
        syncModStates();
        profileStatusTimer = 3.0f;
    }

    private static void syncModStates() {
        for (ModItem m : ALL_MODS) {
            m.toggleAnim = m.getter.getAsBoolean() ? 1.0f : 0.0f;
        }
    }

    // ==================== KEYBINDS TAB ====================
    private static void renderKeybindsTab(float dt) {
        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;

        text("Click a keybind button and press any key (ESC to cancel)", x, y, 4, COLOR_TEXT_MUTED);
        float curY = y + 26f;

        String[] names = {
                "Open Moon Menu", "Zoom", "Freelook 360", "Toggle Sprint", "Toggle Sneak", "Inspect Weapon", "Notch Toggle"
        };
        String[] descs = {
                "Opens this dashboard overlay", "Smooth camera zoom while held", "360-degree camera orbit while held", "Toggles persistent sprint", "Toggles persistent sneak", "Triggers Counter-Strike-style item inspection", "Expands Notch & unlocks cursor"
        };
        int[] defaultKeys = {
                GLFW.GLFW_KEY_RIGHT_SHIFT, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_N
        };
        KeyBinding[] binds = getFluxKeyBindings();

        for (int i = 0; i < binds.length; i++) {
            KeyBinding kb = binds[i];
            float rowH = 54f;
            fillRect(x, curY, w, rowH, 8f, COLOR_INPUT);
            strokeRect(x, curY, w, rowH, 8f, 1f, withAlpha(WHITE, listeningKeyIndex == i ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));

            text(names[i], x + 14f, curY + 10f, 5, COLOR_TEXT_PRIMARY);
            text(descs[i], x + 14f, curY + 29f, 3, COLOR_TEXT_MUTED);

            float resetW = 66f;
            float keyW = 136f;
            float bh = 28f;
            float by = curY + (rowH - bh) / 2f;
            float resetX = x + w - resetW - 12f;
            float keyX = resetX - keyW - 8f;

            boolean isListening = (listeningKeyIndex == i);
            String keyLabel = isListening ? "Press a key..." : (kb != null ? kb.getBoundKeyLocalizedText().getString() : "Unbound");
            boolean keyHov = hit(keyX, by, keyW, bh);
            control(keyX, by, keyW, bh, 5f, keyHov, isListening);
            textBox(keyLabel, keyX, by, keyW, bh, 4, isListening ? COLOR_TEXT_DARK : COLOR_TEXT_PRIMARY, true, true);
            if (clicked(keyX, by, keyW, bh)) {
                listeningKeyIndex = isListening ? -1 : i;
                FluxVectorInput.playClick();
            }

            boolean rstHov = hit(resetX, by, resetW, bh);
            control(resetX, by, resetW, bh, 5f, rstHov, false);
            textBox("Reset", resetX, by, resetW, bh, 4, COLOR_TEXT_PRIMARY, true, true);
            if (clicked(resetX, by, resetW, bh) && kb != null) {
                InputUtil.Key defKey = InputUtil.Type.KEYSYM.createFromCode(defaultKeys[i]);
                kb.setBoundKey(defKey);
                KeyBinding.updateKeysByCode();
                if (kb == FluxKeyBinds.menuKey) {
                    FluxKeyBinds.updateMenuKey(defKey);
                    FluxConfigManager.get().menuKeyName = defKey.getTranslationKey();
                    FluxConfigManager.save();
                }
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null && mc.options != null) mc.options.write();
                listeningKeyIndex = -1;
                FluxVectorInput.playClick();
            }

            curY += rowH + 10f;
        }
    }

    // ==================== COSMETICS TAB (3D PREVIEW + CAPES + SKIN CHANGER) ====================
    private static void renderCosmeticsTab(float dt) {
        FluxCapeManager.ensureInitialized();
        FluxConfig cfg = FluxConfigManager.get();

        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float totalW = DASHBOARD_W - SIDEBAR_W - 36f;
        float totalH = DASHBOARD_H - y - 18f;

        // Left Column: 3D Rotatable Player + Cape Preview
        float previewW = 248f;
        float previewH = totalH;
        drawGlassSurface(x, y, previewW, previewH, 10f, 0f, 0f);
        strokeRect(x, y, previewW, previewH, 10f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        text("3D PREVIEW", x + 14f, y + 10f, 4, COLOR_TEXT_MUTED);
        String activeCapeName = FluxCapeManager.CAPE_NAMES[Math.max(0, Math.min(FluxCapeManager.CAPE_NAMES.length - 1, cfg.selectedCape))];
        text("Cape: " + activeCapeName, x + 14f, y + 26f, 4, COLOR_TEXT_PRIMARY);

        // Drag to rotate (yaw + pitch) inside preview box
        float dragBoxY = y + 44f;
        float dragBoxH = previewH - 94f;
        if (hit(x, dragBoxY, previewW, dragBoxH)) {
            if (FluxVectorInput.down) {
                if (!cosmeticDragging) {
                    cosmeticDragging = true;
                    cosmeticLastDragX = FluxVectorInput.mx;
                    cosmeticLastDragY = FluxVectorInput.my;
                } else {
                    float dx = FluxVectorInput.mx - cosmeticLastDragX;
                    float dy = FluxVectorInput.my - cosmeticLastDragY;
                    cosmeticYaw = (cosmeticYaw + dx * 0.9f) % 360f;
                    if (cosmeticYaw < 0f) cosmeticYaw += 360f;
                    cosmeticPitch = Math.max(-35f, Math.min(35f, cosmeticPitch + dy * 0.5f));
                    cosmeticLastDragX = FluxVectorInput.mx;
                    cosmeticLastDragY = FluxVectorInput.my;
                }
            } else {
                cosmeticDragging = false;
            }
        } else if (!FluxVectorInput.down) {
            cosmeticDragging = false;
        }

        if (cosmeticAutoSpin && !cosmeticDragging) {
            cosmeticYaw = (cosmeticYaw + dt * 28f) % 360f;
        }

        draw3DPlayerPreview(x + previewW / 2f, y + 66f, previewW, dragBoxH);

        // Flip Front / Back + Auto Spin buttons at bottom of preview card
        float flipW = 96f, spinW = 84f, btnGap = 8f, flipH = 26f;
        float flipX = x + (previewW - (flipW + spinW + btnGap)) / 2f;
        float spinX = flipX + flipW + btnGap;
        float flipY = y + previewH - 38f;
        boolean flipHov = hit(flipX, flipY, flipW, flipH);
        control(flipX, flipY, flipW, flipH, 5f, flipHov, false);
        textBox("Flip View", flipX, flipY, flipW, flipH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(flipX, flipY, flipW, flipH)) {
            cosmeticYaw = (cosmeticYaw + 180f) % 360f;
            FluxVectorInput.playClick();
        }
        boolean spinHov = hit(spinX, flipY, spinW, flipH);
        control(spinX, flipY, spinW, flipH, 5f, spinHov, cosmeticAutoSpin);
        textBox(cosmeticAutoSpin ? "Spin: On" : "Spin: Off", spinX, flipY, spinW, flipH, 4,
                cosmeticAutoSpin ? COLOR_TEXT_DARK : COLOR_TEXT_PRIMARY, true, true);
        if (clicked(spinX, flipY, spinW, flipH)) {
            cosmeticAutoSpin = !cosmeticAutoSpin;
            FluxVectorInput.playToggle(cosmeticAutoSpin);
        }
        textBox("Drag model to rotate", x, flipY - 16f, previewW, 14f, 3, COLOR_TEXT_MUTED, true, true);

        // Right Column: Capes & Skin Changer
        float rightX = x + previewW + 16f;
        float rightW = totalW - previewW - 16f;
        float curY = y;

        // Section 1: Animated Capes
        text("ANIMATED CAPES", rightX, curY + 3f, 3, COLOR_TEXT_MUTED);
        {
            String balStr = String.format("%,d", MoonCoinsManager.getCoins());
            String timerStr = "+100 in " + MoonCoinsManager.getFormattedTimeUntilNextReward();
            float[] balSz = textSize(balStr, 3);
            float[] timSz = textSize(timerStr, 3);
            float pillH = 22f;
            float coinIconD = 12f;
            float pillW = 10f + coinIconD + 6f + balSz[0] + 10f + 1f + 10f + timSz[0] + 10f;
            float pillX = rightX + rightW - pillW;
            float pillY = curY - 4f;
            boolean coinHov = hit(pillX, pillY, pillW, pillH);

            // Premium gold-accented glass wallet pill
            fillRect(pillX, pillY, pillW, pillH, 11f, new float[]{0.12f, 0.10f, 0.05f, coinHov ? 0.94f : 0.84f});
            strokeRect(pillX, pillY, pillW, pillH, 11f, 1f, new float[]{0.96f, 0.80f, 0.30f, coinHov ? 0.65f : 0.36f});

            // Vector gold Moon Coin emblem
            float icX = pillX + 9f;
            float icY = pillY + (pillH - coinIconD) * 0.5f;
            fillRect(icX, icY, coinIconD, coinIconD, coinIconD * 0.5f, new float[]{0.98f, 0.78f, 0.22f, 1.0f});
            fillRect(icX + 2f, icY + 2f, coinIconD - 4f, coinIconD - 4f, (coinIconD - 4f) * 0.5f, new float[]{0.68f, 0.48f, 0.08f, 1.0f});
            fillRect(icX + 3.5f, icY + 3.5f, 3.5f, 3.5f, 1.75f, new float[]{1.0f, 0.94f, 0.66f, 0.95f});

            float textY = pillY + (pillH - balSz[1]) * 0.5f - 0.5f;
            float balX = icX + coinIconD + 6f;
            text(balStr, balX, textY, 3, new float[]{1.0f, 0.90f, 0.50f, 1.0f});

            // Vertical divider
            float divX = balX + balSz[0] + 9f;
            fillRect(divX, pillY + 5f, 1f, pillH - 10f, 0f, withAlpha(WHITE, 0.14f));

            // Countdown + live progress bar
            float timX = divX + 10f;
            text(timerStr, timX, textY - 1.5f, 3, new float[]{0.84f, 0.86f, 0.90f, 0.94f});
            float secsLeft = MoonCoinsManager.getSecondsUntilNextReward();
            float prog = Math.max(0.02f, Math.min(1.0f, (3600f - secsLeft) / 3600f));
            float barY = pillY + pillH - 4.5f;
            fillRect(timX, barY, timSz[0], 2f, 1f, withAlpha(WHITE, 0.10f));
            fillRect(timX, barY, timSz[0] * prog, 2f, 1f, new float[]{0.98f, 0.80f, 0.24f, 0.95f});
        }
        curY += 22f;

        int capeCount = FluxCapeManager.CAPE_NAMES.length;
        float cardGap = 6f;
        float cardW = (rightW - cardGap * 2f) / 3f;
        float cardH = 46f;
        for (int i = 0; i < capeCount; i++) {
            int colIdx = i % 3;
            int rowIdx = i / 3;
            float cx = rightX + colIdx * (cardW + cardGap);
            float cy = curY + rowIdx * (cardH + cardGap);
            boolean sel = (cfg.selectedCape == i);
            boolean hov = hit(cx, cy, cardW, cardH);

            drawGlassSurface(cx, cy, cardW, cardH, 8f, hov ? 1f : 0f, sel ? 1f : 0f);
            strokeRect(cx, cy, cardW, cardH, 8f, 1f, withAlpha(WHITE, sel ? BORDER_SELECTED_ALPHA : (hov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA)));

            // Live animated mini cape preview thumbnail
            Identifier cId = (i > 0) ? FluxCapeManager.getCapeId(i) : null;
            float thumbW = 18f, thumbH = 30f;
            float tx = cx + 12f, ty = cy + (cardH - thumbH) / 2f;
            if (cId != null) {
                fillRect(tx - 1f, ty - 1f, thumbW + 2f, thumbH + 2f, 4f, COLOR_INPUT);
                int cTex = FluxTextureHelper.getPixelTextureId(cId);
                if (cTex != 0 && dl != null) {
                    float[] cp1 = pt(tx, ty), cp2 = pt(tx + thumbW, ty + thumbH);
                    dl.addImageRounded((long) cTex, cp1[0], cp1[1], cp2[0], cp2[1], 1f / 64f, 1f / 32f, 11f / 64f, 17f / 32f, col(WHITE), 3f * scale);
                }
                strokeRect(tx - 1f, ty - 1f, thumbW + 2f, thumbH + 2f, 4f, 1f, withAlpha(WHITE, sel ? 0.55f : 0.16f));
            } else {
                fillRect(tx, ty, thumbW, thumbH, 3f, COLOR_INPUT);
                strokeRect(tx, ty, thumbW, thumbH, 3f, 1f, withAlpha(WHITE, 0.2f));
                line(tx + 4, ty + 4, tx + thumbW - 4, ty + thumbH - 4, 1.2f, COLOR_TEXT_MUTED);
            }

            text(FluxCapeManager.CAPE_NAMES[i], cx + 36f, cy + 9f, 4, COLOR_TEXT_PRIMARY);
            text(sel ? "Equipped" : (i == FluxCapeManager.CUSTOM_INDEX ? "GIF / PNG" : "Animated"), cx + 36f, cy + 25f, 3, sel ? COLOR_TEXT_PRIMARY : COLOR_TEXT_MUTED);

            if (clicked(cx, cy, cardW, cardH)) {
                FluxCapeManager.selectCape(i);
                FluxVectorInput.playToggle(i != 0);
            }
        }

        curY += ((capeCount + 2) / 3) * (cardH + cardGap) + 4f;

        // Custom Cape GIF Loader Button
        float capeBtnW = 164f, capeBtnH = 26f;
        boolean capeBtnHov = hit(rightX, curY, capeBtnW, capeBtnH);
        control(rightX, curY, capeBtnW, capeBtnH, 5f, capeBtnHov, false);
        textBox("Import Cape GIF...", rightX, curY, capeBtnW, capeBtnH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(rightX, curY, capeBtnW, capeBtnH)) {
            FluxVectorInput.playClick();
            pickFileAsync("Select Animated Cape GIF", new String[]{"*.gif", "*.png"}, "GIF / PNG (*.gif, *.png)", file -> {
                if (FluxCapeManager.loadCustomCapeFile(file)) {
                    FluxCapeManager.selectCape(FluxCapeManager.CUSTOM_INDEX);
                    cosmeticsStatusMsg = "Loaded GIF cape: " + file.getName();
                } else {
                    cosmeticsStatusMsg = "Failed to load GIF";
                }
                cosmeticsStatusTimer = 3.0f;
            });
        }
        curY += capeBtnH + 8f;

        // Section 2: Skin Changer
        text("SKIN CHANGER", rightX, curY, 3, COLOR_TEXT_MUTED);
        curY += 16f;

        float skinBoxH = 74f;
        fillRect(rightX, curY, rightW, skinBoxH, 8f, COLOR_INPUT);
        strokeRect(rightX, curY, rightW, skinBoxH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        String skinName = (cfg.customSkinPath != null && !cfg.customSkinPath.isEmpty())
                ? new File(cfg.customSkinPath).getName()
                : "Account / Default Skin";
        text("Skin: " + skinName + "  (" + (cfg.customSkinSlim ? "Slim" : "Classic") + ")", rightX + 14f, curY + 10f, 3, COLOR_TEXT_PRIMARY);
        float sbY = curY + 32f;
        float sbH = 28f;
        float loadSkinW = 152f;
        boolean lsHov = hit(rightX + 14f, sbY, loadSkinW, sbH);
        control(rightX + 14f, sbY, loadSkinW, sbH, 5f, lsHov, true);
        textBox("Choose Skin PNG...", rightX + 14f, sbY, loadSkinW, sbH, 4, COLOR_TEXT_DARK, true, true);
        if (clicked(rightX + 14f, sbY, loadSkinW, sbH)) {
            FluxVectorInput.playClick();
            pickPngFileAsync(file -> {
                FluxSkinManager.loadSkinFromFile(file);
                cosmeticsStatusMsg = "Applied skin: " + file.getName();
                cosmeticsStatusTimer = 3.0f;
            });
        }

        float slimW = 128f;
        float slimX = rightX + 14f + loadSkinW + 8f;
        boolean slimHov = hit(slimX, sbY, slimW, sbH);
        control(slimX, sbY, slimW, sbH, 5f, slimHov, false);
        textBox(cfg.customSkinSlim ? "Model: Slim" : "Model: Classic", slimX, sbY, slimW, sbH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(slimX, sbY, slimW, sbH)) {
            FluxSkinManager.setSlim(!cfg.customSkinSlim);
            FluxVectorInput.playToggle(cfg.customSkinSlim);
        }

        float rstSkinW = 96f;
        float rstSkinX = slimX + slimW + 8f;
        boolean rsHov = hit(rstSkinX, sbY, rstSkinW, sbH);
        control(rstSkinX, sbY, rstSkinW, sbH, 5f, rsHov, false);
        textBox("Reset Skin", rstSkinX, sbY, rstSkinW, sbH, 4, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(rstSkinX, sbY, rstSkinW, sbH)) {
            FluxSkinManager.resetSkin();
            cosmeticsStatusMsg = "Reset to default skin";
            cosmeticsStatusTimer = 2.5f;
            FluxVectorInput.playClick();
        }

        curY += skinBoxH + 10f;
        text("ACCESSORIES (MOON COINS)", rightX, curY, 3, COLOR_TEXT_MUTED);
        curY += 14f;

        String eqAcc = MoonCoinsManager.getEquippedId();
        int accCount = MoonCoinsManager.ACCESSORIES.size();
        float accH = 42f;
        for (int i = 0; i < accCount; i++) {
            MoonCoinsManager.AccessoryDef acc = MoonCoinsManager.ACCESSORIES.get(i);
            int colIdx = i % 3;
            int rowIdx = i / 3;
            float ax = rightX + colIdx * (cardW + cardGap);
            float ay = curY + rowIdx * (accH + cardGap);
            boolean owned = MoonCoinsManager.isUnlocked(acc.id);
            boolean eq = acc.id.equals(eqAcc);
            boolean hov = hit(ax, ay, cardW, accH);
            drawGlassSurface(ax, ay, cardW, accH, 7f, hov ? 1f : 0f, eq ? 1f : 0f);
            strokeRect(ax, ay, cardW, accH, 7f, 1f, withAlpha(WHITE, eq ? BORDER_SELECTED_ALPHA : (hov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA)));
            fillRect(ax + 6f, ay + 6f, 30f, 30f, 6f, COLOR_INPUT);
            drawAccessoryCardPreview3D(acc.id, ax + 21f, ay + 21f, (System.currentTimeMillis() % 60000L) / 1000f);
            text(acc.name, ax + 42f, ay + 7f, 4, COLOR_TEXT_PRIMARY);
            String sub = eq ? "Equipped" : (owned ? "Owned" : (acc.price + " Coins"));
            float[] subCol = eq ? new float[]{0.45f, 0.95f, 0.62f, 1f} : (owned ? COLOR_TEXT_SECONDARY : new float[]{0.98f, 0.84f, 0.36f, 1f});
            text(sub, ax + 42f, ay + 23f, 3, subCol);
            if (clicked(ax, ay, cardW, accH)) {
                MoonCoinsManager.ActionResult res = MoonCoinsManager.purchaseOrEquip(acc.id);
                if (res == MoonCoinsManager.ActionResult.PURCHASED) {
                    cosmeticsStatusMsg = "Unlocked & equipped " + acc.name + "!";
                    FluxVectorInput.playToggle(true);
                } else if (res == MoonCoinsManager.ActionResult.EQUIPPED) {
                    cosmeticsStatusMsg = "Equipped " + acc.name;
                    FluxVectorInput.playToggle(true);
                } else if (res == MoonCoinsManager.ActionResult.UNEQUIPPED) {
                    cosmeticsStatusMsg = "Unequipped " + acc.name;
                    FluxVectorInput.playToggle(false);
                } else if (res == MoonCoinsManager.ActionResult.INSUFFICIENT_COINS) {
                    int need = acc.price - MoonCoinsManager.getCoins();
                    cosmeticsStatusMsg = "Need " + need + " more Moon Coins (play in-game!)";
                    FluxVectorInput.playClick();
                }
                cosmeticsStatusTimer = 3.0f;
            }
        }
        curY += ((accCount + 2) / 3) * (accH + cardGap);

        if (cosmeticsStatusTimer > 0f && !cosmeticsStatusMsg.isEmpty()) {
            text(cosmeticsStatusMsg, rightX, curY + 4f, 3, COLOR_TEXT_PRIMARY);
        }
    }

    private static final class Quad3D {
        final int texId;
        final float[] x = new float[4], y = new float[4];
        final float[] u = new float[4], v = new float[4];
        final float depth;
        final float shade;
        final float r, g, b;

        Quad3D(int texId, float[] x, float[] y, float[] u, float[] v, float depth, float shade) {
            this(texId, x, y, u, v, depth, shade, 1f, 1f, 1f);
        }

        Quad3D(int texId, float[] x, float[] y, float[] u, float[] v, float depth, float shade, float r, float g, float b) {
            this.texId = texId;
            this.r = r; this.g = g; this.b = b;
            System.arraycopy(x, 0, this.x, 0, 4);
            System.arraycopy(y, 0, this.y, 0, 4);
            System.arraycopy(u, 0, this.u, 0, 4);
            System.arraycopy(v, 0, this.v, 0, 4);
            this.depth = depth;
            this.shade = shade;
        }
    }

    private static void draw3DPlayerPreview(float cx, float topY, float boxW, float boxH) {
        draw3DPlayerPreviewAt(cx, topY, boxW, boxH, cosmeticYaw, cosmeticPitch, 6.2f, true);
    }

    public static void draw3DPlayerPreviewAt(float cx, float topY, float boxW, float boxH,
                                             float yawDeg, float pitchDeg, float unit) {
        draw3DPlayerPreviewAt(cx, topY, boxW, boxH, yawDeg, pitchDeg, unit, false);
    }

    public static void draw3DPlayerPreviewAt(float cx, float topY, float boxW, float boxH,
                                             float yawDeg, float pitchDeg, float unit, boolean showShadow) {
        if (dl == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        Identifier skinId = FluxSkinManager.getCustomSkinId();
        boolean slim = FluxConfigManager.get().customSkinSlim;
        if (skinId == null && mc != null && mc.player != null) {
            SkinTextures tex = mc.player.getSkin();
            if (tex != null && tex.body() != null) {
                skinId = tex.body().id();
            }
            slim = tex != null && tex.model() == net.minecraft.entity.player.PlayerSkinType.SLIM;
        }
        // On main menu (offline / no player entity), use built-in Steve/Alex directly to avoid magenta missing-texture placeholders
        if (skinId == null) {
            skinId = slim
                    ? Identifier.ofVanilla("textures/entity/player/slim/alex.png")
                    : Identifier.ofVanilla("textures/entity/player/wide/steve.png");
        }
        int skinTex = FluxTextureHelper.getPixelTextureId(skinId);
        if (skinTex == 0) {
            Identifier vanillaFallback = slim
                    ? Identifier.ofVanilla("textures/entity/player/slim/alex.png")
                    : Identifier.ofVanilla("textures/entity/player/wide/steve.png");
            skinTex = FluxTextureHelper.getPixelTextureId(vanillaFallback);
        }
        if (skinTex == 0) {
            skinTex = FluxTextureHelper.getPixelTextureId(DefaultSkinHelper.getTexture());
        }
        if (skinTex == 0) return;

        Identifier capeId = FluxCapeManager.getActiveCapeId();
        int capeTex = capeId != null ? FluxTextureHelper.getPixelTextureId(capeId) : 0;

        float yawRad = (float) Math.toRadians(yawDeg);
        float pitchRad = (float) Math.toRadians(pitchDeg);
        float centerY = topY + boxH * 0.50f;
        float focal = 115f;

        // Subtle floor shadow
        if (showShadow) {
            fillRect(cx - 40f, centerY + 16.5f * unit, 80f, 12f, 6f, new float[]{0f, 0f, 0f, 0.38f});
        }

        List<Quad3D> quads = new ArrayList<>(64);
        float armW = slim ? 3f : 4f;
        float armSway = (float) Math.sin(time * 1.8f) * 0.45f;

        // 1. Head (-4..4, -16..-8, -4..4) + Hat layer
        addSkinBox(quads, skinTex, -4f, -16f, -4f, 4f, -8f, 4f, 0, 0, 8, 8, 8, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, -4.45f, -16.45f, -4.45f, 4.45f, -7.55f, 4.45f, 32, 0, 8, 8, 8, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);

        // 2. Torso (-4..4, -8..4, -2..2) + Jacket layer
        addSkinBox(quads, skinTex, -4f, -8f, -2f, 4f, 4f, 2f, 16, 16, 8, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, -4.25f, -8.25f, -2.28f, 4.25f, 4.25f, 2.28f, 16, 32, 8, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);

        // 3. Right Arm & Left Arm + Sleeves
        addSkinBox(quads, skinTex, -4f - armW, -8f + armSway, -2f, -4f, 4f + armSway, 2f, 40, 16, (int) armW, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, -4.28f - armW, -8.28f + armSway, -2.28f, -3.96f, 4.28f + armSway, 2.28f, 40, 32, (int) armW, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);
        addSkinBox(quads, skinTex, 4f, -8f - armSway, -2f, 4f + armW, 4f - armSway, 2f, 32, 48, (int) armW, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, 3.96f, -8.28f - armSway, -2.28f, 4.28f + armW, 4.28f - armSway, 2.28f, 48, 48, (int) armW, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);

        // 4. Right Leg & Left Leg + Pants
        addSkinBox(quads, skinTex, -4f, 4f, -2f, 0f, 16f, 2f, 0, 16, 4, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, -4.28f, 3.72f, -2.28f, 0.0f, 16.28f, 2.28f, 0, 32, 4, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);
        addSkinBox(quads, skinTex, 0f, 4f, -2f, 4f, 16f, 2f, 16, 48, 4, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal);
        addSkinBox(quads, skinTex, 0.0f, 3.72f, -2.28f, 4.28f, 16.28f, 2.28f, 0, 48, 4, 12, 4, yawRad, pitchRad, cx, centerY, unit, focal, -0.08f);

        // 5. Smooth 16-segment Flowing Volumetric Cape (strictly behind body, never clips into player)
        if (capeTex != 0) {
            int segs = 16;
            float segH = 15.5f / segs;
            float baseZ = -2.75f; // Strictly behind jacket (-2.30f)
            float prevY = -7.2f;
            float prevZ = baseZ;
            for (int s = 0; s < segs; s++) {
                float frac = (float) (s + 1) / segs;
                float nextY = -7.2f + (s + 1) * segH;
                float billow = (0.45f + 0.5f * (float) Math.sin(time * 2.6f - frac * 3.8f)
                        + 0.16f * (float) Math.cos(time * 4.0f - frac * 5.4f)) * (1.25f * frac);
                float nextZ = baseZ - 0.55f - (frac * 3.9f) - billow;
                float v0 = (1f + s * segH) / 32f;
                float v1 = (1f + (s + 1) * segH) / 32f;

                // Outer face (visible from back, strictly behind inner face)
                emitQuad3D(quads, capeTex,
                        new float[]{5f, -5f, -5f, 5f},
                        new float[]{prevY, prevY, nextY, nextY},
                        new float[]{prevZ - 0.34f, prevZ - 0.34f, nextZ - 0.34f, nextZ - 0.34f},
                        new float[]{1f / 64f, 11f / 64f, 11f / 64f, 1f / 64f},
                        new float[]{v0, v0, v1, v1},
                        yawRad, pitchRad, cx, centerY, unit, focal, 1.0f);

                // Inner face (facing player's back, never enters torso/jacket)
                emitQuad3D(quads, capeTex,
                        new float[]{-5f, 5f, 5f, -5f},
                        new float[]{prevY, prevY, nextY, nextY},
                        new float[]{prevZ, prevZ, nextZ, nextZ},
                        new float[]{12f / 64f, 22f / 64f, 22f / 64f, 12f / 64f},
                        new float[]{v0, v0, v1, v1},
                        yawRad, pitchRad, cx, centerY, unit, focal, 0.78f);

                prevY = nextY;
                prevZ = nextZ;
            }
        }

        // 6. Equipped 3D Accessory Preview (multi-segment, beveled, animated)
        String eqAcc = MoonCoinsManager.getEquippedId();
        appendAccessory3D(quads, eqAcc, time, yawRad, pitchRad, cx, centerY, unit, focal, true);

        // Painter's algorithm sort (furthest Z first -> closest Z last)
        quads.sort((a, b) -> Float.compare(b.depth, a.depth));

        for (Quad3D q : quads) {
            float[] p0 = pt(q.x[0], q.y[0]);
            float[] p1 = pt(q.x[1], q.y[1]);
            float[] p2 = pt(q.x[2], q.y[2]);
            float[] p3 = pt(q.x[3], q.y[3]);
            int c = col(new float[]{q.r * q.shade, q.g * q.shade, q.b * q.shade, 1.0f});
            if (q.texId == 0) {
                dl.addQuadFilled(p0[0], p0[1], p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], c);
            } else {
                dl.addImageQuad((long) q.texId,
                    p0[0], p0[1], p1[0], p1[1], p2[0], p2[1], p3[0], p3[1],
                    q.u[0], q.v[0], q.u[1], q.v[1], q.u[2], q.v[2], q.u[3], q.v[3], c);
            }
        }
    }

    private static void drawAccessoryCardPreview3D(String id, float cx, float cy, float time) {
        if (dl == null || id == null || id.isEmpty()) return;
        List<Quad3D> quads = new ArrayList<>(32);
        float yawRad = time * 0.95f;
        float pitchRad = (float) Math.toRadians(16f);
        float unit = "wings".equals(id) ? 0.90f : 1.65f;
        float focal = 95f;
        appendAccessory3D(quads, id, time, yawRad, pitchRad, cx, cy, unit, focal, false);
        quads.sort((a, b) -> Float.compare(b.depth, a.depth));
        for (Quad3D q : quads) {
            float[] p0 = pt(q.x[0], q.y[0]);
            float[] p1 = pt(q.x[1], q.y[1]);
            float[] p2 = pt(q.x[2], q.y[2]);
            float[] p3 = pt(q.x[3], q.y[3]);
            int c = col(new float[]{q.r * q.shade, q.g * q.shade, q.b * q.shade, 1.0f});
            dl.addQuadFilled(p0[0], p0[1], p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], c);
        }
    }

    private static void appendAccessory3D(List<Quad3D> quads, String eqAcc, float time,
                                          float yawRad, float pitchRad, float cx, float centerY,
                                          float unit, float focal, boolean onPlayer) {
        if (eqAcc == null || eqAcc.isEmpty()) return;
        MoonObjMesh mesh = MoonObjMesh.loadResource(eqAcc);
        if (mesh == null) return;

        float headOffY = onPlayer ? 0f : 14.5f;
        float bodyOffY = onPlayer ? 0f : 2.5f;
        float bodyOffZ = onPlayer ? 0f : 3.5f;
        boolean isWings = "wings".equals(eqAcc);
        boolean isHalo = "halo".equals(eqAcc);
        float bob = isHalo ? (float) Math.sin(time * 2.4f) * 0.42f : 0f;
        float spinAngle = isHalo ? time * 0.7f : 0f;
        float cosS = (float) Math.cos(spinAngle), sinS = (float) Math.sin(spinAngle);
        float cosY = (float) Math.cos(yawRad), sinY = (float) Math.sin(yawRad);
        float cosP = (float) Math.cos(pitchRad), sinP = (float) Math.sin(pitchRad);

        for (int t = 0; t < mesh.triCount; t++) {
            float[] sx = new float[4], sy = new float[4];
            float zSum = 0f;
            for (int k = 0; k < 3; k++) {
                int vi = t * 3 + k;
                float vx = mesh.vx[vi];
                float vy = mesh.vy[vi] + (isWings ? bodyOffY : headOffY) + bob;
                float vz = mesh.vz[vi] + (isWings ? bodyOffZ : 0f);
                if (isHalo) {
                    float rx = vx * cosS + vz * sinS;
                    float rz = -vx * sinS + vz * cosS;
                    vx = rx; vz = rz;
                } else if (isWings) {
                    float span = Math.max(0f, (Math.abs(vx) - 1.5f) / 11.5f);
                    float flap = (float) Math.sin(time * 2.8f - span * 0.9f) * (0.45f + 1.35f * span);
                    vy += flap * 0.55f;
                    vz -= flap * 0.65f;
                }
                float x1 = vx * cosY + vz * sinY;
                float z1 = -vx * sinY + vz * cosY;
                float y2 = vy * cosP - z1 * sinP;
                float z2 = vy * sinP + z1 * cosP;
                float persp = focal / (focal - z2);
                sx[k] = cx + x1 * unit * persp;
                sy[k] = centerY + y2 * unit * persp;
                zSum += -z2;
            }
            sx[3] = sx[2]; sy[3] = sy[2];
            float cross = (sx[1] - sx[0]) * (sy[2] - sy[0]) - (sy[1] - sy[0]) * (sx[2] - sx[0]);
            if (cross <= 0.02f) continue;

            float shade = Math.max(0.55f, Math.min(1.05f, 0.78f + 0.24f * (mesh.ny[t] * -0.6f + mesh.nz[t] * 0.6f)));
            float[] zU = {0f, 0f, 0f, 0f};
            quads.add(new Quad3D(0, sx, sy, zU, zU, zSum / 3.0f - 0.06f, shade, mesh.r[t], mesh.g[t], mesh.b[t]));
        }
    }
    private static void addColoredBox(List<Quad3D> quads,
                                      float x0, float y0, float z0, float x1, float y1, float z1,
                                      float r, float g, float b,
                                      float yaw, float pitch, float cx, float cy, float unit, float focal) {
        float[] zU = {0f, 0f, 0f, 0f};
        emitColoredQuad3D(quads, new float[]{x0, x1, x1, x0}, new float[]{y0, y0, y1, y1}, new float[]{z1, z1, z1, z1}, zU, zU, yaw, pitch, cx, cy, unit, focal, 1.0f, r, g, b);
        emitColoredQuad3D(quads, new float[]{x1, x0, x0, x1}, new float[]{y0, y0, y1, y1}, new float[]{z0, z0, z0, z0}, zU, zU, yaw, pitch, cx, cy, unit, focal, 0.92f, r, g, b);
        emitColoredQuad3D(quads, new float[]{x1, x1, x1, x1}, new float[]{y0, y0, y1, y1}, new float[]{z1, z0, z0, z1}, zU, zU, yaw, pitch, cx, cy, unit, focal, 0.85f, r, g, b);
        emitColoredQuad3D(quads, new float[]{x0, x0, x0, x0}, new float[]{y0, y0, y1, y1}, new float[]{z0, z1, z1, z0}, zU, zU, yaw, pitch, cx, cy, unit, focal, 0.85f, r, g, b);
        emitColoredQuad3D(quads, new float[]{x0, x1, x1, x0}, new float[]{y0, y0, y0, y0}, new float[]{z0, z0, z1, z1}, zU, zU, yaw, pitch, cx, cy, unit, focal, 1.0f, r, g, b);
        emitColoredQuad3D(quads, new float[]{x0, x1, x1, x0}, new float[]{y1, y1, y1, y1}, new float[]{z1, z1, z0, z0}, zU, zU, yaw, pitch, cx, cy, unit, focal, 0.72f, r, g, b);
    }

    private static void emitColoredQuad3D(List<Quad3D> quads, float[] vx, float[] vy, float[] vz,
                                          float[] u, float[] v, float yaw, float pitch, float cx, float cy,
                                          float unit, float focal, float shade, float r, float g, float b) {
        float cosY = (float) Math.cos(yaw), sinY = (float) Math.sin(yaw);
        float cosP = (float) Math.cos(pitch), sinP = (float) Math.sin(pitch);
        float[] sx = new float[4], sy = new float[4];
        float zSum = 0f;
        for (int i = 0; i < 4; i++) {
            float x1 = vx[i] * cosY + vz[i] * sinY;
            float z1 = -vx[i] * sinY + vz[i] * cosY;
            float y2 = vy[i] * cosP - z1 * sinP;
            float z2 = vy[i] * sinP + z1 * cosP;
            float persp = focal / (focal - z2);
            sx[i] = cx + x1 * unit * persp;
            sy[i] = cy + y2 * unit * persp;
            zSum += -z2;
        }
        float cross = (sx[1] - sx[0]) * (sy[2] - sy[0]) - (sy[1] - sy[0]) * (sx[2] - sx[0]);
        if (cross <= 0.05f) return;
        quads.add(new Quad3D(0, sx, sy, u, v, zSum * 0.25f - 0.06f, shade, r, g, b));
    }

    private static void addSkinBox(List<Quad3D> quads, int texId,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   int texU, int texV, int w, int h, int d,
                                   float yaw, float pitch, float cx, float cy, float unit, float focal) {
        addSkinBox(quads, texId, x0, y0, z0, x1, y1, z1, texU, texV, w, h, d, yaw, pitch, cx, cy, unit, focal, 0f);
    }

    private static void addSkinBox(List<Quad3D> quads, int texId,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   int texU, int texV, int w, int h, int d,
                                   float yaw, float pitch, float cx, float cy, float unit, float focal, float depthBias) {
        float S = 64f;
        // Front (+Z)
        emitQuad3D(quads, texId,
                new float[]{x0, x1, x1, x0}, new float[]{y0, y0, y1, y1}, new float[]{z1, z1, z1, z1},
                new float[]{(texU + d) / S, (texU + d + w) / S, (texU + d + w) / S, (texU + d) / S},
                new float[]{(texV + d) / S, (texV + d) / S, (texV + d + h) / S, (texV + d + h) / S},
                yaw, pitch, cx, cy, unit, focal, 1.0f, depthBias);
        // Back (-Z)
        emitQuad3D(quads, texId,
                new float[]{x1, x0, x0, x1}, new float[]{y0, y0, y1, y1}, new float[]{z0, z0, z0, z0},
                new float[]{(texU + d + w + d) / S, (texU + d + w + d + w) / S, (texU + d + w + d + w) / S, (texU + d + w + d) / S},
                new float[]{(texV + d) / S, (texV + d) / S, (texV + d + h) / S, (texV + d + h) / S},
                yaw, pitch, cx, cy, unit, focal, 0.94f, depthBias);
        // Right (+X)
        emitQuad3D(quads, texId,
                new float[]{x1, x1, x1, x1}, new float[]{y0, y0, y1, y1}, new float[]{z1, z0, z0, z1},
                new float[]{(texU + d + w) / S, (texU + d + w + d) / S, (texU + d + w + d) / S, (texU + d + w) / S},
                new float[]{(texV + d) / S, (texV + d) / S, (texV + d + h) / S, (texV + d + h) / S},
                yaw, pitch, cx, cy, unit, focal, 0.85f, depthBias);
        // Left (-X)
        emitQuad3D(quads, texId,
                new float[]{x0, x0, x0, x0}, new float[]{y0, y0, y1, y1}, new float[]{z0, z1, z1, z0},
                new float[]{texU / S, (texU + d) / S, (texU + d) / S, texU / S},
                new float[]{(texV + d) / S, (texV + d) / S, (texV + d + h) / S, (texV + d + h) / S},
                yaw, pitch, cx, cy, unit, focal, 0.85f, depthBias);
        // Top (-Y)
        emitQuad3D(quads, texId,
                new float[]{x0, x1, x1, x0}, new float[]{y0, y0, y0, y0}, new float[]{z0, z0, z1, z1},
                new float[]{(texU + d) / S, (texU + d + w) / S, (texU + d + w) / S, (texU + d) / S},
                new float[]{texV / S, texV / S, (texV + d) / S, (texV + d) / S},
                yaw, pitch, cx, cy, unit, focal, 1.0f, depthBias);
        // Bottom (+Y)
        emitQuad3D(quads, texId,
                new float[]{x0, x1, x1, x0}, new float[]{y1, y1, y1, y1}, new float[]{z1, z1, z0, z0},
                new float[]{(texU + d + w) / S, (texU + d + w + w) / S, (texU + d + w + w) / S, (texU + d + w) / S},
                new float[]{texV / S, texV / S, (texV + d) / S, (texV + d) / S},
                yaw, pitch, cx, cy, unit, focal, 0.72f, depthBias);
    }

    private static void emitQuad3D(List<Quad3D> quads, int texId,
                                   float[] vx, float[] vy, float[] vz,
                                   float[] u, float[] v,
                                   float yaw, float pitch, float cx, float cy, float unit, float focal, float shade) {
        emitQuad3D(quads, texId, vx, vy, vz, u, v, yaw, pitch, cx, cy, unit, focal, shade, 0f);
    }

    private static void emitQuad3D(List<Quad3D> quads, int texId,
                                   float[] vx, float[] vy, float[] vz,
                                   float[] u, float[] v,
                                   float yaw, float pitch, float cx, float cy, float unit, float focal, float shade, float depthBias) {
        float cosY = (float) Math.cos(yaw), sinY = (float) Math.sin(yaw);
        float cosP = (float) Math.cos(pitch), sinP = (float) Math.sin(pitch);

        float[] sx = new float[4], sy = new float[4];
        float zSum = 0f;
        for (int i = 0; i < 4; i++) {
            float x1 = vx[i] * cosY + vz[i] * sinY;
            float z1 = -vx[i] * sinY + vz[i] * cosY;
            float y2 = vy[i] * cosP - z1 * sinP;
            float z2 = vy[i] * sinP + z1 * cosP;

            float persp = focal / (focal - z2);
            sx[i] = cx + x1 * unit * persp;
            sy[i] = cy + y2 * unit * persp;
            zSum += -z2;
        }
        // Screen-space back-face culling (counter-clockwise in screen space is back-facing)
        float cross = (sx[1] - sx[0]) * (sy[2] - sy[0]) - (sy[1] - sy[0]) * (sx[2] - sx[0]);
        if (cross <= 0.05f) return;

        quads.add(new Quad3D(texId, sx, sy, u, v, zSum * 0.25f + depthBias, shade));
    }

    private static void pickPngFileAsync(Consumer<File> onFile) {
        pickFileAsync("Select PNG Image", new String[]{"*.png"}, "PNG Images (*.png)", onFile);
    }

    private static void pickFileAsync(String title, String[] patterns, String filterDesc, Consumer<File> onFile) {
        Thread t = new Thread(() -> {
            org.lwjgl.PointerBuffer filters = null;
            long[] strPtrs = new long[patterns.length];
            try {
                filters = org.lwjgl.BufferUtils.createPointerBuffer(patterns.length);
                for (int i = 0; i < patterns.length; i++) {
                    java.nio.ByteBuffer buf = org.lwjgl.system.MemoryUtil.memUTF8(patterns[i]);
                    strPtrs[i] = org.lwjgl.system.MemoryUtil.memAddress(buf);
                    filters.put(buf);
                }
                filters.flip();
                String path = TinyFileDialogs.tinyfd_openFileDialog(title, "", filters, filterDesc, false);
                if (path != null && !path.isEmpty()) {
                    File f = new File(path);
                    if (f.exists() && f.isFile()) {
                        MinecraftClient mc = MinecraftClient.getInstance();
                        if (mc != null) {
                            mc.execute(() -> onFile.accept(f));
                        } else {
                            onFile.accept(f);
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                for (long ptr : strPtrs) {
                    if (ptr != 0L) org.lwjgl.system.MemoryUtil.nmemFree(ptr);
                }
            }
        }, "Flux-FilePicker");
        t.setDaemon(true);
        t.start();
    }

    private static void pickFolderAsync(String title, Consumer<File> onDir) {
        Thread t = new Thread(() -> {
            try {
                String path = TinyFileDialogs.tinyfd_selectFolderDialog(title, "");
                if (path != null && !path.isEmpty()) {
                    File d = new File(path);
                    if (d.exists() && d.isDirectory()) {
                        MinecraftClient mc = MinecraftClient.getInstance();
                        if (mc != null) {
                            mc.execute(() -> onDir.accept(d));
                        } else {
                            onDir.accept(d);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }, "Flux-FolderPicker");
        t.setDaemon(true);
        t.start();
    }

    // ==================== PREFERENCES TAB ====================
    private static void renderPreferencesTab(float dt) {
        FluxConfig cfg = FluxConfigManager.get();
        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;

        text("Global client behavior and HUD editor preferences", x, y, 4, COLOR_TEXT_MUTED);
        float curY = y + 26f;
        float rowH = 40f;
        float gap = 8f;

        curY = drawModalToggle("Master Client Switch", cfg.masterEnabled, v -> { cfg.masterEnabled = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("HUD Editor Snap to Grid", cfg.hudEditor.snapToGrid, v -> { cfg.hudEditor.snapToGrid = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalIntRange("HUD Snap Threshold (px)", cfg.hudEditor.snapThreshold, 2, 20, v -> { cfg.hudEditor.snapThreshold = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("Clean Screenshots (Keep HUD)", cfg.screenshot.enabled, v -> { cfg.screenshot.enabled = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("Acknowledge Competitive Server Notice", cfg.antiCheatWarningAcknowledged, v -> { cfg.antiCheatWarningAcknowledged = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        if (cfg.fpsBoost == null) cfg.fpsBoost = new com.fluxlauncher.mod.config.FluxConfig.FpsBoostConfig();
        curY = drawModalToggle("Block Entity Distance Culling", cfg.fpsBoost.blockEntityCulling, v -> { cfg.fpsBoost.blockEntityCulling = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("Smart Leaves Culling", cfg.fpsBoost.smartLeaves, v -> { cfg.fpsBoost.smartLeaves = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("Animated Texture Throttling", cfg.fpsBoost.animatedSpriteThrottle, v -> { cfg.fpsBoost.animatedSpriteThrottle = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
        curY = drawModalToggle("Entity Shadow Distance Culling", cfg.fpsBoost.shadowCulling, v -> { cfg.fpsBoost.shadowCulling = v; FluxConfigManager.save(); }, x, curY, w, rowH, gap);
    }

    // ==================== CHANGELOG TAB ====================
    private static void renderChangelogTab(float dt) {
        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;
        float h = DASHBOARD_H - y - 18f;

        text("Recent updates and release notes for Moon Client", x, y, 4, COLOR_TEXT_MUTED);
        float listTop = y + 24f;
        float listH = (y + h) - listTop;
        pushClip(x - 2f, listTop, w + 4f, listH);
        clipMinY = listTop;
        clipMaxY = listTop + listH;

        float curY = listTop - FluxVectorInput.scrollY;
        float startY = curY;

        curY = drawChangelogCard("v3.2.0", "LATEST", "Moon Client 1.0 — Animations, Lyrics & Full Rebrand", new String[]{
                "• Unified Dynamic-Island Music Notch with 1-to-1 synced lyrics (Local & Audius)",
                "• Counter-Strike-inspired Item Animations, Weapon Inspection & 6 swing styles",
                "• Rebuilt Toggle Sprint/Sneak, Mod Menu native icon support & smoother options"
        }, x, curY, w);
        curY = drawChangelogCard("v3.2.0", "PREVIOUS", "Moon Client Rebrand, Hit Effects & Font Polish", new String[]{
                "• Rebranded in-game client to Moon Client v3.2.0",
                "• Added Hit Effects module (Rengoku, Sukuna, Thunder, Frost, Void, Bloom)",
                "• Sharper vector font rendering and brighter text contrast"
        }, x, curY, w);
        curY = drawChangelogCard("v2.1.2", "PREVIOUS", "Auto Mod OTA, Keybinds Fix & Music Stability", new String[]{
                "• Automatic launch-time OTA mod updates via Cloudflare KV",
                "• Fixed Key Binds screen buttons and added 2-minute presence heartbeat",
                "• Fixed OpenGL thumbnail crash when opening Music tab"
        }, x, curY, w);
        curY = drawChangelogCard("v2.1.1", "PREVIOUS", "Music Player, Smooth SFX & Armor HUD Fix", new String[]{
                "- Built-in Audius & Local Music Player with draggable/resizable Music Notch",
                "- Smooth new UI click and toggle sounds (removed harsh default clicks)",
                "- Fixed Armor HUD offhand shield and block/item icon rendering",
                "- Updated client version badges and synced OTA mod delivery"
        }, x, curY, w);

        curY = drawChangelogCard("v2.1.0", "PREVIOUS", "End Panorama, Verlet Capes & Nametag Sync", new String[]{
                "• Hardware-accelerated Dear ImGui vector dashboard with frosted backdrop blur",
                "• Interactive 3D Cosmetics preview with custom capes & live Skin Changer",
                "• All sidebar tabs implemented: Profiles, Keybinds, Preferences, Changelog, Credits",
                "• Fixed HUD visibility during screenshots and smoothed loading screen transitions",
                "• Improved 1.7 Animations, Motion Blur, and Scoreboard & Tab restyling"
        }, x, curY, w);

        curY = drawChangelogCard("v1.5.0", "", "Performance & HUD Suite", new String[]{
                "• Added FPS, CPS, Keystrokes, Coordinates, Armor, and Potion Effects widgets",
                "• Added snap-to-grid HUD Editor with per-module scale controls",
                "• Added Freelook 360 and smooth variable Zoom"
        }, x, curY, w);

        curY = drawChangelogCard("v1.0.0", "", "Initial Fabric 1.21.11 Release", new String[]{
                "• Core Moon Client runtime, config persistence, and monochrome theme engine"
        }, x, curY, w);

        popClip();
        float maxScroll = Math.max(0f, (curY - startY) - listH);
        if (FluxVectorInput.scrollTarget > maxScroll) FluxVectorInput.scrollTarget = maxScroll;
    }

    private static float drawChangelogCard(String ver, String badge, String title, String[] notes, float x, float y, float w) {
        float cardH = 52f + notes.length * 18f;
        fillRect(x, y, w, cardH, 8f, COLOR_INPUT);
        strokeRect(x, y, w, cardH, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        text(ver + " — " + title, x + 14f, y + 12f, 5, COLOR_TEXT_PRIMARY);
        if (!badge.isEmpty()) {
            float[] sz = textSize(badge, 3);
            float bw = sz[0] + 14f;
            float bx = x + w - bw - 14f;
            fillRect(bx, y + 11f, bw, 18f, 4f, COLOR_ACCENT);
            textBox(badge, bx, y + 11f, bw, 18f, 3, COLOR_TEXT_DARK, true, true);
        }
        float ny = y + 36f;
        for (String n : notes) {
            text(n, x + 16f, ny, 4, COLOR_TEXT_SECONDARY);
            ny += 18f;
        }
        return y + cardH + 12f;
    }

    // ==================== CREDITS TAB ====================
    private static void renderCreditsTab(float dt) {
        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;
        float h = DASHBOARD_H - y - 18f;

        fillRect(x, y, w, h, 10f, COLOR_INPUT);
        strokeRect(x, y, w, h, 10f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        // Centered Flux Logo
        float logoSize = 84f;
        float logoX = x + (w - logoSize) / 2f;
        float logoY = y + 28f;
        int logoTex = FluxTextureHelper.getSmoothTextureId(CREDITS_LOGO_TEXTURE);
        if (logoTex == 0) logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        if (logoTex != 0 && dl != null) {
            float[] p1 = pt(logoX, logoY), p2 = pt(logoX + logoSize, logoY + logoSize);
            dl.addImage((long) logoTex, p1[0], p1[1], p2[0], p2[1], 0f, 0f, 1f, 1f, col(WHITE));
        }

        textBox("MOON CLIENT", x, logoY + logoSize + 14f, w, 24f, 6, COLOR_TEXT_PRIMARY, true, true);
        float pillW = 60f, pillH = 18f;
        float pillX = x + (w - pillW) / 2f;
        float pillY = logoY + logoSize + 40f;
        fillRect(pillX, pillY, pillW, pillH, 4f, COLOR_ACCENT);
        textBox("v3.2.0", pillX, pillY, pillW, pillH, 3, COLOR_TEXT_DARK, true, true);

        textBox("Monochrome Smoked Obsidian Client for Minecraft 1.21.11 Fabric",
                x, pillY + 26f, w, 18f, 4, COLOR_TEXT_MUTED, true, true);

        // Attribution 2x2 Grid
        float gridX = x + 36f;
        float gridY = pillY + 62f;
        float cardGap = 12f;
        float cardW = (w - 72f - cardGap) / 2f;
        float cardH = 66f;

        drawCreditCard("Moon Team", "Client Architecture, Vector UI & Cosmetics", gridX, gridY, cardW, cardH);
        drawCreditCard("FabricMC", "Mod Loader, Mixin & Fabric API Runtime", gridX + cardW + cardGap, gridY, cardW, cardH);
        drawCreditCard("Dear ImGui", "Hardware-Accelerated Vector Rendering", gridX, gridY + cardH + cardGap, cardW, cardH);
        drawCreditCard("Mojang Studios", "Minecraft: Java Edition", gridX + cardW + cardGap, gridY + cardH + cardGap, cardW, cardH);
    }

    private static void drawCreditCard(String title, String role, float x, float y, float w, float h) {
        drawGlassSurface(x, y, w, h, 8f, 0f, 0f);
        strokeRect(x, y, w, h, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        text(title, x + 14f, y + 14f, 5, COLOR_TEXT_PRIMARY);
        text(role, x + 14f, y + 36f, 3, COLOR_TEXT_MUTED);
    }

    // ==================== MUSIC TAB ====================
    private static void renderMusicTab(float dt) {
        com.fluxlauncher.mod.music.FluxMusicManager.init();
        FluxConfig cfg = FluxConfigManager.get();

        float x = SIDEBAR_W + 18f;
        float y = 56f;
        float w = DASHBOARD_W - SIDEBAR_W - 36f;

        // 1. Now Playing Obsidian Hero Card
        float heroH = 122f;
        drawGlassSurface(x, y, w, heroH, 10f, 0f, 0f);
        strokeRect(x, y, w, heroH, 10f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        com.fluxlauncher.mod.music.FluxMusicTrack current = com.fluxlauncher.mod.music.FluxMusicManager.getCurrentTrack();
        String trackTitle = current != null ? current.title : "No Track Playing";
        String timeInfo = "";
        if (current != null) {
            String elapsed = com.fluxlauncher.mod.music.FluxMusicTrack.formatSeconds(
                    com.fluxlauncher.mod.music.FluxMusicManager.getElapsedSec());
            timeInfo = current.durationSec > 0
                    ? (elapsed + " / " + current.formattedDuration())
                    : (current.source == com.fluxlauncher.mod.music.FluxMusicTrack.Source.LOCAL ? elapsed : (elapsed + " LIVE"));
        }
        String trackSub = current != null
                ? (current.artist + "  |  " + com.fluxlauncher.mod.music.FluxMusicManager.getStatusText()
                    + (timeInfo.isEmpty() ? "" : "  |  " + timeInfo))
                : "Search YouTube, Audius, or pick a Radio station below";

        // Cover Art Thumbnail or Live Equalizer Badge on left
        float eqBoxX = x + 14f;
        float eqBoxY = y + 14f;
        float eqBoxS = 44f;
        int heroThumb = (current != null && !current.thumbnailUrl.isEmpty())
                ? com.fluxlauncher.mod.music.FluxMusicThumbnailCache.getTextureId(current.thumbnailUrl)
                : 0;
        if (heroThumb != 0 && dl != null) {
            float[] hp1 = pt(eqBoxX, eqBoxY), hp2 = pt(eqBoxX + eqBoxS, eqBoxY + eqBoxS);
            dl.addImageRounded((long) heroThumb, hp1[0], hp1[1], hp2[0], hp2[1],
                    0f, 0f, 1f, 1f, col(WHITE), 8f * scale * animScale);
            strokeRect(eqBoxX, eqBoxY, eqBoxS, eqBoxS, 8f, 1f, withAlpha(WHITE, 0.22f));
        } else {
            fillRect(eqBoxX, eqBoxY, eqBoxS, eqBoxS, 8f, COLOR_INPUT);
            strokeRect(eqBoxX, eqBoxY, eqBoxS, eqBoxS, 8f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
            float[] bands = com.fluxlauncher.mod.music.FluxMusicManager.getVisualizerBands();
            boolean isPaused = com.fluxlauncher.mod.music.FluxMusicManager.isPaused();
            for (int i = 0; i < 5; i++) {
                float e = isPaused ? 0.14f : Math.max(0.16f, bands[i]);
                float bh = 6f + e * 18f;
                fillRect(eqBoxX + 9f + i * 5.6f, eqBoxY + eqBoxS * 0.5f - bh * 0.5f, 3.2f, bh, 1.5f,
                        withAlpha(COLOR_TEXT_PRIMARY, isPaused ? 0.4f : 0.92f));
            }
        }

        float infoX = eqBoxX + eqBoxS + 14f;
        text(clipSimple(trackTitle, 44), infoX, y + 15f, 5, COLOR_TEXT_PRIMARY);
        if (current != null) {
            String leftSub = clipSimple(current.artist + "  |  " + com.fluxlauncher.mod.music.FluxMusicManager.getStatusText(), 42);
            text(leftSub, infoX, y + 36f, 3, COLOR_TEXT_MUTED);
            if (!timeInfo.isEmpty()) {
                float[] ls = textSize(leftSub + "  |  ", 3);
                text("  |  ", infoX + textSize(leftSub, 3)[0], y + 36f, 3, COLOR_TEXT_MUTED);
                text(timeInfo, infoX + ls[0], y + 36f, 3, WHITE);
            }
        } else {
            text(clipSimple(trackSub, 56), infoX, y + 36f, 3, COLOR_TEXT_MUTED);
        }

        // Notch Toggle Pill + Bind Lyrics Pill (top-right of hero card)
        float notchBtnW = 92f;
        float notchBtnH = 22f;
        float notchBtnX = x + w - 14f - notchBtnW;
        float notchBtnY = y + 14f;
        boolean notchHov = hit(notchBtnX, notchBtnY, notchBtnW, notchBtnH);
        fillRect(notchBtnX, notchBtnY, notchBtnW, notchBtnH, 6f, cfg.music.showNotch ? COLOR_ACCENT : COLOR_INPUT);
        strokeRect(notchBtnX, notchBtnY, notchBtnW, notchBtnH, 6f, 1f, withAlpha(WHITE, notchHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
        textBox(cfg.music.showNotch ? "Notch: ON" : "Notch: OFF", notchBtnX, notchBtnY, notchBtnW, notchBtnH, 3,
                cfg.music.showNotch ? COLOR_TEXT_DARK : COLOR_TEXT_SECONDARY, true, true);
        if (clicked(notchBtnX, notchBtnY, notchBtnW, notchBtnH)) {
            cfg.music.showNotch = !cfg.music.showNotch;
            FluxConfigManager.save();
            FluxVectorInput.playToggle(cfg.music.showNotch);
        }

        if (current != null) {
            float lrcBtnW = 78f;
            float lrcBtnX = notchBtnX - 8f - lrcBtnW;
            boolean lrcHov = hit(lrcBtnX, notchBtnY, lrcBtnW, notchBtnH);
            fillRect(lrcBtnX, notchBtnY, lrcBtnW, notchBtnH, 6f, lrcHov ? COLOR_HOVER : COLOR_INPUT);
            strokeRect(lrcBtnX, notchBtnY, lrcBtnW, notchBtnH, 6f, 1f, withAlpha(WHITE, lrcHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
            textBox("+ Sync LRC", lrcBtnX, notchBtnY, lrcBtnW, notchBtnH, 3, COLOR_TEXT_PRIMARY, true, true);
            if (clicked(lrcBtnX, notchBtnY, lrcBtnW, notchBtnH)) {
                FluxVectorInput.playClick();
                final com.fluxlauncher.mod.music.FluxMusicTrack targetTr = current;
                pickFileAsync("Select Synced Lyrics (.lrc / .srt)", new String[]{"*.lrc", "*.srt", "*.txt"},
                        "Lyrics Files (*.lrc, *.srt, *.txt)", f -> com.fluxlauncher.mod.music.FluxMusicService.attachLyricsFile(targetTr, f));
            }
        }

        boolean isPaused = com.fluxlauncher.mod.music.FluxMusicManager.isPaused();
        // Playback Controls Row (Prev, Play/Pause, Next, Loop, Shuffle + Volume Slider)
        float ctrlY = y + 66f;
        float btnH = 24f;
        float cx = x + 14f;

        cx = drawMusicActionBtn("Prev", cx, ctrlY, 46f, btnH, false, () -> com.fluxlauncher.mod.music.FluxMusicManager.previous());
        String playLbl = (com.fluxlauncher.mod.music.FluxMusicManager.isPlaying() && !isPaused) ? "Pause" : "Play";
        cx = drawMusicActionBtn(playLbl, cx, ctrlY, 56f, btnH, true, com.fluxlauncher.mod.music.FluxMusicManager::togglePlayPause);
        cx = drawMusicActionBtn("Next", cx, ctrlY, 46f, btnH, false, com.fluxlauncher.mod.music.FluxMusicManager::next);
        cx = drawMusicActionBtn("Loop", cx, ctrlY, 46f, btnH, cfg.music.loop, () -> {
            cfg.music.loop = !cfg.music.loop;
            FluxConfigManager.save();
        });
        cx = drawMusicActionBtn("Shuffle", cx, ctrlY, 58f, btnH, cfg.music.shuffle, () -> {
            cfg.music.shuffle = !cfg.music.shuffle;
            FluxConfigManager.save();
        });

        // Volume Slider on the right of controls row
        float volW = 132f;
        float volX = x + w - 14f - volW;
        float volY = ctrlY + 9f;
        text("Volume: " + Math.round(cfg.music.volume * 100f) + "%", volX - 76f, ctrlY + 5f, 3, COLOR_TEXT_MUTED);
        fillRect(volX, volY, volW, 6f, 3f, COLOR_INPUT);
        fillRect(volX, volY, Math.max(6f, volW * cfg.music.volume), 6f, 3f, COLOR_ACCENT);
        float knobX = volX + volW * cfg.music.volume;
        circleFilled(knobX, volY + 3f, 5.5f, WHITE);
        if (clicked(volX - 6f, volY - 8f, volW + 12f, 22f)) {
            musicVolumeDragging = true;
        }
        if (musicVolumeDragging) {
            if (FluxVectorInput.down) {
                cfg.music.volume = clamp01((FluxVectorInput.mx - volX) / volW);
            } else {
                musicVolumeDragging = false;
                FluxConfigManager.save();
            }
        }

        // Draggable Timeline / Seek Slider (at bottom of Hero Card)
        float tlY = y + 102f;
        int durSec = current != null ? current.durationSec : 0;
        int elapSec = current != null ? com.fluxlauncher.mod.music.FluxMusicManager.getElapsedSec() : 0;
        float liveRatio = (durSec > 0) ? clamp01((float) elapSec / (float) durSec) : 0f;
        float displayRatio = musicTimelineDragging ? musicTimelineDragRatio : liveRatio;
        int previewSec = Math.round(displayRatio * durSec);

        String leftTime = com.fluxlauncher.mod.music.FluxMusicTrack.formatSeconds(musicTimelineDragging ? previewSec : elapSec);
        String rightTime = durSec > 0 ? current.formattedDuration() : "0:00";
        text(leftTime, x + 14f, tlY - 4f, 3, WHITE);
        text(rightTime, x + w - 42f, tlY - 4f, 3, WHITE);

        float tlX = x + 52f;
        float tlW = w - 104f;
        fillRect(tlX, tlY, tlW, 5f, 2.5f, new float[]{1f, 1f, 1f, 0.22f});
        if (displayRatio > 0.005f) {
            fillRect(tlX, tlY, Math.max(5f, tlW * displayRatio), 5f, 2.5f, WHITE);
        }
        boolean tlHov = hit(tlX - 4f, tlY - 7f, tlW + 8f, 19f);
        if (durSec > 0) {
            float knobR = (tlHov || musicTimelineDragging) ? 5.5f : 4.2f;
            circleFilled(tlX + tlW * displayRatio, tlY + 2.5f, knobR, WHITE);
        }
        if (durSec > 0 && clicked(tlX - 4f, tlY - 7f, tlW + 8f, 19f)) {
            musicTimelineDragging = true;
            musicTimelineDragRatio = clamp01((FluxVectorInput.mx - tlX) / tlW);
        }
        if (musicTimelineDragging) {
            if (FluxVectorInput.down) {
                musicTimelineDragRatio = clamp01((FluxVectorInput.mx - tlX) / tlW);
            } else {
                musicTimelineDragging = false;
                if (durSec > 0) {
                    com.fluxlauncher.mod.music.FluxMusicManager.seekTo(Math.round(musicTimelineDragRatio * durSec));
                }
            }
        }

        // 2. Search Bar & Source Filter Pills
        float searchRowY = y + heroH + 12f;
        float searchH = 28f;
        float filterW = 228f;
        float searchBtnW = 64f;
        float searchW = w - filterW - searchBtnW - 16f;

        boolean sHov = hit(x, searchRowY, searchW, searchH);
        drawGlassSurface(x, searchRowY, searchW, searchH, RADIUS_SEARCH_FIELD, sHov ? 1f : 0f, 0f);
        if (FluxVectorInput.searchFocused) {
            strokeRect(x, searchRowY, searchW, searchH, RADIUS_SEARCH_FIELD, 1.0f, withAlpha(WHITE, BORDER_HOVER_ALPHA));
        }
        boolean hasQ = !FluxVectorInput.searchBuffer.isEmpty();
        float clipW = searchW - (hasQ ? 34f : 18f);
        pushClip(x + 10f, searchRowY, clipW, searchH);
        String disp = hasQ ? FluxVectorInput.searchBuffer : "Search Audius or Local songs...";
        float[] qSz = hasQ ? textSize(FluxVectorInput.searchBuffer, 4) : new float[]{0f, 0f};
        float scrollOff = hasQ ? Math.max(0f, qSz[0] - (clipW - 6f)) : 0f;
        float tx = x + 12f - scrollOff;
        float ty = searchRowY + (searchH - textSize("Ag", 4)[1]) * 0.5f;
        text(disp, tx, ty, 4, hasQ ? COLOR_TEXT_PRIMARY : COLOR_TEXT_MUTED);
        if (FluxVectorInput.searchFocused && (FluxVectorInput.cursorTimer % 1.0f < 0.5f)) {
            float caretX = hasQ ? (tx + qSz[0] + 1f) : (x + 12f);
            line(caretX, searchRowY + 6f, caretX, searchRowY + searchH - 6f, 1.2f, WHITE);
        }
        popClip();

        boolean hitClear = hasQ && hit(x + searchW - 22f, searchRowY + 4f, 18f, searchH - 8f);
        if (hasQ) {
            float clrX = x + searchW - 18f;
            float clrY = searchRowY + searchH * 0.5f;
            float[] clrCol = hitClear ? COLOR_TEXT_PRIMARY : COLOR_TEXT_MUTED;
            line(clrX, clrY - 3f, clrX + 6f, clrY + 3f, 1.2f, clrCol);
            line(clrX + 6f, clrY - 3f, clrX, clrY + 3f, 1.2f, clrCol);
        }
        if (clicked(x, searchRowY, searchW, searchH)) {
            if (hitClear) {
                FluxVectorInput.searchBuffer = "";
                FluxVectorInput.playClick();
            } else {
                FluxVectorInput.searchFocused = true;
                FluxVectorInput.playClick();
            }
        }

        // Search Button & Enter Key
        float sbX = x + searchW + 8f;
        boolean sbHov = hit(sbX, searchRowY, searchBtnW, searchH);
        fillRect(sbX, searchRowY, searchBtnW, searchH, 6f, sbHov ? COLOR_HOVER : COLOR_BUTTON);
        strokeRect(sbX, searchRowY, searchBtnW, searchH, 6f, 1f, withAlpha(WHITE, sbHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
        textBox(com.fluxlauncher.mod.music.FluxMusicManager.isSearching() ? "..." : "Search",
                sbX, searchRowY, searchBtnW, searchH, 4, COLOR_TEXT_PRIMARY, true, true);

        MinecraftClient mc = MinecraftClient.getInstance();
        long winH = mc != null && mc.getWindow() != null ? mc.getWindow().getHandle() : 0L;
        boolean enterDown = winH != 0 && GLFW.glfwGetKey(winH, GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS;
        if (clicked(sbX, searchRowY, searchBtnW, searchH) || (FluxVectorInput.searchFocused && enterDown && !musicPrevEnterDown)) {
            FluxVectorInput.playClick();
            com.fluxlauncher.mod.music.FluxMusicManager.searchAsync(FluxVectorInput.searchBuffer, musicSourceFilter, musicLengthFilter);
        }
        musicPrevEnterDown = enterDown;

        // Source Filter Pills (All, Audius, Local, Custom)
        String[] srcIds = {"HYBRID", "AUDIUS", "LOCAL", "CUSTOM"};
        String[] srcLabels = {"All", "Audius", "Local", "Custom"};
        float px = sbX + searchBtnW + 8f;
        float pillW = (filterW - 12f) / 4f;
        for (int i = 0; i < srcIds.length; i++) {
            boolean act = musicSourceFilter.equals(srcIds[i]);
            boolean pHov = hit(px, searchRowY, pillW, searchH);
            fillRect(px, searchRowY, pillW, searchH, 6f, act ? COLOR_ACCENT : (pHov ? COLOR_HOVER : COLOR_INPUT));
            strokeRect(px, searchRowY, pillW, searchH, 6f, 1f, withAlpha(WHITE, act ? 0.5f : BORDER_DEFAULT_ALPHA));
            textBox(srcLabels[i], px, searchRowY, pillW, searchH, 3, act ? COLOR_TEXT_DARK : COLOR_TEXT_SECONDARY, true, true);
            if (clicked(px, searchRowY, pillW, searchH)) {
                musicSourceFilter = srcIds[i];
                FluxVectorInput.playClick();
                com.fluxlauncher.mod.music.FluxMusicManager.searchAsync(FluxVectorInput.searchBuffer, musicSourceFilter, musicLengthFilter);
            }
            px += pillW + 4f;
        }

        // Length Filter Row + Custom Song Import Buttons on the right
        float lenRowY = searchRowY + searchH + 8f;
        float lenH = 22f;
        text("Length:", x + 2f, lenRowY + 4f, 3, COLOR_TEXT_MUTED);
        String[] lenIds = {"ANY", "SHORT", "NORMAL", "LONG"};
        String[] lenLabels = {"Any", "Short (<2m)", "Normal (2-5m)", "Long (5m+)"};
        float[] lenWidths = {44f, 76f, 88f, 74f};
        float lx = x + 50f;
        for (int i = 0; i < lenIds.length; i++) {
            boolean act = musicLengthFilter.equals(lenIds[i]);
            boolean lHov = hit(lx, lenRowY, lenWidths[i], lenH);
            fillRect(lx, lenRowY, lenWidths[i], lenH, 5f, act ? COLOR_ACCENT : (lHov ? COLOR_HOVER : COLOR_INPUT));
            strokeRect(lx, lenRowY, lenWidths[i], lenH, 5f, 1f, withAlpha(WHITE, act ? 0.5f : BORDER_DEFAULT_ALPHA));
            textBox(lenLabels[i], lx, lenRowY, lenWidths[i], lenH, 3, act ? COLOR_TEXT_DARK : COLOR_TEXT_SECONDARY, true, true);
            if (clicked(lx, lenRowY, lenWidths[i], lenH)) {
                musicLengthFilter = lenIds[i];
                FluxVectorInput.playClick();
                com.fluxlauncher.mod.music.FluxMusicManager.searchAsync(FluxVectorInput.searchBuffer, musicSourceFilter, musicLengthFilter);
            }
            lx += lenWidths[i] + 5f;
        }

        // Custom Song Actions (+ Song, + Folder, + URL)
        float urlBtnW = 58f, fldBtnW = 68f, addBtnW = 64f;
        float urlBtnX = x + w - urlBtnW;
        float fldBtnX = urlBtnX - 5f - fldBtnW;
        float addBtnX = fldBtnX - 5f - addBtnW;

        boolean addHov = hit(addBtnX, lenRowY, addBtnW, lenH);
        fillRect(addBtnX, lenRowY, addBtnW, lenH, 5f, addHov ? COLOR_HOVER : COLOR_INPUT);
        strokeRect(addBtnX, lenRowY, addBtnW, lenH, 5f, 1f, withAlpha(WHITE, addHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
        textBox("+ Song", addBtnX, lenRowY, addBtnW, lenH, 3, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(addBtnX, lenRowY, addBtnW, lenH)) {
            FluxVectorInput.playClick();
            pickFileAsync("Add Custom Song", new String[]{"*.mp3", "*.wav", "*.ogg", "*.flac", "*.m4a", "*.aac"},
                    "Audio Files (*.mp3, *.wav, *.ogg, *.flac, *.m4a)", f -> {
                        com.fluxlauncher.mod.music.FluxMusicTrack added = com.fluxlauncher.mod.music.FluxMusicService.addCustomFileTrack(f);
                        if (added != null) {
                            musicSourceFilter = "CUSTOM";
                            com.fluxlauncher.mod.music.FluxMusicManager.searchAsync("", "CUSTOM", musicLengthFilter);
                            com.fluxlauncher.mod.music.FluxMusicManager.playTrack(added, java.util.Collections.singletonList(added));
                        }
                    });
        }

        boolean fldHov = hit(fldBtnX, lenRowY, fldBtnW, lenH);
        fillRect(fldBtnX, lenRowY, fldBtnW, lenH, 5f, fldHov ? COLOR_HOVER : COLOR_INPUT);
        strokeRect(fldBtnX, lenRowY, fldBtnW, lenH, 5f, 1f, withAlpha(WHITE, fldHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
        textBox("+ Folder", fldBtnX, lenRowY, fldBtnW, lenH, 3, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(fldBtnX, lenRowY, fldBtnW, lenH)) {
            FluxVectorInput.playClick();
            pickFolderAsync("Select Music Folder", dir -> {
                com.fluxlauncher.mod.music.FluxMusicService.addCustomFolder(dir);
                musicSourceFilter = "LOCAL";
                com.fluxlauncher.mod.music.FluxMusicManager.searchAsync("", "LOCAL", musicLengthFilter);
            });
        }

        boolean urlHov = hit(urlBtnX, lenRowY, urlBtnW, lenH);
        fillRect(urlBtnX, lenRowY, urlBtnW, lenH, 5f, urlHov ? COLOR_HOVER : COLOR_INPUT);
        strokeRect(urlBtnX, lenRowY, urlBtnW, lenH, 5f, 1f, withAlpha(WHITE, urlHov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA));
        textBox("+ URL", urlBtnX, lenRowY, urlBtnW, lenH, 3, COLOR_TEXT_PRIMARY, true, true);
        if (clicked(urlBtnX, lenRowY, urlBtnW, lenH)) {
            FluxVectorInput.playClick();
            String cand = FluxVectorInput.searchBuffer != null ? FluxVectorInput.searchBuffer.trim() : "";
            if (!com.fluxlauncher.mod.music.FluxMusicService.isHttpUrl(cand) && winH != 0) {
                try {
                    String clip = GLFW.glfwGetClipboardString(winH);
                    if (clip != null) cand = clip.trim();
                } catch (Throwable ignored) {}
            }
            if (com.fluxlauncher.mod.music.FluxMusicService.isHttpUrl(cand)) {
                com.fluxlauncher.mod.music.FluxMusicTrack added = com.fluxlauncher.mod.music.FluxMusicService.addCustomUrlTrack(cand, "", "");
                if (added != null) {
                    FluxVectorInput.searchBuffer = "";
                    musicSourceFilter = "CUSTOM";
                    com.fluxlauncher.mod.music.FluxMusicManager.searchAsync("", "CUSTOM", musicLengthFilter);
                    com.fluxlauncher.mod.music.FluxMusicManager.playTrack(added, java.util.Collections.singletonList(added));
                }
            }
        }

        // 3. Scrollable Track List
        float listY = lenRowY + lenH + 10f;
        float listH = DASHBOARD_H - listY - 14f;
        List<com.fluxlauncher.mod.music.FluxMusicTrack> tracks = com.fluxlauncher.mod.music.FluxMusicManager.getSearchResults();

        float rowH = 38f;
        float rowGap = 6f;
        float totalH = tracks.size() * (rowH + rowGap) + 4f;
        float maxScroll = Math.max(0f, totalH - listH);
        FluxVectorInput.scrollTarget = Math.max(0f, Math.min(maxScroll, FluxVectorInput.scrollTarget));
        FluxVectorInput.scrollY = smooth(FluxVectorInput.scrollY, FluxVectorInput.scrollTarget, dt, 16f);

        pushClip(x - 1f, listY, w + 2f, listH);
        if (tracks.isEmpty()) {
            textBox("No matching songs found. Try another query or length.", x, listY + 24f, w, 24f, 4, COLOR_TEXT_MUTED, true, true);
        } else {
            for (int i = 0; i < tracks.size(); i++) {
                com.fluxlauncher.mod.music.FluxMusicTrack tr = tracks.get(i);
                float ry = listY + 2f + i * (rowH + rowGap) - FluxVectorInput.scrollY;
                if (ry + rowH < listY || ry > listY + listH) continue;

                boolean isCur = current != null && current.id.equals(tr.id) && current.source == tr.source;
                boolean rHov = hit(x, ry, w, rowH) && FluxVectorInput.my >= listY && FluxVectorInput.my <= listY + listH;
                fillRect(x, ry, w, rowH, 8f, isCur ? COLOR_SELECTED : (rHov ? COLOR_HOVER : COLOR_CARD));
                strokeRect(x, ry, w, rowH, 8f, 1f, withAlpha(WHITE, isCur ? BORDER_SELECTED_ALPHA : BORDER_DEFAULT_ALPHA));

                // Real Cover Art Thumbnail (or Radio waveform badge)
                float thumbS = 28f;
                float thumbX = x + 10f;
                float thumbY = ry + (rowH - thumbS) * 0.5f;
                int thumbId = !tr.thumbnailUrl.isEmpty()
                        ? com.fluxlauncher.mod.music.FluxMusicThumbnailCache.getTextureId(tr.thumbnailUrl)
                        : 0;
                if (thumbId != 0 && dl != null) {
                    float[] tp1 = pt(thumbX, thumbY), tp2 = pt(thumbX + thumbS, thumbY + thumbS);
                    dl.addImageRounded((long) thumbId, tp1[0], tp1[1], tp2[0], tp2[1],
                            0f, 0f, 1f, 1f, col(WHITE), 6f * scale * animScale);
                    strokeRect(thumbX, thumbY, thumbS, thumbS, 6f, 1f, withAlpha(WHITE, 0.18f));
                } else {
                    fillRect(thumbX, thumbY, thumbS, thumbS, 6f, withAlpha(WHITE, isCur ? 0.18f : 0.08f));
                    textBox(tr.source == com.fluxlauncher.mod.music.FluxMusicTrack.Source.LOCAL ? "MP3" : tr.source.badge,
                            thumbX, thumbY, thumbS, thumbS, 3, COLOR_TEXT_PRIMARY, true, true);
                }

                // Title & Artist
                text(clipSimple(tr.title, 48), x + 48f, ry + 6f, 4, COLOR_TEXT_PRIMARY);
                text(clipSimple(tr.artist + "  |  " + tr.source.badge, 50), x + 48f, ry + 21f, 3, COLOR_TEXT_MUTED);

                // Duration, optional Remove (for Custom), & +Queue button
                String dur = tr.formattedDuration();
                float qBtnW = 54f, qBtnH = 22f;
                float qBtnX = x + w - 10f - qBtnW;
                float qBtnY = ry + (rowH - qBtnH) * 0.5f;
                boolean isCustom = tr.source == com.fluxlauncher.mod.music.FluxMusicTrack.Source.CUSTOM;
                float rmBtnW = 22f;
                float rmBtnX = qBtnX - 6f - rmBtnW;
                text(dur, (isCustom ? rmBtnX : qBtnX) - 42f, ry + 12f, 3, COLOR_TEXT_MUTED);

                boolean rmHov = isCustom && hit(rmBtnX, qBtnY, rmBtnW, qBtnH) && FluxVectorInput.my >= listY && FluxVectorInput.my <= listY + listH;
                if (isCustom) {
                    fillRect(rmBtnX, qBtnY, rmBtnW, qBtnH, 5f, rmHov ? COLOR_HOVER : COLOR_INPUT);
                    strokeRect(rmBtnX, qBtnY, rmBtnW, qBtnH, 5f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
                    textBox("X", rmBtnX, qBtnY, rmBtnW, qBtnH, 3, COLOR_TEXT_SECONDARY, true, true);
                }

                boolean qHov = hit(qBtnX, qBtnY, qBtnW, qBtnH) && FluxVectorInput.my >= listY && FluxVectorInput.my <= listY + listH;
                fillRect(qBtnX, qBtnY, qBtnW, qBtnH, 5f, qHov ? COLOR_HOVER : COLOR_INPUT);
                strokeRect(qBtnX, qBtnY, qBtnW, qBtnH, 5f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
                textBox("+ Queue", qBtnX, qBtnY, qBtnW, qBtnH, 3, COLOR_TEXT_SECONDARY, true, true);

                if (rmHov && FluxVectorInput.clicked) {
                    FluxVectorInput.playClick();
                    if (com.fluxlauncher.mod.music.FluxMusicService.removeCustomTrack(tr.id)) {
                        com.fluxlauncher.mod.music.FluxMusicManager.searchAsync(FluxVectorInput.searchBuffer, musicSourceFilter, musicLengthFilter);
                    }
                } else if (qHov && FluxVectorInput.clicked) {
                    FluxVectorInput.playClick();
                    com.fluxlauncher.mod.music.FluxMusicManager.addToQueue(tr);
                } else if (rHov && FluxVectorInput.clicked) {
                    FluxVectorInput.playClick();
                    com.fluxlauncher.mod.music.FluxMusicManager.playTrack(tr, tracks);
                }
            }
        }
        popClip();
    }

    private static float drawMusicActionBtn(String label, float x, float y, float w, float h, boolean active, Runnable onClick) {
        boolean hov = hit(x, y, w, h);
        fillRect(x, y, w, h, 6f, active ? COLOR_ACCENT : (hov ? COLOR_HOVER : COLOR_INPUT));
        strokeRect(x, y, w, h, 6f, 1f, withAlpha(WHITE, active ? 0.55f : (hov ? BORDER_HOVER_ALPHA : BORDER_DEFAULT_ALPHA)));
        textBox(label, x, y, w, h, 3, active ? COLOR_TEXT_DARK : COLOR_TEXT_PRIMARY, true, true);
        if (clicked(x, y, w, h) && onClick != null) {
            FluxVectorInput.playClick();
            onClick.run();
        }
        return x + w + 6f;
    }

    private static String clipSimple(String s, int maxChars) {
        if (s == null) return "";
        return s.length() <= maxChars ? s : s.substring(0, Math.max(1, maxChars - 3)) + "...";
    }
}
