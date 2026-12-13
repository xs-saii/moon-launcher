package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.util.FluxSoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvents;

/**
 * High-performance input state tracker for Flux Client hardware vector engine.
 * Directly ported from ApertureMod / Star Client.
 */
public final class FluxVectorInput {
    private FluxVectorInput() {}

    public static float mx = -10000, my = -10000;
    public static boolean down;
    public static boolean clicked;
    public static boolean rightClicked;
    public static boolean close;
    public static boolean windowDragging;

    // Search and Text Field State
    public static boolean searchFocused = false;
    public static String searchBuffer = "";
    public static float cursorTimer = 0f;

    // Scroll physics
    public static float scrollTarget = 0f;
    public static float scrollY = 0f;
    public static float modalScrollTarget = 0f;
    public static float modalScrollY = 0f;

    public static void clearOneShot() {
        clicked = false;
        rightClicked = false;
    }

    public static void playClick() {
        try {
            FluxSoundManager.playClick();
        } catch (Throwable t) {
            playMinecraftSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f, 1.2f);
        }
    }

    public static void playToggle(boolean active) {
        try {
            FluxSoundManager.playToggle(active);
        } catch (Throwable t) {
            playMinecraftSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.7f, active ? 1.4f : 0.9f);
        }
    }

    public static void playOpen() {
        try {
            FluxSoundManager.playOpen();
        } catch (Throwable t) {
            playMinecraftSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6f, 1.0f);
        }
    }

    private static void playMinecraftSound(net.minecraft.sound.SoundEvent sound, float volume, float pitch) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                mc.player.playSound(sound, volume, pitch);
            }
        } catch (Throwable ignored) {}
    }

    public static void mouseDown(int button) {
        if (button == 0) {
            down = true;
            clicked = true;
        } else if (button == 1) {
            rightClicked = true;
        }
    }

    public static void mouseUp(int button) {
        if (button == 0) {
            down = false;
            windowDragging = false;
        }
    }

    public static void scroll(double dy) {
        if (FluxVectorDashboard.isModalOpen()) {
            modalScrollTarget -= (float) (dy * 32.0);
            if (modalScrollTarget < 0f) modalScrollTarget = 0f;
            return;
        }
        scrollTarget -= (float) (dy * 32.0);
        if (scrollTarget < 0f) scrollTarget = 0f;
    }

    public static void key(int keyCode) {
        if (FluxVectorDashboard.isListeningKey()) {
            FluxVectorDashboard.handleKey(keyCode);
            return;
        }
        if (keyCode == 256) { // GLFW_KEY_ESCAPE
            if (searchFocused) {
                searchFocused = false;
            } else if (FluxVectorDashboard.isModalOpen()) {
                FluxVectorDashboard.closeModal();
                playClick();
            } else {
                close = true;
            }
            return;
        }

        if (searchFocused) {
            if (keyCode == 259) { // GLFW_KEY_BACKSPACE
                if (!searchBuffer.isEmpty()) {
                    searchBuffer = searchBuffer.substring(0, searchBuffer.length() - 1);
                    playClick();
                }
            } else if (keyCode == 257 || keyCode == 335) { // GLFW_KEY_ENTER / KP_ENTER
                searchFocused = false;
                playClick();
            }
        }
    }

    public static void typed(int cp) {
        if (!searchFocused) return;
        if (cp >= 32 && cp != 127 && searchBuffer.length() < 36) {
            searchBuffer += new String(Character.toChars(cp));
        }
    }

    public static void update(float dt) {
        cursorTimer += dt;
        if (scrollTarget < 0f) scrollTarget = 0f;
        scrollY = FluxVectorLib.smooth(scrollY, scrollTarget, dt, 18f);
        if (scrollY < 0f) scrollY = 0f;
        if (modalScrollTarget < 0f) modalScrollTarget = 0f;
        modalScrollY = FluxVectorLib.smooth(modalScrollY, modalScrollTarget, dt, 18f);
        if (modalScrollY < 0f) modalScrollY = 0f;
    }
}
