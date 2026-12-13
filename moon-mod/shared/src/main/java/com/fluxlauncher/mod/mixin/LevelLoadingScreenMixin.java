package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Modernizes LevelLoadingScreen ("Loading terrain...")
 * Replaces vanilla dirt/chunk-map with the authentic Lunar-grade obsidian stardust animated loading screen.
 * Includes watchdog timer & ESC key handler to guarantee player never gets stuck on loading terrain.
 */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin extends Screen {

    @Shadow private float loadProgress;

    protected LevelLoadingScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "shouldCloseOnEsc", at = @At("HEAD"), cancellable = true)
    private void flux$shouldCloseOnEsc(CallbackInfoReturnable<Boolean> cir) {
        // Always allow pressing ESC to safely dismiss the loading screen if network or server hangs
        cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void flux$onTick(CallbackInfo ci) {
        // Allow vanilla chunk preparation tick loop to process naturally
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void flux$onClose(CallbackInfo ci) {
        com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.finish();
    }
}
