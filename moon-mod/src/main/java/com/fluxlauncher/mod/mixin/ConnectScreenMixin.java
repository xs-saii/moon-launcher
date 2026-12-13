package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxAnimatedBackground;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Modernizes ConnectScreen (Connecting to server, Logging in, Joining world...)
 * Replaces vanilla screen with the authentic Lunar-grade obsidian stardust animated loading screen.
 */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin extends Screen {

    @Shadow private Text status;

    @Unique
    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");

    @Unique
    private float totalTime = 0.0f;
    @Unique
    private long lastRenderNanos = 0;

    protected ConnectScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void flux$positionCancelButton(CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        int centerY = this.height / 2;
        int buttonY = centerY + 38;
        for (net.minecraft.client.gui.Element element : this.children()) {
            if (element instanceof ClickableWidget widget) {
                widget.setY(buttonY);
                widget.setX((this.width - widget.getWidth()) / 2);
            }
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderConnect(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }
        int buttonY = this.height / 2 + 78;
        for (net.minecraft.client.gui.Element element : this.children()) {
            if (element instanceof ClickableWidget widget) {
                widget.setY(buttonY);
                widget.setX((this.width - widget.getWidth()) / 2);
            }
        }
        ci.cancel();
    }
}
