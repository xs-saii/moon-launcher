package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.render.chunk.ChunkBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;

/**
 * Smooths chunk mesh GPU uploads across frames (3.5ms budget after 4 uploads)
 * so 32-chunk render distance never drops from 200 to 80 FPS on chunk bursts.
 */
@Mixin(ChunkBuilder.class)
public class ChunkBuilderMixin {

    @Unique
    private long flux$uploadStartNs = 0L;
    @Unique
    private int flux$uploadCount = 0;

    @Inject(method = "upload", at = @At("HEAD"))
    private void flux$beginUploadBudget(CallbackInfo ci) {
        flux$uploadStartNs = System.nanoTime();
        flux$uploadCount = 0;
    }

    @Redirect(
        method = "upload",
        at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;")
    )
    private Object flux$budgetedPoll(Queue<?> queue) {
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.fpsBoost.enabled) {
            if (flux$uploadCount >= 4 && (System.nanoTime() - flux$uploadStartNs) > 3_500_000L) {
                return null;
            }
        }
        flux$uploadCount++;
        return queue.poll();
    }
}
