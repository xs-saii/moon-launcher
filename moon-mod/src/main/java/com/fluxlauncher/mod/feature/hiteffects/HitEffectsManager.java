package com.fluxlauncher.mod.feature.hiteffects;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.mixin.PlayerEntityCriticalAccessor;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;

import java.util.Locale;

/**
 * Moon Client Hit Effects module.
 * Spawns stylized slash/burst/spark hit effects and replaces vanilla attack particles when enabled.
 */
public final class HitEffectsManager {
    private HitEffectsManager() {}

    public enum Preset {
        RENGOKU("Rengoku", 0xffffa456, Effects.Shape.FLAME, Effects.Shape.RING, Effects.Shape.EMBER, .95f, 10),
        SUKUNA("Sukuna", 0xffff587c, Effects.Shape.CUT, Effects.Shape.FRACTURE, Effects.Shape.SHARD, .21f, 8),
        THUNDER("Thunder", 0xff8fdcff, Effects.Shape.BOLT, Effects.Shape.SHOCK, Effects.Shape.STATIC, .15f, 7),
        FROST("Frost", 0xff94f8ef, Effects.Shape.ICE, Effects.Shape.CRYSTAL, Effects.Shape.SPLINTER, -.62f, 13),
        VOID("Void", 0xffce9cff, Effects.Shape.RIFT, Effects.Shape.GRAVITY, Effects.Shape.MOTE, 1.5f, 15),
        BLOOM("Bloom", 0xffffa3cc, Effects.Shape.PETALS, Effects.Shape.ROSETTE, Effects.Shape.PETAL, -1.25f, 14);

        public final String title;
        public final int accent;
        public final Effects.Shape stroke, burst, spark;
        public final float turn;
        public final int duration;

        Preset(String title, int accent, Effects.Shape stroke, Effects.Shape burst, Effects.Shape spark,
               float turn, int duration) {
            this.title = title;
            this.accent = accent;
            this.stroke = stroke;
            this.burst = burst;
            this.spark = spark;
            this.turn = turn;
            this.duration = duration;
        }

        public static Preset fromString(String name) {
            if (name == null) return RENGOKU;
            String upper = name.trim().toUpperCase(Locale.ROOT);
            for (Preset p : values()) {
                if (p.name().equals(upper)) return p;
            }
            return RENGOKU;
        }
    }

    public static void init() {
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            FluxConfig cfg = FluxConfigManager.get();
            if (cfg.masterEnabled && cfg.hitEffects != null && cfg.hitEffects.enabled
                    && cfg.hitEffects.opacity > 0f
                    && world instanceof ClientWorld level
                    && player == MinecraftClient.getInstance().player
                    && !player.isSpectator()
                    && target instanceof LivingEntity living
                    && living.isAlive()) {
                boolean charged = player.getAttackCooldownProgress(0.5f) > 0.9f;
                boolean crit = charged && ((PlayerEntityCriticalAccessor) player).flux$isCriticalHit(target);
                if (!cfg.hitEffects.criticalOnly || crit) {
                    Effects.emit(level, living, crit);
                    VanillaParticles.record(level, player, living, charged, crit);
                }
            }
            return ActionResult.PASS;
        });
    }

    public static void tick(MinecraftClient client) {
        if (client == null) return;
        Effects.trackWorld(client.world);
        VanillaParticles.trackWorld(client.world);
    }

    public static boolean isActive() {
        FluxConfig cfg = FluxConfigManager.get();
        return cfg.masterEnabled && cfg.hitEffects != null && cfg.hitEffects.enabled && cfg.hitEffects.opacity > 0f;
    }

    public static Preset getPreset() {
        FluxConfig cfg = FluxConfigManager.get();
        return cfg.hitEffects != null ? Preset.fromString(cfg.hitEffects.preset) : Preset.RENGOKU;
    }
}
