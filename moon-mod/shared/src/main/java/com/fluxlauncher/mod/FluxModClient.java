package com.fluxlauncher.mod;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FreelookManager;
import com.fluxlauncher.mod.feature.MovementManager;
import com.fluxlauncher.mod.feature.ZoomManager;
import com.fluxlauncher.mod.gui.FluxMenuScreen;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import com.fluxlauncher.mod.util.FluxLogger;

@Environment(EnvType.CLIENT)
public class FluxModClient implements ClientModInitializer {
    public static final String MOD_ID = "fluxmod";
    public static final String MOD_NAME = "Flux Mod";
    public static final String MOD_VERSION = "2.0.0";
    public static final FluxLogger LOGGER = FluxLogger.getLogger(MOD_NAME);

    private static FluxModClient instance;
    private static boolean prevMenuDown = false;

    public static FluxModClient getInstance() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        LOGGER.info("[{}] Initializing client companion v{} for Minecraft 1.21.11...", MOD_NAME, MOD_VERSION);

        // 1. Initialize config cache & custom audio engine
        FluxConfigManager.init(FabricLoader.getInstance().getConfigDir());
        com.fluxlauncher.mod.util.FluxSoundManager.init();

        // 2. Register keybindings
        FluxKeyBinds.init();

        // 3. Register client tick loop for utilities
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ZoomManager.tick();
            FreelookManager.tick();
            MovementManager.tick();
            com.fluxlauncher.mod.feature.SessionStatsManager.tick();
            com.fluxlauncher.mod.feature.FluxToastManager.tick();
            com.fluxlauncher.mod.feature.MotionBlurManager.tick();

            // Overlay cursor synchronization
            com.fluxlauncher.mod.vector.FluxVectorOverlay.tick(client);

            // Menu keybind check (Right Shift by default)
            long winHandle = (client.getWindow() != null) ? client.getWindow().getHandle() : 0L;
            boolean rawDown = winHandle != 0 && org.lwjgl.glfw.GLFW.glfwGetKey(winHandle, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            boolean keyBindingDown = FluxKeyBinds.menuKey != null && FluxKeyBinds.menuKey.wasPressed();

            if (client.currentScreen == null) {
                if (keyBindingDown || (rawDown && !prevMenuDown)) {
                    com.fluxlauncher.mod.util.FluxSoundManager.playOpen();
                    com.fluxlauncher.mod.vector.FluxVectorOverlay.toggle();
                }
            }
            prevMenuDown = rawDown;
        });

        // 4. Register client stopping event to release Dear ImGui resources
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            com.fluxlauncher.mod.vector.FluxImGuiEngine.dispose();
            com.fluxlauncher.mod.feature.MotionBlurManager.dispose();
        });

        // 5. Register /flux and /fluxmenu commands
        try {
            net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("flux")
                        .executes(context -> {
                            com.fluxlauncher.mod.util.FluxSoundManager.playOpen();
                            com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
                            return 1;
                        }));
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("fluxmenu")
                        .executes(context -> {
                            com.fluxlauncher.mod.util.FluxSoundManager.playOpen();
                            com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
                            return 1;
                        }));

                var afkzmbNode = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("afkzmb")
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("on").executes(ctx -> {
                            com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
                            cfg.motionBlur.enabled = true;
                            com.fluxlauncher.mod.config.FluxConfigManager.save();
                            ctx.getSource().sendFeedback(net.minecraft.text.Text.literal("§a[AFKZ Motion Blur] Enabled."));
                            return 1;
                        }))
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(ctx -> {
                            com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
                            cfg.motionBlur.enabled = false;
                            com.fluxlauncher.mod.config.FluxConfigManager.save();
                            ctx.getSource().sendFeedback(net.minecraft.text.Text.literal("§c[AFKZ Motion Blur] Disabled."));
                            return 1;
                        }))
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("strength", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> {
                                    int val = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "strength");
                                    com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
                                    cfg.motionBlur.enabled = true;
                                    cfg.motionBlur.blurStrength = val / 10.0f;
                                    com.fluxlauncher.mod.config.FluxConfigManager.save();
                                    ctx.getSource().sendFeedback(net.minecraft.text.Text.literal("§b[AFKZ Motion Blur] Strength set to " + val));
                                    return 1;
                                }))
                        .executes(ctx -> {
                            com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
                            int lvl = Math.clamp(Math.round(cfg.motionBlur.blurStrength * 10f), 1, 10);
                            ctx.getSource().sendFeedback(net.minecraft.text.Text.literal("§b[AFKZ Motion Blur] Enabled: " + cfg.motionBlur.enabled + ", Strength: " + lvl));
                            return 1;
                        });
                var registeredNode = dispatcher.register(afkzmbNode);
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("motionblur")
                        .redirect(registeredNode));
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("mb")
                        .redirect(registeredNode));
            });
        } catch (Throwable t) {
            LOGGER.warn("[{}] Could not register client commands: {}", MOD_NAME, t.getMessage());
        }

        LOGGER.info("[{}] Client companion modules and keybinds registered successfully.", MOD_NAME);
    }
}
