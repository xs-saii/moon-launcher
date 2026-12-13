package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.FluxFont;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Applies custom Plus Jakarta Sans vector typography to Category headers in ControlsListWidget.
 */
@Mixin(targets = "net.minecraft.client.gui.screen.option.ControlsListWidget$CategoryEntry")
public class ControlsListCategoryMixin {

    @ModifyArg(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/widget/NarratedMultilineTextWidget;builder(Lnet/minecraft/text/Text;Lnet/minecraft/client/font/TextRenderer;)Lnet/minecraft/client/gui/widget/NarratedMultilineTextWidget$Builder;"
            ),
            index = 0
    )
    private static Text flux$styleCategoryTitle(Text original) {
        if (!FluxConfigManager.get().masterEnabled) return original;
        Text heading = Text.literal(original.getString().toUpperCase(java.util.Locale.ROOT))
                .setStyle(original.getStyle());
        return FluxFont.styleTextForFluxUi(heading, true);
    }
}
