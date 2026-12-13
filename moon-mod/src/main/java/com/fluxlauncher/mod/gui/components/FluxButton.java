package com.fluxlauncher.mod.gui.components;

import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/**
 * Custom Lunar-style Cyber-Glass button widget.
 * Completely replaces vanilla Minecraft stone button textures with sleek rounded glass.
 */
public class FluxButton extends ClickableWidget {

    public interface PressAction {
        void onPress(FluxButton button);
    }

    private final PressAction pressAction;
    private boolean highlighted = false;

    public FluxButton(int x, int y, int width, int height, Text message, PressAction action) {
        super(x, y, width, height, message);
        this.pressAction = action;
    }

    public FluxButton setHighlighted(boolean highlighted) {
        this.highlighted = highlighted;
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
        int borderColor = highlighted 
                ? (hovered ? com.fluxlauncher.mod.theme.FluxTheme.BORDER_FOCUS : com.fluxlauncher.mod.theme.FluxTheme.BORDER_HOVER) 
                : (hovered ? com.fluxlauncher.mod.theme.FluxTheme.BORDER_HOVER : com.fluxlauncher.mod.theme.FluxTheme.BORDER_GLASS);
        int textColor = hovered ? com.fluxlauncher.mod.theme.FluxTheme.ACCENT_CYAN : (highlighted ? com.fluxlauncher.mod.theme.FluxTheme.TEXT_TITLE : com.fluxlauncher.mod.theme.FluxTheme.TEXT_BODY);

        // Draw rounded cyber-glass button
        FluxRenderUtils.drawRoundedRect(context, getX(), getY(), getWidth(), getHeight(), 4, bgColor, borderColor);

        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int textX = getX() + (getWidth() - tr.getWidth(getMessage())) / 2;
        int textY = getY() + (getHeight() - 8) / 2;
        FluxRenderUtils.drawText(context, tr, getMessage().getString(), textX, textY, textColor);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
