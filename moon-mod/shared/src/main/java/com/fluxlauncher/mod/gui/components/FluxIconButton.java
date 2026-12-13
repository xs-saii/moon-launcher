package com.fluxlauncher.mod.gui.components;

import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Custom square icon button widget with cyber-glass styling and hover effects.
 */
public class FluxIconButton extends ClickableWidget {

    public interface PressAction {
        void onPress(FluxIconButton button);
    }

    private final Identifier icon;
    private final PressAction pressAction;
    private int iconPadding = 3;

    public FluxIconButton(int x, int y, int size, Identifier icon, Text tooltipText, PressAction action) {
        super(x, y, size, size, tooltipText != null ? tooltipText : Text.empty());
        this.icon = icon;
        this.pressAction = action;
        if (tooltipText != null) {
            this.setTooltip(Tooltip.of(tooltipText));
        }
    }

    public FluxIconButton setIconPadding(int padding) {
        this.iconPadding = padding;
        return this;
    }

    @Override
    public void onClick(Click click, boolean bl) {
        playDownSound(MinecraftClient.getInstance().getSoundManager());
        if (pressAction != null) {
            pressAction.onPress(this);
        }
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = this.isHovered();
        int bgColor = hovered ? com.fluxlauncher.mod.theme.FluxTheme.PANEL_GLASS_HOVER : com.fluxlauncher.mod.theme.FluxTheme.PANEL_GLASS;
        int borderColor = hovered ? com.fluxlauncher.mod.theme.FluxTheme.BORDER_FOCUS : com.fluxlauncher.mod.theme.FluxTheme.BORDER_GLASS;

        FluxRenderUtils.drawRoundedRect(context, getX(), getY(), getWidth(), getHeight(), 3, bgColor, borderColor);

        int iconSize = getWidth() - (iconPadding * 2);
        if (icon != null && iconSize > 0) {
            FluxRenderUtils.drawIcon(context, icon, getX() + iconPadding, getY() + iconPadding, iconSize);
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
