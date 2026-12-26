package com.fluxlauncher.mod.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;

/**
 * Headless Hardware Vector Overlay Architecture for Flux Client.
 * Directly ported from the ApertureMod / Star Client overlay engine.
 * 
 * Renders the Dear ImGui physical vector UI directly at RenderSystem.flipFrame.
 * No Minecraft Screen is involved when toggled via hotkey, so the 3D game world
 * continues rendering underneath at full uncapped FPS without interference.
 */
public final class FluxVectorOverlay {
    private FluxVectorOverlay() {}

    public static volatile boolean visible = false;
    public static volatile boolean closing = false;
    public static volatile double mousePxX = -1e4, mousePxY = -1e4;
    private static boolean wasGrabbed = false;
    private static double lastRawX = Double.NaN, lastRawY = Double.NaN;

    public static void open() {
        if (visible || closing) return;
        System.out.println("[FluxVectorOverlay] Opening physical vector overlay...");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.mouse != null) {
            wasGrabbed = mc.mouse.isCursorLocked();
            if (wasGrabbed) {
                mc.mouse.unlockCursor();
            }
        }
        KeyBinding.unpressAll();
        FluxVectorInput.down = false;
        FluxVectorInput.clearOneShot();
        FluxVectorInput.close = false;
        closing = false;
        visible = true;
        FluxVectorDashboard.onOpen();
        pollCursor();
    }

    public static void close() {
        if (!visible || closing) return;
        System.out.println("[FluxVectorOverlay] Closing overlay...");
        closing = true;
        FluxVectorInput.close = false;
        finishClose();
    }

    public static void toggle() {
        if (visible) {
            close();
        } else {
            open();
        }
    }

    public static void finishClose() {
        closing = false;
        visible = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.mouse != null) {
            if (wasGrabbed && mc.currentScreen == null && !mc.mouse.isCursorLocked()) {
                mc.mouse.lockCursor();
            }
        }
        wasGrabbed = false;
        System.out.println("[FluxVectorOverlay] Overlay closed. Cursor restored.");
    }

    public static void tick(MinecraftClient mc) {
        if (visible && mc != null && mc.mouse != null && mc.mouse.isCursorLocked()) {
            wasGrabbed = true;
            mc.mouse.unlockCursor();
        }
    }

    public static void pollCursor() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getWindow() == null) return;
            Window w = mc.getWindow();
            double[] cx = new double[1], cy = new double[1];
            GLFW.glfwGetCursorPos(w.getHandle(), cx, cy);
            if (cx[0] == lastRawX && cy[0] == lastRawY) return;
            lastRawX = cx[0];
            lastRawY = cy[0];
            mousePxX = cx[0] * w.getFramebufferWidth() / Math.max(1, w.getWidth());
            mousePxY = cy[0] * w.getFramebufferHeight() / Math.max(1, w.getHeight());
        } catch (Throwable ignored) {}
    }

    public static void syncMouse() {
        pollCursor();
        FluxVectorInput.mx = (float) ((mousePxX - FluxVectorLib.ox) / FluxVectorLib.scale);
        FluxVectorInput.my = (float) ((mousePxY - FluxVectorLib.oy) / FluxVectorLib.scale);
    }

    public static boolean onMouseMove() {
        pollCursor();
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inCustomScreen = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen
                || mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen
                || mc.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen
                || mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)));
        return visible || inCustomScreen;
    }

    public static boolean onMouseButton(int button, int action) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inCustomScreen = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen
                || mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen
                || mc.currentScreen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen
                || mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)));

        if (!visible && !inCustomScreen) return false;
        if (closing) return true;
        try {
            syncMouse();
            if (action == 1) {
                FluxVectorInput.mouseDown(button);
            } else if (action == 0) {
                FluxVectorInput.mouseUp(button);
            }
            if (FluxVectorInput.close) {
                FluxVectorInput.close = false;
                close();
            }
        } catch (Throwable t) {
            System.err.println("[FluxVectorOverlay] Mouse event error: " + t);
        }
        return true;
    }

    public static boolean onScroll(double dy) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (visible) {
            if (closing) return true;
            try {
                syncMouse();
                FluxVectorInput.scroll(dy);
            } catch (Throwable t) {
                System.err.println("[FluxVectorOverlay] Scroll event error: " + t);
            }
            return true;
        }

        if (mc != null && mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen goScreen) {
            try {
                net.minecraft.client.gui.widget.OptionListWidget b = null;
                if (goScreen instanceof com.fluxlauncher.mod.mixin.GameOptionsScreenAccessor acc) {
                    b = acc.flux$getBody();
                }
                if (b == null) {
                    for (var child : goScreen.children()) {
                        if (child instanceof net.minecraft.client.gui.widget.OptionListWidget olw) {
                            b = olw;
                            break;
                        }
                    }
                }
                if (b != null) {
                    b.setScrollY(b.getScrollY() - dy * 22.0);
                    return true;
                }
            } catch (Throwable ignored) {}
        }

        return false;
    }

    public static boolean onKey(int key, int action) {
        if (FluxVectorWorldHost.isOpen()) {
            if (action == 1 || action == 2) {
                return FluxVectorWorldHost.handleKey(key);
            }
            return true;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inOptions = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)));
        if (!visible && !inOptions) return false;
        if (closing) return true;
        try {
            if (key == GLFW.GLFW_KEY_ESCAPE && (action == 1 || action == 2)) {
                if (FluxVectorDashboard.isListeningKey()) {
                    FluxVectorDashboard.handleKey(key);
                    return true;
                } else if (FluxVectorInput.searchFocused) {
                    FluxVectorInput.searchFocused = false;
                    return true;
                } else if (FluxVectorDashboard.isModalOpen()) {
                    FluxVectorDashboard.closeModal();
                    FluxVectorInput.playClick();
                    return true;
                } else if (visible) {
                    close();
                    return true;
                } else if (inOptions) {
                    mc.currentScreen.close();
                    return true;
                }
            }
            if (visible && action == 1 && FluxVectorInput.searchFocused && FluxVectorDashboard.isMusicTabActive()
                    && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                FluxVectorDashboard.triggerMusicSearch();
                return true;
            }
            if (visible && action == 1 && !FluxVectorDashboard.isListeningKey() && !FluxVectorInput.searchFocused
                    && com.fluxlauncher.mod.keybinds.FluxKeyBinds.menuKey != null) {
                String pressedTrans = net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(key).getTranslationKey();
                if (pressedTrans.equals(com.fluxlauncher.mod.keybinds.FluxKeyBinds.menuKey.getBoundKeyTranslationKey())) {
                    close();
                    return true;
                }
            }
            if (action == 1 || action == 2) {
                syncMouse();
                FluxVectorInput.key(key);
                if (FluxVectorInput.close) {
                    FluxVectorInput.close = false;
                    close();
                }
            }
        } catch (Throwable t) {
            System.err.println("[FluxVectorOverlay] Key event error: " + t);
        }
        return true;
    }

    public static boolean onChar(int cp) {
        if (FluxVectorWorldHost.isOpen()) {
            FluxVectorWorldHost.handleChar(cp);
            return true;
        }
        if (!visible) return false;
        if (closing) return true;
        try {
            FluxVectorInput.typed(cp);
        } catch (Throwable t) {
            System.err.println("[FluxVectorOverlay] Char event error: " + t);
        }
        return true;
    }

    public static boolean isVanillaOrFluxScreen(net.minecraft.client.gui.screen.Screen screen) {
        if (screen == null) return false;
        if (screen instanceof net.minecraft.client.gui.screen.dialog.DialogScreen<?>) return false;
        String cls = screen.getClass().getName();
        if (cls.contains(".dialog.") || cls.contains("Dialog")) return false;
        return cls.startsWith("net.minecraft.") || cls.startsWith("com.fluxlauncher.");
    }

    private static boolean hasActiveInGameVectorOverlay(MinecraftClient mc) {
        var cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
        if (cfg == null || !cfg.masterEnabled) return false;
        if (cfg.fps.enabled || cfg.cps.enabled || cfg.coords.enabled || cfg.ping.enabled
                || cfg.keystrokes.enabled || cfg.clock.enabled || cfg.armor.enabled
                || cfg.potionEffects.enabled || (cfg.perfGraph != null && cfg.perfGraph.enabled)
                || (cfg.movement.showHudIndicator && ((cfg.movement.toggleSprint && cfg.movement.sprintActive) || (cfg.movement.toggleSneak && cfg.movement.sneakActive)))
                || (cfg.blockInspector != null && cfg.blockInspector.enabled)
                || (cfg.sessionStats != null && cfg.sessionStats.enabled && cfg.sessionStats.showInHud)
                || (cfg.waypoints != null && cfg.waypoints.enabled)
                || (cfg.crosshair != null && cfg.crosshair.enabled)
                || (cfg.toasts != null && cfg.toasts.enabled && com.fluxlauncher.mod.feature.FluxToastManager.getCurrentToast() != null)) {
            return true;
        }
        return cfg.music != null && cfg.music.enabled && cfg.music.showNotch
                && (com.fluxlauncher.mod.music.FluxMusicManager.getCurrentTrack() != null
                || com.fluxlauncher.mod.music.FluxMusicManager.isPlaying()
                || com.fluxlauncher.mod.music.FluxMusicManager.isLoading());
    }

    public static void render() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getWindow() == null) return;

            boolean needed = visible
                    || (mc.getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay)
                    || (mc.player != null && mc.currentScreen == null && hasActiveInGameVectorOverlay(mc))
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen))
                    || (isVanillaOrFluxScreen(mc.currentScreen)
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>));

            if (!needed) return;

            pollCursor();
            FluxImGuiEngine.render(mousePxX, mousePxY);
        } catch (Throwable t) {
            System.err.println("[FluxVectorOverlay] Render failed: " + t);
            finishClose();
        }
    }
}
