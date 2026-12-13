package com.fluxlauncher.mod.util;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * High-fidelity Custom Font Manager for Flux Client.
 * Eliminates Minecraft's default pixelated font across all Flux screens,
 * rendering crisp, modern geometric sans typography at all GUI scales.
 */
public final class FluxFont {

    public static final Identifier FONT_OUTFIT = Identifier.of("fluxmod", "flux");
    public static final Identifier FONT_BOLD = Identifier.of("fluxmod", "flux_bold");
    public static final Identifier FONT_POPPINS = Identifier.of("fluxmod", "flux_poppins");
    public static final Identifier FONT_INTER = Identifier.of("fluxmod", "flux_inter");
    public static final Identifier FONT_ID = FONT_OUTFIT;

    private static final StyleSpriteSource SOURCE_OUTFIT = new StyleSpriteSource.Font(FONT_OUTFIT);
    private static final StyleSpriteSource SOURCE_BOLD = new StyleSpriteSource.Font(FONT_BOLD);
    private static final StyleSpriteSource SOURCE_POPPINS = new StyleSpriteSource.Font(FONT_POPPINS);
    private static final StyleSpriteSource SOURCE_INTER = new StyleSpriteSource.Font(FONT_INTER);

    private static final Style STYLE_OUTFIT = Style.EMPTY.withFont(SOURCE_OUTFIT);
    private static final Style STYLE_BOLD = Style.EMPTY.withFont(SOURCE_BOLD);
    private static final Style STYLE_POPPINS = Style.EMPTY.withFont(SOURCE_POPPINS);
    private static final Style STYLE_INTER = Style.EMPTY.withFont(SOURCE_INTER);

    public static final Style FLUX_STYLE = STYLE_OUTFIT;

    private FluxFont() {}

    public static Identifier getCurrentFontId() {
        try {
            var cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
            if (cfg != null && cfg.fontChoice != null) {
                if ("POPPINS".equalsIgnoreCase(cfg.fontChoice)) return FONT_POPPINS;
                if ("INTER".equalsIgnoreCase(cfg.fontChoice)) return FONT_INTER;
            }
        } catch (Throwable ignored) {}
        return FONT_OUTFIT;
    }

    public static Style getFluxStyle() {
        try {
            var cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
            if (cfg != null && cfg.fontChoice != null) {
                if ("POPPINS".equalsIgnoreCase(cfg.fontChoice)) return STYLE_POPPINS;
                if ("INTER".equalsIgnoreCase(cfg.fontChoice)) return STYLE_INTER;
            }
        } catch (Throwable ignored) {}
        return STYLE_OUTFIT;
    }

    private static final java.util.Map<String, MutableText> CACHED_TEXT_NORMAL = new java.util.concurrent.ConcurrentHashMap<>(128);
    private static final java.util.Map<String, MutableText> CACHED_TEXT_BOLD = new java.util.concurrent.ConcurrentHashMap<>(128);
    private static final java.util.Map<String, Integer> CACHED_WIDTHS_NORMAL = new java.util.concurrent.ConcurrentHashMap<>(128);
    private static final java.util.Map<String, Integer> CACHED_WIDTHS_BOLD = new java.util.concurrent.ConcurrentHashMap<>(128);

    public static void clearFontCaches() {
        CACHED_TEXT_NORMAL.clear();
        CACHED_TEXT_BOLD.clear();
        CACHED_WIDTHS_NORMAL.clear();
        CACHED_WIDTHS_BOLD.clear();
    }

    /**
     * Converts a raw string into a Text instance styled with the custom Flux font if enabled.
     */
    public static MutableText text(String content) {
        return text(content, false);
    }

    /**
     * Converts a raw string into a Text instance styled with the genuine bold font asset if enabled.
     * Completely eliminates Minecraft's fake 1px ghost duplicate hack.
     * Uses zero-allocation string pooling for high-frequency HUD labels.
     */
    public static MutableText text(String content, boolean bold) {
        if (content == null || content.isEmpty()) return Text.literal("");
        if (content.length() <= 32) {
            var cache = bold ? CACHED_TEXT_BOLD : CACHED_TEXT_NORMAL;
            MutableText cached = cache.get(content);
            if (cached != null) return cached;
            MutableText created = createStyledText(content, bold);
            if (cache.size() < 256) {
                cache.put(content, created);
            }
            return created;
        }
        return createStyledText(content, bold);
    }

