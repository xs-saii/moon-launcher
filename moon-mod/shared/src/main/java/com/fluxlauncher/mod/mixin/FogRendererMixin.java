package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Shadow private static boolean fogEnabled;

    @Inject(method = "getFogBuffer", at = @At("HEAD"))
    private void onGetFogBuffer(FogRenderer.FogType type, CallbackInfoReturnable<?> cir) {
        if (FluxConfigManager.get().fpsBoost.enabled && FluxConfigManager.get().fpsBoost.noFog) {
            fogEnabled = false;
        } else if (!FluxConfigManager.get().fpsBoost.noFog) {
            fogEnabled = true;
        }
    }
}
