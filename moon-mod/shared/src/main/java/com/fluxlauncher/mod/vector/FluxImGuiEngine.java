package com.fluxlauncher.mod.vector;

import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.gl3.ImGuiImplGl3;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import com.fluxlauncher.mod.config.FluxConfigManager;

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
                try {
                    cfg.setGlyphRanges(atlas.getGlyphRangesDefault());
                } catch (Throwable ignored) {}
                try {
                    byte[] fontData = readResource("/flux_ui/fonts/" + FONTS[i][0] + ".ttf");
                    FluxVectorLib.FONT[i] = atlas.addFontFromMemoryTTF(fontData, px, cfg);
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

    public static void render(double mousePixelX, double mousePixelY) {
        if (failed || isRendering) return;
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

            // Balanced responsive scaling: 78% screen width / 82% screen height, centered with luxury margins
            float scale = FluxMenuLayout.fitScale(fbW, fbH);

            // Main menu, pause, loading, Options and HUD draw in physical pixels (scale=1).
            // Baking their atlas at the smaller dashboard scale upscales glyphs and blurs them.
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                FluxHudLayout.resize(FluxConfigManager.get(), w.getScaledWidth(), w.getScaledHeight());
            }
            boolean scalingMainMenu = client.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen;
            float fontScale = FluxVectorOverlay.visible ? scale
                    : scalingMainMenu ? FluxVectorMainMenu.getUiScale(client, fbW, fbH)
                    : client.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen
                    ? Math.max(1f, (float) w.getScaleFactor())
                    : client.player != null && client.currentScreen == null
                    ? Math.min(2f, Math.max(1f, (float) w.getScaleFactor() / 2f)) : 1f;
            // Resize events arrive every pixel. Rebuild only at stable density buckets.
            fontScale = (float) Math.ceil(fontScale * 4f) / 4f;
            if (Math.abs(fontScale - bakedScale) > 0.001f) {
                bakeFonts(fontScale);
            }

            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - lastTime) / 1e9f);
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
            FluxVectorLib.dl = ImGui.getForegroundDrawList();

            MinecraftClient mc = MinecraftClient.getInstance();

            // Keep startup splash exclusive. Runtime/world loading stays entirely
            // with vanilla so no extra Flux surface can stack over its progress UI.
            boolean splashOverlayPresent = mc.getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay;
            boolean startupSplash = splashOverlayPresent && !FluxVectorLoadingScreen.finished;
            boolean exclusiveLoading = splashOverlayPresent;

            if (startupSplash) {
                FluxVectorLoadingScreen.start();
                FluxVectorLoadingScreen.render(dt, fbW, fbH, FluxVectorLoadingScreen.currentProgress, FluxVectorLoadingScreen.currentStage);
            }

            // 1. In-Game Vector HUD (rendered at physical monitor resolution)
            if (!exclusiveLoading && mc.player != null && (mc.currentScreen == null || FluxVectorOverlay.visible)) {
                FluxVectorHud.render(dt, fbW, fbH);
            }

            // 2. Mod Menu Dashboard (rendered if open)
            if (!exclusiveLoading && FluxVectorOverlay.visible) {
                // Ensure coordinate transform is strictly centered for the dashboard canvas
                FluxVectorLib.ox = nx;
                FluxVectorLib.oy = ny;
                FluxVectorLib.scale = scale;
                FluxVectorInput.mx = (float) ((mousePixelX - nx) / scale);
                FluxVectorInput.my = (float) ((mousePixelY - ny) / scale);

                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorDashboard.draw(dt, blurTex, fbW, fbH);
            }
            // 3. Main Menu (TitleScreen) - Renders with 2-pass hardware blurred rotating Minecraft panorama
            else if (!exclusiveLoading && mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen) {
                int blurTex = FluxBackdropBlur.renderMenuBlur(fbW, fbH);
                FluxVectorMainMenu.render(dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            // 4. In-Game Pause Menu (GameMenuScreen) - Renders with blurred 3D paused world
            else if (!exclusiveLoading && mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorPauseMenu.render(dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            // 4a. HUD editor uses the same full-resolution glass renderer as Flux menus.
            else if (!exclusiveLoading && mc.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen hudEditor) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                float guiScale = Math.max(1f, (float) w.getScaleFactor());
                FluxVectorHudEditor.render(hudEditor, dt, fbW, fbH,
                        mousePixelX / guiScale, mousePixelY / guiScale, blurTex);
            }
            else if (!exclusiveLoading && (mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen
                    || mc.currentScreen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen)) {
                FluxVectorNativeButtons.render(mc.currentScreen, fbW, fbH, mousePixelX, mousePixelY, dt);
            }
            // 5. Options Screen (OptionsScreen) & Sub-Options Screens (GameOptionsScreen: Video, Sound, Controls, etc.)
            else if (!exclusiveLoading && mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen optScreen) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorOptionsMenu.render(optScreen, dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            else if (!exclusiveLoading && mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen goScreen
                    && !(goScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(goScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)) {
                int blurTex = FluxBackdropBlur.renderBlur(fbW, fbH);
                FluxVectorOptionsMenu.render(goScreen, dt, fbW, fbH, mousePixelX, mousePixelY, blurTex);
            }
            else if (!exclusiveLoading && FluxVectorNativeButtons.shouldRenderFor(mc.currentScreen)) {
                FluxVectorNativeButtons.render(mc.currentScreen, fbW, fbH, mousePixelX, mousePixelY, dt);
            }

            ImGui.render();
            gl3.renderDrawData(ImGui.getDrawData());

            if (FluxVectorInput.close) {
                FluxVectorInput.close = false;
                FluxVectorOverlay.close();
            }

            FluxVectorInput.clearOneShot();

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
        } catch (Throwable t) {
            System.err.println("[FluxImGuiEngine] Error during frame render: " + t);
            t.printStackTrace(System.err);
        } finally {
            isRendering = false;
        }
    }

    public static void dispose() {
        FluxBackdropBlur.dispose();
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
