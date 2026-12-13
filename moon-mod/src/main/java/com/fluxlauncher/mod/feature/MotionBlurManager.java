package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.mixin.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

/**
 * Replicated authentic AFKZ Motion Blur (afkzmb) engine.
 * Fully native Fabric / Minecraft post_effect pipeline implementation.
 * 
 * Uses Minecraft's built-in ShaderLoader with a persistent accumulation target
 * and afkz_temporal shader.
 * Completely eliminates screen flickering, driver races, and HUD blur.
 */
public final class MotionBlurManager {
    private static final String NAMESPACE = "fluxmod";
    private static final Identifier RESET_EFFECT_ID = Identifier.of(NAMESPACE, "afkz_motion_blur_reset");

    private static boolean active;
    private static boolean autoDisabled;
    private static Object lastWorld;
    private static int resetTicksRemaining = 0;
    private static Identifier pendingEffectAfterReset = null;

    private MotionBlurManager() {}

    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.gameRenderer == null) return;

        FluxConfig cfg = FluxConfigManager.get();
        boolean shouldEnable = cfg.masterEnabled
                && cfg.motionBlur != null
                && cfg.motionBlur.enabled
                && client.world != null
                && client.player != null;

        // Auto-disable below FPS safety limit
        if (shouldEnable && cfg.motionBlur.autoDisableBelowFps > 0) {
            int fps = client.getCurrentFps();
            if (fps > 0 && fps < cfg.motionBlur.autoDisableBelowFps) {
                autoDisabled = true;
                shouldEnable = false;
            } else {
                autoDisabled = false;
            }
        } else {
            autoDisabled = false;
        }

        // Iris shaderpack detection
        if (shouldEnable && isIrisShaderActive()) {
            shouldEnable = false;
        }

        // Invalidate on world switch
        if (lastWorld != client.world) {
            lastWorld = client.world;
            if (shouldEnable) {
                scheduleReset(getEffectIdForStrength(cfgStrength()));
                return;
            }
        }

        active = shouldEnable;

        // Handle reset sequence (like afkzmb does to wipe persistent targets cleanly)
        if (resetTicksRemaining > 0) {
            resetTicksRemaining--;
            if (resetTicksRemaining == 0) {
                if (pendingEffectAfterReset != null) {
                    applyEffectId(client, pendingEffectAfterReset);
                    pendingEffectAfterReset = null;
                }
            } else {
                applyEffectId(client, RESET_EFFECT_ID);
            }
            return;
        }

        if (shouldEnable) {
            Identifier targetId = getEffectIdForStrength(cfgStrength());
            applyEffectId(client, targetId);
        } else {
            clearOurPostProcessor(client);
        }
    }

    public static Identifier getEffectIdForStrength(float strength) {
        int level = Math.clamp(Math.round(strength * 10f), 1, 10);
        return Identifier.of(NAMESPACE, "afkz_motion_blur_v3_" + level);
    }

    public static void scheduleReset(Identifier nextEffect) {
        pendingEffectAfterReset = nextEffect;
        resetTicksRemaining = 2;
    }

    private static void applyEffectId(MinecraftClient client, Identifier targetId) {
        try {
            Identifier currentId = client.gameRenderer.getPostProcessorId();
            if (targetId != null && !targetId.equals(currentId)) {
                ((GameRendererAccessor) client.gameRenderer).flux$setPostProcessor(targetId);
            }
        } catch (Throwable t) {
            // Silently fallback if shader compilation fails on unusual devices
        }
    }

    private static void clearOurPostProcessor(MinecraftClient client) {
        try {
            Identifier currentId = client.gameRenderer.getPostProcessorId();
            if (currentId != null && currentId.getNamespace().equals(NAMESPACE)) {
                ((GameRendererAccessor) client.gameRenderer).flux$clearPostProcessor();
            }
        } catch (Throwable ignored) {}
    }

    public static void dispose() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.gameRenderer != null) {
            clearOurPostProcessor(client);
        }
        active = false;
        autoDisabled = false;
        lastWorld = null;
        resetTicksRemaining = 0;
        pendingEffectAfterReset = null;
    }

    public static boolean isBlurActive() {
        return active && !autoDisabled;
    }

    public static boolean isAutoDisabled() {
        return autoDisabled;
    }

    public static float getEffectiveStrength() {
        return isBlurActive() ? cfgStrength() : 0f;
    }

    private static float cfgStrength() {
        FluxConfig cfg = FluxConfigManager.get();
        return cfg == null || cfg.motionBlur == null ? 0.35f : cfg.motionBlur.blurStrength;
    }

    private static boolean isIrisShaderActive() {
        try {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object instance = apiClass.getMethod("getInstance").invoke(null);
            return (boolean) apiClass.getMethod("isShaderPackInUse").invoke(instance);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
