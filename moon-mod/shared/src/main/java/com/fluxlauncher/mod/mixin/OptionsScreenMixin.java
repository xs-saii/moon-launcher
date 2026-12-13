package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.vector.FluxVectorOptionsMenu;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts OptionsScreen rendering so pure 1:1 hardware vector graphics render via Dear ImGui
 * while preserving 100% of Minecraft's native layout, positioning, and widgets.
 */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
    protected OptionsScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void flux$onInit(CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        FluxVectorOptionsMenu.onOpen();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderVectorOnly(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled) ci.cancel();
    }

}
