package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps Minecraft's default "Preparing resources" message from appearing over
 * the Flux vector loading surface. The vector pass renders it after the blurred
 * panorama has been captured for the frame.
 */
@Mixin(MessageScreen.class)
public abstract class MessageScreenMixin extends Screen {

    protected MessageScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderMessageScreen(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) ci.cancel();
    }
}
