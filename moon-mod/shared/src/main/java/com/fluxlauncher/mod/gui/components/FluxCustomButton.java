package com.fluxlauncher.mod.gui.components;

import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Hand-crafted Lunar-style Cyber-Glass button widget.
 * Features rounded corners, smooth delta-time hover animation,
 * tactile press feedback, and custom geometric sans typography.
 * Completely eliminates artificial radial glow blooms.
 */
public class FluxCustomButton extends ClickableWidget {

    public static final Identifier TEX_CARD_SQUIRCLE_IDLE = FluxRenderUtils.id("textures/gui/buttons/card_squircle_idle.png");
    public static final Identifier TEX_CARD_SQUIRCLE_HOVER = FluxRenderUtils.id("textures/gui/buttons/card_squircle_hover.png");

    public interface PressAction {
        void onPress(FluxCustomButton button);
    }

    private final PressAction pressAction;
    private boolean highlighted = false;
    private boolean primary = false;
    private boolean cardStyle = true; // Default to true so all Flux buttons use AppleMC squircle card style
    private int customCornerRadius = -1;
    private float hoverAnimation = 0.0f; // 0.0 (idle) to 1.0 (hovered)
    private boolean isPressedDown = false;
    private long lastRenderNanos = 0;
    private Identifier preRenderedIdle = null;
    private Identifier preRenderedHover = null;

    public FluxCustomButton(int x, int y, int width, int height, Text message, PressAction action) {
        super(x, y, width, height, message);
        this.pressAction = action;
    }

    public FluxCustomButton setPreRendered(Identifier idle, Identifier hover) {
        this.preRenderedIdle = idle;
        this.preRenderedHover = hover;
        return this;
    }

    public FluxCustomButton setCardStyle(boolean cardStyle) {
        this.cardStyle = cardStyle;
        return this;
    }

    public FluxCustomButton setCornerRadius(int radius) {
        this.customCornerRadius = radius;
        return this;
    }

    public FluxCustomButton setHighlighted(boolean highlighted) {
        this.highlighted = highlighted;
        return this;
    }

