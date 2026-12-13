package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes all Minecraft Text Fields (Search bars, World name, Direct Connect, etc.)
 * with sleek obsidian glass styling, silky rounded corners, and pure white specular focus rings.
 * Completely replaces the vanilla cyan box texture with our signature luxury glass container.
 */
@Mixin(TextFieldWidget.class)
public abstract class TextFieldWidgetMixin extends ClickableWidget {

    @Shadow
    private boolean drawsBackground;

    protected TextFieldWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void flux$renderCyberGlassField(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled || !this.drawsBackground
                || net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) {
            return;
        }

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean focused = this.isFocused();
        boolean hovered = this.isHovered();

        int corner = Math.min(5, Math.min(w / 4, h / 4));

        // 1. Concentric ambient drop shadow
        FluxRenderUtils.drawSquircle(context, x, y + 1, w, h, corner, 0x40000000, 0x00000000);

        // 2. Translucent obsidian glass bed
        int bg = focused ? 0xE80E131E : (hovered ? 0xD00A0E16 : 0xB806080E);
        // Pure specular white border when focused, subtle white on hover/idle (Zero cyan)
        int border = focused ? 0xFFFFFFFF : (hovered ? 0x80FFFFFF : 0x30FFFFFF);

        FluxRenderUtils.drawSquircle(context, x, y, w, h, corner, bg, border);

        // Inset refractive highlight
        if (w > 8 && h > 8) {
            int innerBorder = focused ? 0x25FFFFFF : 0x10FFFFFF;
            FluxRenderUtils.drawSquircle(context, x + 1, y + 1, w - 2, h - 2, Math.max(1, corner - 1), 0x00000000, innerBorder);
        }
    }

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void flux$cancelVanillaCyanBox(DrawContext context, RenderPipeline pipeline, Identifier texture, int x, int y, int width, int height) {
        if (!FluxConfigManager.get().masterEnabled
                || net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) {
            context.drawGuiTexture(pipeline, texture, x, y, width, height);
        }
    }
}
