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

    private static boolean prevToggleSprint = false;
    private static boolean prevToggleSneak = false;
    private static boolean wasScreenOpen = false;
    private static boolean sneakHeldWasDown = false;
    private static long sneakHeldStartMs = 0L;
    private static boolean toggleSprintKeyWasDown = false;
    private static boolean toggleSneakKeyWasDown = false;

    /**
     * Applied before player movement ticks so toggled states take effect cleanly on the exact tick.
     */
    public static void applyBeforeTick(MinecraftClient client) {
        FluxConfig cfg = FluxConfigManager.get();
        if (client == null || client.player == null || client.options == null) return;

        if (!cfg.masterEnabled) {
            if (prevToggleSprint) {
                client.options.sprintKey.setPressed(false);
                prevToggleSprint = false;
            }
            if (prevToggleSneak) {
                client.options.sneakKey.setPressed(false);
                prevToggleSneak = false;
            }
            return;
        }

        if (cfg.movement.toggleSprint && cfg.movement.sprintActive && client.currentScreen == null) {
            client.options.sprintKey.setPressed(true);
            prevToggleSprint = true;
        } else if (prevToggleSprint) {
            client.options.sprintKey.setPressed(false);
            prevToggleSprint = false;
        }

        if (cfg.movement.toggleSneak && cfg.movement.sneakActive && client.currentScreen == null) {
            client.options.sneakKey.setPressed(true);
            prevToggleSneak = true;
        } else if (prevToggleSneak) {
            client.options.sneakKey.setPressed(false);
            prevToggleSneak = false;
        }
    }

    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null) return;

        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || client.player == null) {
            sneakHeldWasDown = false;
            return;
        }

        // Drain key presses cleanly when UI screens open/close
        if (client.currentScreen != null) {
            wasScreenOpen = true;
            sneakHeldWasDown = false;
            if (prevToggleSneak) {
                client.options.sneakKey.setPressed(false);
                prevToggleSneak = false;
            }
            return;
        } else if (wasScreenOpen) {
            wasScreenOpen = false;
            while (client.options.sprintKey.wasPressed()) {}
            while (client.options.sneakKey.wasPressed()) {}
            if (FluxKeyBinds.toggleSprintKey != null) while (FluxKeyBinds.toggleSprintKey.wasPressed()) {}
            if (FluxKeyBinds.toggleSneakKey != null) while (FluxKeyBinds.toggleSneakKey.wasPressed()) {}
        }

        // 1. Toggle Sprint: dedicated Toggle Sprint key OR tapping vanilla Sprint key
        boolean rawToggleSprintDown = isVanillaKeyPhysicallyDown(client, FluxKeyBinds.toggleSprintKey);
        boolean dedicatedSprintTap = (FluxKeyBinds.toggleSprintKey != null && FluxKeyBinds.toggleSprintKey.wasPressed())
                || (rawToggleSprintDown && !toggleSprintKeyWasDown);
        toggleSprintKeyWasDown = rawToggleSprintDown;
        boolean vanillaSprintTap = cfg.movement.toggleSprint && client.options.sprintKey.wasPressed();
        if (dedicatedSprintTap || vanillaSprintTap) {
            if (!cfg.movement.toggleSprint) {
                cfg.movement.toggleSprint = true;
            }
            cfg.movement.sprintActive = !cfg.movement.sprintActive;
            if (!cfg.movement.sprintActive) {
                client.options.sprintKey.setPressed(false);
                prevToggleSprint = false;
            }
            FluxConfigManager.save();
        } else if (!cfg.movement.toggleSprint && cfg.movement.sprintActive) {
            cfg.movement.sprintActive = false;
            client.options.sprintKey.setPressed(false);
            prevToggleSprint = false;
        }

        // 2. Toggle Sneak: dedicated Toggle Sneak key always toggles; quick tap (<260ms) of vanilla Sneak key also toggles when enabled
        boolean rawToggleSneakDown = isVanillaKeyPhysicallyDown(client, FluxKeyBinds.toggleSneakKey);
        boolean dedicatedSneakTap = (FluxKeyBinds.toggleSneakKey != null && FluxKeyBinds.toggleSneakKey.wasPressed())
                || (rawToggleSneakDown && !toggleSneakKeyWasDown);
        toggleSneakKeyWasDown = rawToggleSneakDown;
        if (dedicatedSneakTap) {
            if (!cfg.movement.toggleSneak) {
                cfg.movement.toggleSneak = true;
            }
            cfg.movement.sneakActive = !cfg.movement.sneakActive;
            if (!cfg.movement.sneakActive) {
                client.options.sneakKey.setPressed(false);
                prevToggleSneak = false;
            }
            FluxConfigManager.save();
        } else if (cfg.movement.toggleSneak) {
            boolean rawSneakDown = isVanillaKeyPhysicallyDown(client, client.options.sneakKey);
            long now = System.currentTimeMillis();
            if (rawSneakDown && !sneakHeldWasDown) {
                sneakHeldStartMs = now;
            } else if (!rawSneakDown && sneakHeldWasDown) {
                if (now - sneakHeldStartMs < 260L) {
                    cfg.movement.sneakActive = !cfg.movement.sneakActive;
                    if (!cfg.movement.sneakActive) {
                        client.options.sneakKey.setPressed(false);
                        prevToggleSneak = false;
                    }
                    FluxConfigManager.save();
                }
            }
            sneakHeldWasDown = rawSneakDown;
        } else {
            sneakHeldWasDown = false;
            if (cfg.movement.sneakActive) {
                cfg.movement.sneakActive = false;
                client.options.sneakKey.setPressed(false);
                prevToggleSneak = false;
            }
        }

        // Apply immediately at end of tick as well
        applyBeforeTick(client);
    }

    private static boolean isVanillaKeyPhysicallyDown(MinecraftClient client, net.minecraft.client.option.KeyBinding kb) {
        if (client == null || client.getWindow() == null || kb == null) return false;
        long win = client.getWindow().getHandle();
        if (win == 0L) return false;
        try {
            String tKey = kb.getBoundKeyTranslationKey();
            if (tKey == null) return false;
            net.minecraft.client.util.InputUtil.Key key = net.minecraft.client.util.InputUtil.fromTranslationKey(tKey);
            if (key.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM) {
                return org.lwjgl.glfw.GLFW.glfwGetKey(win, key.getCode()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            } else if (key.getCategory() == net.minecraft.client.util.InputUtil.Type.MOUSE) {
                return org.lwjgl.glfw.GLFW.glfwGetMouseButton(win, key.getCode()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
