package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.vector.FluxVectorOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the high-DPI hardware vector overlay at the HEAD of RenderSystem.flipFrame.
 * Directly replicated from ApertureMod / Star Client architecture.
 * Completely bypasses Minecraft's DrawContext, GUI scale matrix, and vanilla shaders.
 */
@Mixin(targets = "com.mojang.blaze3d.systems.RenderSystem", remap = false)
public abstract class RenderSystemMixin {
    @Unique
    private static boolean flux$priorityBoosted = false;

    @Inject(method = "flipFrame", at = @At("HEAD"), remap = false)
    private static void flux$renderVectorOverlay(CallbackInfo ci) {
        if (!flux$priorityBoosted) {
            flux$priorityBoosted = true;
            try {
                Thread.currentThread().setPriority(Math.min(Thread.MAX_PRIORITY, Thread.NORM_PRIORITY + 2));
            } catch (Throwable ignored) {}
        }
        FluxVectorOverlay.render();
    }
}
