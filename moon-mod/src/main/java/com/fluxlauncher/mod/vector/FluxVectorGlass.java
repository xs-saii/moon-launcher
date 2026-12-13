package com.fluxlauncher.mod.vector;

import imgui.ImGui;

import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Premium Smoked Glass Vector Theme & Material Library for Flux Client.
 * Implements the multi-layered glass material specification:
 * 1. Translucent charcoal-grey base: RGBA(38, 38, 42, 190) -> RGBA(65, 65, 69, 210) -> RGBA(30, 30, 34, 220)
 * 2. Subtle internal surface lighting gradient (Top 5%/12%, Mid 2%/5%, Bottom -4%/1%)
 * 3. Soft upper-edge specular highlight (8% idle -> 18% hover) following the rounded corners
 * 4. Thin anti-aliased outer border (20% idle -> 45% hover) at 1 physical pixel
 * 5. Extremely subtle inner illumination (soft 4-8% white glow fading inward from upper edge)
 * 6. Sharp foreground text and Lucide icons rendered above all glass overlays
 */
public final class FluxVectorGlass {

    // Base Palette
    public static final float[] WHITE             = {1.0f, 1.0f, 1.0f, 1.0f};
    public static final float[] CLEAR             = {1.0f, 1.0f, 1.0f, 0.0f};

    // Centralized Design Tokens (Deep luxury obsidian black monochrome system)
    public static final float[] COLOR_MAIN_BG     = {0.051f, 0.051f, 0.059f, 0.92f}; // #0D0D0F @ 92%
    public static final float[] COLOR_SIDEBAR     = {0.067f, 0.067f, 0.075f, 0.95f}; // #111113 @ 95%
    public static final float[] COLOR_SURFACE_SEC = {0.090f, 0.090f, 0.102f, 1.0f};  // #17171A
    public static final float[] COLOR_CARD        = {0.082f, 0.082f, 0.094f, 0.90f}; // #151518 @ 90%
    public static final float[] COLOR_INPUT       = {0.067f, 0.067f, 0.075f, 0.95f}; // #111113 @ 95%
    public static final float[] COLOR_BUTTON      = {0.063f, 0.063f, 0.075f, 0.84f}; // #101013 @ 84%
    public static final float[] COLOR_HOVER       = {0.110f, 0.110f, 0.129f, 0.92f}; // #1C1C21 @ 92%
    public static final float[] COLOR_PRESSED     = {0.039f, 0.039f, 0.047f, 0.96f}; // #0A0A0C @ 96%
    public static final float[] COLOR_SELECTED    = {0.141f, 0.141f, 0.165f, 0.96f}; // #24242A @ 96%
    public static final float[] COLOR_ACCENT      = {0.9098f, 0.9098f, 0.9176f, 1.0f};  // #E8E8EA
    public static final float[] COLOR_TEXT_PRIMARY   = {1.0000f, 1.0000f, 1.0000f, 1.0f}; // #FFFFFF
    public static final float[] COLOR_TEXT_SECONDARY = {0.8784f, 0.8784f, 0.9098f, 1.0f}; // #E0E0E8
    public static final float[] COLOR_TEXT_MUTED     = {0.6784f, 0.6784f, 0.7216f, 1.0f}; // #ADADB8
    public static final float[] COLOR_TEXT_DARK      = {0.051f, 0.051f, 0.059f, 1.0f}; // #0D0D0F
    public static final float[] COLOR_HUD_BG         = {0.051f, 0.051f, 0.059f, 0.35f}; // #0D0D0F @ 35%
    public static final float[] COLOR_TOOLTIP_BG     = {0.051f, 0.051f, 0.059f, 0.95f}; // #0D0D0F @ 95%

