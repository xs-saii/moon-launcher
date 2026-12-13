package com.fluxlauncher.mod.adapter;

/**
 * Version-independent keybinding registration abstraction.
 */
public interface IFluxKeybindAdapter {
    void registerKeybind(String id, int defaultKeyCode, String category, Runnable onPress);
    boolean isPressed(String id);
}
