package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;

/**
 * Freelook Camera Orbit Engine.
 * Decouples the camera in 3rd-person perspective, clamps pitch to [-90, +90],
 * and seamlessly restores real orientation and original perspective on release.
 */
public class FreelookManager {

    private static boolean active = false;
    private static Perspective savedPerspective = Perspective.FIRST_PERSON;
    private static float savedYaw = 0.0f;
    private static float savedPitch = 0.0f;

    private static float freelookYaw = 0.0f;
    private static float freelookPitch = 0.0f;

    public static void tick() {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.freelook.enabled || FluxKeyBinds.freelookKey == null) {
            if (active) {
                stop();
            }
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            if (active) {
                stop();
            }
            return;
        }

        boolean keyHeld = FluxKeyBinds.freelookKey.isPressed();

        if (keyHeld && !active) {
            // Start freelook
            active = true;
            savedPerspective = client.options.getPerspective();
            savedYaw = player.getYaw();
            savedPitch = player.getPitch();
            freelookYaw = savedYaw;
            freelookPitch = savedPitch;
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        } else if (!keyHeld && active) {
            // Stop freelook
            stop();
        }
    }

    public static void onMouseTurn(double cursorDeltaX, double cursorDeltaY) {
        if (!active) {
            return;
        }

        FluxConfig cfg = FluxConfigManager.get();
        float sens = cfg.freelook.sensitivity * 0.15f;
        freelookYaw += (float) (cursorDeltaX * sens);
        float pitchDelta = (float) (cursorDeltaY * sens) * (cfg.freelook.invertPitch ? -1.0f : 1.0f);
        freelookPitch = MathHelper.clamp(freelookPitch + pitchDelta, -90.0f, 90.0f);
    }

    public static void stop() {
        if (!active) {
            return;
        }
        active = false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.setYaw(savedYaw);
            client.player.setPitch(savedPitch);
        }
        client.options.setPerspective(savedPerspective);
    }

    public static boolean isActive() {
        return active;
    }

    public static float getFreelookYaw() {
        return freelookYaw;
    }

    public static float getFreelookPitch() {
        return freelookPitch;
    }

    public static float getSavedYaw() {
        return savedYaw;
    }

    public static float getSavedPitch() {
        return savedPitch;
    }
}
