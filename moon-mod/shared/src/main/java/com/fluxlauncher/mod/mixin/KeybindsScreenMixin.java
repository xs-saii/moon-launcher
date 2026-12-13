package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes the KeybindsScreen layout with an Obsidian Cyber-Glass card chassis and squircle corners.
 */
@Mixin(KeybindsScreen.class)
public class KeybindsScreenMixin {

    @Inject(method = "render", at = @At("HEAD"))
    private void flux$renderCardBackdrop(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        KeybindsScreen self = (KeybindsScreen) (Object) this;
        int cardW = Math.min(self.width - 24, 460);
        int cardX = (self.width - cardW) / 2;
        int cardY = 8;
        int cardH = Math.max(20, self.height - 46);

        // Ambient micro drop shadow
        FluxRenderUtils.drawSquircle(context, cardX, cardY + 2, cardW, cardH, 12, 0x28000000, 0);
        // Match the title UI's translucent navy glass and restrained hairline border.
        FluxRenderUtils.drawSquircle(context, cardX, cardY, cardW, cardH, 12, 0x900B1019, 0x18FFFFFF);
    }
}
