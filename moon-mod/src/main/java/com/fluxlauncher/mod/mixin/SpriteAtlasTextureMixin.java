package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.texture.SpriteAtlasTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Throttles animated sprite atlas uploads (water, lava, fire, prismarine, etc.)
 * to every 2nd tick, halving per-tick GPU texture sub-image upload overhead.
 */
@Mixin(SpriteAtlasTexture.class)
public class SpriteAtlasTextureMixin {

    @Unique
    private int flux$animTick = 0;

    @Inject(method = "tickAnimatedSprites", at = @At("HEAD"), cancellable = true)
    private void flux$throttleAnimatedSprites(CallbackInfo ci) {
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.fpsBoost.enabled && cfg.fpsBoost.animatedSpriteThrottle) {
            if ((++flux$animTick % 3) != 0) {
                ci.cancel();
            }
        }
    }
}
