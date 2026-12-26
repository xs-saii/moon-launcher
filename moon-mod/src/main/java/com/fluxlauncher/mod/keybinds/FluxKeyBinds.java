package com.fluxlauncher.mod.keybinds;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class FluxKeyBinds {
    public static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("fluxmod", "main"));

    public static KeyBinding menuKey;
    public static KeyBinding zoomKey;
    public static KeyBinding freelookKey;
    public static KeyBinding toggleSprintKey;
    public static KeyBinding toggleSneakKey;
    public static KeyBinding musicPlayPauseKey;
    public static KeyBinding musicNextKey;
    public static KeyBinding inspectKey;
    public static KeyBinding notchKey;

    public static void init() {
        InputUtil.Key initialMenuKey = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_RIGHT_SHIFT);
        try {
            String saved = FluxConfigManager.get().menuKeyName;
            if (saved != null && !saved.isEmpty()) {
                initialMenuKey = InputUtil.fromTranslationKey(saved);
            }
        } catch (Exception ignored) {}

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.menu",
                initialMenuKey.getCategory(),
                initialMenuKey.getCode(),
                CATEGORY
        ));

        zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.zoom",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                CATEGORY
        ));

        freelookKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.freelook",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_ALT,
                CATEGORY
        ));

        toggleSprintKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.toggle_sprint",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                CATEGORY
        ));

        toggleSneakKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.toggle_sneak",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_B,
                CATEGORY
        ));

        musicPlayPauseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.music_play_pause",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                CATEGORY
        ));

        musicNextKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.music_next",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                CATEGORY
        ));

        inspectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.inspect",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                CATEGORY
        ));

        notchKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fluxmod.notch",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_N,
                CATEGORY
        ));
    }

    public static void updateMenuKey(InputUtil.Key newKey) {
        if (menuKey != null && newKey != null) {
            menuKey.setBoundKey(newKey);
            KeyBinding.updateKeysByCode();
        }
    }
}
