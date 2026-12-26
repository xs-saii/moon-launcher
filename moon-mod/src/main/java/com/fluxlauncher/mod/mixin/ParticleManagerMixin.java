package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;

@Mixin(ParticleManager.class)
public class ParticleManagerMixin {

    @Shadow @Final private Queue<Particle> newParticles;

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void onAddParticle(Particle particle, CallbackInfo ci) {
        if (FluxConfigManager.get().fpsBoost.enabled && FluxConfigManager.get().fpsBoost.particleCulling) {
            int limit = FluxConfigManager.get().fpsBoost.maxParticles;
            if (this.newParticles.size() >= limit) {
                ci.cancel();
                return;
            }
            if (particle != null) {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null && mc.player != null) {
                    Box box = particle.getBoundingBox();
                    double dx = ((box.minX + box.maxX) * 0.5) - mc.player.getX();
                    double dy = ((box.minY + box.maxY) * 0.5) - mc.player.getY();
                    double dz = ((box.minZ + box.maxZ) * 0.5) - mc.player.getZ();
                    if (dx * dx + dy * dy + dz * dz > 1600.0) { // > 40 blocks
                        ci.cancel();
                    }
                }
            }
        }
    }
}
