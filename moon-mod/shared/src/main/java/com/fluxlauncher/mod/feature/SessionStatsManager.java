package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.util.Locale;

/**
 * Session Statistics Tracker for Flux Client.
 * Tracks playtime, blocks mined, and distance traveled completely client-side
 * from normal gameplay observations without server advantages or exploits.
 */
public class SessionStatsManager {

    private static long sessionStartTime = System.currentTimeMillis();
    private static double lastX = 0;
    private static double lastY = 0;
    private static double lastZ = 0;
    private static boolean initializedPos = false;

    public static void init() {
        sessionStartTime = System.currentTimeMillis();
        initializedPos = false;
    }

    public static void onBlockBroken() {
        FluxConfig cfg = FluxConfigManager.get();
        cfg.sessionStats.blocksBroken++;
    }

    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            initializedPos = false;
            return;
        }

        if (!initializedPos) {
            lastX = player.getX();
            lastY = player.getY();
            lastZ = player.getZ();
            initializedPos = true;
            return;
        }

        double dx = player.getX() - lastX;
        double dy = player.getY() - lastY;
        double dz = player.getZ() - lastZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

        // Only accumulate reasonable movements (ignore respawns / huge teleports > 50 blocks in 1 tick)
        if (dist > 0.05 && dist < 50.0) {
            FluxConfig cfg = FluxConfigManager.get();
            cfg.sessionStats.distanceTraveled += dist;
        }

        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
    }

    public static String getPlaytimeFormatted() {
        long elapsed = System.currentTimeMillis() - sessionStartTime;
        long totalSecs = elapsed / 1000L;
        long hours = totalSecs / 3600L;
        long mins = (totalSecs % 3600L) / 60L;
        long secs = totalSecs % 60L;

        if (hours > 0) {
            return String.format(Locale.US, "%dh %02dm", hours, mins);
        } else {
            return String.format(Locale.US, "%02dm %02ds", mins, secs);
        }
    }

    public static String getDistanceFormatted() {
        FluxConfig cfg = FluxConfigManager.get();
        double dist = cfg.sessionStats.distanceTraveled;
        if (dist >= 1000.0) {
            return String.format(Locale.US, "%.1f km", dist / 1000.0);
        } else {
            return String.format(Locale.US, "%.0f m", dist);
        }
    }

    public static int getBlocksBroken() {
        return FluxConfigManager.get().sessionStats.blocksBroken;
    }

    public static void resetSession() {
        sessionStartTime = System.currentTimeMillis();
        FluxConfig cfg = FluxConfigManager.get();
        cfg.sessionStats.blocksBroken = 0;
        cfg.sessionStats.distanceTraveled = 0.0;
        FluxConfigManager.save();
    }
}
