package com.fluxlauncher.mod.theme;

/**
 * Single-source-of-truth design tokens and shared styling constants for Flux Client.
 * Exactly matches the Flux Launcher design tokens across Black, Flux, and Rose themes.
 */
public final class FluxTheme {

    public enum Theme {
        FLUX("Flux", "Default Dark", 0xFF0B0F19, 0xA60F172A, 0xFF38BDF8),
        BLACK("Black", "Minimal Monochrome", 0xFF050607, 0xF014171C, 0xFFE4E6EA),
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

    // Core Theme Palette (ARGB format) - Dynamically set by applyTheme()
    public static int BG_DARK             = 0xFF050608;
    public static int PANEL_GLASS         = 0xDC09090B;
    public static int PANEL_GLASS_HOVER   = 0xEB18181B;
    public static int PANEL_GLASS_DEEP    = 0xF5050608;
    public static int BORDER_GLASS        = 0x22FFFFFF;
    public static int BORDER_HOVER        = 0x55FFFFFF;
    public static int BORDER_FOCUS        = 0xFFFFFFFF;
    public static int SHADOW_COLOR        = 0x80000000;
    public static int SHADOW_SOFT         = 0x35000000;

    // Accent Brand Colors (Crisp White / Platinum Monochrome)
    public static int ACCENT_CYAN         = 0xFFFFFFFF;
    public static int ACCENT_SKY          = 0xFFE4E4E7;
    public static int ACCENT_INDIGO       = 0xFFD4D4D8;
    public static int ACCENT_VIOLET       = 0xFFA1A1AA;
    public static int ACCENT_GLOW         = 0x30FFFFFF;

    // Typography Colors (Pure Brilliant White - Zero Muddy Grey)
    public static int TEXT_TITLE          = 0xFFFFFFFF;
    public static int TEXT_BODY           = 0xFFFFFFFF;
    public static int TEXT_MUTED          = 0xFFF4F4F5;
    public static int TEXT_DIM            = 0xFFE4E4E7;
    public static int TEXT_ACCENT         = 0xFFFFFFFF;

    // Status Colors (Lunar-grade)
    public static int STATUS_SUCCESS      = 0xFF10B981; // Lunar green
    public static int STATUS_WARNING      = 0xFFF59E0B;
    public static int STATUS_DANGER       = 0xFFBE123C; // Lunar red

    // Radii Tokens (Stay identical across all themes)
    public static final int RADIUS_BUTTON       = 4;
    public static final int RADIUS_PANEL        = 8;
    public static final int RADIUS_PILL         = 6;
    public static final int RADIUS_CARD         = 6;

    // 8px Spatial Grid System (Stay identical across all themes)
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
                PANEL_GLASS         = 0xF014171C;
                PANEL_GLASS_HOVER   = 0xF01C2027;
                PANEL_GLASS_DEEP    = 0xF8050607;
                BORDER_GLASS        = 0xFF22262D;
                BORDER_HOVER        = 0xFF3A3F4A;
                BORDER_FOCUS        = 0xFFE4E6EA;
                SHADOW_COLOR        = 0x50000000;
                SHADOW_SOFT         = 0x20000000;

                ACCENT_CYAN         = 0xFFF1F5F9;
                ACCENT_SKY          = 0xFFE4E6EA;
                ACCENT_INDIGO       = 0xFFCBD5E1;
                ACCENT_VIOLET       = 0xFF94A3B8;
                ACCENT_GLOW         = 0x20E4E6EA;

                TEXT_TITLE          = 0xFFFFFFFF;
                TEXT_BODY           = 0xFFFFFFFF;
                TEXT_MUTED          = 0xFFF4F4F5;
                TEXT_DIM            = 0xFFE4E4E7;
                TEXT_ACCENT         = 0xFFFFFFFF;

                STATUS_SUCCESS      = 0xFF4ADE80;
                STATUS_WARNING      = 0xFFFBBF24;
                STATUS_DANGER       = 0xFFEF4444;
            }
            case ROSE -> {
                BG_DARK             = 0xFF16090C;
                PANEL_GLASS         = 0xB82A1317;
                PANEL_GLASS_HOVER   = 0xCC3D1A20;
                PANEL_GLASS_DEEP    = 0xD016090C;
                BORDER_GLASS        = 0xFF3D1A20;
                BORDER_HOVER        = 0x80F43F5E;
                BORDER_FOCUS        = 0xFFF43F5E;
                SHADOW_COLOR        = 0x73000000;
                SHADOW_SOFT         = 0x30000000;

                ACCENT_CYAN         = 0xFFFB7185;
                ACCENT_SKY          = 0xFFF43F5E;
                ACCENT_INDIGO       = 0xFFBE123C;
                ACCENT_VIOLET       = 0xFFE11D48;
                ACCENT_GLOW         = 0xFFFDA4AF;

                TEXT_TITLE          = 0xFFFFFFFF;
                TEXT_BODY           = 0xFFFFFFFF;
                TEXT_MUTED          = 0xFFF4F4F5;
                TEXT_DIM            = 0xFFE4E4E7;
                TEXT_ACCENT         = 0xFFFFFFFF;

                STATUS_SUCCESS      = 0xFF4ADE80;
                STATUS_WARNING      = 0xFFFBBF24;
                // High contrast danger red to avoid confusion with Rose pink/crimson
                STATUS_DANGER       = 0xFFDC2626;
            }
            default -> { // FLUX (Monochrome Obsidian Luxury)
                BG_DARK             = 0xFF050608;
                PANEL_GLASS         = 0xDC09090B;
                PANEL_GLASS_HOVER   = 0xEB18181B;
                PANEL_GLASS_DEEP    = 0xF5050608;
                BORDER_GLASS        = 0x22FFFFFF;
                BORDER_HOVER        = 0x55FFFFFF;
                BORDER_FOCUS        = 0xFFFFFFFF;
                SHADOW_COLOR        = 0x80000000;
                SHADOW_SOFT         = 0x35000000;

                ACCENT_CYAN         = 0xFFFFFFFF;
                ACCENT_SKY          = 0xFFE4E4E7;
                ACCENT_INDIGO       = 0xFFD4D4D8;
                ACCENT_VIOLET       = 0xFFA1A1AA;
                ACCENT_GLOW         = 0x30FFFFFF;

                TEXT_TITLE          = 0xFFFFFFFF;
                TEXT_BODY           = 0xFFFFFFFF;
                TEXT_MUTED          = 0xFFF4F4F5;
                TEXT_DIM            = 0xFFE4E4E7;
                TEXT_ACCENT         = 0xFFFFFFFF;

                STATUS_SUCCESS      = 0xFF10B981;
                STATUS_WARNING      = 0xFFF59E0B;
                STATUS_DANGER       = 0xFFBE123C;
            }
        }
    }

    /**
     * Linearly interpolates between two ARGB colors.
     * Essential for 60FPS buttery smooth hover and press transitions.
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
