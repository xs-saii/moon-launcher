package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Custom Crosshair Rendering Engine for Flux Client.
 * Supports CS:GO / Lunar / Valorant style esports reticles:
 * - Cross (+), T-Shape, Dot, Circle, Arrow, Square, Hollow Cross, Chevron
 * - Full opacity alpha channel control
 * - Dynamic attack cooldown bloom
 * - Multi-pixel high-contrast outline for maximum visibility on bright/white terrain (snow, clouds, sky)
 * - Full ARGB color palette customization
 */
public class CrosshairManager {

    public static boolean render(DrawContext context, RenderTickCounter tickCounter) {
        FluxConfig config = FluxConfigManager.get();
        if (!config.masterEnabled || config.crosshair == null || !config.crosshair.enabled) {
            return false; // Render vanilla crosshair
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return false;
        }

        // Hide when debug F3 3D crosshair is active or debug hud
        if (client.getDebugHud().shouldShowDebugHud()) {
            return false;
        }

        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;

        FluxConfig.CrosshairConfig cfg = config.crosshair;
        int dynamicGap = Math.max(0, cfg.gap);
        if (cfg.dynamic && client.player != null) {
            float progress = client.player.getAttackCooldownProgress(0.0f);
            if (progress < 1.0f) {
                dynamicGap += (int) ((1.0f - progress) * 6.0f);
            }
        }

        float guiScale = (float) client.getWindow().getScaleFactor();
        float responsiveScale = Math.clamp(2f / Math.max(1f, guiScale), 0.75f, 1.5f);
        renderInternal(context, cx, cy, scaledForViewport(cfg, responsiveScale), Math.round(dynamicGap * responsiveScale));
        return true; // Cancel vanilla crosshair
    }

    /**
     * Renders a live crosshair preview into any screen context (e.g. settings modal).
     */
    public static void renderPreview(DrawContext context, int cx, int cy, FluxConfig.CrosshairConfig cfg) {
        if (cfg == null) return;
        renderInternal(context, cx, cy, cfg, Math.max(0, cfg.gap));
    }

    private static FluxConfig.CrosshairConfig scaledForViewport(FluxConfig.CrosshairConfig source, float factor) {
        FluxConfig.CrosshairConfig scaled = new FluxConfig.CrosshairConfig();
        scaled.enabled = source.enabled;
        scaled.shape = source.shape;
        scaled.color = source.color;
        scaled.size = Math.max(1, Math.round(source.size * factor));
        scaled.thickness = Math.max(1, Math.round(source.thickness * factor));
        scaled.gap = Math.max(0, Math.round(source.gap * factor));
        scaled.dot = source.dot;
        scaled.dotSize = Math.max(1, Math.round(source.dotSize * factor));
        scaled.outline = source.outline;
        scaled.outlineColor = source.outlineColor;
        scaled.outlineThickness = Math.max(1, Math.round(source.outlineThickness * factor));
        scaled.opacity = source.opacity;
        scaled.dynamic = source.dynamic;
        scaled.showThirdPerson = source.showThirdPerson;
        return scaled;
    }

