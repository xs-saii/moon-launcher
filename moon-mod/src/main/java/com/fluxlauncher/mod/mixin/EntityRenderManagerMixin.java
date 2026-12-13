package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderManager.class)
public class EntityRenderManagerMixin {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void onShouldRender(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (!FluxConfigManager.get().fpsBoost.enabled || !FluxConfigManager.get().fpsBoost.entityCulling) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return;
        }

        // Never cull the player's own model
        if (entity == client.player) {
            return;
        }

        int maxDist = FluxConfigManager.get().fpsBoost.entityDistance;
        double distSq = entity.squaredDistanceTo(client.player);

        // Cull distant general entities
        if (distSq > (double) (maxDist * maxDist)) {
            cir.setReturnValue(false);
            return;
        }

        // Aggressive culling for non-essential decorative entities beyond 32 blocks
        if (distSq > 1024.0) { // 32 * 32
            if (entity instanceof ItemEntity || entity instanceof ItemFrameEntity || entity instanceof ArmorStandEntity) {
                cir.setReturnValue(false);
            }
        }
    }
}
