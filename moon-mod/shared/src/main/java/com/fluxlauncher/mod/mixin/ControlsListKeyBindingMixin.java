package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxFont;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Applies custom Plus Jakarta Sans vector typography to KeyBinding entries in ControlsListWidget.
 */
@Mixin(targets = "net.minecraft.client.gui.screen.option.ControlsListWidget$KeyBindingEntry")
public class ControlsListKeyBindingMixin {

    @ModifyArg(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)V"
            ),
            index = 1
    )
    private Text flux$styleKeybindName(Text original) {
        if (!FluxConfigManager.get().masterEnabled) return original;
        Text label = Text.literal(original.getString().toUpperCase(java.util.Locale.ROOT))
                .setStyle(original.getStyle());
        return FluxFont.styleTextForFluxUi(label, true);
    }
}
