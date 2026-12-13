package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.hiteffects.VanillaParticles;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerHitEffectsMixin {
    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;)V",
            at = @At("HEAD"), cancellable = true)
    private void flux$replaceEmitter(Entity entity, ParticleEffect effect, CallbackInfo ci) {
        if (VanillaParticles.replaceEmitter(entity, effect)) ci.cancel();
    }
}