    // Exact Smoked Obsidian Glass Base Colors (Deep black instead of washed-out grey)
    public static final float[] COLOR_GLASS_DEFAULT = {16f / 255f, 16f / 255f, 19f / 255f, 215f / 255f}; // #101013 @ ~84%
    public static final float[] COLOR_GLASS_HOVER   = {28f / 255f, 28f / 255f, 33f / 255f, 235f / 255f}; // #1C1C21 @ ~92%
    public static final float[] COLOR_GLASS_PRESSED = {10f / 255f, 10f / 255f, 12f / 255f, 245f / 255f}; // #0A0A0C @ ~96%

    // Glass Border & Specular Edge Highlight Opacities
    public static final float OUTLINE_DEFAULT_ALPHA   = 0.16f; // White @ 16%
    public static final float OUTLINE_HOVER_ALPHA     = 0.38f; // White @ 38%
    public static final float SPECULAR_DEFAULT_ALPHA  = 0.10f; // White @ 10%
    public static final float SPECULAR_HOVER_ALPHA    = 0.22f; // White @ 22%

    // Functional Status Colors
    public static final float[] GREEN             = {0.0627f, 0.7255f, 0.5059f, 1.0f}; // #10B981
    public static final float[] AMBER             = {0.9608f, 0.6196f, 0.0431f, 1.0f}; // #F59E0B
    public static final float[] RED               = {0.9373f, 0.2667f, 0.2667f, 1.0f}; // #EF4444

    // Aliases for compatibility
    public static final float[] MUTED             = COLOR_TEXT_SECONDARY;
    public static final float[] FAINT             = COLOR_TEXT_MUTED;
    public static final float[] DARK_TEXT         = COLOR_TEXT_DARK;
    public static final float[] CHASSIS_BED       = COLOR_MAIN_BG;
    public static final float[] CHASSIS_GRAD      = COLOR_MAIN_BG;
    public static final float[] CARD_IDLE         = COLOR_CARD;
    public static final float[] CARD_HOVER        = COLOR_HOVER;
    public static final float[] CARD_ACTIVE       = COLOR_SELECTED;

    // Border Alpha Constants
    public static final float BORDER_DEFAULT_ALPHA     = 0.12f;
    public static final float BORDER_INTERACTIVE_ALPHA = 0.22f;
    public static final float BORDER_HOVER_ALPHA       = 0.40f;
    public static final float BORDER_SELECTED_ALPHA    = 0.60f;

    // Corner Radii (logical GUI units)
    public static final float RADIUS_MAIN_WINDOW  = 12f;
    public static final float RADIUS_MODULE_CARD  = 9f;
    public static final float RADIUS_BUTTON       = 7f;
    public static final float RADIUS_SIDEBAR_ITEM = 6f;
    public static final float RADIUS_SEARCH_FIELD = 6f;
    public static final float RADIUS_HUD_WIDGET   = 7f;
    public static final float RADIUS_CATEGORY_TAB = 5f;
    public static final float RADIUS_TOOLTIP      = 6f;

    private FluxVectorGlass() {}

    public static void shadow(float x, float y, float w, float h, float radius) {
        // Strictly no external drop shadows per specification
    }

    public static void cardShadow(float x, float y, float w, float h, float radius) {
        // Strictly no external drop shadows per specification
    }

    public static void ambient(float cx, float cy, float radius, float[] tint) {
        // Neon blooms strictly forbidden
    }

    public static void gradient(float x, float y, float w, float h, float radius, float[] top, float[] bottom) {
        fillRect(x, y, w, h, radius, top);
    }

    public static void panel(float x, float y, float w, float h, float radius) {
        fillRect(x, y, w, h, radius, COLOR_MAIN_BG);
        strokeRect(x, y, w, h, radius, 1f, withAlpha(WHITE, BORDER_DEFAULT_ALPHA));
    }

