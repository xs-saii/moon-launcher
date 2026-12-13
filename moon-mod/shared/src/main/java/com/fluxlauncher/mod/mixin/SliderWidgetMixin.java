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
        if (MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) {
            return;
        }

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean hovered = this.isHovered() || this.isSelected() || this.isFocused();
        boolean active = this.active;

        int corner = Math.min(8, Math.min(w / 2, h / 2));

        // 1. Subtle Ambient Drop Shadow
        FluxRenderUtils.drawSmoothRoundedRect(context, x, y + 1, w, h, corner, 0x40000000, 0);

        // 2. Obsidian Glass Track Bed
        int trackBg = !active ? 0x5505070B : (hovered ? 0xEE111724 : 0xD8080C14);
        int trackBorder = !active ? 0x1AFFFFFF : (hovered ? 0x80FFFFFF : 0x38FFFFFF);
        FluxRenderUtils.drawSmoothRoundedRect(context, x, y, w, h, corner, trackBg, trackBorder);

        // 3. Starlight Progress Fill Bar & Tactile Porcelain Handle
        int pad = 2;
        int handleW = Math.max(8, Math.min(12, (int) (10 * (h / 20.0f))));
        int handleH = Math.max(8, h - 4);
        int handleCorner = handleW / 2;
        int handleY = y + (h - handleH) / 2;
        int travel = Math.max(1, w - handleW - pad * 2);
        double clampedVal = Math.clamp(this.value, 0.0, 1.0);
        int handleX = x + pad + (int) Math.round(clampedVal * (double) travel);

        // Progress fill from left to handle center
        int fillW = handleX + handleW / 2 - (x + pad);
        if (fillW > 3 && active) {
            int fillBg = hovered ? 0x32FFFFFF : 0x20FFFFFF;
            FluxRenderUtils.drawSmoothRoundedRect(context, x + pad, y + pad, fillW, h - pad * 2, Math.max(2, corner - 2), fillBg, 0);
        }

        // Tactile Porcelain Pill Handle
        if (active) {
            // Drop shadow
            FluxRenderUtils.drawSmoothRoundedRect(context, handleX - 1, handleY + 1, handleW + 2, handleH + 2, handleCorner + 1, 0x45000000, 0);

            // Hover glow
            if (hovered) {
                FluxRenderUtils.drawSmoothRoundedRect(context, handleX - 1, handleY - 1, handleW + 2, handleH + 2, handleCorner + 1, 0x35FFFFFF, 0);
            }

            // Porcelain knob body
            int handleBg = hovered ? 0xFFFFFFFF : 0xFFF2F4F7;
            int handleBorder = hovered ? 0x55FFFFFF : 0x25FFFFFF;
            FluxRenderUtils.drawSmoothRoundedRect(context, handleX, handleY, handleW, handleH, handleCorner, handleBg, handleBorder);

            // Subtle vertical tactile grip groove in center of handle
            int gripX = handleX + handleW / 2;
            int gripPadY = 4;
            if (handleH > gripPadY * 2) {
                context.fill(gripX, handleY + gripPadY, gripX + 1, handleY + handleH - gripPadY, 0x35000000);
            }
        }

        // 4. Centered Typography with Drop Shadow (Always Crisp and Legible)
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int textColor = !active ? 0x75FFFFFF : 0xFFFFFFFF;
        int textY = y + (h - tr.fontHeight) / 2;
        int centerX = x + w / 2;

        String label = getMessage().getString();
        int labelWidth = FluxFont.getWidth(tr, label, true);
        float fittedWidth = Math.min(labelWidth, w - 8f);
        float labelLeft = centerX - fittedWidth / 2f;
        if (active && handleX < labelLeft + fittedWidth + 3f && handleX + handleW > labelLeft - 3f) {
            // Keep white lettering readable as the porcelain handle passes beneath it.
            FluxRenderUtils.drawSmoothRoundedRect(context, Math.round(labelLeft - 3f), textY - 2,
                    Math.round(fittedWidth + 6f), tr.fontHeight + 4, 3, 0xD9161B24, 0);
        }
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
