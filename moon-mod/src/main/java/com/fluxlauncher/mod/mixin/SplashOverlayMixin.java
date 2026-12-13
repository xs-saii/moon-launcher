package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Eliminates vanilla white/red early loading screen flash on launch.
 * Renders an ultra-smooth Lunar-grade obsidian glass loading screen with kinetic logo and glowing stardust progress bar.
 */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {

    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private ResourceReload reload;
    @Shadow @Final private boolean reloading;
    @Shadow @Final private java.util.function.Consumer<java.util.Optional<java.lang.Throwable>> exceptionHandler;
    @Shadow private float progress;
    @Shadow private long reloadStartTime;
    @Shadow private long reloadCompleteTime;

    @Unique
    private static final Identifier FLUX_LOGO = FluxRenderUtils.id("textures/gui/icons/logo_flux_64.png");

    @Unique
    private float smoothProgress = 0.05f;

    @Unique
    private float fadeOutAlpha = 1.0f;

    @Unique
    private long lastRenderNanos = 0;

    @Unique
    private long startNanos = 0;

    @Unique
    private boolean completed = false;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void onRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.reloading) {
            com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.reloadingTransparent = true;
            com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.currentProgress = Math.max(0.05f, this.reload.getProgress());
            if (this.reload.isComplete()) {
                if (this.exceptionHandler != null) {
                    try {
                        this.reload.throwException();
                        this.exceptionHandler.accept(java.util.Optional.empty());
                    } catch (Throwable t) {
                        this.exceptionHandler.accept(java.util.Optional.of(t));
                    }
                }
                com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.reloadingTransparent = false;
                this.client.setOverlay(null);
            }
            ci.cancel();
            return;
        }

        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();

        // Calculate delta time
        long now = System.nanoTime();
        if (startNanos == 0) startNanos = now;
        if (lastRenderNanos == 0) lastRenderNanos = now;
        float dt = (now - lastRenderNanos) / 1_000_000_000.0f;
        dt = Math.max(0.001f, Math.min(0.05f, dt));
        lastRenderNanos = now;

        float elapsedSec = (now - startNanos) / 1_000_000_000.0f;

        // Progress calculation with smooth damping and minimum display pacing
        boolean isComplete = this.reload.isComplete();
        float reloadProgress = this.reload.getProgress();

        // Steady lunar-style forward progression even on instantaneous resource reload
        float pacing = Math.min(1.0f, elapsedSec / 1.15f);
        float target = isComplete ? 1.0f : Math.max(reloadProgress, Math.min(0.88f, pacing));
        smoothProgress = FluxAnimationUtils.damp(smoothProgress, target, 6.5f, dt);
        if (isComplete && elapsedSec >= 1.0f && smoothProgress < 0.99f) {
            smoothProgress += dt * 1.8f;
        }

        if (isComplete && elapsedSec >= 1.0f && smoothProgress >= 0.98f) {
            completed = true;
            fadeOutAlpha = Math.max(0.0f, fadeOutAlpha - dt * 2.8f);
            if (fadeOutAlpha <= 0.0f) {
                if (this.exceptionHandler != null) {
                    try {
                        this.reload.throwException();
                        this.exceptionHandler.accept(java.util.Optional.empty());
                    } catch (Throwable t) {
                        this.exceptionHandler.accept(java.util.Optional.of(t));
                    }
                }
                this.client.setOverlay(null);
                com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.finish();
                ci.cancel();
                return;
            }
        }

        // Update hardware vector loading screen and cancel vanilla rendering
        com.fluxlauncher.mod.vector.FluxVectorLoadingScreen.update(smoothProgress, "Loading game assets...", fadeOutAlpha);
        ci.cancel();
    }
}
