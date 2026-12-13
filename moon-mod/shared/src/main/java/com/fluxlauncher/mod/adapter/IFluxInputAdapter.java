package com.fluxlauncher.mod.adapter;

/**
 * Version-independent input handling abstraction for keyboard, mouse, and scroll events.
 */
public interface IFluxInputAdapter {
    boolean isKeyDown(int keyCode);
    double getMouseX();
    double getMouseY();
    boolean isMouseButtonDown(int button);
}
