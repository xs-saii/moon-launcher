package com.fluxlauncher.mod.adapter;

/**
 * Version-independent rendering abstraction.
 * Encapsulates DrawContext (1.20+), MatrixStack (1.16-1.19), and legacy rendering.
 */
public interface IFluxRenderAdapter {
    void fill(int x1, int y1, int x2, int y2, int color);
    void drawNineSlice(String texturePath, int x, int y, int width, int height, int corner, int color);
    void drawSmoothPill(int x, int y, int width, int height, int bg, int border);
    void drawSmoothRoundedRect(int x, int y, int width, int height, int radius, int bg, int border);
    void drawRadialGlow(int centerX, int centerY, int radius, int color);
    void drawIcon(String iconPath, int x, int y, int size, int color);
    void drawText(String text, int x, int y, int color, boolean shadow);
    int getTextWidth(String text);
    int getScaledWindowWidth();
    int getScaledWindowHeight();
}
