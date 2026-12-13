package com.fluxlauncher.mod.adapter;

/**
 * Version-independent screen navigation and widget creation abstraction.
 */
public interface IFluxScreenAdapter {
    void openScreen(Object targetScreen);
    void setScreen(Object parentScreen, Object targetScreen);
    Object createButton(int x, int y, int width, int height, String text, Runnable onPress);
    int getScreenWidth(Object screen);
    int getScreenHeight(Object screen);
}
