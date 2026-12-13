package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.SmoothHudManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.item.ItemGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CreativeInventoryScreen.class)
public abstract class CreativeInventoryScreenMixin {

    @Shadow private float scrollPosition;
    @Shadow private boolean scrolling;
    @Shadow protected abstract boolean hasScrollbar();

    @Inject(method = "init", at = @At("RETURN"))
    private void flux$onInit(CallbackInfo ci) {
        SmoothHudManager.setDirectScroll(this.scrollPosition);
    }

    @Inject(method = "setSelectedTab", at = @At("RETURN"))
    private void flux$onSetSelectedTab(ItemGroup group, CallbackInfo ci) {
        SmoothHudManager.setDirectScroll(this.scrollPosition);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"))
    private void flux$onMouseScrolledHead(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (SmoothHudManager.isEnabled() && this.hasScrollbar()) {
            this.scrollPosition = SmoothHudManager.getTargetScroll();
        }
    }

    @Inject(method = "mouseScrolled", at = @At("RETURN"))
    private void flux$onMouseScrolledReturn(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && SmoothHudManager.isEnabled() && this.hasScrollbar()) {
            CreativeInventoryScreen screen = (CreativeInventoryScreen)(Object)this;
            var handler = (CreativeInventoryScreen.CreativeScreenHandler) screen.getScreenHandler();
            if (handler != null) {
                SmoothHudManager.setTargetScroll(this.scrollPosition);
                this.scrollPosition = SmoothHudManager.getCurrentScroll();
                handler.scrollItems(this.scrollPosition);
            }
        }
    }

    @Inject(method = "mouseDragged", at = @At("RETURN"))
    private void flux$onMouseDragged(Click click, double deltaX, double deltaY, CallbackInfoReturnable<Boolean> cir) {
        if (this.scrolling) {
            SmoothHudManager.setDirectScroll(this.scrollPosition);
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void flux$onRenderSmoothScroll(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (SmoothHudManager.isEnabled() && this.hasScrollbar()) {
            CreativeInventoryScreen screen = (CreativeInventoryScreen)(Object)this;
            var handler = (CreativeInventoryScreen.CreativeScreenHandler) screen.getScreenHandler();
            if (handler != null) {
                float updated = SmoothHudManager.updateSmoothScroll();
                if (Math.abs(updated - this.scrollPosition) > 0.0001f) {
                    this.scrollPosition = updated;
                    handler.scrollItems(this.scrollPosition);
                }
            }
        }
    }
}
