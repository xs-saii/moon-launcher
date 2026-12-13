package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.ScreenshotManager;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.io.File;
import java.util.function.Consumer;

/**
 * Mixin to intercept vanilla screenshot completion and transform it into
 * the interactive Flux Lunar-style widget:
 * Screen Shot Taken DATE / TIME [COPY] [OPEN FOLDER]
 */
@Mixin(ScreenshotRecorder.class)
public class ScreenshotRecorderMixin {

    @ModifyVariable(
        method = "saveScreenshot(Ljava/io/File;Lnet/minecraft/client/gl/Framebuffer;Ljava/util/function/Consumer;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private static Consumer<Text> flux$wrap3ArgReceiver(Consumer<Text> originalReceiver) {
        return originalMessage -> {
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
            Text customMessage = ScreenshotManager.formatScreenshotMessage(originalMessage);
            originalReceiver.accept(customMessage != null ? customMessage : originalMessage);
        };
    }
}
