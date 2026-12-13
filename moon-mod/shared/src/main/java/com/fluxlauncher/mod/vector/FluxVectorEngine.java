package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxMenuScreen;
import com.fluxlauncher.mod.gui.FluxModuleSettingsScreen;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import com.fluxlauncher.mod.util.FluxSoundManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.gl3.ImGuiImplGl3;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.client.util.Window;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

/**
 * Dear ImGui-powered Hardware Vector Rendering Engine for Flux Client.
 * Replicates the ApertureMod / Star Client vector architecture across ALL UI surfaces:
 * - In-Game Mod Menu (FluxMenuScreen)
 * - In-Game Pause Menu (GameMenuScreen)
 * - In-Game HUD Modules (FPS, CPS, Coords, Keystrokes, Armor, Ping)
 * - Early Startup Loading Screen (SplashOverlay)
 * 
 * The 4 Core Pillars:
 * 1. Analytical Subpixel Corner Mesh Tessellation (gradient):
 *    10-segment radial arc with outward normal AA feather fringe (alpha -> 0) into vertex buffer.
 * 2. Multi-Pass Low-Opacity Gaussian Shadow Layering (shadow):
 *    7 concentric passes with microscopic 0.022f opacity outward expansion.
 * 3. Specular Top Reflection Hairlines & Inset Refraction Strokes:
 *    0.8px hairline at 42% opacity + 1.5px inset refraction highlight.
 * 4. Native Physical-Pixel Font Atlas Baking with Subpixel Snapping:
 *    Plus Jakarta Sans TrueType vectors baked with cfg.setPixelSnapH(true) at 1:1 physical pixel scale.
 */
public final class FluxVectorEngine {

    private static boolean inited = false;
    private static boolean failed = false;
    private static ImGuiImplGl3 gl3;
    private static float bakedScale = -1f;

    // TrueType Fonts (Physical Baked at user display resolution)
    public static ImFont FONT_TITLE;
    public static ImFont FONT_HEADING;
    public static ImFont FONT_BUTTON;
    public static ImFont FONT_BODY;
    public static ImFont FONT_SMALL;
    public static ImFont FONT_BADGE;
    public static ImFont FONT_HUD;

    // Baked Font Sizes
    public static float S_TITLE   = 22f;
    public static float S_HEADING = 15f;
    public static float S_BUTTON  = 13f;
    public static float S_BODY    = 12f;
    public static float S_SMALL   = 10.5f;
    public static float S_BADGE   = 12f;
    public static float S_HUD     = 14f;

    public static float getFontSize(ImFont font) {
        if (font == FONT_TITLE) return S_TITLE;
        if (font == FONT_HEADING) return S_HEADING;
        if (font == FONT_BUTTON) return S_BUTTON;
        if (font == FONT_BODY) return S_BODY;
        if (font == FONT_SMALL) return S_SMALL;
        if (font == FONT_BADGE) return S_BADGE;
        if (font == FONT_HUD) return S_HUD;
        return 14f;
    }

    // Shared Identifiers
    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");

    // Menu layout cache for hit testing
    private static float menuModalX, menuModalY, menuModalW, menuModalH, menuCanvasScale;
    private static float menuGridX, menuGridY, menuGridW, menuGridH;
    private static float menuCardW, menuCardH, menuCardGap;
    private static int menuNumCols;

    // Pause menu button bounds cache for hit testing: [x, y, w, h]
    private static final float[] pauseBtnResume = new float[4];
    private static final float[] pauseBtnFlux   = new float[4];
    private static final float[] pauseBtnOpts   = new float[4];
    private static final float[] pauseBtnQuit   = new float[4];

    // Main menu (Title screen) button bounds cache for hit testing: [x, y, w, h]
    private static final float[] titleBtnSP   = new float[4];
    private static final float[] titleBtnMP   = new float[4];
    private static final float[] titleBtnFlux = new float[4];
    private static final float[] titleBtnOpts = new float[4];
    private static final float[] titleBtnQuit = new float[4];

    private FluxVectorEngine() {}

    private static byte[] readResource(String path) {
        try {
            InputStream in = FluxVectorEngine.class.getResourceAsStream(path);
            if (in == null && path.startsWith("/")) in = FluxVectorEngine.class.getResourceAsStream(path.substring(1));
            if (in == null) in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path.startsWith("/") ? path.substring(1) : path);
            if (in == null) return null;
            try (InputStream stream = in) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                stream.transferTo(out);
                return out.toByteArray();
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void init() {
        if (inited || failed) return;
        try {
            System.out.println("[FluxVectorEngine] Initializing Dear ImGui vector pipeline...");
            ImGui.createContext();
            ImGuiIO io = ImGui.getIO();
            io.setIniFilename(null);
            gl3 = new ImGuiImplGl3();
            gl3.init("#version 150");
            inited = true;
            System.out.println("[FluxVectorEngine] ImGui context and GL3 initialized successfully!");
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] CRITICAL: Failed to initialize ImGui context: " + t);
            t.printStackTrace(System.err);
            failed = true;
        }
    }

