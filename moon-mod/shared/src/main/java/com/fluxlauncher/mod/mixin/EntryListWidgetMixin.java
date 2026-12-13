package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.widget.EntryListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Eliminates vanilla header, footer gray separator lines, and dirt menu list background
 * across all scrollable lists (Options, Select World, Multiplayer, Video Settings, Controls, Keybinds, Language, Resource Packs, etc.)
 * giving a seamless, continuous Obsidian Cyber-Glass luxury finish.
 */
@Mixin(EntryListWidget.class)
public abstract class EntryListWidgetMixin {

    @Inject(method = "drawMenuListBackground", at = @At("HEAD"), cancellable = true)
    private void flux$cancelListBackground(DrawContext context, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled
                && !(MinecraftClient.getInstance().currentScreen instanceof KeybindsScreen)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawHeaderAndFooterSeparators", at = @At("HEAD"), cancellable = true)
    private void flux$cancelSeparators(DrawContext context, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled
                && !(MinecraftClient.getInstance().currentScreen instanceof KeybindsScreen)) {
            ci.cancel();
        }
    }
}