    private static MutableText createStyledText(String content, boolean bold) {
        try {
            if (!com.fluxlauncher.mod.config.FluxConfigManager.get().customFont) {
                MutableText t = Text.literal(content);
                if (bold) t.styled(s -> s.withBold(true));
                return t;
            }
        } catch (Throwable ignored) {}
        return Text.literal(content).setStyle(bold ? STYLE_BOLD : getFluxStyle());
    }

    /**
     * Converts an existing Minecraft Text instance (preserving team colors and formatting)
     * into custom Flux font typography.
     */
    public static Text styleText(Text original) {
        return styleText(original, false);
    }

    public static Text styleText(Text original, boolean bold) {
        if (original == null) return Text.literal("");
        try {
            var cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
            if (cfg == null || !cfg.masterEnabled || !cfg.customFont) return original;
            Style baseStyle = bold ? STYLE_BOLD : getFluxStyle();
            MutableText result = Text.empty();
            original.visit((style, text) -> {
                Style newStyle = style.withFont(baseStyle.getFont());
                result.append(Text.literal(text).setStyle(newStyle));
                return java.util.Optional.empty();
            }, Style.EMPTY);
            return result;
        } catch (Throwable t) {
            return original;
        }
    }

    /**
     * Flux-owned screens use the same Plus Jakarta Sans faces as the vector UI,
     * regardless of the optional global custom-font setting.
     */
    public static MutableText textForFluxUi(String content, boolean bold) {
        if (content == null || content.isEmpty()) return Text.literal("");
        return Text.literal(content).setStyle(bold ? STYLE_BOLD : STYLE_OUTFIT);
    }

