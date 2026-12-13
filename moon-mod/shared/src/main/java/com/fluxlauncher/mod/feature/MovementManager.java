package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import net.minecraft.client.MinecraftClient;

/**
 * Client-side Toggle Sprint & Sneak Manager.
 * Strictly simulates physical key states without modifying player speed or network packets.
 */
public class MovementManager {

    public static void tick() {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) {
            return;
        }

        if (FluxKeyBinds.toggleSprintKey != null && FluxKeyBinds.toggleSprintKey.wasPressed()) {
            cfg.movement.sprintActive = !cfg.movement.sprintActive;
            FluxConfigManager.save();
        }

        if (FluxKeyBinds.toggleSneakKey != null && FluxKeyBinds.toggleSneakKey.wasPressed()) {
            cfg.movement.sneakActive = !cfg.movement.sneakActive;
            FluxConfigManager.save();
        }

        if (cfg.movement.toggleSprint && cfg.movement.sprintActive) {
            client.options.sprintKey.setPressed(true);
        }

        if (cfg.movement.toggleSneak && cfg.movement.sneakActive && client.currentScreen == null) {
            client.options.sneakKey.setPressed(true);
        }
    }
}
