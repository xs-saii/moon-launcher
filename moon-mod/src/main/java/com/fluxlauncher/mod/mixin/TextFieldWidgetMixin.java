package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Styles vanilla TextFieldWidget (world search, server IP, world name, etc.)
 * with smoked obsidian glass while preserving native text, selection, and cursor rendering.
 */
@Mixin(TextFieldWidget.class)
public abstract class TextFieldWidgetMixin extends ClickableWidget {

    @Shadow
    private boolean drawsBackground;

    @Unique
    private boolean flux$savedDrawsBackground = false;

    protected TextFieldWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void flux$renderGlassBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        flux$savedDrawsBackground = this.drawsBackground;
        // Keep Minecraft default TextFieldWidget rendering so typed text/cursor is always clearly visible
    }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void flux$restoreDrawsBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        this.drawsBackground = flux$savedDrawsBackground;
    }
}
