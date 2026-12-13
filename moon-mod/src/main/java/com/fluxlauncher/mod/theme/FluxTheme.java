package com.fluxlauncher.mod.theme;

/**
 * Single-source-of-truth design tokens and shared styling constants for Flux Client.
 * Implements the centralized monochrome design system matching the Flux Client specification.
 */
public final class FluxTheme {

    public enum Theme {
        FLUX("Flux", "Default Monochrome", 0xFF121214, 0xE6121214, 0xFFE8E8EA),
        BLACK("Black", "Minimal Monochrome", 0xFF050607, 0xF014171C, 0xFFE8E8EA),
        ROSE("Rose", "Warm Crimson Ruby", 0xFF16090C, 0xB82A1317, 0xFFF43F5E);

        public final String displayName;
        public final String tagline;
        public final int bgPreview;
        public final int panelPreview;
        public final int accentPreview;

        Theme(String displayName, String tagline, int bgPreview, int panelPreview, int accentPreview) {
            this.displayName = displayName;
            this.tagline = tagline;
            this.bgPreview = bgPreview;
            this.panelPreview = panelPreview;
            this.accentPreview = accentPreview;
        }

        public static Theme fromString(String name) {
            if (name == null) return FLUX;
            for (Theme t : values()) {
                if (t.name().equalsIgnoreCase(name.trim())) {
                    return t;
                }
            }
            return FLUX;
        }
    }

    private static Theme activeTheme = Theme.FLUX;

    // Exact Specification Monochrome Color Tokens (ARGB)
    public static final int COLOR_MAIN_BG_HEX         = 0xFF121214;
    public static final int COLOR_SIDEBAR_HEX         = 0xFF18181B;
    public static final int COLOR_SURFACE_SEC_HEX     = 0xFF1E1E21;
    public static final int COLOR_CARD_HEX            = 0xFF29292C;
    public static final int COLOR_INPUT_HEX           = 0xFF202023;
    public static final int COLOR_BUTTON_HEX          = 0xFF303033;
    public static final int COLOR_HOVER_HEX           = 0xFF414145;
    public static final int COLOR_PRESSED_HEX         = 0xFF252528;
    public static final int COLOR_SELECTED_HEX        = 0xFF48484C;
    public static final int COLOR_ACCENT_HEX          = 0xFFE8E8EA;
    public static final int COLOR_TEXT_PRIMARY_HEX    = 0xFFF5F5F5;
    public static final int COLOR_TEXT_SECONDARY_HEX  = 0xFFB5B5BA;
    public static final int COLOR_TEXT_MUTED_HEX      = 0xFF808086;
    public static final int COLOR_TEXT_DARK_HEX       = 0xFF121214;

    // Exact Smoked Obsidian Glass Color Tokens (ARGB)
    public static final int COLOR_GLASS_DEFAULT_HEX   = 0xD7101013; // RGBA(16, 16, 19, 215)
    public static final int COLOR_GLASS_HOVER_HEX     = 0xEB1C1C21; // RGBA(28, 28, 33, 235)
    public static final int COLOR_GLASS_PRESSED_HEX   = 0xF50A0A0C; // RGBA(10, 10, 12, 245)

    // Dynamic Palette (ARGB format) - Dynamically set by applyTheme()
    public static int BG_DARK             = 0xFF121214;
    public static int PANEL_GLASS         = 0xE6121214; // 90% opacity of #121214
    public static int PANEL_GLASS_HOVER   = 0xE0414145;
    public static int PANEL_GLASS_DEEP    = 0xF018181B; // 94% opacity of #18181B
    public static int SELECTED_SURFACE    = 0xF248484C;
    public static int HUD_BG              = 0x59121214; // 35% opacity of #121214
    public static int BORDER_GLASS        = 0x1FFFFFFF; // 12% white outline
    public static int BORDER_HOVER        = 0x66FFFFFF; // 40% white outline
    public static int BORDER_FOCUS        = 0x99FFFFFF; // 60% white outline
    public static int SHADOW_COLOR        = 0x00000000; // Zero drop shadow
    public static int SHADOW_SOFT         = 0x00000000;