    public FluxCustomButton setPrimary(boolean primary) {
        this.primary = primary;
        return this;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    @Override
    public void onClick(Click click, boolean bl) {
        isPressedDown = true;
        if (this.pressAction != null) {
            this.pressAction.onPress(this);
        }
    }

    @Override
    public void onRelease(Click click) {
        isPressedDown = false;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = isHovered();

        // Calculate delta time
        long now = System.nanoTime();
        if (lastRenderNanos == 0) lastRenderNanos = now;
        float dt = (now - lastRenderNanos) / 1_000_000_000.0f;
        dt = Math.max(0.001f, Math.min(0.05f, dt));
        lastRenderNanos = now;

        // Smoothly damp hover animation
        float targetHover = hovered ? 1.0f : 0.0f;
        hoverAnimation = FluxAnimationUtils.damp(hoverAnimation, targetHover, 14.0f, dt);

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        // If configured with pre-rendered High-Res PNG textures (Main title buttons)
        if (this.preRenderedIdle != null) {
            int pressOffset = isPressedDown ? 1 : 0;
            int drawY = y + pressOffset;

            // 1. Draw pre-rendered Idle Texture (Hardware Bilinear, crisp typography and smooth Apple squircle)
            context.drawTexture(RenderPipelines.GUI_TEXTURED, preRenderedIdle, x, drawY, 0.0f, 0.0f, w, h, 816, 88, 816, 88, 0xFFFFFFFF);

            // 2. Draw pre-rendered Hover Texture with pure white luminous glow
            if (hoverAnimation > 0.01f && preRenderedHover != null) {
                int hoverAlpha = (int) (Math.min(1.0f, hoverAnimation) * 255.0f);
                int hoverColor = (hoverAlpha << 24) | 0x00FFFFFF;
                context.drawTexture(RenderPipelines.GUI_TEXTURED, preRenderedHover, x, drawY, 0.0f, 0.0f, w, h, 816, 88, 816, 88, hoverColor);
            }
            return;
        }

        // If configured as exact SVG AppleMC squircle card (Multiplayer test button)
        // Uses 9-slice + vector text to guarantee 100% distortion-free rendering at ALL resolutions & scales
        if (this.cardStyle) {
            int corner = 7; // Silky smooth AppleMC squircle radius
            int pressOffset = isPressedDown ? 1 : 0;
            int drawY = y + pressOffset;

            // 1. Subtle perimeter contour border glow on hover (conforms to squircle corners) - Pure White Specular Glow
            if (hoverAnimation > 0.02f) {
                int glowAlpha1 = (int) (hoverAnimation * 155); // Prominent luminous white contour
                int glowColor1 = (glowAlpha1 << 24) | 0xFFFFFF;
                FluxRenderUtils.drawSmoothRoundedRect(context, x - 1, drawY - 1, w + 2, h + 2, corner + 1, 0, glowColor1);
                
                int glowAlpha2 = (int) (hoverAnimation * 85); // Soft white starlight aura bloom
                int glowColor2 = (glowAlpha2 << 24) | 0xFFFFFF;
                FluxRenderUtils.drawSmoothRoundedRect(context, x - 2, drawY - 2, w + 4, h + 4, corner + 2, 0, glowColor2);
            }

            // 2. Draw Base Surface (Primary porcelain white or analytical squircle card)
            if (this.primary) {
                int primaryBg = FluxTheme.lerpColor(hoverAnimation, 0xFFFFFFFF, 0xFFE2E8F0);
                FluxRenderUtils.drawAnalyticalRoundedRect(context, x, drawY, w, h, corner, primaryBg, 0xFFFFFFFF, true);
            } else {
                // Analytical subpixel squircle button body with top specular hairline
                int btnBg = FluxTheme.lerpColor(hoverAnimation, 0xCC111624, 0xEE1E2638);
                int btnBorder = FluxTheme.lerpColor(hoverAnimation, 0x30FFFFFF, 0x90FFFFFF);
                FluxRenderUtils.drawAnalyticalRoundedRect(context, x, drawY, w, h, corner, btnBg, btnBorder, true);
            }

            // 4. Render label with bold refined typography (crisp native resolution, zero squashing)
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            int textColor;
            if (this.primary) {
                textColor = 0xFF09090B; // Deep dark on white primary
            } else {
                textColor = FluxTheme.lerpColor(hoverAnimation, FluxTheme.TEXT_TITLE, 0xFFFFFFFF);
            }
            int textY = y + (h - tr.fontHeight) / 2 + pressOffset;
            int centerX = x + w / 2;

            String rawLabel = getMessage().getString();
            int textW = FluxFont.getWidth(tr, rawLabel);
            int maxAllowedW = w - 12;

            if (textW <= maxAllowedW) {
                FluxFont.drawCentered(context, tr, rawLabel, centerX, textY, textColor, false, true); // Bold native crisp scale
            } else {
                float scale = (float) maxAllowedW / (float) textW;
                context.getMatrices().pushMatrix();
                context.getMatrices().translate((float) centerX, (float) (textY + 4));
                context.getMatrices().scale(scale, scale);
                context.getMatrices().translate((float) -centerX, (float) -(textY + 4));
                FluxFont.drawCentered(context, tr, rawLabel, centerX, textY, textColor, false, true); // Bold scaled to fit
                context.getMatrices().popMatrix();
            }
            return;
        }

        // 1. Draw smooth anti-aliased AppleMC Squircle Glass Button
        int corner;
        if (customCornerRadius > 0) {
            corner = customCornerRadius;
        } else if (cardStyle) {
            corner = 6;
        } else {
            corner = Math.min(6, Math.min(w / 2, h / 2));
        }

        // Subtle perimeter contour border glow on hover - Pure White Glow
        if (hoverAnimation > 0.02f) {
            int glowAlpha1 = (int) (hoverAnimation * 155);
            int glowColor1 = (glowAlpha1 << 24) | 0xFFFFFF;
            FluxRenderUtils.drawSmoothRoundedRect(context, x - 1, y - 1, w + 2, h + 2, corner + 1, 0, glowColor1);
            
            int glowAlpha2 = (int) (hoverAnimation * 85);
            int glowColor2 = (glowAlpha2 << 24) | 0xFFFFFF;
            FluxRenderUtils.drawSmoothRoundedRect(context, x - 2, y - 2, w + 4, h + 4, corner + 2, 0, glowColor2);
        }

        int idleBg = 0x550F141F;       // Lunar-grade frosted cyber glass
        int hoverBg = 0x85182232;      // Elevated cyber glass
        int pressedBg = 0xB0080B10;    // Tactile pressed depth
        int highlightBg = 0x70182232;

        int idleBorder = 0x45FFFFFF;   // Crisp specular outline
        int hoverBorder = 0x90FFFFFF;  // Focused specular highlight
        int pressedBorder = 0x40FFFFFF;
        int highlightBorder = 0x75FFFFFF;

        int bgColor;
        int borderColor;
        if (this.primary) {
            bgColor = FluxTheme.lerpColor(hoverAnimation, 0xFFFFFFFF, 0xFFE4E4E7);
            borderColor = 0xFFFFFFFF;
        } else if (isPressedDown && hovered) {
            bgColor = pressedBg;
            borderColor = pressedBorder;
        } else if (this.highlighted) {
            bgColor = highlightBg;
            borderColor = highlightBorder;
        } else {
            bgColor = FluxTheme.lerpColor(hoverAnimation, idleBg, hoverBg);
            borderColor = FluxTheme.lerpColor(hoverAnimation, idleBorder, hoverBorder);
        }

        // Draw clean rounded rectangle button with AppleMC squircle curvature
        FluxRenderUtils.drawSmoothRoundedRect(context, x, y, w, h, corner, bgColor, borderColor);

        // 2. Render label with refined, minimalist typography (scaled down slightly for luxury feel)
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int textColor;
        if (this.primary) {
            textColor = 0xFF09090B; // Deep dark high-contrast on white primary
        } else {
            int baseText = highlighted ? FluxTheme.TEXT_TITLE : FluxTheme.TEXT_BODY;
            int hoverText = 0xFFFFFFFF;
            textColor = FluxTheme.lerpColor(hoverAnimation, baseText, hoverText);
        }

        int textY = y + (h - tr.fontHeight) / 2 + (isPressedDown ? 1 : 0);
        int centerX = x + w / 2;

        String rawLabel = getMessage().getString();
        int textW = FluxFont.getWidth(tr, rawLabel);
        float baseScale = cardStyle ? 0.78f : 0.88f; // AppleMC refined minimalist font scaling (smaller for card style)
        float maxAllowedW = (float) (w - 8);
        float finalScale = (textW * baseScale > maxAllowedW) ? (maxAllowedW / (float) textW) : baseScale;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate((float) centerX, (float) (textY + 4));
        context.getMatrices().scale(finalScale, finalScale);
        context.getMatrices().translate((float) -centerX, (float) -(textY + 4));
        FluxFont.drawCentered(context, tr, rawLabel, centerX, textY, textColor, false, true); // Bold font
        context.getMatrices().popMatrix();
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