    /**
     * Renders a multi-layered smoked glass surface.
     * 
     * Layers:
     * 1. Translucent charcoal base fill (RGBA 38, 38, 42, 190 -> 65, 65, 69, 210 -> 30, 30, 34, 220)
     * 2. Clipped vertical surface shine lighting gradient
     * 3. Soft internal illumination fading inward from the upper edge
     * 4. Thin anti-aliased base border (20% -> 45%) at 1.0 physical pixel
     * 5. Specular upper-edge highlight (8% -> 18%) following the top rounded corners
     */
    public static void drawGlassSurface(float x, float y, float w, float h, float radius,
                                        float hoverProgress, float pressedProgress) {
        if (dl == null || w <= 0f || h <= 0f) return;

        float hov = clamp01(hoverProgress);
        float prs = clamp01(pressedProgress);
        float t = easeOutCubic(hov);
        float microScale = 1.0f + 0.012f * t - 0.026f * prs;
        float mw = w * microScale;
        float mh = h * microScale;
        float mx = x + (w - mw) * 0.5f;
        float my = y + (h - mh) * 0.5f;

        float[] p1 = pt(mx, my);
        float[] p2 = pt(mx + mw, my + mh);
        float sx1 = p1[0], sy1 = p1[1];
        float sx2 = p2[0], sy2 = p2[1];
        float rad = Math.max(0f, radius * microScale * scale * animScale);

        // Layer 1: Translucent Deep Obsidian Black Base Fill
        float[] baseBg = lerp(COLOR_GLASS_DEFAULT, COLOR_GLASS_HOVER, t);
        if (prs > 0f) {
            baseBg = lerp(baseBg, COLOR_GLASS_PRESSED, prs);
        }
        dl.addRectFilled(sx1, sy1, sx2, sy2, col(baseBg), rad, 0);

        // Layer 1b: Subtle Upper-Half Internal Glass Sheen (Apple/Lunar smoked glass depth)
        float sheenAlpha = lerp(0.035f, 0.070f, t);
        if (prs > 0f) sheenAlpha = lerp(sheenAlpha, 0.015f, prs);
        float midY = sy1 + (sy2 - sy1) * 0.48f;
        dl.addRectFilled(sx1 + 1f, sy1 + 1f, sx2 - 1f, midY, col(withAlpha(WHITE, sheenAlpha)), Math.max(0f, rad - 1f), 0);

        // Layer 2: Thin Anti-Aliased Outer Border (1.0 physical pixel)
        float baseOutlineAlpha = lerp(OUTLINE_DEFAULT_ALPHA, OUTLINE_HOVER_ALPHA, t);
        if (prs > 0f) {
            baseOutlineAlpha = lerp(baseOutlineAlpha, 0.24f, prs);
        }
        dl.addRect(sx1, sy1, sx2, sy2, col(withAlpha(WHITE, baseOutlineAlpha)), rad, 0, 1.0f);

        // Layer 3: Specular Upper-Edge Highlight following top edge and top rounded corners
        float upperHighlightAlpha = lerp(SPECULAR_DEFAULT_ALPHA, SPECULAR_HOVER_ALPHA, t);
        if (prs > 0f) {
            upperHighlightAlpha = lerp(upperHighlightAlpha, 0.04f, prs);
        }
        if (upperHighlightAlpha > 0.005f) {
            dl.pathClear();
            if (rad > 0.5f) {
                // Left tangent through top-left corner arc
                dl.pathArcTo(sx1 + rad, sy1 + rad, rad, (float) Math.PI, (float) (1.5 * Math.PI), 10);
                // Top horizontal edge
                dl.pathLineTo(sx2 - rad, sy1);
                // Top-right corner arc to right tangent
                dl.pathArcTo(sx2 - rad, sy1 + rad, rad, (float) (1.5 * Math.PI), (float) (2.0 * Math.PI), 10);
            } else {
                dl.pathLineTo(sx1, sy1);
                dl.pathLineTo(sx2, sy1);
            }
            dl.pathStroke(col(withAlpha(WHITE, upperHighlightAlpha)), 0, 1.0f);
        }
    }

    /**
     * Standard shared glass button with Lucide icon and responsive typography.
     * Prevents text truncation or overflow in compact half-width buttons.
     */
    public static void drawGlassButton(float x, float y, float w, float h, String label,
                                       float hoverProgress, float pressedProgress, int iconType, float uiScale) {
        drawGlassButton(x, y, w, h, label, hoverProgress, pressedProgress, iconType, uiScale, COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY);
    }

