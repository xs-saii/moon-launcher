package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.vector.FluxMenuMotion;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ScrollableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ScrollableWidget.class)
public abstract class ScrollableWidgetMixin extends ClickableWidget {

    protected ScrollableWidgetMixin(int x, int y, int width, int height, net.minecraft.text.Text message) {
        super(x, y, width, height, message);
    }

    @Shadow
    public abstract double getScrollY();

    @Shadow
    public abstract int getMaxScrollY();

    @Shadow
    protected abstract double getDeltaYPerScroll();

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void flux$smoothMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (!FluxConfigManager.get().masterEnabled || !this.visible) return;
        double deltaPixels = -verticalAmount * this.getDeltaYPerScroll();
        FluxMenuMotion.onWheelScroll(this, this.getScrollY(), deltaPixels, this.getMaxScrollY());
        cir.setReturnValue(true);
    }

    @Inject(method = "setScrollY", at = @At("TAIL"))
    private void flux$syncExternalSetScroll(double scrollY, CallbackInfo ci) {
        FluxMenuMotion.onExternalSetScroll(this, this.getScrollY(), this.getMaxScrollY());
    }
}
