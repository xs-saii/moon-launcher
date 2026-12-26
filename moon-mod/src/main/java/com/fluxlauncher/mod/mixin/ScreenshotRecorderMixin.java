package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.ScreenshotManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.function.Consumer;

/**
 * Mixin to intercept vanilla screenshot completion and transform it into
 * the interactive Flux Lunar-style widget, and bake the Flux vector HUD
 * into the framebuffer before ScreenshotRecorder captures pixels.
 */
@Mixin(ScreenshotRecorder.class)
public class ScreenshotRecorderMixin {

    @Unique
    private static int flux$screenshotFbo = 0;

    @Inject(
        method = "saveScreenshot(Ljava/io/File;Ljava/lang/String;Lnet/minecraft/client/gl/Framebuffer;ILjava/util/function/Consumer;)V",
        at = @At("HEAD")
    )
    private static void flux$bakeHudIntoScreenshot(File gameDirectory, String fileName, Framebuffer framebuffer,
                                                   int downscaleFactor, Consumer<Text> messageReceiver, CallbackInfo ci) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || framebuffer == null || framebuffer != mc.getFramebuffer()) return;
            var attachment = framebuffer.getColorAttachment();
            if (!(attachment instanceof GlTexture glTex)) return;
            int colorTexId = glTex.getGlId();
            if (colorTexId <= 0) return;

            int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int[] prevViewport = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

            try {
                if (flux$screenshotFbo == 0) {
                    flux$screenshotFbo = GL30.glGenFramebuffers();
                }
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, flux$screenshotFbo);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTexId, 0);
                GL11.glViewport(0, 0, framebuffer.textureWidth, framebuffer.textureHeight);
                com.fluxlauncher.mod.vector.FluxVectorOverlay.render();
            } finally {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
                GL11.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
            }
        } catch (Throwable ignored) {}
    }

    @ModifyVariable(
        method = "saveScreenshot(Ljava/io/File;Lnet/minecraft/client/gl/Framebuffer;Ljava/util/function/Consumer;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private static Consumer<Text> flux$wrap3ArgReceiver(Consumer<Text> originalReceiver) {
        return originalMessage -> {
            com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
            if (cfg.notch != null && cfg.notch.enabled && cfg.notch.showScreenshotAlerts) {
                com.fluxlauncher.mod.vector.FluxVectorNotch.pushAlert(
                        "Screenshot Saved", "", new float[]{0.35f, 0.90f, 0.62f, 1.0f}, 2400L);
            }
            Text customMessage = ScreenshotManager.formatScreenshotMessage(originalMessage);
            originalReceiver.accept(customMessage != null ? customMessage : originalMessage);
        };
    }

    @ModifyVariable(
        method = "saveScreenshot(Ljava/io/File;Ljava/lang/String;Lnet/minecraft/client/gl/Framebuffer;ILjava/util/function/Consumer;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private static Consumer<Text> flux$wrap5ArgReceiver(Consumer<Text> originalReceiver) {
        return originalMessage -> {
            com.fluxlauncher.mod.config.FluxConfig cfg = com.fluxlauncher.mod.config.FluxConfigManager.get();
            if (cfg.notch != null && cfg.notch.enabled && cfg.notch.showScreenshotAlerts) {
                com.fluxlauncher.mod.vector.FluxVectorNotch.pushAlert(
                        "Screenshot Saved", "", new float[]{0.35f, 0.90f, 0.62f, 1.0f}, 2400L);
            }
            Text customMessage = ScreenshotManager.formatScreenshotMessage(originalMessage);
            originalReceiver.accept(customMessage != null ? customMessage : originalMessage);
        };
    }
}
