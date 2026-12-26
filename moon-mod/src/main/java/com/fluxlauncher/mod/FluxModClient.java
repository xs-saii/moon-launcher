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
    public static final String MOD_VERSION = "1.0.0";
    public static final FluxLogger LOGGER = FluxLogger.getLogger(MOD_NAME);

    private static FluxModClient instance;
    private static boolean prevMenuDown = false;

    public static FluxModClient getInstance() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        if (!com.fluxlauncher.mod.util.LauncherAuth.verify(FabricLoader.getInstance().isDevelopmentEnvironment())) {
            FluxConfigManager.get().masterEnabled = false;
            LOGGER.error("Moon Client must be launched via Moon Launcher.");
            return;
        }
        instance = this;
        LOGGER.info("[{}] Initializing client companion v{} for Minecraft 1.21.11...", MOD_NAME, MOD_VERSION);

        // 1. Initialize config cache & custom audio engine
        FluxConfigManager.init(FabricLoader.getInstance().getConfigDir());
        com.fluxlauncher.mod.util.FluxSoundManager.init();
        com.fluxlauncher.mod.music.FluxMusicManager.init();
        com.fluxlauncher.mod.feature.hiteffects.HitEffectsManager.init();
        com.fluxlauncher.mod.feature.CombatStatsManager.init();

        // 2. Register keybindings
        FluxKeyBinds.init();
        com.fluxlauncher.mod.feature.FluxCosmeticsSync.publishLocalCosmetics();
        com.fluxlauncher.mod.feature.FluxCosmeticsSync.startHeartbeat();

        // 3. Register client tick loop for utilities
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            MovementManager.applyBeforeTick(client);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ZoomManager.tick();
            FreelookManager.tick();
            MovementManager.tick();
            com.fluxlauncher.mod.feature.SessionStatsManager.tick();
            com.fluxlauncher.mod.feature.FluxToastManager.tick();
            if (com.fluxlauncher.mod.util.MoonCoinsManager.tickPlaytime(client.world != null && client.player != null, client.isPaused())) {
                com.fluxlauncher.mod.feature.FluxToastManager.show("Moon Coins +100", "1h Playtime reward (Balance: " + com.fluxlauncher.mod.util.MoonCoinsManager.getCoins() + ")");
            }
            com.fluxlauncher.mod.feature.MotionBlurManager.tick();
            com.fluxlauncher.mod.feature.hiteffects.HitEffectsManager.tick(client);
            com.fluxlauncher.mod.feature.ElytraEffectsManager.tick(client);
            com.fluxlauncher.mod.vector.FluxVectorNotch.tick(client);
            com.fluxlauncher.mod.feature.FluxDiscordRpc.tick(client);
            com.fluxlauncher.mod.feature.CombatStatsManager.tick(client);
            com.fluxlauncher.mod.worldhost.MoonWorldHostManager.tick(client);

            // Overlay cursor synchronization
            com.fluxlauncher.mod.vector.FluxVectorOverlay.tick(client);

            // Menu keybind check (uses bound menuKey; falls back to Right Shift only if still bound to Right Shift)
            long winHandle = (client.getWindow() != null) ? client.getWindow().getHandle() : 0L;
            boolean isDefaultRShift = FluxKeyBinds.menuKey == null || "key.keyboard.right.shift".equals(FluxKeyBinds.menuKey.getBoundKeyTranslationKey());
            boolean rawDown = isDefaultRShift && winHandle != 0 && org.lwjgl.glfw.GLFW.glfwGetKey(winHandle, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            boolean keyBindingDown = FluxKeyBinds.menuKey != null && FluxKeyBinds.menuKey.wasPressed();

            if (client.currentScreen == null) {
                if (keyBindingDown || (rawDown && !prevMenuDown)) {
                    com.fluxlauncher.mod.util.FluxSoundManager.playOpen();
                    com.fluxlauncher.mod.vector.FluxVectorOverlay.toggle();
                }
                if (FluxKeyBinds.musicPlayPauseKey != null && FluxKeyBinds.musicPlayPauseKey.wasPressed()) {
                    com.fluxlauncher.mod.music.FluxMusicManager.togglePlayPause();
                }
                if (FluxKeyBinds.musicNextKey != null && FluxKeyBinds.musicNextKey.wasPressed()) {
                    com.fluxlauncher.mod.music.FluxMusicManager.next();
                }
                if (FluxKeyBinds.inspectKey != null && FluxKeyBinds.inspectKey.wasPressed()) {
                    com.fluxlauncher.mod.feature.animations.ItemAnimationEngine.triggerInspect(client.player);
                }
            }
            prevMenuDown = rawDown;
        });

        // 4. Register client stopping event to release Dear ImGui & Music resources
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            com.fluxlauncher.mod.feature.FluxDiscordRpc.shutdown();
            com.fluxlauncher.mod.music.FluxMusicManager.stop();
            com.fluxlauncher.mod.vector.FluxImGuiEngine.dispose();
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
            });
        } catch (Throwable t) {
            LOGGER.warn("[{}] Could not register client commands: {}", MOD_NAME, t.getMessage());
        }

        LOGGER.info("[{}] Client companion modules and keybinds registered successfully.", MOD_NAME);
    }
}
