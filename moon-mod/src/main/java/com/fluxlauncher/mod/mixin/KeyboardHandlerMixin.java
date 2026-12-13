package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.vector.FluxVectorOverlay;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts keyboard input while the physical vector overlay is visible.
 * Directly replicated from ApertureMod / Star Client architecture.
 */
@Mixin(Keyboard.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void flux$onKey(long window, int action, KeyInput ev, CallbackInfo ci) {
        if (FluxVectorOverlay.onKey(ev.key(), action)) {
            ci.cancel();
        }
    }

    @Inject(method = "onChar", at = @At("HEAD"), cancellable = true)
    private void flux$onChar(long window, CharInput ev, CallbackInfo ci) {
        if (FluxVectorOverlay.onChar(ev.codepoint())) {
            ci.cancel();
        }
    }
}