    public static void drawGlassButton(float x, float y, float w, float h, String label,
                                       float hoverProgress, float pressedProgress, int iconType, float uiScale,
                                       float[] idleCol, float[] hoverCol) {
        // 1. Draw Multi-layered Smoked Obsidian Glass Surface
        drawGlassSurface(x, y, w, h, RADIUS_BUTTON, hoverProgress, pressedProgress);

        float t = easeOutCubic(clamp01(hoverProgress));
        boolean isCompact = w < 170f * uiScale;

        // 2. Responsive icon size
        float iconSize = isCompact ? 13f * uiScale : 15f * uiScale;
        float[] iconCol = lerp(idleCol, hoverCol, t);

        // 3. Responsive Typography Selection
        int font;
        if (isCompact) {
            font = (h >= 28f * uiScale) ? 5 : 4;
        } else {
            font = (h >= 32f * uiScale) ? 7 : (h >= 24f * uiScale ? 2 : 5);
        }
        float[] textSz = textSize(label, font);
        float textY = y + (h - textSz[1]) / 2f;
        float[] textCol = lerp(idleCol, hoverCol, t);

        if (isCompact) {
            // Symmetrically center icon + text together inside half-width buttons (Options..., Quit Game)
            float iconGap = 6f * uiScale;
            float totalContentW = (iconType >= 0 ? iconSize + iconGap : 0f) + textSz[0];
            float startX = x + (w - totalContentW) / 2f;

            if (iconType >= 0) {
                float iconCenterX = startX + iconSize / 2f;
                float iconCenterY = y + h / 2f;
                drawIcon(iconType, iconCenterX, iconCenterY, iconSize, iconCol);
                text(label, startX + iconSize + iconGap, textY, font, textCol);
            } else {
                text(label, startX, textY, font, textCol);
            }
        } else {
            // Full-width buttons: left-aligned with clean 22px padding + subtle 2px hover glide
            float glide = t * 2.5f * uiScale;
            float iconCenterX = x + 22f * uiScale + glide;
            float iconCenterY = y + h / 2f;
            if (iconType >= 0) {
                drawIcon(iconType, iconCenterX, iconCenterY, iconSize, iconCol);
                float textX = iconCenterX + iconSize / 2f + 13f * uiScale;
                text(label, textX, textY, font, textCol);
            } else {
                text(label, x + (w - textSz[0]) / 2f, textY, font, textCol);
            }
        }
    }

    private static void drawIcon(int iconType, float cx, float cy, float size, float[] col) {
        switch (iconType) {
            case 0 -> FluxVectorMainMenu.drawPlayIcon(cx, cy, size, col);
            case 1 -> FluxVectorMainMenu.drawUsersIcon(cx, cy, size, col);
            case 2 -> FluxVectorMainMenu.drawCubeIcon(cx, cy, size, col);
            case 3 -> FluxVectorMainMenu.drawSlidersIcon(cx, cy, size, col);
            case 4 -> FluxVectorMainMenu.drawGearIcon(cx, cy, size, col);
            case 5 -> FluxVectorMainMenu.drawPowerIcon(cx, cy, size, col);
            case 6 -> FluxVectorMainMenu.drawLayoutIcon(cx, cy, size, col);
        }
    }

