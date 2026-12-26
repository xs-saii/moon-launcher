package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Lightweight client-side combat stats tracker for Combo Counter and Reach Display.
 */
public final class CombatStatsManager {
    private CombatStatsManager() {}

    private static volatile int combo = 0;
    private static volatile long lastHitMs = 0L;
    private static volatile double lastReach = 0.0;
    private static volatile long lastReachMs = 0L;
    private static float lastPlayerHp = -1f;
    private static boolean inited = false;

    public static void init() {
        if (inited) return;
        inited = true;
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && entity instanceof LivingEntity) {
                long now = System.currentTimeMillis();
                FluxConfig cfg = FluxConfigManager.get();
                int resetMs = (cfg.combo != null) ? Math.max(1000, cfg.combo.resetMs) : 3000;
                if (now - lastHitMs > resetMs) {
                    combo = 0;
                }
                combo++;
                lastHitMs = now;

                Vec3d eye = player.getEyePos();
                Box bb = entity.getBoundingBox();
                double cx = Math.max(bb.minX, Math.min(eye.x, bb.maxX));
                double cy = Math.max(bb.minY, Math.min(eye.y, bb.maxY));
                double cz = Math.max(bb.minZ, Math.min(eye.z, bb.maxZ));
                lastReach = eye.distanceTo(new Vec3d(cx, cy, cz));
                lastReachMs = now;
            }
            return ActionResult.PASS;
        });
    }

    public static void tick(MinecraftClient mc) {
        if (mc == null || mc.player == null) {
            combo = 0;
            lastPlayerHp = -1f;
            return;
        }
        float hp = mc.player.getHealth();
        if (lastPlayerHp >= 0f && hp < lastPlayerHp - 0.1f) {
            combo = 0; // Reset combo when taking damage
        }
        lastPlayerHp = hp;

        long now = System.currentTimeMillis();
        FluxConfig cfg = FluxConfigManager.get();
        int resetMs = (cfg.combo != null) ? Math.max(1000, cfg.combo.resetMs) : 3000;
        if (combo > 0 && now - lastHitMs > resetMs) {
            combo = 0;
        }
    }

    public static int getCombo() {
        return combo;
    }

    public static double getLastReach() {
        return lastReach;
    }

    public static boolean hasRecentReach() {
        return lastReach > 0.0 && (System.currentTimeMillis() - lastReachMs < 4000L);
    }

    public static double getSpeedBps(MinecraftClient mc, boolean includeVertical) {
        if (mc == null || mc.player == null) return 0.0;
        double dx = mc.player.getX() - mc.player.lastX;
        double dy = mc.player.getY() - mc.player.lastY;
        double dz = mc.player.getZ() - mc.player.lastZ;
        double dist = includeVertical
                ? Math.sqrt(dx * dx + dy * dy + dz * dz)
                : Math.sqrt(dx * dx + dz * dz);
        return dist * 20.0;
    }

    public static String getCurrentBiomeName(MinecraftClient mc) {
        if (mc == null || mc.world == null || mc.player == null) return "Unknown";
        try {
            var entry = mc.world.getBiome(mc.player.getBlockPos());
            var keyOpt = entry.getKey();
            if (keyOpt.isPresent()) {
                String path = keyOpt.get().getValue().getPath();
                String[] parts = path.split("_");
                StringBuilder sb = new StringBuilder();
                for (String p : parts) {
                    if (p.isEmpty()) continue;
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
                }
                return sb.toString();
            }
        } catch (Throwable ignored) {}
        return "Plains";
    }
}