    public static void bakeFonts(float scale) {
        if (!inited || failed) return;
        try {
            System.out.println("[FluxVectorEngine] Baking TrueType font atlas for physical scale: " + scale);
            ImFontAtlas atlas = ImGui.getIO().getFonts();
            atlas.clear();

            byte[] boldTtf    = readResource("/assets/fluxmod/font/plus_jakarta_sans_bold.ttf");
            byte[] semiTtf    = readResource("/assets/fluxmod/font/plus_jakarta_sans_semibold.ttf");
            byte[] regularTtf = readResource("/assets/fluxmod/font/plus_jakarta_sans_regular.ttf");
            byte[] medTtf     = readResource("/assets/fluxmod/font/plus_jakarta_sans_medium.ttf");

            // Fallbacks
            if (boldTtf == null)    boldTtf    = readResource("/assets/fluxmod/font/outfit_bold.ttf");
            if (regularTtf == null) regularTtf = readResource("/assets/fluxmod/font/flux_sans.ttf");
            if (semiTtf == null)    semiTtf    = readResource("/assets/fluxmod/font/outfit_semibold.ttf");

            ImFontConfig cfg = new ImFontConfig();
            cfg.setPixelSnapH(true); // Locks glyph stems and baselines to exact physical pixels!

            float s = Math.max(0.6f, scale);
            byte[] strong = boldTtf != null ? boldTtf : semiTtf;
            byte[] mid    = semiTtf != null ? semiTtf : (medTtf != null ? medTtf : boldTtf);
            byte[] norm   = regularTtf != null ? regularTtf : mid;

            S_TITLE   = Math.round(22f * s);
            S_HEADING = Math.round(15f * s);
            S_BADGE   = Math.round(12f * s);
            S_BUTTON  = Math.round(13f * s);
            S_HUD     = Math.round(14f * s);
            S_BODY    = Math.round(12f * s);
            S_SMALL   = Math.round(10.5f * s);

            if (strong != null) {
                FONT_TITLE   = atlas.addFontFromMemoryTTF(strong, S_TITLE, cfg);
                FONT_HEADING = atlas.addFontFromMemoryTTF(strong, S_HEADING, cfg);
                FONT_BADGE   = atlas.addFontFromMemoryTTF(strong, S_BADGE, cfg);
            }
            if (mid != null) {
                FONT_BUTTON = atlas.addFontFromMemoryTTF(mid, S_BUTTON, cfg);
                FONT_HUD    = atlas.addFontFromMemoryTTF(mid, S_HUD, cfg);
            }
            if (norm != null) {
                FONT_BODY  = atlas.addFontFromMemoryTTF(norm, S_BODY, cfg);
                FONT_SMALL = atlas.addFontFromMemoryTTF(norm, S_SMALL, cfg);
            }

            if (FONT_TITLE == null)   FONT_TITLE   = atlas.addFontDefault();
            if (FONT_HEADING == null) FONT_HEADING = atlas.addFontDefault();
            if (FONT_BUTTON == null)  FONT_BUTTON  = atlas.addFontDefault();
            if (FONT_BODY == null)    FONT_BODY    = atlas.addFontDefault();
            if (FONT_SMALL == null)   FONT_SMALL   = atlas.addFontDefault();
            if (FONT_BADGE == null)   FONT_BADGE   = atlas.addFontDefault();
            if (FONT_HUD == null)     FONT_HUD     = atlas.addFontDefault();

            cfg.destroy();
            atlas.build();
            gl3.destroyFontsTexture();
            gl3.createFontsTexture();
            bakedScale = scale;
            System.out.println("[FluxVectorEngine] TrueType fonts successfully baked with subpixel baseline snapping!");
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] Error during font baking: " + t);
            t.printStackTrace(System.err);
        }
    }

    public static boolean beginFrame(double mousePxX, double mousePxY) {
        if (failed) return false;
        if (!inited) {
            init();
            if (failed) return false;
        }

        Window w = MinecraftClient.getInstance().getWindow();
        int fbW = w.getFramebufferWidth();
        int fbH = w.getFramebufferHeight();
        if (fbW <= 0 || fbH <= 0) return false;

        float targetScale = Math.min((fbW - 32f) / 960f, (fbH - 32f) / 600f);
        targetScale = Math.max(0.6f, Math.min(1.8f, targetScale));
        targetScale = (float) (Math.floor(targetScale * 50.0) / 50.0);

        if (Math.abs(targetScale - bakedScale) > 0.01f) {
            bakeFonts(targetScale);
        }

        ImGuiIO io = ImGui.getIO();
        io.setDisplaySize(fbW, fbH);
        io.setDeltaTime(0.016f);
        io.setMousePos((float) mousePxX, (float) mousePxY);

        gl3.newFrame();
        ImGui.newFrame();
        return true;
    }

    public static void endFrame() {
        if (!inited || failed) return;
        ImGui.render();
        gl3.renderDrawData(ImGui.getDrawData());
    }

    public static ImDrawList getDrawList() {
        return ImGui.getForegroundDrawList();
    }

    // Color conversion ARGB -> ImU32 (ABGR format for OpenGL)
    public static int col(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    public static int col(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    /**
     * Resolves the live OpenGL texture ID for any Minecraft Identifier texture.
     */
    public static int getTextureId(Identifier id) {
        if (id == null) return 0;
        try {
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            AbstractTexture tex = tm.getTexture(id);
            if (tex == null) {
                tm.registerTexture(id);
                tex = tm.getTexture(id);
            }
            if (tex != null && tex.getGlTexture() instanceof GlTexture glTex) {
                return glTex.getGlId();
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    public static void drawIcon(ImDrawList dl, Identifier icon, float x, float y, float size, int color) {
        if (dl == null || icon == null || size <= 0) return;
        int tex = getTextureId(icon);
        if (tex != 0) {
            float px = (float) Math.round(x);
            float py = (float) Math.round(y);
            dl.addImage((long) tex, px, py, px + size, py + size, 0f, 0f, 1f, 1f, color);
        }
    }

    /**
     * Pillar 1: Analytical Subpixel Corner Mesh Tessellation directly into Dear ImGui's vertex buffer.
     * Generates a 10-segment radial fan arc per corner with analytical AA feather fringe
     * along the outward normal vector, eliminating all stair-stepping.
     */
    public static void gradient(ImDrawList dl, float x, float y, float w, float h, float radius, int topCol, int botCol, float scale) {
        if (dl == null || w <= 0 || h <= 0) return;
        final int segments = 10, count = 4 * (segments + 1);
        float rounding = Math.min(radius, Math.min(w, h) / 2f);
        float fringe = 0.8f / Math.max(0.01f, scale);
        float u = ImGui.getFontTexUvWhitePixelX(), v = ImGui.getFontTexUvWhitePixelY();

        dl.primReserve(count * 9, 1 + count * 2);
        int base = dl.getVtxCurrentIdx();
        for (int i = 0; i < count; i++) {
            int inner = base + 1 + i * 2, outer = inner + 1;
            int next = base + 1 + ((i + 1) % count) * 2;
            dl.primWriteIdx(base); dl.primWriteIdx(inner); dl.primWriteIdx(next);
            dl.primWriteIdx(inner); dl.primWriteIdx(outer); dl.primWriteIdx(next + 1);
            dl.primWriteIdx(inner); dl.primWriteIdx(next + 1); dl.primWriteIdx(next);
        }

        // Center vertex
        int midCol = col(lerpColor(topCol, botCol, 0.5f));
        dl.primWriteVtx(x + w / 2f, y + h / 2f, u, v, midCol);

        // Corner radial fans with AA fringe
        for (int corner = 0; corner < 4; corner++) {
            float cx = x + (corner == 0 || corner == 3 ? rounding : w - rounding);
            float cy = y + (corner < 2 ? rounding : h - rounding);
            for (int step = 0; step <= segments; step++) {
                double angle = Math.PI + corner * Math.PI / 2.0 + step * Math.PI / (2.0 * segments);
                float nx = (float) Math.cos(angle), ny = (float) Math.sin(angle);
                float px = cx + nx * rounding, py = cy + ny * rounding;
                float t = Math.max(0f, Math.min(1f, (py - y) / h));
                int pointColor = col(lerpColor(topCol, botCol, t));
                int zeroAlphaColor = pointColor & 0x00FFFFFF;

                dl.primWriteVtx(px, py, u, v, pointColor);
                dl.primWriteVtx(px + nx * fringe, py + ny * fringe, u, v, zeroAlphaColor);
            }
        }
    }

    /**
     * Pillar 2: 7-Pass Concentric Gaussian Ambient Drop Shadow with microscopic opacities.
     * Replaces muddy outlines with clean ambient depth.
     */
    public static void shadow(ImDrawList dl, float x, float y, float w, float h, float radius, float scale) {
        if (dl == null || w <= 0 || h <= 0) return;
        for (int i = 7; i >= 1; i--) {
            float spread = i * 3.2f * scale;
            float yOff = 6.0f * scale;
            int shadowCol = col(0x02050D, 0.022f);
            dl.addRectFilled(x - spread, y - spread + yOff, x + w + spread, y + h + spread + yOff, shadowCol, radius + spread);
        }
    }

    /**
     * 4-Pass Ambient Card Drop Shadow.
     */
    public static void cardShadow(ImDrawList dl, float x, float y, float w, float h, float radius, float scale) {
        if (dl == null || w <= 0 || h <= 0) return;
        for (int i = 4; i >= 1; i--) {
            float spread = i * 2.2f * scale;
            float yOff = 3.0f * scale;
            int shadowCol = col(0x02050D, 0.032f);
            dl.addRectFilled(x - spread, y - spread + yOff, x + w + spread, y + h + spread + yOff, shadowCol, radius + spread);
        }
    }

    /**
     * Pillar 3: High-Fidelity Chassis with Specular Top Hairlines & Inset Refraction.
     */
    public static void drawChassis(ImDrawList dl, float x, float y, float w, float h, float radius, float scale) {
        shadow(dl, x, y, w, h, radius, scale);
        dl.addRectFilled(x, y, x + w, y + h, col(0x07090F, 0.94f), radius);
        gradient(dl, x, y, w, h, radius, 0x14FFFFFF, 0x02FFFFFF, scale);
        dl.addRect(x, y, x + w, y + h, col(0xFFFFFF, 0.22f), radius, 0, 1.0f);

        if (w > 6 && h > 6 && radius > 2) {
            dl.addRect(x + 1.5f * scale, y + 1.5f * scale, x + w - 1.5f * scale, y + h - 1.5f * scale,
                    col(0xFFFFFF, 0.045f), Math.max(1f, radius - 1.5f * scale), 0, 0.6f * scale);
        }

        float specStart = x + Math.max(18f * scale, radius + 4f * scale);
        float specEnd = x + w * 0.62f;
        if (specEnd > specStart) {
            dl.addLine(specStart, y + 0.8f * scale, specEnd, y + 0.8f * scale, col(0xFFFFFF, 0.42f), 0.8f * scale);
        }
    }

    /**
     * Luxury Squircle Mod Card.
     */
    public static void drawCard(ImDrawList dl, float x, float y, float w, float h, float radius, boolean active, float hover, float scale) {
        cardShadow(dl, x, y, w, h, radius, scale);

        int baseRgb = active ? 0x101524 : (hover > 0.01f ? lerpColor(0x0A0D15, 0x141A28, hover) : 0x0A0D15);
        dl.addRectFilled(x, y, x + w, y + h, col(baseRgb, 0.92f), radius);

        int topGrad = active ? 0x22FFFFFF : col(0xFFFFFF, 0.04f + hover * 0.08f);
        gradient(dl, x, y, w, h, radius, topGrad, 0x00FFFFFF, scale);

        float borderAlpha = active ? 0.92f : (0.16f + hover * 0.45f);
        dl.addRect(x, y, x + w, y + h, col(0xFFFFFF, borderAlpha), radius, 0, 1.0f);

        if (active || hover > 0.05f) {
            float innerAlpha = active ? 0.16f : hover * 0.10f;
            dl.addRect(x + 1.2f * scale, y + 1.2f * scale, x + w - 1.2f * scale, y + h - 1.2f * scale,
                    col(0xFFFFFF, innerAlpha), Math.max(1f, radius - 1.2f * scale), 0, 0.6f * scale);
        }

        float specStart = x + radius;
        float specEnd = x + w - radius;
        if (specEnd > specStart) {
            float topAlpha = active ? 0.55f : (0.20f + hover * 0.35f);
            dl.addLine(specStart, y + 0.8f * scale, specEnd, y + 0.8f * scale, col(0xFFFFFF, topAlpha), 0.8f * scale);
        }
    }

    public static void drawPill(ImDrawList dl, float x, float y, float w, float h, int bgCol, int borderCol, float scale) {
        float r = h / 2f;
        dl.addRectFilled(x, y, x + w, y + h, bgCol, r);
        if ((borderCol & 0xFF000000) != 0) {
            dl.addRect(x, y, x + w, y + h, borderCol, r, 0, 1.0f);
        }
    }

    public static void drawToggleSwitch(ImDrawList dl, float x, float y, float w, float h, boolean enabled, float anim, float scale) {
        float r = h / 2f;
        int trackBg = enabled ? lerpColor(0x3B82F6, 0x2563EB, 0.5f) : 0x1E293B;
        int trackBorder = enabled ? 0x9060A5FA : 0x40FFFFFF;
        dl.addRectFilled(x, y, x + w, y + h, col(trackBg, 0.88f), r);
        dl.addRect(x, y, x + w, y + h, col(trackBorder), r, 0, 1.0f);

        float knobRadius = (h - 4f * scale) / 2f;
        float knobMinX = x + 2f * scale + knobRadius;
        float knobMaxX = x + w - 2f * scale - knobRadius;
        float knobX = knobMinX + (knobMaxX - knobMinX) * anim;
        float knobY = y + h / 2f;

        dl.addCircleFilled(knobX, knobY + 1f * scale, knobRadius, col(0x000000, 0.35f));
        dl.addCircleFilled(knobX, knobY, knobRadius, col(0xFFFFFF, 1.0f));
    }

    // 1:1 Pixel-Perfect Text Drawing (Guarantees zero bilinear scaling blur)
    public static void drawText(ImDrawList dl, ImFont font, float x, float y, int color, String text) {
        if (dl == null || font == null || text == null || text.isEmpty()) return;
        float px = (float) Math.round(x);
        float py = (float) Math.round(y);
        int size = Math.round(getFontSize(font));
        dl.addText(font, size, px, py, color, text);
    }

    public static void drawTextCentered(ImDrawList dl, ImFont font, float centerX, float y, int color, String text) {
        if (dl == null || font == null || text == null || text.isEmpty()) return;
        float w = getTextWidth(font, text);
        float px = (float) Math.round(centerX - w / 2f);
        float py = (float) Math.round(y);
        int size = Math.round(getFontSize(font));
        dl.addText(font, size, px, py, color, text);
    }

    public static float getTextWidth(ImFont font, String text) {
        if (font == null || text == null || text.isEmpty()) return 0f;
        float size = getFontSize(font);
        return font.calcTextSizeAX(size, Float.MAX_VALUE, -1f, text);
    }

    public static String trimText(ImFont font, String text, float maxW) {
        if (font == null || text == null || text.isEmpty() || maxW <= 0) return "";
        if (getTextWidth(font, text) <= maxW) return text;
        String ell = "...";
        float ellW = getTextWidth(font, ell);
        if (ellW >= maxW) return "";
        String s = text;
        while (!s.isEmpty() && (getTextWidth(font, s) + ellW) > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + ell;
    }

    // =========================================================================
    // 1. IN-GAME MOD MENU (FluxMenuScreen) - Retinal Sharpness with Icons
    // =========================================================================
    public static boolean renderMenu(FluxMenuScreen screen, double mousePxX, double mousePxY, float delta) {
        if (!beginFrame(mousePxX, mousePxY)) return false;

        try {
            Window w = MinecraftClient.getInstance().getWindow();
            int fbW = w.getFramebufferWidth();
            int fbH = w.getFramebufferHeight();
            ImDrawList dl = getDrawList();

            // 0. Transparent Backdrop: 45% dark overlay
            dl.addRectFilled(0, 0, fbW, fbH, col(0x000000, 0.45f));

            // Floating canvas coordinates
            float canvasScale = Math.min((fbW - 40f) / 960f, (fbH - 40f) / 600f);
            canvasScale = Math.max(0.7f, Math.min(1.5f, canvasScale));
            menuCanvasScale = canvasScale;

            float modalW = Math.round(920f * canvasScale);
            float modalH = Math.round(580f * canvasScale);
            float modalX = (fbW - modalW) / 2f;
            float modalY = (fbH - modalH) / 2f;

            menuModalX = modalX;
            menuModalY = modalY;
            menuModalW = modalW;
            menuModalH = modalH;

            // 1. High-Fidelity Chassis
            drawChassis(dl, modalX, modalY, modalW, modalH, 14f * canvasScale, canvasScale);

            // 2. Brand Header (Row 1)
            float brandX = modalX + 22f * canvasScale;
            float brandY = modalY + 18f * canvasScale;

            // Crescent logo icon + Title
            drawIcon(dl, LOGO_TEXTURE, brandX, brandY, 24f * canvasScale, col(0xFFFFFF, 1.0f));
            drawText(dl, FONT_TITLE, brandX + 32f * canvasScale, brandY + 1f * canvasScale, col(0xFFFFFF, 0.98f), "FLUX CLIENT");
            float titleW = getTextWidth(FONT_TITLE, "FLUX CLIENT");
            drawText(dl, FONT_SMALL, brandX + 32f * canvasScale + titleW + 12f * canvasScale, brandY + 6f * canvasScale, col(0x94A3B8, 0.85f), "v2.0.0 · Minecraft 1.21.11");

            // Top Right: HUD Editor Pill & Close Pill
            float closeSize = 28f * canvasScale;
            float closeX = modalX + modalW - 22f * canvasScale - closeSize;
            float closeY = brandY - 2f * canvasScale;
            boolean closeHover = mousePxX >= closeX && mousePxX <= closeX + closeSize && mousePxY >= closeY && mousePxY <= closeY + closeSize;
            drawPill(dl, closeX, closeY, closeSize, closeSize, closeHover ? col(0xEF4444, 0.85f) : col(0x1F293D, 0.6f), closeHover ? col(0xFFFFFF, 0.9f) : col(0xFFFFFF, 0.2f), canvasScale);
            drawTextCentered(dl, FONT_BUTTON, closeX + closeSize / 2f, closeY + 6f * canvasScale, col(0xFFFFFF, 0.95f), "✕");

            float hudW = 110f * canvasScale;
            float hudH = closeSize;
            float hudX = closeX - hudW - 10f * canvasScale;
            float hudY = closeY;
            boolean hudHover = mousePxX >= hudX && mousePxX <= hudX + hudW && mousePxY >= hudY && mousePxY <= hudY + hudH;
            drawPill(dl, hudX, hudY, hudW, hudH, hudHover ? col(0x2563EB, 0.85f) : col(0x131A2A, 0.7f), hudHover ? col(0x60A5FA, 0.9f) : col(0xFFFFFF, 0.25f), canvasScale);
            drawTextCentered(dl, FONT_BUTTON, hudX + hudW / 2f, hudY + 7f * canvasScale, col(0xFFFFFF, 0.95f), "HUD EDITOR");

            // Specular Divider
            float headerDivY = modalY + 52f * canvasScale;
            dl.addLine(modalX + 16f * canvasScale, headerDivY, modalX + modalW - 16f * canvasScale, headerDivY, col(0xFFFFFF, 0.08f), 1f);

            // 3. Row 2: Category Tabs & Search Bar
            float tabY = headerDivY + 10f * canvasScale;
            float tabH = 28f * canvasScale;
            float curTabX = modalX + 22f * canvasScale;

            String[] categories = FluxMenuScreen.CATEGORY_NAMES;
            int selCat = screen.getSelectedCategory();
            String query = screen.getSearchQuery();

            for (int c = 0; c < categories.length; c++) {
                String catName = categories[c];
                float txtW = getTextWidth(FONT_BUTTON, catName);
                float tabW = txtW + 24f * canvasScale;
                boolean isSel = (selCat == c) && (query == null || query.isEmpty());
                boolean isHov = mousePxX >= curTabX && mousePxX <= curTabX + tabW && mousePxY >= tabY && mousePxY <= tabY + tabH;

                if (isSel) {
                    drawPill(dl, curTabX, tabY, tabW, tabH, col(0xFFFFFF, 1.0f), col(0xFFFFFF, 1.0f), canvasScale);
                    drawTextCentered(dl, FONT_BUTTON, curTabX + tabW / 2f, tabY + 7f * canvasScale, col(0x09090B, 1.0f), catName);
                } else {
                    int bg = isHov ? col(0x1F2A3F, 0.85f) : col(0x101522, 0.45f);
                    int border = isHov ? col(0xFFFFFF, 0.7f) : col(0xFFFFFF, 0.18f);
                    drawPill(dl, curTabX, tabY, tabW, tabH, bg, border, canvasScale);
                    drawTextCentered(dl, FONT_BUTTON, curTabX + tabW / 2f, tabY + 7f * canvasScale, isHov ? col(0xFFFFFF, 1.0f) : col(0x94A3B8, 0.9f), catName);
                }
                curTabX += tabW + 8f * canvasScale;
            }

            // Search Capsule on right
            float searchW = 160f * canvasScale;
            float searchH = tabH;
            float searchX = modalX + modalW - 22f * canvasScale - searchW;
            float searchY = tabY;
            boolean searchHov = mousePxX >= searchX && mousePxX <= searchX + searchW && mousePxY >= searchY && mousePxY <= searchY + searchH;
            drawPill(dl, searchX, searchY, searchW, searchH, col(0x0C101A, 0.7f), searchHov ? col(0xFFFFFF, 0.6f) : col(0xFFFFFF, 0.18f), canvasScale);

            float magX = searchX + 12f * canvasScale;
            float magY = searchY + searchH / 2f;
            dl.addCircle(magX, magY - 1f, 4f * canvasScale, col(0x94A3B8, 0.8f), 12, 1.2f);
            dl.addLine(magX + 2.8f * canvasScale, magY + 1.8f * canvasScale, magX + 6.5f * canvasScale, magY + 5.5f * canvasScale, col(0x94A3B8, 0.8f), 1.4f);

            String searchDisplay = (query != null && !query.isEmpty()) ? query : "Search mods...";
            int searchColor = (query != null && !query.isEmpty()) ? col(0xFFFFFF, 0.95f) : col(0x64748B, 0.8f);
            drawText(dl, FONT_BODY, searchX + 24f * canvasScale, searchY + 7f * canvasScale, searchColor, searchDisplay);

            // Divider below tabs
            float tabDivY = tabY + tabH + 10f * canvasScale;
            dl.addLine(modalX + 16f * canvasScale, tabDivY, modalX + modalW - 16f * canvasScale, tabDivY, col(0xFFFFFF, 0.08f), 1f);

            // 4. Mod Grid with Centered Icons
            float gridX = modalX + 18f * canvasScale;
            float gridY = tabDivY + 8f * canvasScale;
            float gridW = modalW - 36f * canvasScale;
            float gridH = modalH - (gridY - modalY) - 14f * canvasScale;

            menuGridX = gridX;
            menuGridY = gridY;
            menuGridW = gridW;
            menuGridH = gridH;

            List<FluxMenuScreen.ModEntry> mods = screen.getFilteredMods();
            int numCols = 3;
            menuNumCols = numCols;
            float cardGap = 10f * canvasScale;
            menuCardGap = cardGap;
            float cardW = (gridW - (numCols - 1) * cardGap) / numCols;
            float cardH = 138f * canvasScale;
            menuCardW = cardW;
            menuCardH = cardH;

            dl.pushClipRect(gridX, gridY, gridX + gridW, gridY + gridH, true);

            float scroll = screen.getSmoothScroll() * canvasScale;
            int totalRows = (mods.size() + numCols - 1) / numCols;

            for (int i = 0; i < mods.size(); i++) {
                FluxMenuScreen.ModEntry mod = mods.get(i);
                int r = i / numCols;
                int c = i % numCols;

                float cX = gridX + c * (cardW + cardGap);
                float cY = gridY + r * (cardH + cardGap) - scroll;

                if (cY + cardH < gridY - 10f || cY > gridY + gridH + 10f) continue;

                boolean active = mod.getter.getAsBoolean();
                boolean cardHov = mousePxX >= cX && mousePxX <= cX + cardW && mousePxY >= cY && mousePxY <= cY + cardH;
                float hoverAnim = screen.getCardHoverAnim(mod.id);
                float toggleAnim = screen.getToggleAnim(mod.id, active);

                drawCard(dl, cX, cY, cardW, cardH, 9f * canvasScale, active, hoverAnim, canvasScale);

                // Mod Icon: Centered white vector icon with hover float
                if (mod.icon != null) {
                    float iconSize = 28f * canvasScale;
                    float iconX = cX + (cardW - iconSize) / 2f;
                    float iconY = cY + 12f * canvasScale - hoverAnim * 2f * canvasScale;
                    drawIcon(dl, mod.icon, iconX, iconY, iconSize, active ? col(0xFFFFFF, 1.0f) : col(0xCBD5E1, 0.9f));
                }

                // Mod Title: Centered bold typography
                float titleY = cY + 46f * canvasScale;
                drawTextCentered(dl, FONT_HEADING, cX + cardW / 2f, titleY, active ? col(0xFFFFFF, 1.0f) : col(0xE2E8F0, 0.95f), mod.name);

                // Mod Description: Centered subtitle
                String desc = mod.getDescription();
                if (desc != null && !desc.isEmpty()) {
                    String trimmed = trimText(FONT_SMALL, desc, cardW - 20f * canvasScale);
                    drawTextCentered(dl, FONT_SMALL, cX + cardW / 2f, titleY + 20f * canvasScale, col(0x94A3B8, 0.85f), trimmed);
                }

                // Card Footer
                float footerY = cY + cardH - 34f * canvasScale;

                // OPTIONS Button Pill
                float optW = cardW - 68f * canvasScale;
                float optH = 24f * canvasScale;
                float optX = cX + 12f * canvasScale;
                float optY = footerY;
                boolean optHov = cardHov && mousePxX >= optX && mousePxX <= optX + optW && mousePxY >= optY && mousePxY <= optY + optH;
                drawPill(dl, optX, optY, optW, optH, optHov ? col(0xFFFFFF, 0.95f) : col(0x131A2A, 0.5f), optHov ? col(0xFFFFFF, 1.0f) : col(0xFFFFFF, 0.18f), canvasScale);
                drawTextCentered(dl, FONT_BUTTON, optX + optW / 2f, optY + 5f * canvasScale, optHov ? col(0x09090B, 1.0f) : col(0xFFFFFF, 0.95f), "OPTIONS");

                // Toggle Switch Slider
                float swW = 34f * canvasScale;
                float swH = 20f * canvasScale;
                float swX = cX + cardW - 12f * canvasScale - swW;
                float swY = footerY + 2f * canvasScale;
                drawToggleSwitch(dl, swX, swY, swW, swH, active, toggleAnim, canvasScale);
            }

            dl.popClipRect();

            // 5. Scrollbar
            float totalH = totalRows * (cardH + cardGap) - cardGap;
            if (totalH > gridH && gridH > 20f) {
                float trackX = modalX + modalW - 8f * canvasScale;
                float trackY = gridY;
                float trackH = gridH;
                float ratio = gridH / totalH;
                float thumbH = Math.max(24f * canvasScale, trackH * ratio);
                float maxScroll = totalH - gridH;
                float currentScroll = Math.max(0f, Math.min(maxScroll, scroll));
                float thumbY = trackY + (currentScroll / maxScroll) * (trackH - thumbH);

                dl.addRectFilled(trackX, trackY, trackX + 3f * canvasScale, trackY + trackH, col(0xFFFFFF, 0.05f), 1.5f);
                dl.addRectFilled(trackX, thumbY, trackX + 3f * canvasScale, thumbY + thumbH, col(0xFFFFFF, 0.35f), 1.5f);
            }

            endFrame();
            return true;
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] Error during renderMenu: " + t);
            t.printStackTrace(System.err);
            endFrame();
            return false;
        }
    }

    public static boolean handleMouseClick(FluxMenuScreen screen, double mousePxX, double mousePxY, int button) {
        if (!inited || failed) return false;
        float canvasScale = menuCanvasScale;
        if (canvasScale <= 0f) return false;

        float modalX = menuModalX;
        float modalY = menuModalY;
        float modalW = menuModalW;
        float modalH = menuModalH;

        if (mousePxX < modalX || mousePxX > modalX + modalW || mousePxY < modalY || mousePxY > modalY + modalH) {
            screen.close();
            return true;
        }

        // Close button
        float closeSize = 28f * canvasScale;
        float closeX = modalX + modalW - 22f * canvasScale - closeSize;
        float closeY = modalY + 16f * canvasScale;
        if (mousePxX >= closeX && mousePxX <= closeX + closeSize && mousePxY >= closeY && mousePxY <= closeY + closeSize) {
            FluxSoundManager.playClick();
            screen.close();
            return true;
        }

        // HUD Editor Button
        float hudW = 110f * canvasScale;
        float hudH = closeSize;
        float hudX = closeX - hudW - 10f * canvasScale;
        float hudY = closeY;
        if (mousePxX >= hudX && mousePxX <= hudX + hudW && mousePxY >= hudY && mousePxY <= hudY + hudH) {
            screen.openHudEditor();
            return true;
        }

        // Category Tabs
        float headerDivY = modalY + 52f * canvasScale;
        float tabY = headerDivY + 10f * canvasScale;
        float tabH = 28f * canvasScale;
        float curTabX = modalX + 22f * canvasScale;

        String[] categories = FluxMenuScreen.CATEGORY_NAMES;
        for (int c = 0; c < categories.length; c++) {
            float txtW = getTextWidth(FONT_BUTTON, categories[c]);
            float tabW = txtW + 24f * canvasScale;
            if (mousePxX >= curTabX && mousePxX <= curTabX + tabW && mousePxY >= tabY && mousePxY <= tabY + tabH) {
                screen.setSelectedCategory(c);
                FluxSoundManager.playClick();
                return true;
            }
            curTabX += tabW + 8f * canvasScale;
        }

        // Search Capsule
        float searchW = 160f * canvasScale;
        float searchH = tabH;
        float searchX = modalX + modalW - 22f * canvasScale - searchW;
        float searchY = tabY;
        if (mousePxX >= searchX && mousePxX <= searchX + searchW && mousePxY >= searchY && mousePxY <= searchY + searchH) {
            screen.focusSearch();
            return true;
        }

        // Mod Cards
        float gridX = menuGridX;
        float gridY = menuGridY;
        float gridW = menuGridW;
        float gridH = menuGridH;

        if (mousePxX >= gridX && mousePxX <= gridX + gridW && mousePxY >= gridY && mousePxY <= gridY + gridH) {
            List<FluxMenuScreen.ModEntry> mods = screen.getFilteredMods();
            int numCols = menuNumCols;
            float cardGap = menuCardGap;
            float cardW = menuCardW;
            float cardH = menuCardH;
            float scroll = screen.getSmoothScroll() * canvasScale;

            for (int i = 0; i < mods.size(); i++) {
                FluxMenuScreen.ModEntry mod = mods.get(i);
                int r = i / numCols;
                int c = i % numCols;

                float cX = gridX + c * (cardW + cardGap);
                float cY = gridY + r * (cardH + cardGap) - scroll;

                if (mousePxX >= cX && mousePxX <= cX + cardW && mousePxY >= cY && mousePxY <= cY + cardH) {
                    float footerY = cY + cardH - 34f * canvasScale;

                    if (button == 1) {
                        screen.openSettings(mod.id);
                        return true;
                    }

                    if (button == 0) {
                        float optW = cardW - 68f * canvasScale;
                        float optH = 24f * canvasScale;
                        float optX = cX + 12f * canvasScale;
                        float optY = footerY;

                        if (mousePxX >= optX && mousePxX <= optX + optW && mousePxY >= optY && mousePxY <= optY + optH) {
                            screen.openSettings(mod.id);
                            return true;
                        }

                        boolean current = mod.getter.getAsBoolean();
                        boolean next = !current;
                        mod.setter.accept(next);
                        FluxConfigManager.save();
                        FluxSoundManager.playToggle(next);
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public static boolean handleMouseScroll(FluxMenuScreen screen, double dy) {
        if (!inited || failed) return false;
        float cur = screen.getTargetScroll();
        screen.setTargetScroll((float) Math.max(0.0, cur - dy * 36.0));
        return true;
    }

    // =========================================================================
    // 2. IN-GAME PAUSE MENU (GameMenuScreen) - Retinal Floating Luxury Pills
    // =========================================================================
    public static boolean renderPauseMenu(GameMenuScreen screen, double mousePxX, double mousePxY, float delta) {
        if (!beginFrame(mousePxX, mousePxY)) return false;

        try {
            Window w = MinecraftClient.getInstance().getWindow();
            int fbW = w.getFramebufferWidth();
            int fbH = w.getFramebufferHeight();
            float scale = (float) w.getScaleFactor();
            ImDrawList dl = getDrawList();

            // 1. Transparent subtle darkening over Minecraft 3D world
            dl.addRectFilled(0, 0, fbW, fbH, col(0x000000, 0.42f));

            float centerX = fbW / 2f;
            float centerY = fbH / 2f;

            // 2. Centered Crescent Logo & "GAME MENU" Header
            float logoSize = 44f * scale;
            float logoY = centerY - 130f * scale;
            drawIcon(dl, LOGO_TEXTURE, centerX - logoSize / 2f, logoY, logoSize, col(0xFFFFFF, 1.0f));

            drawTextCentered(dl, FONT_TITLE, centerX, logoY + logoSize + 8f * scale, col(0xFFFFFF, 0.98f), "GAME MENU");

            // 3. Uniform Floating Pills
            float btnW = 210f * scale;
            float btnH = 34f * scale;
            float btnX = centerX - btnW / 2f;
            float gap  = 9f * scale;
            float startY = centerY - 25f * scale;

            // Cache bounds for click handler
            pauseBtnResume[0] = btnX; pauseBtnResume[1] = startY;                pauseBtnResume[2] = btnW; pauseBtnResume[3] = btnH;
            pauseBtnFlux[0]   = btnX; pauseBtnFlux[1]   = startY + (btnH + gap); pauseBtnFlux[2]   = btnW; pauseBtnFlux[3]   = btnH;
            pauseBtnOpts[0]   = btnX; pauseBtnOpts[1]   = startY + (btnH + gap)*2; pauseBtnOpts[2] = btnW; pauseBtnOpts[3]   = btnH;
            pauseBtnQuit[0]   = btnX; pauseBtnQuit[1]   = startY + (btnH + gap)*3; pauseBtnQuit[2] = btnW; pauseBtnQuit[3]   = btnH;

            // Draw button helper
            drawPauseButton(dl, pauseBtnResume, "BACK TO GAME", mousePxX, mousePxY, true, scale);
            drawPauseButton(dl, pauseBtnFlux,   "FLUX SETTINGS", mousePxX, mousePxY, false, scale);
            drawPauseButton(dl, pauseBtnOpts,   "OPTIONS", mousePxX, mousePxY, false, scale);
            drawPauseButton(dl, pauseBtnQuit,   "DISCONNECT", mousePxX, mousePxY, false, scale);

            endFrame();
            return true;
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] Error during renderPauseMenu: " + t);
            endFrame();
            return false;
        }
    }

    private static void drawPauseButton(ImDrawList dl, float[] b, String label, double mx, double my, boolean primary, float scale) {
        float x = b[0], y = b[1], w = b[2], h = b[3];
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;

        cardShadow(dl, x, y, w, h, h / 2f, scale);

        int bg = primary
                ? (hov ? col(0x2563EB, 0.95f) : col(0x1D4ED8, 0.85f))
                : (hov ? col(0x1E293B, 0.92f) : col(0x0F172A, 0.72f));
        int border = primary
                ? col(0x60A5FA, hov ? 1.0f : 0.6f)
                : col(0xFFFFFF, hov ? 0.65f : 0.20f);

        drawPill(dl, x, y, w, h, bg, border, scale);

        int textCol = primary ? col(0xFFFFFF, 1.0f) : (hov ? col(0xFFFFFF, 1.0f) : col(0xE2E8F0, 0.95f));
        drawTextCentered(dl, FONT_BUTTON, x + w / 2f, y + (h - getFontSize(FONT_BUTTON)) / 2f, textCol, label);
    }

    public static boolean handlePauseMenuClick(GameMenuScreen screen, double mousePxX, double mousePxY) {
        if (!inited || failed) return false;
        MinecraftClient mc = MinecraftClient.getInstance();

        if (isInside(mousePxX, mousePxY, pauseBtnResume)) {
            FluxSoundManager.playClick();
            screen.close();
            return true;
        }
        if (isInside(mousePxX, mousePxY, pauseBtnFlux)) {
            FluxSoundManager.playOpen();
            mc.setScreen(new FluxMenuScreen(screen));
            return true;
        }
        if (isInside(mousePxX, mousePxY, pauseBtnOpts)) {
            FluxSoundManager.playClick();
            mc.setScreen(new OptionsScreen(screen, mc.options));
            return true;
        }
        if (isInside(mousePxX, mousePxY, pauseBtnQuit)) {
            FluxSoundManager.playClick();
            boolean isLocal = mc.isInSingleplayer();
            mc.disconnect(Text.literal("Disconnect"));
            TitleScreen titleScreen = new TitleScreen();
            if (isLocal) {
                mc.setScreen(titleScreen);
            } else {
                mc.setScreen(new net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen(titleScreen));
            }
            return true;
        }
        return false;
    }

    // =========================================================================
    // 2.5 MAIN MENU (TitleScreen) - Retinal Obsidian Stardust Vector Architecture
    // =========================================================================
    public static boolean renderMainMenu(TitleScreen screen, double mousePxX, double mousePxY, float delta) {
        if (!beginFrame(mousePxX, mousePxY)) return false;

        try {
            Window w = MinecraftClient.getInstance().getWindow();
            int fbW = w.getFramebufferWidth();
            int fbH = w.getFramebufferHeight();
            float scale = (float) w.getScaleFactor();
            ImDrawList dl = getDrawList();

            // 1. Deep Obsidian Void
            dl.addRectFilled(0, 0, fbW, fbH, col(0x050608, 1.0f));

            // 2. Cinematic Vignette
            dl.addRectFilledMultiColor(0, 0, fbW, 110f * scale, col(0x000000, 0.70f), col(0x000000, 0.70f), col(0x000000, 0f), col(0x000000, 0f));
            dl.addRectFilledMultiColor(0, fbH - 120f * scale, fbW, fbH, col(0x000000, 0f), col(0x000000, 0f), col(0x000000, 0.80f), col(0x000000, 0.80f));

            float centerX = fbW / 2f;
            float centerY = fbH / 2f;

            // 3. Centered Glowing Crescent Logo & Title
            float logoSize = 54f * scale;
            float logoY = centerY - 150f * scale;
            drawIcon(dl, LOGO_TEXTURE, centerX - logoSize / 2f, logoY, logoSize, col(0xFFFFFF, 1.0f));

            drawTextCentered(dl, FONT_TITLE, centerX, logoY + logoSize + 10f * scale, col(0xFFFFFF, 0.98f), "FLUX CLIENT");

            // 4. Uniform Floating Luxury Pills
            float btnW = 224f * scale;
            float btnH = 34f * scale;
            float btnX = centerX - btnW / 2f;
            float gap  = 8f * scale;
            float startY = centerY - 32f * scale;

            titleBtnSP[0]   = btnX; titleBtnSP[1]   = startY;                  titleBtnSP[2]   = btnW; titleBtnSP[3]   = btnH;
            titleBtnMP[0]   = btnX; titleBtnMP[1]   = startY + (btnH + gap);   titleBtnMP[2]   = btnW; titleBtnMP[3]   = btnH;
            titleBtnFlux[0] = btnX; titleBtnFlux[1] = startY + (btnH + gap)*2; titleBtnFlux[2] = btnW; titleBtnFlux[3] = btnH;

            // Dock for Options & Quit
            float dockH = 30f * scale;
            float dockW = (btnW - gap) / 2f;
            float dockY = startY + (btnH + gap) * 3 + 2f * scale;

            titleBtnOpts[0] = btnX;              titleBtnOpts[1] = dockY; titleBtnOpts[2] = dockW; titleBtnOpts[3] = dockH;
            titleBtnQuit[0] = btnX + dockW + gap; titleBtnQuit[1] = dockY; titleBtnQuit[2] = dockW; titleBtnQuit[3] = dockH;

            drawTitleButton(dl, titleBtnSP,   "SINGLEPLAYER",  mousePxX, mousePxY, true,  scale);
            drawTitleButton(dl, titleBtnMP,   "MULTIPLAYER",   mousePxX, mousePxY, false, scale);
            drawTitleButton(dl, titleBtnFlux, "FLUX SETTINGS", mousePxX, mousePxY, false, scale);
            drawTitleButton(dl, titleBtnOpts, "OPTIONS",       mousePxX, mousePxY, false, scale);
            drawTitleButton(dl, titleBtnQuit, "QUIT",          mousePxX, mousePxY, false, scale);



            endFrame();
            return true;
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] Error during renderMainMenu: " + t);
            endFrame();
            return false;
        }
    }

    private static void drawTitleButton(ImDrawList dl, float[] b, String label, double mx, double my, boolean primary, float scale) {
        float x = b[0], y = b[1], w = b[2], h = b[3];
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;

        cardShadow(dl, x, y, w, h, h / 2f, scale);

        int bg = primary
                ? (hov ? col(0x2563EB, 0.95f) : col(0x1D4ED8, 0.88f))
                : (hov ? col(0x1E293B, 0.92f) : col(0x0F172A, 0.72f));
        int border = primary
                ? col(0x60A5FA, hov ? 1.0f : 0.65f)
                : col(0xFFFFFF, hov ? 0.65f : 0.20f);

        drawPill(dl, x, y, w, h, bg, border, scale);

        int textCol = primary ? col(0xFFFFFF, 1.0f) : (hov ? col(0xFFFFFF, 1.0f) : col(0xE2E8F0, 0.95f));
        drawTextCentered(dl, FONT_BUTTON, x + w / 2f, y + (h - getFontSize(FONT_BUTTON)) / 2f, textCol, label);
    }

    public static boolean handleMainMenuClick(TitleScreen screen, double mousePxX, double mousePxY) {
        if (!inited || failed) return false;
        MinecraftClient mc = MinecraftClient.getInstance();

        if (isInside(mousePxX, mousePxY, titleBtnSP)) {
            FluxSoundManager.playClick();
            mc.setScreen(new SelectWorldScreen(screen));
            return true;
        }
        if (isInside(mousePxX, mousePxY, titleBtnMP)) {
            FluxSoundManager.playClick();
            mc.setScreen(new MultiplayerScreen(screen));
            return true;
        }
        if (isInside(mousePxX, mousePxY, titleBtnFlux)) {
            FluxSoundManager.playOpen();
            mc.setScreen(new FluxMenuScreen(screen));
            return true;
        }
        if (isInside(mousePxX, mousePxY, titleBtnOpts)) {
            FluxSoundManager.playClick();
            mc.setScreen(new OptionsScreen(screen, mc.options));
            return true;
        }
        if (isInside(mousePxX, mousePxY, titleBtnQuit)) {
            FluxSoundManager.playClick();
            mc.scheduleStop();
            return true;
        }
        return false;
    }

    private static boolean isInside(double mx, double my, float[] b) {
        return mx >= b[0] && mx <= b[0] + b[2] && my >= b[1] && my <= b[1] + b[3];
    }

    // =========================================================================
    // 3. STARTUP LOADING SCREEN (SplashOverlay) - Retinal Obsidian Glass Bar
    // =========================================================================
    public static boolean renderLoadingScreen(float progress, float fadeOutAlpha) {
        if (!beginFrame(0, 0)) return false;

        try {
            Window w = MinecraftClient.getInstance().getWindow();
            int fbW = w.getFramebufferWidth();
            int fbH = w.getFramebufferHeight();
            float scale = (float) w.getScaleFactor();
            ImDrawList dl = getDrawList();

            // 1. Solid obsidian void #050608 with smooth fade
            dl.addRectFilled(0, 0, fbW, fbH, col(0x050608, fadeOutAlpha));

            float centerX = fbW / 2f;
            float centerY = fbH / 2f;

            // 2. Centered Kinetic Crescent Logo
            float logoSize = 64f * scale;
            float logoX = centerX - logoSize / 2f;
            float logoY = centerY - 52f * scale;
            drawIcon(dl, LOGO_TEXTURE, logoX, logoY, logoSize, col(0xFFFFFF, fadeOutAlpha));

            // 3. Header Branding Typography
            drawTextCentered(dl, FONT_TITLE, centerX, logoY + logoSize + 12f * scale, col(0xFFFFFF, fadeOutAlpha), "FLUX CLIENT");

            // 4. Smooth Lunar-Grade Obsidian Glass Progress Bar
            float barW = 280f * scale;
            float barH = 10f * scale;
            float barX = centerX - barW / 2f;
            float barY = logoY + logoSize + 40f * scale;

            // 7-pass Gaussian glow under progress bar
            shadow(dl, barX, barY, barW, barH, barH / 2f, scale);

            // Track
            dl.addRectFilled(barX, barY, barX + barW, barY + barH, col(0x101524, 0.85f * fadeOutAlpha), barH / 2f);
            dl.addRect(barX, barY, barX + barW, barY + barH, col(0xFFFFFF, 0.22f * fadeOutAlpha), barH / 2f, 0, 1.0f);

            // Animated progressive fill
            float pClamped = Math.max(0.02f, Math.min(1.0f, progress));
            float fillW = barW * pClamped;
            dl.addRectFilled(barX, barY, barX + fillW, barY + barH, col(0xFFFFFF, 0.95f * fadeOutAlpha), barH / 2f);

            // Subtitle status
            int percent = Math.min(100, Math.max(0, (int) (progress * 100)));
            String status = percent < 100 ? "Loading Flux Client (" + percent + "%)" : "Ready";
            drawTextCentered(dl, FONT_SMALL, centerX, barY + barH + 10f * scale, col(0x94A3B8, 0.85f * fadeOutAlpha), status);

            endFrame();
            return true;
        } catch (Throwable t) {
            System.err.println("[FluxVectorEngine] Error during renderLoadingScreen: " + t);
            endFrame();
            return false;
        }
    }

    // =========================================================================
    // 4. IN-GAME HUD BADGES - Retinal Subpixel AA Cyber-Glass Pills
    // =========================================================================
    public static boolean renderHudBadge(float x, float y, float w, float h, String text, int textColor, Identifier icon, float scale) {
        ImDrawList dl = getDrawList();
        if (dl == null) return false;

        float r = h / 2f;

        // Ambient shadow
        cardShadow(dl, x, y, w, h, r, scale);

        // Cyber glass body
        dl.addRectFilled(x, y, x + w, y + h, col(0x070912, 0.78f), r);
        gradient(dl, x, y, w, h, r, 0x16FFFFFF, 0x02FFFFFF, scale);
        dl.addRect(x, y, x + w, y + h, col(0xFFFFFF, 0.24f), r, 0, 1.0f);

        // Icon if provided
        float textStartX = x + 10f * scale;
        if (icon != null) {
            float iconSize = h - 6f * scale;
            drawIcon(dl, icon, x + 5f * scale, y + 3f * scale, iconSize, col(0xFFFFFF, 1.0f));
            textStartX += iconSize + 3f * scale;
        }

        // TrueType Text
        drawText(dl, FONT_HUD, textStartX, y + (h - getFontSize(FONT_HUD)) / 2f, col(textColor), text);
        return true;
    }

    public static int lerpColor(int a, int b, float t) {
        float f = Math.max(0f, Math.min(1f, t));
        int aA = (a >>> 24) & 0xFF, aR = (a >>> 16) & 0xFF, aG = (a >>> 8) & 0xFF, aB = a & 0xFF;
        int bA = (b >>> 24) & 0xFF, bR = (b >>> 16) & 0xFF, bG = (b >>> 8) & 0xFF, bB = b & 0xFF;
        int rA = Math.round(aA + (bA - aA) * f);
        int rR = Math.round(aR + (bR - aR) * f);
        int rG = Math.round(aG + (bG - aG) * f);
        int rB = Math.round(aB + (bB - aB) * f);
        return (rA << 24) | (rR << 16) | (rG << 8) | rB;
    }
}
