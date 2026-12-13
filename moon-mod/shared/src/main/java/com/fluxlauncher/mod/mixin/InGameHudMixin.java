package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.CrosshairManager;
import com.fluxlauncher.mod.feature.FluxToastManager;
import com.fluxlauncher.mod.feature.ScoreboardRestyler;
import com.fluxlauncher.mod.feature.SmoothHudManager;
import com.fluxlauncher.mod.hud.FluxHudRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void onRenderCrosshair(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (CrosshairManager.render(context, tickCounter)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void onRenderStatusEffectOverlay(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled && FluxConfigManager.get().potionEffects.enabled) {
            ci.cancel();
        }
    }

    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V", at = @At("HEAD"), cancellable = true)
    private void onRenderScoreboardSidebar(DrawContext context, ScoreboardObjective objective, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled && FluxConfigManager.get().scoreboardTab.restyleScoreboard) {
            ScoreboardRestyler.render(context, objective);
            ci.cancel();
        }
    }

    @Redirect(
        method = "renderHotbar",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V",
            ordinal = 1
        )
    )
    private void flux$renderSmoothHotbarSelection(DrawContext context, com.mojang.blaze3d.pipeline.RenderPipeline pipeline, Identifier texture, int x, int y, int width, int height) {
        if (!SmoothHudManager.isEnabled()) {
            context.drawGuiTexture(pipeline, texture, x, y, width, height);
            return;
        }

        float smoothOffset = SmoothHudManager.getHotbarSmoothOffsetX(x);
        if (Math.abs(smoothOffset) > 0.05f) {
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(smoothOffset, 0f);
            context.drawGuiTexture(pipeline, texture, x, y, width, height);
            context.getMatrices().popMatrix();
        } else {
            context.drawGuiTexture(pipeline, texture, x, y, width, height);
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRender(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled) {
            FluxHudRenderer.renderArmor(context, tickCounter);
        }
        FluxToastManager.render(context);
    }
}
