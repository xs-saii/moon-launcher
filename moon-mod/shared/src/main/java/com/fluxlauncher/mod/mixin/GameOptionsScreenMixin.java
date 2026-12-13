package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxFont;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Modernizes other GameOptionsScreen titles while leaving Keybinds native.
 */
@Mixin(GameOptionsScreen.class)
public class GameOptionsScreenMixin {

    @ModifyArg(
            method = "initHeader",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/widget/ThreePartsLayoutWidget;addHeader(Lnet/minecraft/text/Text;Lnet/minecraft/client/font/TextRenderer;)V"
            ),
            index = 0
    )
    private Text flux$styleHeaderTitle(Text original) {
        if (!FluxConfigManager.get().masterEnabled || (Object) this instanceof KeybindsScreen) return original;
        return FluxFont.styleText(original, true);
    }
}
