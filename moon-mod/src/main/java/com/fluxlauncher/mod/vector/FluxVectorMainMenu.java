package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.realms.gui.screen.RealmsMainScreen;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Premium Monochrome Native Main Menu for Flux Client.
 * Matches the official design mockup:
 * - Centered Flux crescent emblem with sharp bold branding typography and v2.0.0 badge
 * - Vertically stacked rounded buttons: Singleplayer, Multiplayer, Minecraft Realms, Flux Settings
 * - Side-by-side Options... and Quit Game buttons
 * - Top-left user avatar and username chip with dropdown indicator
 * - Top-right utility icon dock (Notifications, Updates, Settings)
 * - Bottom-left Minecraft version/mod loader and bottom-right Flux branding
 * - Consistent monochrome Lucide-style iconography and smooth frame-time-independent easing
 */
public final class FluxVectorMainMenu {
    private FluxVectorMainMenu() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");
    private static final Identifier MENU_BG_TEXTURE = Identifier.of("fluxmod", "textures/gui/moon_menu_bg.png");
    private static final Identifier MOTE_TEXTURE = Identifier.of("fluxmod", "textures/gui/moon_mote.png");

    private static float animOpen = 0f;
    private static final long START_NANOS = System.nanoTime();
    private static float time = 0f;

    // Button hover animation states (140-180ms ease-out cubic)
    private static float hoverSp = 0f;
    private static float hoverMp = 0f;
    private static float hoverRealms = 0f;
    private static float hoverFlux = 0f;
    private static float hoverOpt = 0f;
    private static float hoverQuit = 0f;
    private static float hoverBell = 0f;
    private static float hoverDownload = 0f;
    private static float hoverGear = 0f;
    private static float hoverMods = 0f;
    private static float hoverUser = 0f;
    private static float hoverCos = 0f;

    // Button pressed animation states (70-90ms tactile feedback)
    private static float pressSp = 0f;
    private static float pressMp = 0f;
    private static float pressRealms = 0f;
    private static float pressFlux = 0f;
    private static float pressOpt = 0f;
    private static float pressQuit = 0f;
    private static float pressBell = 0f;
    private static float pressDownload = 0f;
    private static float pressGear = 0f;
    private static float pressMods = 0f;
    private static float pressUser = 0f;
    private static float pressCos = 0f;
    private static float menuPlayerYaw = 18f;
    private static float menuPlayerPitch = 4f;

    // Top-bar popovers: 0=none, 1=profile, 2=notifications, 3=updates
    private static int activePopover = 0;
    private static net.minecraft.client.gui.screen.Screen lastScreen = null;
    private static boolean justOpened = false;

    public static Runnable pendingAction;

    public static boolean hasMenuBackdropTexture() {
        return FluxTextureHelper.getSmoothTextureId(MENU_BG_TEXTURE) != 0;
    }

    public static void render(float dt, int fbW, int fbH, double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(mc.currentScreen instanceof TitleScreen)) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        if (lastScreen != mc.currentScreen) {
            lastScreen = mc.currentScreen;
            animOpen = 0f;
            justOpened = true;
            activePopover = 0;
            pendingAction = null;
        }

        time += dt;
        if (justOpened) {
            justOpened = false;
        } else {
            animOpen = FluxMenuMotion.stepValue(animOpen, 1f, dt, 14f);
        }

        // Coordinate space: full physical monitor framebuffer
        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        animPivotX = -1f;
        animPivotY = -1f;
        gAlpha = 1f;

        float mx = (float) mouseX;
        float my = (float) mouseY;

        // Responsive scaling following Minecraft's GUI scale
        float guiScale = (float) mc.getWindow().getScaleFactor();
        float uiScale = computeUiScale(fbW, fbH, guiScale);

        // 1. Soft frosted blur over the Moon Client night landscape (gentle breeze drift + wind)
        renderMenuBackdrop(fbW, fbH, blurTex, uiScale, 0f);
        float easedOpen = easeOutCubic(clamp01(animOpen));
        animPivotX = fbW * 0.5f;
        animPivotY = fbH * 0.5f;
        animScale = 0.96f + 0.04f * easedOpen;
        animDY = (1f - easedOpen) * 14f * uiScale;
        gAlpha = clamp01(0.25f + 0.75f * easedOpen);
        float centerX = fbW / 2f;
        float centerY = fbH / 2f;

