package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes all Minecraft sliders (FOV, Volume, Sensitivity, GUI Scale, etc.)
 * with sharp, anti-aliased Lunar-grade obsidian glass tracks and tactile porcelain capsule handles.
 */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin extends ClickableWidget {

    @Shadow
    protected double value;

    protected SliderWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void flux$renderWidget(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }
        if (!com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(MinecraftClient.getInstance().currentScreen)) {
            return;
        }
        if (MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) {
            return;
        }

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean hovered = this.isHovered() || this.isSelected() || this.isFocused();
        boolean active = this.active;

        int corner = Math.min(7, Math.min(w / 2, h / 2));

        // 1. Smoked Obsidian Glass Track Bed (#101013 -> #1C1C21 on hover)
        int trackBg = !active ? 0x80101013 : (hovered ? 0xEB1C1C21 : 0xD7101013);
        int trackBorder = !active ? 0x1AFFFFFF : (hovered ? 0x61FFFFFF : 0x29FFFFFF);
        FluxRenderUtils.drawAnalyticalRoundedRect(context, x, y, w, h, corner, trackBg, trackBorder, true);

        // 3. Clean Frosted Fill + Sleek Bottom Accent Rail (zero overlap with centered label)
        int pad = 2;
        double clampedVal = Math.clamp(this.value, 0.0, 1.0);
        int fillW = (int) Math.round((w - pad * 2) * clampedVal);
        if (fillW > 3 && active) {
            int fillBg = hovered ? 0x24FFFFFF : 0x14FFFFFF;
            FluxRenderUtils.drawSmoothRoundedRect(context, x + pad, y + pad, fillW, h - pad * 2, Math.max(2, corner - 2), fillBg, 0);
        }

        int railPad = 6;
        int railW = Math.max(1, w - railPad * 2);
        int railY = y + h - 4;
        context.fill(x + railPad, railY, x + railPad + railW, railY + 2, 0xB30A0A0D);
        if (active && clampedVal > 0.005) {
            int activeRailW = Math.max(2, (int) Math.round(railW * clampedVal));
            int railCol = hovered ? 0xE6FFFFFF : 0xA6FFFFFF;
            context.fill(x + railPad, railY, x + railPad + activeRailW, railY + 2, railCol);
        }

        // 4. Centered Typography with Drop Shadow (Always Crisp and Legible)
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int textColor = !active ? 0x75FFFFFF : 0xFFFFFFFF;
        int textY = y + (h - tr.fontHeight - 2) / 2;
        int centerX = x + w / 2;

        String label = getMessage().getString();
        int labelWidth = FluxFont.getWidth(tr, label, true);
        if (labelWidth > w - 8 && labelWidth > 0) {
            float textScale = Math.max(0.01f, (w - 8f) / labelWidth);
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(centerX, textY + 4f);
            context.getMatrices().scale(textScale, textScale);
            context.getMatrices().translate(-centerX, -(textY + 4f));
            FluxFont.drawCentered(context, tr, label, centerX, textY, textColor, true, true);
            context.getMatrices().popMatrix();
        } else {
            FluxFont.drawCentered(context, tr, label, centerX, textY, textColor, true, true);
        }

        ci.cancel();
    }
}
