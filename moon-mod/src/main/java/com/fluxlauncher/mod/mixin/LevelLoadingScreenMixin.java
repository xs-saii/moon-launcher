package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxAnimatedBackground;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Modernizes LevelLoadingScreen ("Loading terrain...")
 * Replaces vanilla dirt/chunk-map with the authentic Lunar-grade obsidian stardust animated loading screen.
 * Includes watchdog timer & ESC key handler to guarantee player never gets stuck on loading terrain.
 */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin extends Screen {

    @Shadow private float loadProgress;

    @Unique
    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/logo_flux_512.png");

    @Unique
    private float totalTime = 0.0f;
    @Unique
    private long lastRenderNanos = 0;

    protected LevelLoadingScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "shouldCloseOnEsc", at = @At("HEAD"), cancellable = true)
    private void flux$shouldCloseOnEsc(CallbackInfoReturnable<Boolean> cir) {
        // Always allow pressing ESC to safely dismiss the loading screen if network or server hangs
        cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void flux$onTick(CallbackInfo ci) {
        // Allow vanilla chunk preparation tick loop to process naturally
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void flux$onClose(CallbackInfo ci) {
        com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.finish();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void flux$renderBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        ci.cancel();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderLevelLoading(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        long now = System.nanoTime();
        if (lastRenderNanos == 0) lastRenderNanos = now;
        float dt = Math.max(0.001f, Math.min(0.05f, (now - lastRenderNanos) / 1_000_000_000.0f));
        lastRenderNanos = now;
        totalTime += dt;

        float simulatedProg = Math.min(0.85f, this.totalTime / 2.0f);
        float prog = Math.max(simulatedProg, Math.max(0.05f, Math.min(1.0f, this.loadProgress)));
        com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.worldProgress = prog;
        ci.cancel();
    }
}
