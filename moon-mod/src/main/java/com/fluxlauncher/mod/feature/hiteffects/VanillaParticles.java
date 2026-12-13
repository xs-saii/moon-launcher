package com.fluxlauncher.mod.feature.hiteffects;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;

import java.util.Arrays;

public final class VanillaParticles {
    private static final int MAX_AGE_TICKS = 9;
    private static final Hit[] RECENT = new Hit[16];
    private static ClientWorld trackedWorld;
    private static int cursor;

    private VanillaParticles() {}

    static void trackWorld(ClientWorld world) {
        if (trackedWorld != world) {
            Arrays.fill(RECENT, null);
            trackedWorld = world;
            cursor = 0;
        }
    }

    static void record(ClientWorld world, PlayerEntity player, LivingEntity target, boolean charged, boolean critical) {
        trackWorld(world);
        double yaw = Math.toRadians(player.getYaw());
        boolean sweep = charged && !critical && player.isOnGround() && !player.isSprinting()
                && player.getMainHandStack().isIn(ItemTags.SWORDS);
        RECENT[cursor] = new Hit(world.getTime(), target.getId(), target.getX(), target.getBodyY(.5), target.getZ(),
                sweep, player.getX() - Math.sin(yaw), player.getBodyY(.5), player.getZ() + Math.cos(yaw));
        cursor = (cursor + 1) % RECENT.length;
    }

    public static boolean replaceEmitter(Entity target, ParticleEffect effect) {
        if (effect != ParticleTypes.CRIT && effect != ParticleTypes.ENCHANTED_HIT) return false;
        ClientWorld world = replacementWorld();
        if (world == null || target.getEntityWorld() != world) return false;
        for (Hit hit : RECENT) {
            if (isRecent(world, hit) && hit.targetId == target.getId()) return true;
        }
        return false;
    }

    public static boolean replacePacket(ParticleS2CPacket packet) {
        var type = packet.getParameters().getType();
        boolean sweep = type == ParticleTypes.SWEEP_ATTACK && packet.getCount() == 0;
        boolean damage = type == ParticleTypes.DAMAGE_INDICATOR && packet.getCount() > 0;
        if (!sweep && !damage) return false;
        ClientWorld world = replacementWorld();
        if (world == null) return false;
        for (Hit hit : RECENT) {
            if (!isRecent(world, hit)) continue;
            if (sweep && hit.sweep && near(packet, hit.sweepX, hit.sweepY, hit.sweepZ, .80)) return true;
            if (damage) {
                if (near(packet, hit.targetX, hit.targetY, hit.targetZ, .60)) return true;
                Entity target = world.getEntityById(hit.targetId);
                if (target != null && near(packet, target.getX(), target.getBodyY(.5), target.getZ(), .60)) return true;
            }
        }
        return false;
    }

    private static ClientWorld replacementWorld() {
        ClientWorld world = MinecraftClient.getInstance().world;
        return world != null && world == trackedWorld && HitEffectsManager.isActive() ? world : null;
    }

    private static boolean isRecent(ClientWorld world, Hit hit) {
        return hit != null && world.getTime() - hit.tick >= 0 && world.getTime() - hit.tick <= MAX_AGE_TICKS;
    }

    private static boolean near(ParticleS2CPacket packet, double x, double y, double z, double radius) {
        double dx = packet.getX() - x, dy = packet.getY() - y, dz = packet.getZ() - z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    private record Hit(long tick, int targetId, double targetX, double targetY, double targetZ, boolean sweep,
                       double sweepX, double sweepY, double sweepZ) {}
}
