package com.fluxlauncher.mod.gui.components;

import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Hand-crafted 20-24px icon button matching Lunar Client obsidian glass aesthetics.
 * Supports standard icon button and sleek borderless close-style action.
 */
public class FluxCustomIconButton extends ClickableWidget {

    public interface PressAction {
        void onPress(FluxCustomIconButton button);
    }

    private final Identifier icon;
    private final PressAction pressAction;
    private float hoverAnimation = 0.0f;
    private boolean isPressedDown = false;
    private boolean isCloseButton = false;
    private long lastRenderNanos = 0;

    public FluxCustomIconButton(int x, int y, int size, Identifier icon, Text tooltipText, PressAction action) {
        super(x, y, size, size, tooltipText != null ? tooltipText : Text.empty());
        this.icon = icon;
        this.pressAction = action;
    }

    public FluxCustomIconButton setCloseStyle(boolean closeStyle) {
        this.isCloseButton = closeStyle;
        return this;
    }

    @Override
    public void onClick(Click click, boolean bl) {
        isPressedDown = true;
        com.fluxlauncher.mod.util.FluxSoundManager.playClick();
        if (pressAction != null) {
            pressAction.onPress(this);
        }
    }

    @Override
    public void onRelease(Click click) {
        isPressedDown = false;
        super.onRelease(click);
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = this.isHovered() && this.active;

        long now = System.nanoTime();
        if (lastRenderNanos == 0) lastRenderNanos = now;
        float dt = (now - lastRenderNanos) / 1_000_000_000.0f;
        lastRenderNanos = now;

        float target = hovered ? 1.0f : 0.0f;
        hoverAnimation = com.fluxlauncher.mod.util.FluxAnimationUtils.damp(hoverAnimation, target, 16.0f, dt);

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        int corner = 6; // Squircle 6px radius

        if (isCloseButton) {
            int dangerBg = FluxTheme.withAlpha(FluxTheme.STATUS_DANGER, 0.40f);
            int dangerBorder = FluxTheme.withAlpha(FluxTheme.STATUS_DANGER, 0.80f);
            int bgCol = FluxTheme.lerpColor(hoverAnimation, 0x1AFFFFFF, dangerBg);

            if (hoverAnimation > 0.02f) {
                int glowAlpha = (int) (hoverAnimation * 140);
                FluxRenderUtils.drawSmoothRoundedRect(context, x - 1, y - 1, w + 2, h + 2, corner + 1, 0, (glowAlpha << 24) | 0xFFFFFF);
            }

            FluxRenderUtils.drawSmoothRoundedRect(context, x, y, w, h, corner, bgCol, dangerBorder);

            if (icon != null) {
                int iconSize = 10;
                int iconX = x + (w - iconSize) / 2;
                int iconY = y + (h - iconSize) / 2 + (isPressedDown ? 1 : 0);
                int iconColor = FluxTheme.lerpColor(hoverAnimation, 0xFFA1A1AA, 0xFFFFFFFF);
                FluxRenderUtils.drawIcon(context, icon, iconX, iconY, iconSize, iconColor);
            }
        } else {
            int idleBg = 0xD00C0D12;
            int hoverBg = 0xE81C1D26;
            int pressedBg = 0xF5060709;

            int idleBorder = 0x24FFFFFF;
            int hoverBorder = 0x90FFFFFF;
            int pressedBorder = 0x40FFFFFF;

            int bgCol = isPressedDown ? pressedBg : FluxTheme.lerpColor(hoverAnimation, idleBg, hoverBg);
            int borderCol = isPressedDown ? pressedBorder : FluxTheme.lerpColor(hoverAnimation, idleBorder, hoverBorder);

            // Pure White Specular Glow on hover
            if (hoverAnimation > 0.02f) {
                int glowAlpha = (int) (hoverAnimation * 140);
                FluxRenderUtils.drawSmoothRoundedRect(context, x - 1, y - 1, w + 2, h + 2, corner + 1, 0, (glowAlpha << 24) | 0xFFFFFF);
            }

            FluxRenderUtils.drawSmoothRoundedRect(context, x, y, w, h, corner, bgCol, borderCol);

            if (icon != null) {
                int iconSize = Math.min(14, w - 6);
                int iconX = x + (w - iconSize) / 2;
                int iconY = y + (h - iconSize) / 2 + (isPressedDown ? 1 : 0);
                int iconColor = FluxTheme.lerpColor(hoverAnimation, 0xFFA1A1AA, 0xFFFFFFFF);
                FluxRenderUtils.drawIcon(context, icon, iconX, iconY, iconSize, iconColor);
            }
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
