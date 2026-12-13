package com.fluxlauncher.mod.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Custom Haptic & Audio Feedback Manager for Flux Client.
 * Provides crisp modern cybernetic UI sounds, eliminating vanilla wooden clicks.
 */
public class FluxSoundManager {

    public static final SoundEvent UI_OPEN       = register("ui_open");
    public static final SoundEvent UI_CLICK      = register("ui_click");
    public static final SoundEvent UI_TOGGLE_ON  = register("ui_toggle_on");
    public static final SoundEvent UI_TOGGLE_OFF = register("ui_toggle_off");
    public static final SoundEvent UI_SLIDE      = register("ui_slide");
    public static final SoundEvent UI_WOOSH      = register("ui_woosh");

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of("fluxmod", name);
        SoundEvent event = SoundEvent.of(id);
        return Registry.register(Registries.SOUND_EVENT, id, event);
    }

    public static void init() {
        // Triggers static classloader registration
    }

    public static void playOpen() {
        play(UI_OPEN, 1.0f, 0.72f);
    }

    public static void playClick() {
        play(UI_CLICK, 1.0f, 0.78f);
    }

    public static void playToggle(boolean enabled) {
        play(enabled ? UI_TOGGLE_ON : UI_TOGGLE_OFF, 1.0f, 0.78f);
    }

    public static void playSlide() {
        play(UI_SLIDE, 1.0f, 0.45f);
    }

    public static void playWoosh() {
        play(UI_WOOSH, 1.0f, 0.65f);
    }

    public static void play(SoundEvent sound, float pitch, float volume) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSoundManager() != null) {
            client.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, volume));
        }
    }
}
