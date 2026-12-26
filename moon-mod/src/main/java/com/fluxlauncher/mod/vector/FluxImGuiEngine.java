package com.fluxlauncher.mod.vector;

import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.gl3.ImGuiImplGl3;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Dear ImGui Hardware Vector Lifecycle & Dynamic Font Atlas Baker for Flux Client.
 * Directly replicated from ApertureMod / Star Client.
 * 
 * Features:
 * - Dynamic FreeType/TTF Vector Font Atlas Baking at 1:1 physical monitor pixels
 * - Horizontal baseline pixel locking (cfg.setPixelSnapH(true))
 * - Real 2-pass hardware Gaussian backdrop blur integration
 * - Draggable floating canvas coordinates with smooth spring physics
 */
public final class FluxImGuiEngine {
    private FluxImGuiEngine() {}

    private static boolean inited = false;
    private static boolean failed = false;
    private static boolean isRendering = false;
    private static ImGuiImplGl3 gl3;
    private static float bakedScale = -1f;
    private static long lastTime = System.nanoTime();

    // Draggable window coordinates
    public static float fracX = 0.5f, fracY = 0.5f;
    private static boolean posLoaded = false;
    private static boolean prevDragging = false;
    private static double dragLastX = 0, dragLastY = 0;

    public static void loadPos() {
        if (posLoaded) return;
        posLoaded = true;
        try {
            java.nio.file.Path configDir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
            java.nio.file.Path f = configDir.resolve("flux_pos.json");
            if (java.nio.file.Files.exists(f)) {
                String content = java.nio.file.Files.readString(f);
                java.util.regex.Matcher mx = java.util.regex.Pattern.compile("\"x\"\\s*:\\s*(-?[0-9.]+)").matcher(content);
                java.util.regex.Matcher my = java.util.regex.Pattern.compile("\"y\"\\s*:\\s*(-?[0-9.]+)").matcher(content);
                if (mx.find()) fracX = Math.max(0f, Math.min(1f, Float.parseFloat(mx.group(1))));
                if (my.find()) fracY = Math.max(0f, Math.min(1f, Float.parseFloat(my.group(1))));
            }
        } catch (Throwable ignored) {}
    }

    public static void savePos() {
        try {
            java.nio.file.Path configDir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir();
            java.nio.file.Path f = configDir.resolve("flux_pos.json");
            java.nio.file.Files.writeString(f, "{\"x\": " + fracX + ", \"y\": " + fracY + "}\n");
        } catch (Throwable ignored) {}
    }

    private static final String[][] FONTS = {
        {"PlusJakartaSans-Bold", "22"},
        {"PlusJakartaSans-Bold", "26"},
        {"PlusJakartaSans-SemiBold", "17"},
        {"PlusJakartaSans-Regular", "15"},
        {"PlusJakartaSans-Medium", "12"},
        {"PlusJakartaSans-SemiBold", "14"},
        {"PlusJakartaSans-Bold", "20"},
        {"PlusJakartaSans-SemiBold", "20"},
        {"PlusJakartaSans-Bold", "28"},
        {"PlusJakartaSans-SemiBold", "28"},
        {"PlusJakartaSans-Medium", "16"}
    };

    // Extended Unicode ranges merged from system fonts for Urdu/Arabic script & presentation forms
    private static final short[] EXTENDED_SCRIPT_RANGES = new short[]{
            0x0600, 0x06FF,
            0x0750, 0x077F,
            0x08A0, 0x08FF,
            0x0900, 0x097F,
            (short) 0xFB50, (short) 0xFDFF,
            (short) 0xFE70, (short) 0xFEFF,
            0
    };

