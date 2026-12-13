package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.vector.FluxMenuMotion;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.EntryListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Eliminates vanilla header, footer gray separator lines, and dirt menu list background
 * across all scrollable lists (Options, Select World, Multiplayer, Video Settings, Controls, Keybinds, Language, Resource Packs, etc.)
 * giving a seamless, continuous Obsidian Cyber-Glass luxury finish, and steps smooth list scroll interpolation.
 */
@Mixin(EntryListWidget.class)
public abstract class EntryListWidgetMixin {

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void flux$stepSmoothScroll(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        EntryListWidget<?> self = (EntryListWidget<?>) (Object) this;
        if (((ScrollableWidgetAccessor) self).flux$isScrollbarDragged()) return;
        FluxMenuMotion.ScrollState state = FluxMenuMotion.peekScrollState(self);
        if (state == null || !state.initialized) return;
        double next = FluxMenuMotion.stepScroll(self, self.getScrollY(), self.getMaxScrollY());
        if (Math.abs(next - self.getScrollY()) > 0.001) {
            FluxMenuMotion.runApplyingScroll(() -> self.setScrollY(next));
        }
    }

    @Inject(method = "drawMenuListBackground", at = @At("HEAD"), cancellable = true)
    private void flux$cancelListBackground(DrawContext context, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled
                && com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(
                        net.minecraft.client.MinecraftClient.getInstance().currentScreen)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawHeaderAndFooterSeparators", at = @At("HEAD"), cancellable = true)
    private void flux$cancelSeparators(DrawContext context, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled
                && com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(
                        net.minecraft.client.MinecraftClient.getInstance().currentScreen)) {
            ci.cancel();
        }
    }
}