    public static Text styleTextForFluxUi(Text original, boolean bold) {
        if (original == null) return Text.literal("");
        StyleSpriteSource font = bold ? SOURCE_BOLD : SOURCE_OUTFIT;
        MutableText result = Text.empty();
        original.visit((style, segment) -> {
            result.append(Text.literal(segment).setStyle(style.withFont(font)));
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    public static int getFluxUiWidth(TextRenderer tr, String content, boolean bold) {
        return content == null || content.isEmpty() ? 0 : tr.getWidth(textForFluxUi(content, bold));
    }

    public static String trimFluxUi(TextRenderer tr, String content, int maxWidth, boolean bold) {
        if (content == null || content.isEmpty() || maxWidth <= 0) return "";
        return tr.trimToWidth(textForFluxUi(content, bold), maxWidth).getString();
    }

    public static void drawCenteredFluxUi(DrawContext context, TextRenderer tr, String content,
                                          int centerX, int y, int color, boolean shadow, boolean bold) {
        if (content == null || content.isEmpty()) return;
        MutableText text = textForFluxUi(content, bold);
        int x = Math.round(centerX - tr.getWidth(text) / 2.0f);
        int alpha = (color >>> 24) & 0xFF;
        if (shadow && alpha > 15) {
            int shadowColor = ((int) (alpha * 0.28f) << 24);
            context.drawText(tr, text, x + 1, y + 1, shadowColor, false);
        }
        context.drawText(tr, text, x, y, color, false);
    }

    /**
     * Measures the rendered width of text using current font metrics.
     * Caches short strings to eliminate per-frame glyph layout traversals.
     */
    public static int getWidth(TextRenderer tr, String content) {
        return getWidth(tr, content, false);
    }

    public static int getWidth(TextRenderer tr, String content, boolean bold) {
        if (content == null || content.isEmpty()) return 0;
        if (content.length() <= 32) {
            var cache = bold ? CACHED_WIDTHS_BOLD : CACHED_WIDTHS_NORMAL;
            Integer cached = cache.get(content);
            if (cached != null) return cached;
            int w = tr.getWidth(text(content, bold));
            if (cache.size() < 256) {
                cache.put(content, w);
            }
            return w;
        }
        return tr.getWidth(text(content, bold));
    }

    public static int getWidth(TextRenderer tr, Text text) {
        try {
            if (!com.fluxlauncher.mod.config.FluxConfigManager.get().customFont) {
                return tr.getWidth(text);
            }
        } catch (Throwable ignored) {}
        return tr.getWidth(text.copy().setStyle(getFluxStyle()));
    }

    /**
     * Draws custom font text with alpha-safe color and subpixel baseline snapping.
     */
    public static void draw(DrawContext context, TextRenderer tr, String content, int x, int y, int color) {
        draw(context, tr, content, (float) x, (float) y, color, false);
    }

    public static void draw(DrawContext context, TextRenderer tr, String content, float x, float y, int color) {
        draw(context, tr, content, x, y, color, false);
    }

    /**
     * Draws custom font text with genuine bold font weight and subpixel baseline snapping.
     * Horizontal glyph baselines and stems are locked to physical pixels, eliminating chromatic blur.
     */
    public static void draw(DrawContext context, TextRenderer tr, String content, int x, int y, int color, boolean bold) {
        draw(context, tr, content, (float) x, (float) y, color, bold);
    }

    public static void draw(DrawContext context, TextRenderer tr, String content, float x, float y, int color, boolean bold) {
        if (content == null || content.isEmpty()) return;
        int c = (color & 0xFF000000) == 0 ? (0xFF000000 | color) : color;
        MutableText t = text(content, bold);
        // Subpixel baseline snapping: lock to exact physical screen pixels
        int sx = Math.round(x);
        int sy = Math.round(y);
        context.drawText(tr, t, sx, sy, c, false);
    }

    /**
     * Draws custom font text with soft low-opacity ambient drop shadow.
     */
    public static void drawWithShadow(DrawContext context, TextRenderer tr, String content, int x, int y, int color) {
        drawWithShadow(context, tr, content, (float) x, (float) y, color, false);
    }

    public static void drawWithShadow(DrawContext context, TextRenderer tr, String content, float x, float y, int color, boolean bold) {
        if (content == null || content.isEmpty()) return;
        int c = (color & 0xFF000000) == 0 ? (0xFF000000 | color) : color;
        MutableText t = text(content, bold);
        int sx = Math.round(x);
        int sy = Math.round(y);
        int a = (c >>> 24) & 0xFF;
        // Soft diffused shadow at +1px with ~28% opacity
        if (a > 15) {
            int shadowColor = ((int) (a * 0.28f) << 24) | 0x000000;
            context.drawText(tr, t, sx + 1, sy + 1, shadowColor, false);
        }
        context.drawText(tr, t, sx, sy, c, false);
    }

    /**
     * Draws horizontally centered text with subpixel baseline snapping.
     */
    public static void drawCentered(DrawContext context, TextRenderer tr, String content, int centerX, int y, int color) {
        drawCentered(context, tr, content, (float) centerX, (float) y, color, false, false);
    }

    public static void drawCentered(DrawContext context, TextRenderer tr, String content, float centerX, float y, int color) {
        drawCentered(context, tr, content, centerX, y, color, false, false);
    }

    public static void drawCentered(DrawContext context, TextRenderer tr, String content, int centerX, int y, int color, boolean shadow) {
        drawCentered(context, tr, content, (float) centerX, (float) y, color, shadow, false);
    }

    public static void drawCentered(DrawContext context, TextRenderer tr, String content, int centerX, int y, int color, boolean shadow, boolean bold) {
        drawCentered(context, tr, content, (float) centerX, (float) y, color, shadow, bold);
    }

    /**
     * Draws horizontally centered text with vector precision, genuine bold weight, and subpixel baseline snapping.
     */
    public static void drawCentered(DrawContext context, TextRenderer tr, String content, float centerX, float y, int color, boolean shadow, boolean bold) {
        if (content == null || content.isEmpty()) return;
        MutableText t = text(content, bold);
        int w = tr.getWidth(t);
        int c = (color & 0xFF000000) == 0 ? (0xFF000000 | color) : color;
        int sx = Math.round(centerX - w / 2.0f);
        int sy = Math.round(y);
        if (shadow) {
            int a = (c >>> 24) & 0xFF;
            if (a > 15) {
                int shadowColor = ((int) (a * 0.28f) << 24) | 0x000000;
                context.drawText(tr, t, sx + 1, sy + 1, shadowColor, false);
            }
        }
        context.drawText(tr, t, sx, sy, c, false);
    }

    /**
     * Safely and efficiently truncates text to fit within maxWidth using binary search.
     * Guaranteed termination in O(log N) iterations with zero thread blocking.
     */
    public static String trimToWidth(TextRenderer tr, String content, int maxWidth) {
        if (content == null || content.isEmpty()) return "";
        if (maxWidth <= 0) return "";
        if (getWidth(tr, content) <= maxWidth + 4) return content;

        String ellipsis = "...";
        int ellipsisW = getWidth(tr, ellipsis);
        if (ellipsisW >= maxWidth) {
            return ".";
        }

        int targetW = maxWidth - ellipsisW;
        int low = 0;
        int high = content.length();
        int best = 0;

        while (low <= high) {
            int mid = (low + high) >>> 1;
            String sub = content.substring(0, mid);
            if (getWidth(tr, sub) <= targetW) {
                best = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }

        return content.substring(0, best).trim() + ellipsis;
    }
}
