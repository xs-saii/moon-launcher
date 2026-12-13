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
        FluxVectorInput.mouseDown(0);
        FluxVectorInput.mouseUp(0);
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
            lastRawX = cx[0];
            lastRawY = cy[0];
            mousePxX = cx[0] * w.getFramebufferWidth() / Math.max(1, w.getWidth());
            mousePxY = cy[0] * w.getFramebufferHeight() / Math.max(1, w.getHeight());
        } catch (Throwable ignored) {}
    }

    public static void syncMouse() {
        pollCursor();
        FluxVectorLib.syncCanvasMouse(mousePxX, mousePxY);
    }

    public static boolean onMouseMove() {
        pollCursor();
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inCustomScreen = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen
                || mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen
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
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inOptions = mc != null && (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)));
        if (!visible && !inOptions) return false;
        if (closing) return true;
        try {
            if (key == GLFW.GLFW_KEY_ESCAPE && action == 2) return true;
            if (key == GLFW.GLFW_KEY_ESCAPE && action == 1) {
                if (FluxVectorInput.searchFocused) {
                    FluxVectorInput.searchFocused = false;
                    return true;
                } else if (visible && FluxVectorDashboard.isModalOpen()) {
                    FluxVectorDashboard.closeModal();
                    return true;
                } else if (visible) {
                    close();
                    return true;
                } else if (inOptions) {
                    mc.currentScreen.close();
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
        if (!visible) return false;
        if (closing) return true;
        try {
            FluxVectorInput.typed(cp);
        } catch (Throwable t) {
            System.err.println("[FluxVectorOverlay] Char event error: " + t);
        }
        return true;
    }

    public static void render() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getWindow() == null) return;

            boolean needed = visible
                    || (mc.getOverlay() instanceof net.minecraft.client.gui.screen.SplashOverlay)
                    || mc.player != null
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.OptionsScreen)
                    || (mc.currentScreen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                        && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen))
                    || (mc.currentScreen != null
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