    // Accent Brand Colors (Crisp White / Platinum Monochrome)
    public static int ACCENT_CYAN         = 0xFFE8E8EA;
    public static int ACCENT_SKY          = 0xFFE8E8EA;
    public static int ACCENT_INDIGO       = 0xFFB5B5BA;
    public static int ACCENT_VIOLET       = 0xFF808086;
    public static int ACCENT_GLOW         = 0x20E8E8EA;

    // Typography Colors (F5F5F5 primary, B5B5BA secondary, 808086 muted)
    public static int TEXT_TITLE          = 0xFFF5F5F5;
    public static int TEXT_BODY           = 0xFFF5F5F5;
    public static int TEXT_MUTED          = 0xFF808086;
    public static int TEXT_DIM            = 0xFFB5B5BA;
    public static int TEXT_ACCENT         = 0xFFE8E8EA;

    // Status Colors (Lunar-grade)
    public static int STATUS_SUCCESS      = 0xFF10B981; // Functional green
    public static int STATUS_WARNING      = 0xFFF59E0B;
    public static int STATUS_DANGER       = 0xFFEF4444;

    // Radii Tokens (logical GUI units)
    public static final int RADIUS_MAIN_WINDOW  = 12;
    public static final int RADIUS_MODULE_CARD  = 8;
    public static final int RADIUS_BUTTON       = 5;
    public static final int RADIUS_SIDEBAR_ITEM = 5;
    public static final int RADIUS_SEARCH_FIELD = 5;
    public static final int RADIUS_HUD_WIDGET   = 6;
    public static final int RADIUS_CATEGORY_TAB = 4;
    public static final int RADIUS_TOOLTIP      = 5;

    // Backward-compat aliases
    public static final int RADIUS_PANEL        = 12;
    public static final int RADIUS_PILL         = 4;
    public static final int RADIUS_CARD         = 8;

    // 8px Spatial Grid System
    public static final int GRID_UNIT           = 8;
    public static final int BTN_WIDTH           = 200;
    public static final int BTN_HEIGHT          = 24;
    public static final int BTN_GAP             = 8;
    public static final int ICON_BTN_SIZE       = 24;
    public static final int ICON_BTN_GAP        = 8;

    static {
        applyTheme(Theme.FLUX);
    }

    private FluxTheme() {}

    public static Theme getActiveTheme() {
        return activeTheme;
    }

