package com.fluxlauncher.mod.theme;

/**
 * Single-source-of-truth design tokens and shared styling constants for Flux Client.
 * Exactly matches the Flux Launcher design tokens across Black, Flux, and Rose themes.
 *
 * RULE: No version-specific adapter or file may contain hardcoded colors,
 * corner radii, spacing, or animation durations. All values must reference this class.
 */
public class FluxThemeTokens {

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

    protected static Theme activeTheme = Theme.FLUX;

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
    public static int HUD_BG              = 0x59121214; // 35% opacity of #121214

    // Accent Brand Colors (Crisp White / Platinum Monochrome)
    public static int ACCENT_CYAN         = 0xFFFFFFFF;
    public static int ACCENT_SKY          = 0xFFE4E4E7;
    public static int ACCENT_INDIGO       = 0xFFD4D4D8;
    public static int ACCENT_VIOLET       = 0xFFA1A1AA;
    public static int ACCENT_GLOW         = 0x30FFFFFF;

    // Typography Colors
    public static int TEXT_TITLE          = 0xFFFFFFFF;
    public static int TEXT_BODY           = 0xFFF4F4F5;
    public static int TEXT_MUTED          = 0xFFA1A1AA;
    public static int TEXT_DIM            = 0xFF71717A;
    public static int TEXT_ACCENT         = 0xFFFFFFFF;

    // Status Colors (Lunar-grade)
    public static int STATUS_SUCCESS      = 0xFF10B981; // Lunar green
    public static int STATUS_WARNING      = 0xFFF59E0B;
    public static int STATUS_DANGER       = 0xFFBE123C; // Lunar red

    // --- Spatial Grid System & Layout Dimensions ---
    public static final int GRID_UNIT           = 8;
    public static final int SIDEBAR_WIDTH       = 160;
    public static final int HEADER_HEIGHT       = 44;
    public static final int CARD_PADDING        = 12;
    public static final int GRID_GAP            = 10;
    public static final int BTN_WIDTH           = 200;
    public static final int BTN_HEIGHT          = 24;
    public static final int BTN_GAP             = 8;
    public static final int ICON_BTN_SIZE       = 24;
    public static final int ICON_BTN_GAP        = 8;

    // --- Corner Radii Tokens (Uniform across themes) ---
    public static final int RADIUS_PANEL        = 10;
    public static final int RADIUS_CARD         = 8;
    public static final int RADIUS_BUTTON       = 6;
    public static final int RADIUS_PILL         = 4;
    public static final int RADIUS_SWITCH       = 6;
    public static final int RADIUS_HUD_WIDGET   = 6;

    // --- Animation & Motion Physics Tokens ---
    public static final int ANIM_DURATION_FAST   = 120; // ms
    public static final int ANIM_DURATION_NORMAL = 200; // ms
    public static final int ANIM_DURATION_SLOW   = 300; // ms
    public static final float ANIM_SPRING_DAMP   = 0.15f;
    public static final float HOVER_SCALE_FACTOR = 1.02f;

    static {
        applyTheme(Theme.FLUX);
    }

    public static Theme getActiveTheme() {
        return activeTheme;
    }

    public static void applyTheme(Theme theme) {
        if (theme == null) theme = Theme.FLUX;
        activeTheme = theme;

        switch (theme) {
            case BLACK:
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
                TEXT_BODY           = 0xFFE4E6EA;
                TEXT_MUTED          = 0xFF94A3B8;
                TEXT_DIM            = 0xFF64748B;
                TEXT_ACCENT         = 0xFFE4E6EA;
                break;

            case ROSE:
                BG_DARK             = 0xFF16090C;
                PANEL_GLASS         = 0xB82A1317;
                PANEL_GLASS_HOVER   = 0xCC3D1C23;
                PANEL_GLASS_DEEP    = 0xD8100507;
                BORDER_GLASS        = 0x25F43F5E;
                BORDER_HOVER        = 0x70F43F5E;
                BORDER_FOCUS        = 0xFFF43F5E;
                SHADOW_COLOR        = 0x73000000;
                SHADOW_SOFT         = 0x30000000;

                ACCENT_CYAN         = 0xFFFB7185;
                ACCENT_SKY          = 0xFFF43F5E;
                ACCENT_INDIGO       = 0xFFE11D48;
                ACCENT_VIOLET       = 0xFFBE123C;
                ACCENT_GLOW         = 0xFFFDA4AF;

                TEXT_TITLE          = 0xFFFFF1F2;
                TEXT_BODY           = 0xFFFFE4E6;
                TEXT_MUTED          = 0xFFFDA4AF;
                TEXT_DIM            = 0xFFF43F5E;
                TEXT_ACCENT         = 0xFFF43F5E;
                break;

            case FLUX:
            default:
                BG_DARK             = 0xFF0B0F19;
                PANEL_GLASS         = 0xA60F172A;
                PANEL_GLASS_HOVER   = 0xBF1E293B;
                PANEL_GLASS_DEEP    = 0xD0070A11;
                BORDER_GLASS        = 0x14FFFFFF;
                BORDER_HOVER        = 0x5938BDF8;
                BORDER_FOCUS        = 0xFF38BDF8;
                SHADOW_COLOR        = 0x73000000;
                SHADOW_SOFT         = 0x30000000;

                ACCENT_CYAN         = 0xFF22D3EE;
                ACCENT_SKY          = 0xFF38BDF8;
                ACCENT_INDIGO       = 0xFF6366F1;
                ACCENT_VIOLET       = 0xFF818CF8;
                ACCENT_GLOW         = 0xFF7DD3FC;

                TEXT_TITLE          = 0xFFF8FAFC;
                TEXT_BODY           = 0xFFF1F5F9;
                TEXT_MUTED          = 0xFF94A3B8;
                TEXT_DIM            = 0xFF64748B;
                TEXT_ACCENT         = 0xFF38BDF8;
                break;
        }
    }

    public static int lerpColor(int color1, int color2, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (color1 >> 24) & 0xFF;
        int r1 = (color1 >> 16) & 0xFF;
        int g1 = (color1 >> 8) & 0xFF;
        int b1 = color1 & 0xFF;

        int a2 = (color2 >> 24) & 0xFF;
        int r2 = (color2 >> 16) & 0xFF;
        int g2 = (color2 >> 8) & 0xFF;
        int b2 = color2 & 0xFF;

        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int lerpColor(float t, int color1, int color2) {
        return lerpColor(color1, color2, t);
    }

    public static int withAlpha(int color, int alpha) {
        alpha = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static int withAlpha(int color, float alpha) {
        return withAlpha(color, (int) (alpha * 255.0f));
    }
}
