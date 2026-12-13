package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes all Minecraft vanilla buttons across all menus (Options, Video, Audio, Chat, etc.)
 * with authentic Lunar-grade Cyber-Glass styling.
 * Completely eliminates highlight glow bloom and selection outline bugs.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin extends ClickableWidget {

    protected PressableWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void flux$renderWidget(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }
        if (!com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(MinecraftClient.getInstance().currentScreen)) {
            return;
        }
        if (MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) {
            return;
        }



        // Do not alter checkboxes, custom buttons, textured buttons, recipe widgets, or icon/small buttons
        Object self = this;
        String className = self.getClass().getName();
        if (self instanceof CheckboxWidget 
            || self instanceof FluxCustomButton
            || self instanceof TexturedButtonWidget
            || className.contains("recipebook")
            || className.contains("Recipe")
            || className.contains("Icon")
            || className.contains("Lock")
            || className.contains("PageTurn")
            || getWidth() < 32 || getHeight() < 18
            || getMessage() == null
            || getMessage().getString().trim().isEmpty()
            || getMessage().getString().contains("[item/")
            || getMessage().getString().contains("[block/")
            || getMessage().getString().contains("@items")
            || getMessage().getString().contains("@blocks")) {
            return;
        }

        // Keep native focus, accessibility, layout and click behavior; draw all
        // standard button visuals later through the shared Flux vector renderer.
        com.fluxlauncher.mod.vector.FluxVectorNativeButtons.markRendered((PressableWidget) self);
        ci.cancel();
    }
}