    /**
     * Reassigns all design tokens to match the selected theme.
     * Triggers immediate visual re-styling across all screens and HUD widgets.
     */
    public static void applyTheme(Theme theme) {
        if (theme == null) theme = Theme.FLUX;
        activeTheme = theme;

        switch (theme) {
            case BLACK -> {
                BG_DARK             = 0xFF050607;
                PANEL_GLASS         = 0xF0050607;
                PANEL_GLASS_HOVER   = 0xF01C2027;
                PANEL_GLASS_DEEP    = 0xF8050607;
                BORDER_GLASS        = 0x1FFFFFFF;
                BORDER_HOVER        = 0x66FFFFFF;
                BORDER_FOCUS        = 0x99FFFFFF;
                SHADOW_COLOR        = 0x00000000;
                SHADOW_SOFT         = 0x00000000;

                ACCENT_CYAN         = 0xFFE8E8EA;
                ACCENT_SKY          = 0xFFE8E8EA;
                ACCENT_INDIGO       = 0xFFB5B5BA;
                ACCENT_VIOLET       = 0xFF808086;
                ACCENT_GLOW         = 0x20E8E8EA;

                TEXT_TITLE          = 0xFFF5F5F5;
                TEXT_BODY           = 0xFFF5F5F5;
                TEXT_MUTED          = 0xFF808086;
                TEXT_DIM            = 0xFFB5B5BA;
                TEXT_ACCENT         = 0xFFE8E8EA;

                STATUS_SUCCESS      = 0xFF4ADE80;
                STATUS_WARNING      = 0xFFFBBF24;
                STATUS_DANGER       = 0xFFEF4444;
            }
            case ROSE -> {
                BG_DARK             = 0xFF16090C;
                PANEL_GLASS         = 0xB82A1317;
                PANEL_GLASS_HOVER   = 0xCC3D1A20;
                PANEL_GLASS_DEEP    = 0xD016090C;
                BORDER_GLASS        = 0x1FFFFFFF;
                BORDER_HOVER        = 0x80F43F5E;
                BORDER_FOCUS        = 0xFFF43F5E;
                SHADOW_COLOR        = 0x00000000;
                SHADOW_SOFT         = 0x00000000;

                ACCENT_CYAN         = 0xFFFB7185;
                ACCENT_SKY          = 0xFFF43F5E;
                ACCENT_INDIGO       = 0xFFBE123C;
                ACCENT_VIOLET       = 0xFFE11D48;
                ACCENT_GLOW         = 0xFFFDA4AF;

                TEXT_TITLE          = 0xFFF5F5F5;
                TEXT_BODY           = 0xFFF5F5F5;
                TEXT_MUTED          = 0xFF808086;
                TEXT_DIM            = 0xFFB5B5BA;
                TEXT_ACCENT         = 0xFFE8E8EA;

                STATUS_SUCCESS      = 0xFF4ADE80;
                STATUS_WARNING      = 0xFFFBBF24;
                STATUS_DANGER       = 0xFFDC2626;
            }
            default -> { // FLUX (Centralized Monochrome Design System)
                BG_DARK             = 0xFF121214;
                PANEL_GLASS         = 0xE6121214; // 90% opacity
                PANEL_GLASS_HOVER   = 0xE0414145;
                PANEL_GLASS_DEEP    = 0xF018181B; // 94% opacity
                BORDER_GLASS        = 0x1FFFFFFF; // 12% opacity
                BORDER_HOVER        = 0x66FFFFFF; // 40% opacity
                BORDER_FOCUS        = 0x99FFFFFF; // 60% opacity
                SHADOW_COLOR        = 0x00000000; // Zero drop shadow
                SHADOW_SOFT         = 0x00000000;

                ACCENT_CYAN         = 0xFFE8E8EA;
                ACCENT_SKY          = 0xFFE8E8EA;
                ACCENT_INDIGO       = 0xFFB5B5BA;
                ACCENT_VIOLET       = 0xFF808086;
                ACCENT_GLOW         = 0x20E8E8EA;

                TEXT_TITLE          = 0xFFF5F5F5;
                TEXT_BODY           = 0xFFF5F5F5;
                TEXT_MUTED          = 0xFF808086;
                TEXT_DIM            = 0xFFB5B5BA;
                TEXT_ACCENT         = 0xFFE8E8EA;

                STATUS_SUCCESS      = 0xFF10B981;
                STATUS_WARNING      = 0xFFF59E0B;
                STATUS_DANGER       = 0xFFEF4444;
            }
        }
    }

    /**
     * Linearly interpolates between two ARGB colors.
     */
    public static int lerpColor(float t, int c1, int c2) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (c1 >> 24) & 0xFF;
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >> 24) & 0xFF;
        int r2 = (c2 >> 16) & 0xFF;
        int g2 = (c2 >> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = (int) (a1 + t * (a2 - a1));
        int r = (int) (r1 + t * (r2 - r1));
        int g = (int) (g1 + t * (g2 - g1));
        int b = (int) (b1 + t * (b2 - b1));

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * Modifies the alpha component of an ARGB color.
     */
    public static int withAlpha(int color, float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255.0f);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
