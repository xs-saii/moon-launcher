package com.fluxlauncher.mod.mixin;

import net.minecraft.client.util.Monitor;
import net.minecraft.client.util.VideoMode;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Window.class)
public abstract class WindowMixin {

    @Shadow
    public abstract Monitor getMonitor();

    @Redirect(
        method = "updateWindowRegion",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwSetWindowMonitor(JJIIIII)V"
        )
    )
    private void flux$borderlessFullscreen(long window, long monitorHandle, int x, int y, int width, int height, int refreshRate) {
        if (monitorHandle != 0L) {
            // Borderless Fullscreen: Remove OS borders and fill the monitor workspace
            GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);

            int posX = 0;
            int posY = 0;
            int targetWidth = width;
            int targetHeight = height;

            try {
                Monitor monitor = this.getMonitor();
                if (monitor != null) {
                    posX = monitor.getViewportX();
                    posY = monitor.getViewportY();
                    VideoMode mode = monitor.getCurrentVideoMode();
                    if (mode != null) {
                        targetWidth = mode.getWidth();
                        targetHeight = mode.getHeight();
                    }
                }
            } catch (Throwable ignored) {
            }

            GLFW.glfwSetWindowMonitor(window, 0L, posX, posY, targetWidth, targetHeight, GLFW.GLFW_DONT_CARE);
            GLFW.glfwSetWindowPos(window, posX, posY);
            GLFW.glfwSetWindowSize(window, targetWidth, targetHeight);
        } else {
            // Standard Windowed Mode: Restore OS borders and exact windowed geometry
            GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
            GLFW.glfwSetWindowMonitor(window, 0L, x, y, width, height, GLFW.GLFW_DONT_CARE);
            GLFW.glfwSetWindowPos(window, x, y);
            GLFW.glfwSetWindowSize(window, width, height);
        }
    }
}
