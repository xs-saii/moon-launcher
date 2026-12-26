package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FreelookManager;
import com.fluxlauncher.mod.feature.ZoomManager;
import com.fluxlauncher.mod.hud.CpsTracker;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {

    @Shadow
    private double cursorDeltaX;
    @Shadow
    private double cursorDeltaY;

    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void onMouseButton(long window, MouseInput input, int action, CallbackInfo ci) {
        if (com.fluxlauncher.mod.vector.FluxVectorOverlay.onMouseButton(input.button(), action)) {
            ci.cancel();
            return;
        }
        if (com.fluxlauncher.mod.vector.FluxVectorNotch.isExpanded()) {
            ci.cancel();
            return;
        }

        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }

        // 1 = GLFW_PRESS (0 = LMB, 1 = RMB)
        if (action == 1) {
            int btn = input.button();
            if (btn == 0) {
                CpsTracker.recordLeftClick();
            } else if (btn == 1) {
                CpsTracker.recordRightClick();
            }
        }
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (com.fluxlauncher.mod.vector.FluxVectorOverlay.onScroll(vertical)) {
            ci.cancel();
            return;
        }

        if (ZoomManager.onMouseScroll(vertical)) {
            ci.cancel();
        }
    }

    @Inject(method = "onCursorPos", at = @At("HEAD"), cancellable = true)
    private void onCursorPos(long window, double x, double y, CallbackInfo ci) {
        if (com.fluxlauncher.mod.vector.FluxVectorOverlay.onMouseMove()
                || com.fluxlauncher.mod.vector.FluxVectorNotch.isExpanded()) {
            ci.cancel();
        }
    }

    @Inject(method = "updateMouse", at = @At("HEAD"))
    private void onUpdateMouse(double timeDelta, CallbackInfo ci) {
        if (FreelookManager.isActive()) {
            FreelookManager.onMouseTurn(cursorDeltaX, cursorDeltaY);
            cursorDeltaX = 0;
            cursorDeltaY = 0;
        } else if (ZoomManager.isZooming()) {
            FluxConfig cfg = FluxConfigManager.get();
            if (cfg.zoom.reduceMouseSensitivity) {
                float zoom = ZoomManager.getCurrentZoom();
                if (zoom > 1.0f) {
                    cursorDeltaX /= zoom;
                    cursorDeltaY /= zoom;
                }
            }
        }
    }
}
