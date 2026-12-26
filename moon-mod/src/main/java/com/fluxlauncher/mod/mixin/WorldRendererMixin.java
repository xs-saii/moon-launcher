package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.AbstractChunkRenderData;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collections;
import java.util.List;

/**
 * Early section-level block entity culling inside WorldRenderer.fillBlockEntityRenderStates.
 * Skips BlockEntityRenderState extraction for entire 16x16x16 chunk sections beyond entityDistance
 * (preserving Beacons).
 */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {

    @Redirect(
        method = "fillBlockEntityRenderStates",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/chunk/AbstractChunkRenderData;getBlockEntities()Ljava/util/List;"
        )
    )
    private List<BlockEntity> flux$cullDistantSectionBlockEntities(AbstractChunkRenderData data) {
        List<BlockEntity> list = data.getBlockEntities();
        if (list.isEmpty()) {
            return list;
        }
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.fpsBoost.enabled || !cfg.fpsBoost.blockEntityCulling) {
            return list;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) {
            return list;
        }
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        // Check first block entity in this 16x16x16 section with a 24-block section margin
        BlockEntity first = list.get(0);
        if (first instanceof BeaconBlockEntity) {
            return list;
        }
        BlockPos pos = first.getPos();
        double limit = Math.max(24, cfg.fpsBoost.entityDistance) + 24.0;
        double dx = (pos.getX() + 0.5) - cam.x;
        double dy = (pos.getY() + 0.5) - cam.y;
        double dz = (pos.getZ() + 0.5) - cam.z;
        if (dx * dx + dy * dy + dz * dz > limit * limit) {
            // Preserve beacons if any exist in this section
            for (int i = 1; i < list.size(); i++) {
                if (list.get(i) instanceof BeaconBlockEntity) {
                    return list;
                }
            }
            return Collections.emptyList();
        }
        return list;
    }

    private static BlockPos flux$lastTargetBlock = null;
    private static long flux$targetEnterMs = 0L;

    @ModifyVariable(method = "drawBlockOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int flux$whiteBlockOutlineColor(int color) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.blockOutline == null || !cfg.blockOutline.enabled) return color;
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        BlockPos cur = null;
        if (mc != null && mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult bhr) {
            cur = bhr.getBlockPos();
        }
        if (cur != null && !cur.equals(flux$lastTargetBlock)) {
            flux$lastTargetBlock = cur.toImmutable();
            flux$targetEnterMs = now;
        } else if (cur == null) {
            flux$lastTargetBlock = null;
            flux$targetEnterMs = 0L;
        }
        float fadeMs = Math.max(0f, cfg.blockOutline.fadeMs);
        float ease = 1.0f;
        if (fadeMs > 10f) {
            float t = Math.max(0.0f, Math.min(1.0f, (now - flux$targetEnterMs) / fadeMs));
            float inv = 1.0f - t;
            ease = 1.0f - inv * inv * inv * inv;
        }
        int maxAlpha = Math.max(20, Math.min(255, Math.round(cfg.blockOutline.opacity * 255f)));
        int alpha = Math.max(8, Math.min(maxAlpha, Math.round(ease * maxAlpha)));
        return (alpha << 24) | (cfg.blockOutline.color & 0xFFFFFF);
    }

    @ModifyVariable(method = "drawBlockOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float flux$whiteBlockOutlineWidth(float width) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.blockOutline == null || !cfg.blockOutline.enabled) return width;
        float targetW = Math.max(1.0f, Math.min(4.0f, cfg.blockOutline.width));
        float fadeMs = Math.max(0f, cfg.blockOutline.fadeMs);
        float ease = 1.0f;
        if (fadeMs > 10f) {
            float t = Math.max(0.0f, Math.min(1.0f, (System.currentTimeMillis() - flux$targetEnterMs) / fadeMs));
            float inv = 1.0f - t;
            ease = 1.0f - inv * inv * inv * inv;
        }
        return Math.max(1.0f, targetW - 0.45f) + ease * 0.45f;
    }
}
