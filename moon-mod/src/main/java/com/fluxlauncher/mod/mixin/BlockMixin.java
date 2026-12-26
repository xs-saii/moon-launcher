package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Smart Leaves culling: skips internal faces between adjacent leaf blocks while
 * keeping outer leaf faces Fancy, cutting forest triangle counts dramatically.
 */
@Mixin(Block.class)
public class BlockMixin {

    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true)
    private static void flux$cullInnerLeafFaces(BlockState state, BlockState otherState, Direction side,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (state.getBlock() instanceof LeavesBlock && otherState.getBlock() instanceof LeavesBlock) {
            FluxConfig cfg = FluxConfigManager.get();
            if (cfg.masterEnabled && cfg.fpsBoost.enabled && cfg.fpsBoost.smartLeaves) {
                cir.setReturnValue(false);
            }
        }
    }
}