    private static byte[] readResource(String path) throws Exception {
        InputStream in = FluxImGuiEngine.class.getResourceAsStream(path);
        if (in == null && path.startsWith("/")) {
            in = FluxImGuiEngine.class.getResourceAsStream(path.substring(1));
        }
        if (in == null) {
            in = FluxImGuiEngine.class.getClassLoader().getResourceAsStream(path.startsWith("/") ? path.substring(1) : path);
        }
        if (in == null) {
            in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path.startsWith("/") ? path.substring(1) : path);
        }
        if (in == null) {
            // Secondary fallback to assets path
            String alt = path.replace("/flux_ui/fonts/", "/assets/fluxmod/font/plus_jakarta_sans_").toLowerCase();
            in = FluxImGuiEngine.class.getResourceAsStream(alt);
        }
        if (in == null) {
            throw new IllegalStateException("Missing font asset on classpath: " + path);
        }
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            stream.transferTo(out);
            return out.toByteArray();
        }
    }

    public static void init() {
        if (inited) return;
        try {
            System.out.println("[FluxImGuiEngine] Initializing Dear ImGui vector pipeline...");
            ImGui.createContext();
            ImGuiIO io = ImGui.getIO();
            io.setIniFilename(null);
            gl3 = new ImGuiImplGl3();
            gl3.init("#version 150");
            inited = true;
            System.out.println("[FluxImGuiEngine] Dear ImGui context and GL3 initialized successfully!");
        } catch (Throwable t) {
            System.err.println("[FluxImGuiEngine] Critical init failure: " + t);
            t.printStackTrace(System.err);
            failed = true;
        }
    }

    public static void bakeFonts(float scale) {
        try {
            System.out.println("[FluxImGuiEngine] Baking TrueType vector font atlas for physical scale: " + scale);
            ImFontAtlas atlas = ImGui.getIO().getFonts();
            atlas.clear();
            for (int i = 0; i < FONTS.length; i++) {
                float px = Math.max(7f, Math.round(FluxVectorLib.FONT_SIZE[i] * scale));
                FluxVectorLib.BAKED[i] = px;
                ImFontConfig cfg = new ImFontConfig();
                cfg.setPixelSnapH(true); // Locks glyph stems and baselines to exact physical pixels!
                cfg.setOversampleH(4);
                cfg.setOversampleV(2);
                try {
                    cfg.setGlyphRanges(atlas.getGlyphRangesDefault());
                } catch (Throwable ignored) {}
                try {
                    byte[] fontData = readResource("/flux_ui/fonts/" + FONTS[i][0] + ".ttf");
                    FluxVectorLib.FONT[i] = atlas.addFontFromMemoryTTF(fontData, px, cfg);
                    mergeFallbackFonts(atlas, px, i >= 4);
                } catch (Throwable t) {
                    System.err.println("[FluxImGuiEngine] Font warning for " + FONTS[i][0] + ": " + t.getMessage());
                    FluxVectorLib.FONT[i] = atlas.addFontDefault();
                }
                cfg.destroy();
            }
            atlas.build();
            gl3.destroyFontsTexture();
            gl3.createFontsTexture();
            bakedScale = scale;
            System.out.println("[FluxImGuiEngine] TrueType fonts successfully baked with subpixel baseline snapping!");
        } catch (Throwable t) {
            System.err.println("[FluxImGuiEngine] Error during font baking: " + t);
            t.printStackTrace(System.err);
        }
    }

    private static void mergeFallbackFonts(ImFontAtlas atlas, float px, boolean boldWeight) {
        String[] candidates = boldWeight
                ? new String[]{
                        "C:\\Windows\\Fonts\\tahomabd.ttf",
                        "C:\\Windows\\Fonts\\arialbd.ttf",
                        "C:\\Windows\\Fonts\\tahoma.ttf",
                        "C:\\Windows\\Fonts\\NirmalaB.ttf"
                }
                : new String[]{
                        "C:\\Windows\\Fonts\\tahoma.ttf",
                        "C:\\Windows\\Fonts\\arial.ttf",
                        "C:\\Windows\\Fonts\\Nirmala.ttf"
                };
        for (String fontPath : candidates) {
            try {
                java.io.File f = new java.io.File(fontPath);
                if (!f.isFile()) continue;
                ImFontConfig mergeCfg = new ImFontConfig();
                mergeCfg.setMergeMode(true);
                mergeCfg.setPixelSnapH(true);
                mergeCfg.setGlyphRanges(EXTENDED_SCRIPT_RANGES);
                atlas.addFontFromFileTTF(f.getAbsolutePath(), px, mergeCfg, EXTENDED_SCRIPT_RANGES);
                mergeCfg.destroy();
                return;
            } catch (Throwable ignored) {}
        }
    }

    private static boolean mcSplashOrLoading(MinecraftClient client) {
        if (client == null) return false;
        if (client.getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay) return true;
        return client.currentScreen instanceof net.minecraft.client.gui.screen.world.LevelLoadingScreen
                || client.currentScreen instanceof net.minecraft.client.gui.screen.MessageScreen
                || client.currentScreen instanceof net.minecraft.client.gui.screen.ProgressScreen
                || client.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
    }

    public static void render(double mousePixelX, double mousePixelY) {
        if (failed || isRendering) return;
        boolean frameStarted = false;
        try {
            isRendering = true;
            if (!inited) {
                init();
                if (failed) return;
            }

            Window w = MinecraftClient.getInstance().getWindow();
            int fbW = w.getFramebufferWidth();
            int fbH = w.getFramebufferHeight();
            if (fbW <= 0 || fbH <= 0) return;

            // Responsive fullscreen scaling: fill 84% width / 88% height without artificial 1500x900 cap
            float maxTargetW = fbW * 0.84f;
            float maxTargetH = fbH * 0.88f;
            float scale = Math.min(maxTargetW / FluxVectorLib.CANVAS_W, maxTargetH / FluxVectorLib.CANVAS_H);
            scale = Math.max(0.35f, Math.min(2.6f, scale));

            // Bake TrueType font atlas once per physical display/GUI scale so opening/switching screens never rebakes.
            MinecraftClient client = MinecraftClient.getInstance();
            float guiScale = (float) w.getScaleFactor();
            float fontScale = Math.max(1.0f, Math.min(2.6f, Math.max(scale, guiScale * 0.65f)));
            if (Math.abs(fontScale - bakedScale) > 0.05f) {
                bakeFonts(fontScale);
            }

            long now = System.nanoTime();
            float dt = Math.min(0.033f, Math.max(0.0005f, (now - lastTime) / 1e9f));
            lastTime = now;

            ImGuiIO io = ImGui.getIO();
            io.setDisplaySize(fbW, fbH);
            io.setDeltaTime(Math.max(dt, 1e-4f));

            // Keep the dashboard perfectly centered on screen at all times
            float nx = Math.max(0f, (fbW - FluxVectorLib.CANVAS_W * scale) * 0.5f);
            float ny = Math.max(0f, (fbH - FluxVectorLib.CANVAS_H * scale) * 0.5f);

            FluxVectorLib.ox = nx;
            FluxVectorLib.oy = ny;
            FluxVectorLib.scale = scale;

            FluxVectorInput.mx = (float) ((mousePixelX - FluxVectorLib.ox) / scale);
            FluxVectorInput.my = (float) ((mousePixelY - FluxVectorLib.oy) / scale);
            FluxVectorInput.update(dt);

            gl3.newFrame();
            ImGui.newFrame();
            frameStarted = true;
            FluxVectorLib.dl = ImGui.getForegroundDrawList();

            MinecraftClient mc = MinecraftClient.getInstance();

            // 0. Splash Loading Screen (Initial launch or half-transparent resource reload)
            boolean splashActive = mc.getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay;
            boolean renderUnderSplash = !splashActive || FluxVectorLoadingScreen.fadeOutAlpha < 0.99f || FluxVectorLoadingScreen.reloadingTransparent;
            if (!splashActive) {
                FluxVectorLoadingScreen.reloadingTransparent = false;
                FluxVectorLoadingScreen.finish();
            }

            // 1. In-Game Vector HUD (rendered at physical monitor resolution)
            if (renderUnderSplash && mc.player != null && (mc.currentScreen == null || FluxVectorOverlay.visible)) {
                FluxVectorHud.render(dt, fbW, fbH);
            }

            // 2. Mod Menu Dashboard (rendered if open)
            if (renderUnderSplash && FluxVectorOverlay.visible) {
                int blurTex = 0;
                if (mc.world == null) {
                    FluxVectorLib.ox = 0;
                    FluxVectorLib.oy = 0;
                    FluxVectorLib.scale = 1f;
                    FluxVectorLib.gAlpha = 1f;
                    FluxVectorMainMenu.renderMenuBackdrop(fbW, fbH, 0, scale, dt);
                } else {
                    blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                }
                // Ensure coordinate transform is strictly centered for the dashboard canvas
                FluxVectorLib.ox = nx;
                FluxVectorLib.oy = ny;
                FluxVectorLib.scale = scale;
                FluxVectorLib.hudFontScale = 1f;
                FluxVectorInput.mx = (float) ((mousePixelX - nx) / scale);
                FluxVectorInput.my = (float) ((mousePixelY - ny) / scale);

                FluxVectorDashboard.draw(dt, blurTex, fbW, fbH);
            }
            // 3. Main Menu (TitleScreen) - Uses preloaded backdrop texture when ready to avoid double blur passes
            else if (renderUnderSplash && mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen) {
                int blurTex = FluxVectorMainMenu.hasMenuBackdropTexture() ? 0 : FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorMainMenu.render(dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            // 4. In-Game Pause Menu (GameMenuScreen) - Renders with blurred 3D paused world
            else if (renderUnderSplash && mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorPauseMenu.render(dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            // 4b. In-Game HUD Layout Editor (FluxHudEditorScreen) - Renders with blurred 3D world & vector glass UI
            else if (renderUnderSplash && mc.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen hudEditor) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorHudEditor.render(hudEditor, dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            else if (renderUnderSplash && (mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen
                    || mc.currentScreen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen)) {
                FluxVectorNativeButtons.render(mc.currentScreen, fbW, fbH, mousePixelX, mousePixelY, dt);
            }
            // 5. Options Screen & Sub-menus (OptionsScreen, GameOptionsScreen except Language/Keybinds)
            else if (renderUnderSplash && (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)))) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorOptionsMenu.render(mc.currentScreen, dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            else if (renderUnderSplash && mc.currentScreen instanceof net.minecraft.client.gui.screen.world.LevelLoadingScreen) {
                FluxVectorLoadingScreen.renderBlurred(dt, fbW, fbH, FluxVectorLoadingScreen.worldProgress, 1.0f, 0, "Loading World...");
            }
            else if (renderUnderSplash && (mc.currentScreen instanceof net.minecraft.client.gui.screen.MessageScreen
                    || mc.currentScreen instanceof net.minecraft.client.gui.screen.ProgressScreen)) {
                float p = 0.25f + 0.65f * ((float) Math.sin(FluxVectorLoadingScreen.pulseTime * 2.4f) * 0.5f + 0.5f);
                String msg = mc.currentScreen.getTitle() != null ? mc.currentScreen.getTitle().getString() : "Loading...";
                FluxVectorLoadingScreen.renderBlurred(dt, fbW, fbH, p, 1.0f, 0, msg);
            }
            else if (renderUnderSplash && mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.ConnectScreen) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                float p = 0.25f + 0.65f * ((float) Math.sin(FluxVectorLoadingScreen.pulseTime * 2.4f) * 0.5f + 0.5f);
                FluxVectorLoadingScreen.renderBlurred(dt, fbW, fbH, p, 1.0f, blurTex, null);
                FluxVectorNativeButtons.render(mc.currentScreen, fbW, fbH, mousePixelX, mousePixelY, dt);
            }
            else if (renderUnderSplash && com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(mc.currentScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen)) {
                FluxVectorNativeButtons.render(mc.currentScreen, fbW, fbH, mousePixelX, mousePixelY, dt);
            }

            // Render Draggable Obsidian Music Notch on top of gameplay & menus (except HUD editor which has its own preview)
            if (!splashActive && !(mc.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen)) {
                boolean interactiveNotch = FluxVectorOverlay.visible
                        || mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen
                        || mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen
                        || mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen;
                FluxVectorMusicNotch.render(dt, fbW, fbH, interactiveNotch);
            }

            // Render Splash Loading Screen LAST (on top) for seamless cross-fade out into Main Menu
            if (splashActive) {
                FluxVectorLoadingScreen.render(dt, fbW, fbH, FluxVectorLoadingScreen.currentProgress, FluxVectorLoadingScreen.currentStage);
            }

            ImGui.render();
            frameStarted = false;
            gl3.renderDrawData(ImGui.getDrawData());

            if (FluxVectorInput.close) {
                FluxVectorInput.close = false;
                FluxVectorOverlay.close();
            }

            // Safely execute pending screen transitions or world disconnects AFTER ImGui frame is finished
            if (FluxVectorMainMenu.pendingAction != null) {
                Runnable act = FluxVectorMainMenu.pendingAction;
                FluxVectorMainMenu.pendingAction = null;
                act.run();
            }
            if (FluxVectorPauseMenu.pendingAction != null) {
                Runnable act = FluxVectorPauseMenu.pendingAction;
                FluxVectorPauseMenu.pendingAction = null;
                act.run();
            }
            if (FluxVectorOptionsMenu.pendingAction != null) {
                Runnable act = FluxVectorOptionsMenu.pendingAction;
                FluxVectorOptionsMenu.pendingAction = null;
                act.run();
            }
            if (FluxVectorHudEditor.pendingAction != null) {
                Runnable act = FluxVectorHudEditor.pendingAction;
                FluxVectorHudEditor.pendingAction = null;
                act.run();
            }
        } catch (Throwable t) {
            if (frameStarted) {
                try { ImGui.endFrame(); } catch (Throwable ignored) {}
            }
            System.err.println("[FluxImGuiEngine] Error during frame render: " + t);
            t.printStackTrace(System.err);
        } finally {
            FluxVectorInput.clearOneShot();
            FluxVectorNativeButtons.endFrame();
            isRendering = false;
        }
    }

    public static void dispose() {
        FluxBackdropBlur.dispose();
        FluxGlassTexture.dispose();
        FluxGlassShader.dispose();
        if (gl3 != null) {
            gl3.shutdown();
            gl3 = null;
        }
        if (inited) ImGui.destroyContext();
        inited = failed = false;
        bakedScale = -1f;
        FluxVectorLib.dl = null;
        java.util.Arrays.fill(FluxVectorLib.FONT, null);
    }
}
