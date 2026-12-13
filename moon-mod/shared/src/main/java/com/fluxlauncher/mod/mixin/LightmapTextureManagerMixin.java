package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightmapTextureManager.class)
public class LightmapTextureManagerMixin {

    @Shadow private boolean dirty;

    private boolean lastFullbrightState = false;

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTick(CallbackInfo ci) {
        boolean currentFullbright = FluxConfigManager.get().fullbright.enabled;
        if (currentFullbright) {
            this.dirty = true;
        } else if (lastFullbrightState) {
            lastFullbrightState = false;
            this.dirty = true;
        }
        lastFullbrightState = currentFullbright;
    }

    @Redirect(
        method = "update",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;"
        )
    )
    private Object redirectGamma(SimpleOption<?> option) {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client != null && client.options != null && option == client.options.getGamma()) {
            if (FluxConfigManager.get().fullbright.enabled) {
                return (double) Math.max(12.0f, FluxConfigManager.get().fullbright.gamma);
            }
        }
        return option.getValue();
    }

    @Inject(method = "getDarkness", at = @At("HEAD"), cancellable = true)
    private void onGetDarkness(LivingEntity entity, float factor, float delta, CallbackInfoReturnable<Float> cir) {
        if (FluxConfigManager.get().fullbright.enabled) {
            cir.setReturnValue(0.0f);
        }
    }
}