        float savedFontScale = hudFontScale;
        hudFontScale = uiScale;
        try {
            boolean whOpen = FluxVectorWorldHost.isOpen();
            float effMx = whOpen ? -9999f : mx;
            float effMy = whOpen ? -9999f : my;

            // 2. Top-Left Player Chip (Avatar + Username + "Flux User" + Chevron)
            renderUserChip(mc, effMx, effMy, dt, uiScale);
            FluxVectorWorldHost.renderTriggerPill(24f * uiScale, 70f * uiScale, 32f * uiScale, effMx, effMy, dt, uiScale, false);

            // 3. Top-Right Utility Actions (Bell, Updates/Download, Settings Gear)
            renderTopRightDock(mc, effMx, effMy, dt, fbW, uiScale);

            // 4. Center Branding: Flux Crescent Logo, "FLUX CLIENT", and "v2.0.0" Badge
            renderBranding(centerX, centerY, uiScale);

            // 5. Center Action Buttons
            renderCenterButtons(mc, effMx, effMy, dt, centerX, centerY, fbW, fbH, uiScale);

            // 5b. Right-Side Interactive Player Preview + Cosmetics Button
            renderRightPlayerShowcase(effMx, effMy, dt, fbW, fbH, uiScale);

            // 6. Top-bar Smoked Glass Popover (if open)
            renderActivePopover(mc, effMx, effMy, fbW, uiScale);

            // 7. Built-in Local Multiplayer (World Host) Modal
            FluxVectorWorldHost.renderModal(dt, fbW, fbH, mx, my, uiScale);
        } finally {
            hudFontScale = savedFontScale;
            animPivotX = -1f;
            animPivotY = -1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = 1f;
        }
    }

    public static float getSharedTime() {
        return (System.nanoTime() - START_NANOS) / 1_000_000_000f;
    }

    public static void renderMenuBackdrop(int fbW, int fbH, int fallbackBlurTex, float uiScale, float extraDt) {
        time = getSharedTime();
        float u0 = 0f, v0 = 0f;
        float u1 = 1f, v1 = 1f;
        int bgTex = FluxTextureHelper.getSmoothTextureId(MENU_BG_TEXTURE);
        int blurredBg = (bgTex != 0) ? FluxBackdropBlur.renderTexture(bgTex, fbW, fbH, 3.8f) : 0;
        if (dl != null && blurredBg != 0) {
            dl.addImage((long) blurredBg, 0, 0, fbW, fbH, u0, v0, u1, v1, col(WHITE));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.025f, 0.34f * gAlpha});
        } else if (dl != null && bgTex != 0) {
            dl.addImage((long) bgTex, 0, 0, fbW, fbH, u0, v0, u1, v1, col(WHITE));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.025f, 0.45f * gAlpha});
        } else if (dl != null && fallbackBlurTex != 0) {
            dl.addImage((long) fallbackBlurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(WHITE));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.45f * gAlpha});
        } else {
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.85f * gAlpha});
        }
        renderWindEffects(fbW, fbH, uiScale);
    }

    public static void renderMenuWindGui(net.minecraft.client.gui.DrawContext context, int guiW, int guiH) {
        if (context == null || guiW <= 0 || guiH <= 0) return;
        float t = getSharedTime();
        float s = Math.max(0.75f, guiH / 540f);

        for (int i = 0; i < 8; i++) {
            float seed = i * 1.731f;
            float speed = (28f + (i % 4) * 12f) * s;
            float wispW = (100f + (i % 3) * 50f) * s;
            float wispH = Math.max(1f, (1.4f + (i % 2) * 0.8f) * s);
            float span = guiW + wispW * 2f;
            float px = ((t * speed + seed * 180f) % span) - wispW;
            float baseY = guiH * (0.14f + ((i * 0.113f) % 0.72f));
            float py = baseY + (float) Math.sin(t * (0.55f + (i % 3) * 0.18f) + seed) * 10f * s;
            int a = Math.max(4, Math.min(24, Math.round((0.032f + 0.018f * (float) Math.sin(t * 0.8f + seed)) * 255f)));
            int col = (a << 24) | 0xC8DCFF;
            context.fill(Math.round(px), Math.round(py), Math.round(px + wispW), Math.round(py + wispH), col);
        }

        for (int i = 0; i < 46; i++) {
            float s1 = ((i * 73 + 19) % 100) / 100f;
            float s2 = ((i * 41 + 7) % 100) / 100f;
            float s3 = ((i * 29 + 11) % 100) / 100f;
            float gust = 1.0f + 0.30f * (float) Math.sin(t * 0.45f + s1 * 6.28f);
            float vx = (18f + s1 * 38f) * s * gust;
            float spanX = guiW + 40f * s;
            float px = ((t * vx + s2 * spanX) % spanX) - 20f * s;
            float baseY = s3 * guiH;
            float wave = (float) Math.sin(t * (0.9f + s1 * 1.1f) + s2 * 12f) * (8f + s1 * 12f) * s;
            float driftY = -(t * (3.5f + s2 * 5.5f) * s) % guiH;
            float py = (baseY + driftY + wave + guiH) % guiH;

            float pulse = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(t * 1.8f + i));
            boolean warmEmber = (i % 5 == 0) && (py > guiH * 0.42f);
            int rgb = warmEmber ? 0xFFD98C : 0xEBF5FF;
            int coreA = Math.max(40, Math.min(220, Math.round((warmEmber ? 0.85f : 0.78f) * pulse * 255f)));
            int size = Math.max(4, Math.round((2.6f + s1 * 3.0f) * s));
            int half = size / 2;
            int x0 = Math.round(px) - half;
            int y0 = Math.round(py) - half;
            context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, MOTE_TEXTURE, x0, y0, 0f, 0f, size, size, size, size, size, size, (coreA << 24) | rgb);
        }
    }

    private static void renderWindEffects(int fbW, int fbH, float uiScale) {
        if (fbW <= 0 || fbH <= 0) return;

        // Soft drifting wind/mist wisps across the valley
        for (int i = 0; i < 8; i++) {
            float seed = i * 1.731f;
            float speed = (48f + (i % 4) * 22f) * uiScale;
            float wispW = (180f + (i % 3) * 95f) * uiScale;
            float wispH = (2.2f + (i % 2) * 1.4f) * uiScale;
            float span = fbW + wispW * 2f;
            float px = ((time * speed + seed * 310f) % span) - wispW;
            float baseY = fbH * (0.14f + ((i * 0.113f) % 0.72f));
            float py = baseY + (float) Math.sin(time * (0.55f + (i % 3) * 0.18f) + seed) * 18f * uiScale;
            float fade = 0.032f + 0.018f * (float) Math.sin(time * 0.8f + seed);
            fillRect(px, py, wispW, wispH, wispH * 0.5f, new float[]{0.78f, 0.86f, 1.0f, fade * gAlpha});
        }

        // Wind-blown moonlight dust motes & warm lantern embers
        for (int i = 0; i < 46; i++) {
            float s1 = ((i * 73 + 19) % 100) / 100f;
            float s2 = ((i * 41 + 7) % 100) / 100f;
            float s3 = ((i * 29 + 11) % 100) / 100f;
            float gust = 1.0f + 0.30f * (float) Math.sin(time * 0.45f + s1 * 6.28f);
            float vx = (32f + s1 * 68f) * uiScale * gust;
            float spanX = fbW + 80f * uiScale;
            float px = ((time * vx + s2 * spanX) % spanX) - 40f * uiScale;

            float baseY = s3 * fbH;
            float wave = (float) Math.sin(time * (0.9f + s1 * 1.1f) + s2 * 12f) * (14f + s1 * 22f) * uiScale;
            float driftY = -(time * (6f + s2 * 10f) * uiScale) % fbH;
            float py = (baseY + driftY + wave + fbH) % fbH;

            float r = (1.1f + s1 * 1.7f) * uiScale;
            float pulse = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(time * 1.8f + i));
            boolean warmEmber = (i % 5 == 0) && (py > fbH * 0.42f);
            float[] glowCol = warmEmber
                    ? new float[]{1.0f, 0.72f, 0.34f, 0.14f * pulse * gAlpha}
                    : new float[]{0.80f, 0.88f, 1.0f, 0.12f * pulse * gAlpha};
            float[] coreCol = warmEmber
                    ? new float[]{1.0f, 0.85f, 0.55f, 0.55f * pulse * gAlpha}
                    : new float[]{0.92f, 0.96f, 1.0f, 0.48f * pulse * gAlpha};

            circleFilled(px, py, r * 2.4f, glowCol);
            circleFilled(px, py, r, coreCol);
        }
    }

    private static void renderUserChip(MinecraftClient mc, float mx, float my, float dt, float uiScale) {
        float chipX = 24f * uiScale;
        float chipY = 20f * uiScale;
        float chipH = 42f * uiScale;

        String username = mc.getSession() != null && mc.getSession().getUsername() != null
                ? mc.getSession().getUsername() : "Moon User";

        float[] uSz = textSize(username, 4);
        float[] rSz = textSize("Moon User", 4);
        float textMaxW = Math.max(uSz[0], rSz[0]);
        float chipW = Math.max(160f * uiScale, 48f * uiScale + textMaxW + 28f * uiScale);

        boolean hov = mx >= chipX && mx <= chipX + chipW && my >= chipY && my <= chipY + chipH;
        boolean isDown = FluxVectorInput.down;
        hoverUser = smooth(hoverUser, hov ? 1f : 0f, dt, 18f);
        pressUser = smooth(pressUser, (hov && isDown) ? 1f : 0f, dt, 32f);

        drawGlassSurface(chipX, chipY, chipW, chipH, RADIUS_BUTTON + 2f, hoverUser, pressUser);

        // Player Head Avatar
        float avSize = 28f * uiScale;
        float avX = chipX + 7f * uiScale;
        float avY = chipY + (chipH - avSize) / 2f;

        drawPlayerAvatar(mc, avX, avY, avSize);

        // Username and Role
        text(username, avX + avSize + 8f * uiScale, avY + 1f * uiScale, 4, COLOR_TEXT_PRIMARY);
        text("Moon User", avX + avSize + 8f * uiScale, avY + 14f * uiScale, 4, COLOR_TEXT_MUTED);

        // Dropdown Chevron
        float chevX = chipX + chipW - 16f * uiScale;
        float chevY = chipY + chipH / 2f;
        drawChevronDown(chevX, chevY, 4f * uiScale, COLOR_TEXT_MUTED);

        if (FluxVectorInput.clicked && hov) {
            FluxVectorInput.playClick();
            activePopover = (activePopover == 1) ? 0 : 1;
        }
    }

    public static void drawPlayerAvatar(MinecraftClient mc, float x, float y, float size) {
        fillRect(x, y, size, size, 4f, COLOR_SURFACE_SEC);
        strokeRect(x, y, size, size, 4f, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));

        if (mc.player != null) {
            try {
                SkinTextures st = mc.player.getSkin();
                if (st != null && st.body() != null && st.body().id() != null) {
                    int texId = FluxTextureHelper.getPixelTextureId(st.body().id());
                    if (texId != 0 && dl != null) {
                        float[] p1 = pt(x, y), p2 = pt(x + size, y + size);
                        dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.125f, 0.125f, 0.25f, 0.25f, col(WHITE), 4f);
                        dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.625f, 0.125f, 0.75f, 0.25f, col(WHITE), 4f);
                        return;
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (com.fluxlauncher.mod.feature.FluxSkinManager.hasCustomSkin()) {
            try {
                SkinTextures custom = com.fluxlauncher.mod.feature.FluxSkinManager.getCustomSkin();
                if (custom != null && custom.body() != null && custom.body().id() != null) {
                    int texId = FluxTextureHelper.getPixelTextureId(custom.body().id());
                    if (texId != 0 && dl != null) {
                        float[] p1 = pt(x, y), p2 = pt(x + size, y + size);
                        dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.125f, 0.125f, 0.25f, 0.25f, col(WHITE), 4f);
                        dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.625f, 0.125f, 0.75f, 0.25f, col(WHITE), 4f);
                        return;
                    }
                }
            } catch (Throwable ignored) {}
        }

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
                    float[] p1 = pt(x, y), p2 = pt(x + size, y + size);
                    dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.125f, 0.125f, 0.25f, 0.25f, col(WHITE), 4f);
                    dl.addImageRounded((long) texId, p1[0], p1[1], p2[0], p2[1], 0.625f, 0.125f, 0.75f, 0.25f, col(WHITE), 4f);
                    return;
                }
            }
        } catch (Throwable ignored) {}

        // Clean, elegant monochrome user avatar icon (no magenta missing texture boxes)
        float cx = x + size / 2f;
        float cy = y + size / 2f;
        drawUsersIcon(cx, cy, size * 0.72f, COLOR_TEXT_SECONDARY);
    }

    private static void renderTopRightDock(MinecraftClient mc, float mx, float my, float dt, int fbW, float uiScale) {
        float btnSize = 34f * uiScale;
        float b3X = fbW - 24f * uiScale - btnSize;
        float btnY = 20f * uiScale;
        boolean isDown = FluxVectorInput.down;

        // Settings (Gear)
        boolean hovGear = mx >= b3X && mx <= b3X + btnSize && my >= btnY && my <= btnY + btnSize;
        hoverGear = smooth(hoverGear, hovGear ? 1f : 0f, dt, 18f);
        pressGear = smooth(pressGear, (hovGear && isDown) ? 1f : 0f, dt, 32f);
        drawIconButton(b3X, btnY, btnSize, hoverGear, pressGear);
        drawGearIcon(b3X + btnSize / 2f, btnY + btnSize / 2f, 14f * uiScale, lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, easeOutCubic(hoverGear)));
        if (FluxVectorInput.clicked && hovGear) {
            FluxVectorInput.playOpen();
            activePopover = 0;
            pendingAction = FluxVectorOverlay::open;
        }

        // Mod Menu button (if Mod Menu is installed)
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) {
            float modsW = 78f * uiScale;
            float modsX = b3X - 10f * uiScale - modsW;
            boolean hovMods = mx >= modsX && mx <= modsX + modsW && my >= btnY && my <= btnY + btnSize;
            hoverMods = smooth(hoverMods, hovMods ? 1f : 0f, dt, 18f);
            pressMods = smooth(pressMods, (hovMods && isDown) ? 1f : 0f, dt, 32f);
            drawGlassButton(modsX, btnY, modsW, btnSize, "Mods", hoverMods, pressMods, true, uiScale);
            if (FluxVectorInput.clicked && hovMods) {
                FluxVectorInput.playOpen();
                activePopover = 0;
                pendingAction = () -> {
                    try {
                        Class<?> cls = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
                        net.minecraft.client.gui.screen.Screen s = (net.minecraft.client.gui.screen.Screen)
                                cls.getConstructor(net.minecraft.client.gui.screen.Screen.class).newInstance(mc.currentScreen);
                        mc.setScreen(s);
                    } catch (Throwable ignored) {}
                };
            }
        }
    }

    private static void renderActivePopover(MinecraftClient mc, float mx, float my, int fbW, float uiScale) {
        if (activePopover != 1) return;

        float popW = 220f * uiScale;
        float popH = 104f * uiScale;
        float popX = 24f * uiScale;
        float popY = 66f * uiScale;

        drawGlassSurface(popX, popY, popW, popH, 8f * uiScale, 0f, 0f);

        String user = (mc.getSession() != null && mc.getSession().getUsername() != null)
                ? mc.getSession().getUsername() : "Moon User";
        text("Account Profile", popX + 14f * uiScale, popY + 12f * uiScale, 4, COLOR_TEXT_MUTED);
        text(user, popX + 14f * uiScale, popY + 30f * uiScale, 5, COLOR_TEXT_PRIMARY);
        text("Status: Active Session", popX + 14f * uiScale, popY + 48f * uiScale, 4, GREEN);

        float bx = popX + 14f * uiScale, by = popY + popH - 34f * uiScale;
        float bw = popW - 28f * uiScale, bh = 24f * uiScale;
        boolean hov = mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
        drawGlassButton(bx, by, bw, bh, "Open Moon Settings", hov ? 1f : 0f, (hov && FluxVectorInput.down) ? 1f : 0f, true, uiScale);
        if (FluxVectorInput.clicked && hov) {
            FluxVectorInput.playOpen();
            activePopover = 0;
            pendingAction = FluxVectorOverlay::open;
        }

        // Close popover if user clicked outside both popover and top bar
        if (FluxVectorInput.clicked && my > 64f * uiScale && (mx < popX || mx > popX + popW || my > popY + popH)) {
            activePopover = 0;
        }
    }

    private static void drawIconButton(float x, float y, float size, float hovAnim, float pressAnim) {
        drawGlassIconButton(x, y, size, hovAnim, pressAnim);
    }

    private static void drawIconButton(float x, float y, float size, float hovAnim) {
        drawGlassIconButton(x, y, size, hovAnim, 0f);
    }

    private static void renderBranding(float centerX, float centerY, float uiScale) {
        // Original Flux Crescent Emblem
        int logoTex = FluxTextureHelper.getSmoothTextureId(LOGO_TEXTURE);
        float logoSize = 70f * uiScale;
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            float ly = centerY - 178f * uiScale;
            dl.addImage((long) logoTex, lx, ly, lx + logoSize, ly + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        // "MOON CLIENT" Title Typography
        float[] titleSz = textSize("MOON CLIENT", 8);
        text("MOON CLIENT", centerX - titleSz[0] / 2f, centerY - 102f * uiScale, 8, COLOR_TEXT_PRIMARY);

        // Subtitle Version Badge: "v3.2.0"
        String versionStr = "v3.2.0";
        float[] verSz = textSize(versionStr, 4);
        float pillW = verSz[0] + 18f * uiScale;
        float pillH = 20f * uiScale;
        float pillX = centerX - pillW / 2f;
        float pillY = centerY - 60f * uiScale;

        fillRect(pillX, pillY, pillW, pillH, pillH / 2f, COLOR_INPUT);
        strokeRect(pillX, pillY, pillW, pillH, pillH / 2f, 1.0f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
        textBox(versionStr, pillX, pillY, pillW, pillH, 4, COLOR_TEXT_SECONDARY, true, true);
    }

    private static void renderCenterButtons(MinecraftClient mc, float mx, float my, float dt,
                                            float centerX, float centerY, int fbW, int fbH, float uiScale) {
        float btnW = Math.min(fbW - 48f, 264f * uiScale);
        float btnH = 40f * uiScale;
        float btnX = centerX - btnW / 2f;
        float startY = centerY - 26f * uiScale;
        float gap = 8f * uiScale;
        boolean isDown = FluxVectorInput.down;

        // Button 1: SINGLEPLAYER
        boolean hovSp = mx >= btnX && mx <= btnX + btnW && my >= startY && my <= startY + btnH;
        hoverSp = smooth(hoverSp, hovSp ? 1f : 0f, dt, 18f);
        pressSp = smooth(pressSp, (hovSp && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(btnX, startY, btnW, btnH, "Singleplayer", hoverSp, pressSp, 0, uiScale);
        if (FluxVectorInput.clicked && hovSp) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new SelectWorldScreen(mc.currentScreen));
        }

        // Button 2: MULTIPLAYER
        float sp2Y = startY + btnH + gap;
        boolean hovMp = mx >= btnX && mx <= btnX + btnW && my >= sp2Y && my <= sp2Y + btnH;
        hoverMp = smooth(hoverMp, hovMp ? 1f : 0f, dt, 18f);
        pressMp = smooth(pressMp, (hovMp && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(btnX, sp2Y, btnW, btnH, "Multiplayer", hoverMp, pressMp, 1, uiScale);
        if (FluxVectorInput.clicked && hovMp) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new MultiplayerScreen(mc.currentScreen));
        }

        // Button 3: MINECRAFT REALMS
        float sp3Y = sp2Y + btnH + gap;
        boolean hovRealms = mx >= btnX && mx <= btnX + btnW && my >= sp3Y && my <= sp3Y + btnH;
        hoverRealms = smooth(hoverRealms, hovRealms ? 1f : 0f, dt, 18f);
        pressRealms = smooth(pressRealms, (hovRealms && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(btnX, sp3Y, btnW, btnH, "Minecraft Realms", hoverRealms, pressRealms, 2, uiScale);
        if (FluxVectorInput.clicked && hovRealms) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new RealmsMainScreen(mc.currentScreen));
        }

        // Button 4: MOON SETTINGS
        float sp4Y = sp3Y + btnH + gap;
        boolean hovFlux = mx >= btnX && mx <= btnX + btnW && my >= sp4Y && my <= sp4Y + btnH;
        hoverFlux = smooth(hoverFlux, hovFlux ? 1f : 0f, dt, 18f);
        pressFlux = smooth(pressFlux, (hovFlux && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(btnX, sp4Y, btnW, btnH, "Moon Settings", hoverFlux, pressFlux, 3, uiScale);
        if (FluxVectorInput.clicked && hovFlux) {
            FluxVectorInput.playOpen();
            pendingAction = FluxVectorOverlay::open;
        }

        // Side-by-side Row: Options... and Quit Game
        float dockY = sp4Y + btnH + gap;
        float dockGap = 8f * uiScale;
        float dockBtnW = (btnW - dockGap) / 2f;
        float dockX1 = btnX;
        float dockX2 = btnX + dockBtnW + dockGap;

        // Button 5: OPTIONS...
        boolean hovOpt = mx >= dockX1 && mx <= dockX1 + dockBtnW && my >= dockY && my <= dockY + btnH;
        hoverOpt = smooth(hoverOpt, hovOpt ? 1f : 0f, dt, 18f);
        pressOpt = smooth(pressOpt, (hovOpt && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(dockX1, dockY, dockBtnW, btnH, "Options...", hoverOpt, pressOpt, 4, uiScale);
        if (FluxVectorInput.clicked && hovOpt) {
            FluxVectorInput.playClick();
            pendingAction = () -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
        }

        // Button 6: QUIT GAME
        boolean hovQuit = mx >= dockX2 && mx <= dockX2 + dockBtnW && my >= dockY && my <= dockY + btnH;
        hoverQuit = smooth(hoverQuit, hovQuit ? 1f : 0f, dt, 18f);
        pressQuit = smooth(pressQuit, (hovQuit && isDown) ? 1f : 0f, dt, 32f);
        drawMenuButton(dockX2, dockY, dockBtnW, btnH, "Quit Game", hoverQuit, pressQuit, 5, uiScale,
                new float[]{0.88f, 0.44f, 0.44f, 1.0f}, new float[]{0.98f, 0.30f, 0.30f, 1.0f});
        if (FluxVectorInput.clicked && hovQuit) {
            FluxVectorInput.playClick();
            pendingAction = mc::scheduleStop;
        }
    }

    private static void renderRightPlayerShowcase(float mx, float my, float dt, int fbW, int fbH, float uiScale) {
        if (fbW < 720f * uiScale) return;
        float px = fbW * 0.74f;
        float py = fbH * 0.44f;
        float boxW = 240f * uiScale;
        float boxH = 260f * uiScale;

        float dx = (mx - px) / Math.max(180f * uiScale, fbW * 0.35f);
        float dy = (my - (py - 40f * uiScale)) / Math.max(180f * uiScale, fbH * 0.40f);
        float targetYaw = 18f + Math.max(-1f, Math.min(1f, dx)) * 36f;
        float targetPitch = -Math.max(-1f, Math.min(1f, dy)) * 18f;
        menuPlayerYaw = smooth(menuPlayerYaw, targetYaw, dt, 10f);
        menuPlayerPitch = smooth(menuPlayerPitch, targetPitch, dt, 10f);

        float savedOx = ox, savedOy = oy, savedScale = scale;
        ox = 0f;
        oy = 0f;
        scale = 1f;
        try {
            FluxVectorDashboard.draw3DPlayerPreviewAt(px, py - boxH * 0.5f, boxW, boxH, menuPlayerYaw, menuPlayerPitch, 7.2f * uiScale, false);
        } finally {
            ox = savedOx;
            oy = savedOy;
            scale = savedScale;
        }

        float cosW = 148f * uiScale;
        float cosH = 34f * uiScale;
        float cosX = px - cosW * 0.5f;
        float cosY = py + boxH * 0.5f + 16f * uiScale;
        boolean hovCos = mx >= cosX && mx <= cosX + cosW && my >= cosY && my <= cosY + cosH;
        hoverCos = smooth(hoverCos, hovCos ? 1f : 0f, dt, 18f);
        pressCos = smooth(pressCos, (hovCos && FluxVectorInput.down) ? 1f : 0f, dt, 32f);
        drawMenuButton(cosX, cosY, cosW, cosH, "Cosmetics", hoverCos, pressCos, -1, uiScale);
        if (FluxVectorInput.clicked && hovCos) {
            FluxVectorInput.playOpen();
            activePopover = 0;
            pendingAction = FluxVectorDashboard::openCosmetics;
        }
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label, float hovAnim) {
        drawMenuButton(x, y, w, h, label, hovAnim, 0f, -1, 1.0f);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label, float hovAnim, boolean enabled) {
        drawGlassButton(x, y, w, h, label, hovAnim, enabled);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label, float hovAnim, int iconType, float uiScale) {
        drawMenuButton(x, y, w, h, label, hovAnim, 0f, iconType, uiScale);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label,
                                      float hovAnim, float pressAnim, int iconType, float uiScale) {
        drawGlassButton(x, y, w, h, label, hovAnim, pressAnim, iconType, uiScale);
    }

    public static void drawMenuButton(float x, float y, float w, float h, String label,
                                      float hovAnim, float pressAnim, int iconType, float uiScale,
                                      float[] idleCol, float[] hoverCol) {
        drawGlassButton(x, y, w, h, label, hovAnim, pressAnim, iconType, uiScale, idleCol, hoverCol);
    }

    private static void renderFooterMetadata(int fbW, int fbH, float uiScale) {
        // Bottom-Left: Tag Icon + "Minecraft 1.21.11 | Fabric"
        float blX = 24f * uiScale;
        float blY = fbH - 24f * uiScale;
        drawTagIcon(blX + 6f * uiScale, blY + 5f * uiScale, 10f * uiScale, COLOR_TEXT_SECONDARY);
        text("Minecraft 1.21.11  |  Fabric", blX + 16f * uiScale, blY, 4, COLOR_TEXT_SECONDARY);

        // Bottom-Right: Crescent Icon + "Moon Client v3.2.0"
        String brText = "Moon Client  v3.2.0";
        float[] brSz = textSize(brText, 4);
        float brX = fbW - 24f * uiScale - brSz[0] - 18f * uiScale;
        float brY = fbH - 24f * uiScale;
        drawCrescentIcon(brX + 6f * uiScale, brY + 5f * uiScale, 10f * uiScale, COLOR_TEXT_SECONDARY);
        text(brText, brX + 16f * uiScale, brY, 4, COLOR_TEXT_SECONDARY);
    }

    // --- Custom High-DPI Vector Icons (Anti-Aliased Path Rendering) ---

    public static void drawPlayIcon(float cx, float cy, float size, float[] col) {
        float half = size * 0.40f;
        float x1 = cx - half * 0.65f;
        float x2 = cx + half * 0.90f;
        float y1 = cy - half * 0.92f;
        float y2 = cy;
        float y3 = cy + half * 0.92f;
        triangleFilled(x1, y1, x2, y2, x1, y3, withAlpha(col, 0.20f));
        triangle(x1, y1, x2, y2, x1, y3, 1.35f, col);
    }

    public static void drawUsersIcon(float cx, float cy, float size, float[] col) {
        if (dl == null) return;
        float r = size * 0.19f;
        float thick = Math.max(1.2f, 1.35f * scale * animScale);
        int c = col(col);
        int cSub = col(withAlpha(col, 0.68f));

        // Primary user (left-center): head + smooth shoulder arc
        float ux = cx - size * 0.14f;
        float uy = cy - size * 0.18f;
        circle(ux, uy, r, 1.35f, col);
        float[] arcC = pt(ux, cy + size * 0.42f);
        float arcR = size * 0.34f * scale * animScale;
        dl.pathClear();
        dl.pathArcTo(arcC[0], arcC[1], arcR, (float) (Math.PI * 1.12), (float) (Math.PI * 1.88), 16);
        dl.pathStroke(c, 0, thick);

        // Secondary user (right): head + subtle shoulder arc
        float sx = cx + size * 0.24f;
        float sy = cy - size * 0.14f;
        circle(sx, sy, r * 0.85f, 1.25f, withAlpha(col, 0.72f));
        float[] sArcC = pt(sx, cy + size * 0.40f);
        float sArcR = size * 0.28f * scale * animScale;
        dl.pathClear();
        dl.pathArcTo(sArcC[0], sArcC[1], sArcR, (float) (Math.PI * 1.30), (float) (Math.PI * 1.86), 12);
        dl.pathStroke(cSub, 0, Math.max(1.1f, thick * 0.9f));
    }

    public static void drawCubeIcon(float cx, float cy, float size, float[] col) {
        float s = size * 0.46f;
        float dx = s * 0.866f;
        float dy = s * 0.5f;

        line(cx, cy - s, cx + dx, cy - dy, 1.35f, col);
        line(cx + dx, cy - dy, cx + dx, cy + dy, 1.35f, col);
        line(cx + dx, cy + dy, cx, cy + s, 1.35f, col);
        line(cx, cy + s, cx - dx, cy + dy, 1.35f, col);
        line(cx - dx, cy + dy, cx - dx, cy - dy, 1.35f, col);
        line(cx - dx, cy - dy, cx, cy - s, 1.35f, col);

        line(cx, cy, cx, cy + s, 1.25f, withAlpha(col, 0.85f));
        line(cx, cy, cx + dx, cy - dy, 1.25f, withAlpha(col, 0.85f));
        line(cx, cy, cx - dx, cy - dy, 1.25f, withAlpha(col, 0.85f));
    }

    public static void drawSlidersIcon(float cx, float cy, float size, float[] col) {
        float half = size * 0.42f;
        float y1 = cy - size * 0.27f;
        float y2 = cy;
        float y3 = cy + size * 0.27f;
        float kr = size * 0.11f;

        line(cx - half, y1, cx + half, y1, 1.3f, withAlpha(col, 0.75f));
        circleFilled(cx - half * 0.35f, y1, kr, col);

        line(cx - half, y2, cx + half, y2, 1.3f, withAlpha(col, 0.75f));
        circleFilled(cx + half * 0.35f, y2, kr, col);

        line(cx - half, y3, cx + half, y3, 1.3f, withAlpha(col, 0.75f));
        circleFilled(cx - half * 0.40f, y3, kr, col);
    }

    public static void drawGearIcon(float cx, float cy, float size, float[] col) {
        if (dl == null) return;
        float rOuter = size * 0.46f;
        float rInner = size * 0.33f;
        float rHole = size * 0.16f;
        int teeth = 8;
        dl.pathClear();
        for (int i = 0; i < teeth; i++) {
            double a0 = (i * 2.0 * Math.PI) / teeth;
            double da = (2.0 * Math.PI) / (teeth * 4.0);
            float[] p1 = pt(cx + (float) Math.cos(a0 - da) * rInner, cy + (float) Math.sin(a0 - da) * rInner);
            float[] p2 = pt(cx + (float) Math.cos(a0 - da * 0.65) * rOuter, cy + (float) Math.sin(a0 - da * 0.65) * rOuter);
            float[] p3 = pt(cx + (float) Math.cos(a0 + da * 0.65) * rOuter, cy + (float) Math.sin(a0 + da * 0.65) * rOuter);
            float[] p4 = pt(cx + (float) Math.cos(a0 + da) * rInner, cy + (float) Math.sin(a0 + da) * rInner);
            dl.pathLineTo(p1[0], p1[1]);
            dl.pathLineTo(p2[0], p2[1]);
            dl.pathLineTo(p3[0], p3[1]);
            dl.pathLineTo(p4[0], p4[1]);
        }
        dl.pathStroke(col(col), imgui.flag.ImDrawFlags.Closed, Math.max(1.1f, 1.25f * scale * animScale));
        circle(cx, cy, rHole, 1.25f, col);
    }

    public static void drawPowerIcon(float cx, float cy, float size, float[] col) {
        if (dl == null) return;
        float r = size * 0.38f;
        float[] c = pt(cx, cy + size * 0.04f);
        float pr = r * scale * animScale;
        float thick = Math.max(1.2f, 1.4f * scale * animScale);
        dl.pathClear();
        dl.pathArcTo(c[0], c[1], pr, (float) (-Math.PI * 0.25), (float) (Math.PI * 1.25), 22);
        dl.pathStroke(col(col), 0, thick);
        line(cx, cy - size * 0.42f, cx, cy + size * 0.04f, 1.4f, col);
    }

    public static void drawBellIcon(float cx, float cy, float size, float[] col) {
        float w = size * 0.70f;
        float h = size * 0.65f;
        float top = cy - h / 2f;
        float bot = cy + h / 2f;

        // Dome outline
        line(cx - w / 2f, bot, cx + w / 2f, bot, 1.2f, col);
        line(cx - w / 2f, bot, cx - w / 3f, top + 3f, 1.2f, col);
        line(cx + w / 2f, bot, cx + w / 3f, top + 3f, 1.2f, col);
        line(cx - w / 3f, top + 3f, cx + w / 3f, top + 3f, 1.2f, col);

        // Clapper bead
        circleFilled(cx, bot + 2f, 1.6f, col);
    }

    public static void drawDownloadIcon(float cx, float cy, float size, float[] col) {
        float w = size * 0.75f;
        float h = size * 0.70f;
        float bot = cy + h / 2f;

        // Tray bed
        line(cx - w / 2f, bot - 3f, cx - w / 2f, bot, 1.2f, col);
        line(cx - w / 2f, bot, cx + w / 2f, bot, 1.2f, col);
        line(cx + w / 2f, bot, cx + w / 2f, bot - 3f, 1.2f, col);

        // Down arrow
        line(cx, cy - h / 2f, cx, bot - 2.5f, 1.4f, col);
        line(cx - 3.5f, bot - 6f, cx, bot - 2.5f, 1.4f, col);
        line(cx + 3.5f, bot - 6f, cx, bot - 2.5f, 1.4f, col);
    }

    public static void drawChevronDown(float cx, float cy, float size, float[] col) {
        line(cx - size, cy - size * 0.5f, cx, cy + size * 0.5f, 1.4f, col);
        line(cx, cy + size * 0.5f, cx + size, cy - size * 0.5f, 1.4f, col);
    }

    public static void drawTagIcon(float cx, float cy, float size, float[] col) {
        float s = size * 0.45f;
        line(cx - s, cy, cx, cy - s, 1.2f, col);
        line(cx, cy - s, cx + s, cy, 1.2f, col);
        line(cx + s, cy, cx, cy + s, 1.2f, col);
        line(cx, cy + s, cx - s, cy, 1.2f, col);
        circleFilled(cx, cy, 1.2f, col);
    }

    public static void drawCrescentIcon(float cx, float cy, float size, float[] col) {
        float r = size * 0.45f;
        circleFilled(cx, cy, r, col);
        circleFilled(cx + r * 0.42f, cy - r * 0.25f, r * 0.78f, COLOR_MAIN_BG);
    }

    public static void drawLayoutIcon(float cx, float cy, float size, float[] col) {
        float half = size * 0.45f;
        float x1 = cx - half;
        float y1 = cy - half;
        float w = half * 2f;
        float h = half * 2f;
        strokeRect(x1, y1, w, h, 2.0f, 1.2f, col);
        float splitX = x1 + w * 0.38f;
        line(splitX, y1, splitX, y1 + h, 1.2f, col);
        line(splitX, y1 + h * 0.5f, x1 + w, y1 + h * 0.5f, 1.2f, col);
    }
}