    /**
     * Overloaded glass button for simple text buttons (native screens: SelectWorld, Multiplayer, etc.).
     */
    public static void drawGlassButton(float x, float y, float w, float h, String label,
                                       float hoverProgress, float pressedProgress, boolean enabled, float guiScale) {
        float hov = enabled ? hoverProgress : 0f;
        float prs = enabled ? pressedProgress : 0f;
        drawGlassSurface(x, y, w, h, RADIUS_BUTTON, hov, prs);

        float savedScale = hudFontScale;
        hudFontScale = Math.max(0.65f, Math.min(1.4f, guiScale * 0.55f));
        try {
            int font = 7;
            float[] textSz = textSize(label, font);
            if (textSz[0] > w - 12f * guiScale) {
                font = 5;
                textSz = textSize(label, font);
            }
            float textY = y + (h - textSz[1]) / 2f;
            float[] textCol = enabled ? lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, easeOutCubic(hov)) : COLOR_TEXT_MUTED;
            text(label, x + (w - textSz[0]) / 2f, textY, font, textCol);
        } finally {
            hudFontScale = savedScale;
        }
    }

    public static void drawGlassButton(float x, float y, float w, float h, String label,
                                       float hoverProgress, boolean enabled) {
        drawGlassButton(x, y, w, h, label, hoverProgress, 0f, enabled, Math.max(1f, h / 20f));
    }

    /**
     * Glass icon button for utility docks.
     */
    public static void drawGlassIconButton(float x, float y, float size, float hoverProgress, float pressedProgress) {
        drawGlassSurface(x, y, size, size, RADIUS_BUTTON, hoverProgress, pressedProgress);
    }

    /**
     * Smoked obsidian glass card for Module Dashboard entries.
     */
    public static void card(float x, float y, float w, float h, float radius, boolean hover, boolean active) {
        float[] bg = hover ? COLOR_HOVER : COLOR_CARD;
        fillRect(x, y, w, h, radius, bg);

        float borderAlpha = active ? BORDER_SELECTED_ALPHA : (hover ? OUTLINE_HOVER_ALPHA : OUTLINE_DEFAULT_ALPHA);
        strokeRect(x, y, w, h, radius, 1f, withAlpha(WHITE, borderAlpha));

        // Upper edge specular highlight on card
        if (hover) {
            float[] p1 = pt(x, y), p2 = pt(x + w, y + h);
            float rad = radius * scale * animScale;
            dl.pathClear();
            dl.pathArcTo(p1[0] + rad, p1[1] + rad, rad, (float) Math.PI, (float) (1.5 * Math.PI), 8);
            dl.pathLineTo(p2[0] - rad, p1[1]);
            dl.pathArcTo(p2[0] - rad, p1[1] + rad, rad, (float) (1.5 * Math.PI), (float) (2.0 * Math.PI), 8);
            dl.pathStroke(col(withAlpha(WHITE, SPECULAR_HOVER_ALPHA)), 0, 1.0f);
        }
    }

    /**
     * Interactive control pill / category tab.
     */
    public static void control(float x, float y, float w, float h, float radius, boolean hover, boolean selected) {
        if (selected) {
            fillRect(x, y, w, h, radius, COLOR_ACCENT);
            strokeRect(x, y, w, h, radius, 1f, withAlpha(WHITE, BORDER_SELECTED_ALPHA));
        } else {
            drawGlassSurface(x, y, w, h, radius, hover ? 1.0f : 0.0f, 0f);
        }
    }

    /**
     * Interactive Toggle Switch matching the mockup.
     */
    public static void drawToggleSwitch(float x, float y, float w, float h, boolean active, float animProgress) {
        float r = h / 2f;
        float p = clamp01(animProgress);

        // Track Bed (deep obsidian when inactive, silver-white when active)
        float[] trackBg = lerp(new float[]{0.12f, 0.12f, 0.14f, 0.90f}, COLOR_ACCENT, p);
        float borderAlpha = lerp(BORDER_DEFAULT_ALPHA, BORDER_SELECTED_ALPHA, p);
        fillRect(x, y, w, h, r, trackBg);
        strokeRect(x, y, w, h, r, 0.8f, withAlpha(WHITE, borderAlpha));

        // Knob
        float knobMargin = 2f;
        float knobDia = h - knobMargin * 2f;
        float knobRadius = knobDia / 2f;
        float travelX = w - knobDia - knobMargin * 2f;
        float knobX = x + knobMargin + travelX * p;
        float knobY = y + knobMargin;

        float[] knobColor = lerp(WHITE, COLOR_TEXT_DARK, p);
        circleFilled(knobX + knobRadius, knobY + knobRadius, knobRadius, knobColor);
    }
}