    private static void renderInternal(DrawContext context, int cx, int cy, FluxConfig.CrosshairConfig cfg, int gap) {
        float opacity = Math.clamp(cfg.opacity, 0.1f, 1.0f);
        int alpha = (int) (opacity * 255.0f);

        int color = (cfg.color & 0x00FFFFFF) | (alpha << 24);
        int outlineAlpha = (int) (opacity * 0.92f * 255.0f);
        int outlineColor = (cfg.outlineColor & 0x00FFFFFF) | (outlineAlpha << 24);

        boolean outline = cfg.outline;
        int ot = Math.max(1, cfg.outlineThickness);

        int size = Math.max(1, cfg.size);
        int thick = Math.max(1, cfg.thickness);
        int halfThick = thick / 2;

        String shape = cfg.shape != null ? cfg.shape.toUpperCase() : "CROSS";

        switch (shape) {
            case "DOT" -> {
                drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
            }
            case "T_SHAPE" -> {
                // Left Arm
                drawArm(context, cx - gap - size, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                // Right Arm
                drawArm(context, cx + gap, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                // Bottom Arm
                drawArm(context, cx - halfThick, cy + gap, thick, size, outline, ot, color, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            case "CIRCLE" -> {
                drawCircleReticle(context, cx, cy, gap + size, color, outline, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            case "ARROW" -> {
                drawArrowReticle(context, cx, cy, gap, size, color, outline, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            case "SQUARE" -> {
                int side = (gap + size) * 2;
                int halfSide = side / 2;
                int left = cx - halfSide;
                int top = cy - halfSide;
                // Top border
                drawArm(context, left, top, side, thick, outline, ot, color, outlineColor);
                // Bottom border
                drawArm(context, left, top + side - thick, side, thick, outline, ot, color, outlineColor);
                // Left border
                drawArm(context, left, top + thick, thick, side - (thick * 2), outline, ot, color, outlineColor);
                // Right border
                drawArm(context, left + side - thick, top + thick, thick, side - (thick * 2), outline, ot, color, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            case "HOLLOW_CROSS" -> {
                int hollowGap = Math.max(2, gap + 2);
                drawArm(context, cx - halfThick, cy - hollowGap - size, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - halfThick, cy + hollowGap, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - hollowGap - size, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                drawArm(context, cx + hollowGap, cy - halfThick, size, thick, outline, ot, color, outlineColor);
            }
            case "CHEVRON" -> {
                int wingW = size + gap;
                for (int i = 0; i < size; i++) {
                    int lx = cx - gap - i;
                    int rx = cx + gap + i;
                    int ly = cy - gap - (i / 2);
                    context.fill(lx - ot, ly - ot, lx + thick + ot, ly + thick + ot, outlineColor);
                    context.fill(rx - ot, ly - ot, rx + thick + ot, ly + thick + ot, outlineColor);
                    context.fill(lx, ly, lx + thick, ly + thick, color);
                    context.fill(rx, ly, rx + thick, ly + thick, color);
                }
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            case "CROSS" -> {
                drawArm(context, cx - halfThick, cy - gap - size, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - halfThick, cy + gap, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - gap - size, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                drawArm(context, cx + gap, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
            default -> {
                drawArm(context, cx - halfThick, cy - gap - size, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - halfThick, cy + gap, thick, size, outline, ot, color, outlineColor);
                drawArm(context, cx - gap - size, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                drawArm(context, cx + gap, cy - halfThick, size, thick, outline, ot, color, outlineColor);
                if (cfg.dot) {
                    drawDot(context, cx, cy, cfg.dotSize, outline, ot, color, outlineColor);
                }
            }
        }
    }

    private static void drawArm(DrawContext context, int x, int y, int w, int h, boolean outline, int ot, int color, int outlineColor) {
        if (outline) {
            context.fill(x - ot, y - ot, x + w + ot, y + h + ot, outlineColor);
        } else {
            // Ambient subtle high-contrast border for visibility against snow/sky
            context.fill(x - 1, y - 1, x + w + 1, y + h + 1, (outlineColor & 0x00FFFFFF) | (0x45 << 24));
        }
        context.fill(x, y, x + w, y + h, color);
    }

    private static void drawDot(DrawContext context, int cx, int cy, int size, boolean outline, int ot, int color, int outlineColor) {
        int dSize = Math.max(2, size);
        int half = dSize / 2;
        int x = cx - half;
        int y = cy - half;
        if (outline) {
            context.fill(x - ot, y - ot, x + dSize + ot, y + dSize + ot, outlineColor);
        } else {
            context.fill(x - 1, y - 1, x + dSize + 1, y + dSize + 1, (outlineColor & 0x00FFFFFF) | (0x45 << 24));
        }
        context.fill(x, y, x + dSize, y + dSize, color);
    }

    private static void drawCircleReticle(DrawContext context, int cx, int cy, int radius, int color, boolean outline, int outlineColor) {
        int r = Math.max(4, radius);
        int diam = r * 2;
        if (outline) {
            // High-contrast 4-way offset outline for maximum visibility in snow, clouds and white terrain
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r - 1, cy - r, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r + 1, cy - r, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r, cy - r - 1, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r, cy - r + 1, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, outlineColor);
        } else {
            int ambientShadow = (outlineColor & 0x00FFFFFF) | (0x45 << 24);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r + 1, cy - r + 1, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, ambientShadow);
        }
        context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_CIRCLE, cx - r, cy - r, 0.0f, 0.0f, diam, diam, 128, 128, 128, 128, color);
    }

    private static void drawArrowReticle(DrawContext context, int cx, int cy, int gap, int size, int color, boolean outline, int outlineColor) {
        int w = Math.max(10, (gap + size) * 2);
        int h = Math.max(8, (gap + size));
        int x = cx - w / 2;
        int y = cy - h / 2;
        if (outline) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x - 1, y, 0.0f, 0.0f, w, h, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x + 1, y, 0.0f, 0.0f, w, h, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x, y - 1, 0.0f, 0.0f, w, h, 128, 128, 128, 128, outlineColor);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x, y + 1, 0.0f, 0.0f, w, h, 128, 128, 128, 128, outlineColor);
        } else {
            int ambientShadow = (outlineColor & 0x00FFFFFF) | (0x45 << 24);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x + 1, y + 1, 0.0f, 0.0f, w, h, 128, 128, 128, 128, ambientShadow);
        }
        context.drawTexture(RenderPipelines.GUI_TEXTURED, FluxRenderUtils.TEX_CROSSHAIR_ARROW, x, y, 0.0f, 0.0f, w, h, 128, 128, 128, 128, color);
    }
}
