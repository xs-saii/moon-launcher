package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Thread-local 8-slot cache for ClientWorld.getColor(BlockPos, ColorResolver).
 * Eliminates repeated BiomeColorCache lookups across multiple faces/vertices of the same block.
 */
@Mixin(ClientWorld.class)
public class ClientWorldMixin {

    @Unique
    private static final int CACHE_SLOTS = 8;
    @Unique
    private static final int CACHE_MASK = CACHE_SLOTS - 1;

    @Unique
    private static final class LocalColorCache {
        final long[] keys = new long[CACHE_SLOTS];
        final ColorResolver[] resolvers = new ColorResolver[CACHE_SLOTS];
        final int[] colors = new int[CACHE_SLOTS];
        final boolean[] valid = new boolean[CACHE_SLOTS];
    }

    @Unique
    private static final ThreadLocal<LocalColorCache> FLUX_COLOR_CACHE =
            ThreadLocal.withInitial(LocalColorCache::new);

    @Inject(method = "getColor", at = @At("HEAD"), cancellable = true)
    private void flux$fastCachedBiomeColor(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> cir) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.fpsBoost.enabled) {
            return;
        }
        long key = pos.asLong();
        int slot = (int) ((key ^ (key >>> 32)) & CACHE_MASK);
        LocalColorCache cache = FLUX_COLOR_CACHE.get();
        if (cache.valid[slot] && cache.keys[slot] == key && cache.resolvers[slot] == resolver) {
            cir.setReturnValue(cache.colors[slot]);
        }
    }

    @Inject(method = "getColor", at = @At("RETURN"))
    private void flux$storeCachedBiomeColor(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> cir) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.fpsBoost.enabled) {
            return;
        }
        long key = pos.asLong();
        int slot = (int) ((key ^ (key >>> 32)) & CACHE_MASK);
        LocalColorCache cache = FLUX_COLOR_CACHE.get();
        cache.keys[slot] = key;
        cache.resolvers[slot] = resolver;
        cache.colors[slot] = cir.getReturnValueI();
        cache.valid[slot] = true;
    }
}
