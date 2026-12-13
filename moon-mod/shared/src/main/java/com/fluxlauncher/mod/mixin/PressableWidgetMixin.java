package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes all Minecraft vanilla buttons across all menus (Options, Video, Audio, Chat, Keybinds, etc.)
 * with authentic Lunar-grade Cyber-Glass styling.
 * Completely eliminates highlight glow bloom and selection outline bugs.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin extends ClickableWidget {

    protected PressableWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @ModifyArg(
            method = "drawButton",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V"
            ),
            index = 1
    )
    private Identifier flux$useVanillaKeybindButtonTexture(Identifier texture) {
        if (!(MinecraftClient.getInstance().currentScreen
                instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                || !"minecraft".equals(texture.getNamespace())) {
            return texture;
        }

        return switch (texture.getPath()) {
            case "widget/button" -> Identifier.of("fluxmod", "widget/keybind_native");
            case "widget/button_highlighted" -> Identifier.of("fluxmod", "widget/keybind_native_highlighted");
            case "widget/button_disabled" -> Identifier.of("fluxmod", "widget/keybind_native_disabled");
            default -> texture;
        };
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void flux$renderWidget(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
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
            || getMessage().getString().trim().isEmpty()) {
            return;
        }

        Screen screen = MinecraftClient.getInstance().currentScreen;
        boolean keybindScreen = screen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen;
        if (keybindScreen) {
            // The footer is drawn by FluxVectorNativeButtons; leave all key rows
            // to Minecraft's native widgets and text renderer.
            if (screen.children().contains(this)) {
                ci.cancel();
            }
            return;
        }

        if (com.fluxlauncher.mod.vector.FluxVectorNativeButtons.shouldRenderFor(screen)) {
            // Keep native focus, accessibility, layout and click behavior; draw all
            // standard button visuals later through the shared Flux vector renderer (drawMenuButton).
            // Cancelling here completely eliminates text and button double-draw overlaps!
            ci.cancel();
            return;
        }

        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        boolean hovered = (this.isHovered() || this.isFocused()) && this.active;
        boolean active = this.active;

        int corner = keybindScreen
                ? Math.min(6, h / 2)
                : Math.min(8, Math.min(w / 4, h / 2));

        // Multi-tier diffused ambient shadow
        FluxRenderUtils.drawSquircle(context, x - 2, y + 1, w + 4, h + 4, corner + 2, 0x18000000, 0);
        FluxRenderUtils.drawSquircle(context, x - 1, y + 2, w + 2, h + 2, corner + 1, 0x24000000, 0);
        FluxRenderUtils.drawSquircle(context, x, y + 2, w, h, corner, 0x38000000, 0);

        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int textY = y + (h - tr.fontHeight) / 2;
        int centerX = x + w / 2;
        String raw = getMessage().getString();
        if (keybindScreen) {
            raw = raw.toUpperCase(java.util.Locale.ROOT);
        }
        int textColor;
        boolean shadow;

        if (hovered && active) {
            // Stark pure porcelain white fill matching Dear ImGui / Lunar design
            FluxRenderUtils.drawSquircle(context, x, y, w, h, corner, 0xFFFFFFFF, 0xFFFFFFFF);
            textColor = 0xFF09090B; // High-contrast pitch-black text on white button
            shadow = false;
        } else if (active) {
            // Authentic Obsidian Cyber-Glass bed with specular hairline border
            FluxRenderUtils.drawSquircle(context, x, y, w, h, corner,
                    keybindScreen ? 0xC70B1019 : 0xE0131822,
                    keybindScreen ? 0x38FFFFFF : 0x45FFFFFF);
            textColor = 0xFFFFFFFF; // Brilliant pure white text
            shadow = true;
        } else {
            // Disabled state
            FluxRenderUtils.drawSquircle(context, x, y, w, h, corner, 0x900D1118, 0x20FFFFFF);
            textColor = 0x65FFFFFF;
            shadow = false;
        }

        // Highlight selected keybinds or conflicted duplicate keybinds in vivid yellow
        if (!hovered && active && (raw.startsWith(">") || raw.startsWith("["))) {
            textColor = 0xFFFFFF55;
        }

        int textW = FluxFont.getFluxUiWidth(tr, raw, true);
        if (textW <= w - 6) {
            FluxFont.drawCenteredFluxUi(context, tr, raw, centerX, textY, textColor, shadow, true);
        } else {
            float scale = (float) (w - 8) / (float) textW;
            if (scale >= 0.76f) {
                context.getMatrices().pushMatrix();
                context.getMatrices().translate((float) centerX, (float) (textY + 4));
                context.getMatrices().scale(scale, scale);
                context.getMatrices().translate((float) -centerX, (float) -(textY + 4));
                FluxFont.drawCenteredFluxUi(context, tr, raw, centerX, textY, textColor, shadow, true);
                context.getMatrices().popMatrix();
            } else {
                String label = FluxFont.trimFluxUi(tr, raw, w - 6, true);
                FluxFont.drawCenteredFluxUi(context, tr, label, centerX, textY, textColor, shadow, true);
            }
        }

        ci.cancel();
    }
}
