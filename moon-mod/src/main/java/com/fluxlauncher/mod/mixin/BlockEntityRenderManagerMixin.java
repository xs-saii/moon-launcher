package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderManager.class)
public class BlockEntityRenderManagerMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <S extends BlockEntityRenderState> void flux$cullBlockEntity(
            S state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState, CallbackInfo ci) {
        if (state == null || state.pos == null || cameraState == null || cameraState.pos == null) {
            return;
        }
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.fpsBoost.enabled || !cfg.fpsBoost.blockEntityCulling) {
            return;
        }
        if (state.type == BlockEntityType.BEACON) {
            return;
        }

        int maxDist = Math.max(24, cfg.fpsBoost.entityDistance);
        double dx = (state.pos.getX() + 0.5) - cameraState.pos.x;
        double dy = (state.pos.getY() + 0.5) - cameraState.pos.y;
        double dz = (state.pos.getZ() + 0.5) - cameraState.pos.z;
        if (dx * dx + dy * dy + dz * dz > (double) (maxDist * maxDist)) {
            ci.cancel();
        }
    }
}
