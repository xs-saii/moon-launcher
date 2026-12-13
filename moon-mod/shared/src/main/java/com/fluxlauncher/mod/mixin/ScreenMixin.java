package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.FluxToastManager;
import com.fluxlauncher.mod.feature.ScreenshotManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.lang.reflect.Method;

/**
 * Handles text click events from chat and HUD for interactive Flux actions,
 * such as [COPY], [OPEN FOLDER], and screenshot viewing.
 * Cancels vanilla rendering for OptionsScreen and all GameOptionsScreen sub-screens
 * (Video Settings, Audio, Controls, Skin, etc.) so Flux's hardware Dear ImGui vector pipeline takes over.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {

    @org.spongepowered.asm.mixin.Shadow
    protected abstract void renderPanoramaBackground(DrawContext context, float delta);

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderVectorOptions(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (screen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(screen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                    && !(screen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)))
                || !com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) return;
        ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void flux$renderScreenBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) return;
        Screen s = (Screen) (Object) this;
        if (s instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (s instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(s instanceof net.minecraft.client.gui.screen.option.KeybindsScreen))
                || s instanceof net.minecraft.client.gui.screen.GameMenuScreen) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.world == null
                    && !(s instanceof net.minecraft.client.gui.screen.GameMenuScreen)) {
                this.renderPanoramaBackground(context, delta);
                if (s instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen) {
                    // Keep the native searchable language list, but bring its panorama
                    // contrast in line with Flux's darker glass options surfaces.
                    context.fill(0, 0, s.width, s.height, 0x38353C48);
                }
            }
            ci.cancel();
            return;
        }
    }

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void flux$tintKeybindsBackdrop(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled
                || !((Object) this instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)) {
            return;
        }

        Screen screen = (Screen) (Object) this;
        // Match the title UI's darkened, blue-tinted treatment while keeping
        // Minecraft's native blur pass underneath.
        context.fill(0, 0, screen.width, screen.height, 0x50040A17);
        context.fill(0, 0, screen.width, screen.height, 0x1B2A4772);
    }

    @Inject(method = "handleClickEvent", at = @At("HEAD"), cancellable = true)
    private static void flux$handleClickEvent(ClickEvent clickEvent, MinecraftClient client, Screen screen, CallbackInfo ci) {
        if (clickEvent == null) return;

        // 1. Direct typed check (remapped by Loom at compile-time)
        if (clickEvent instanceof ClickEvent.RunCommand runCmd) {
            String cmd = runCmd.command();
            if (cmd != null && flux$handleFluxCommand(cmd, client)) {
                ci.cancel();
                return;
            }
        }

        // 2. Reflective fallback check
        String cmd = flux$extractCommand(clickEvent);
        if (cmd != null && flux$handleFluxCommand(cmd, client)) {
            ci.cancel();
        }
    }

    private static boolean flux$handleFluxCommand(String cmd, MinecraftClient client) {
        if (cmd.startsWith("/flux_copy_ss:")) {
            String path = cmd.substring("/flux_copy_ss:".length());
            File f = new File(path);
            ScreenshotManager.copyImageToClipboard(f);
            if (client != null && client.inGameHud != null) {
                client.inGameHud.getChatHud().addMessage(Text.literal("§b[Flux] §aScreenshot copied to clipboard! (Ready to paste)"));
            }
            try {
                FluxToastManager.show("Copied to Clipboard", "Ready to paste in Discord or Explorer");
            } catch (Throwable ignored) {}
            return true;
        }

        if (cmd.startsWith("/flux_open_folder:")) {
            String path = cmd.substring("/flux_open_folder:".length());
            File f = new File(path);
            ScreenshotManager.openFolder(f);
            if (client != null && client.inGameHud != null) {
                client.inGameHud.getChatHud().addMessage(Text.literal("§b[Flux] §eOpening screenshots folder in Explorer..."));
            }
            return true;
        }

        if (cmd.startsWith("/flux_open_file:")) {
            String path = cmd.substring("/flux_open_file:".length());
            File f = new File(path);
            ScreenshotManager.openFile(f);
            return true;
        }

        return false;
    }

    private static String flux$extractCommand(ClickEvent ce) {
        try {
            Method m = ce.getClass().getMethod("command");
            Object res = m.invoke(ce);
            if (res instanceof String s) return s;
        } catch (Throwable ignored) {}
        try {
            Method m = ce.getClass().getMethod("getValue");
            Object res = m.invoke(ce);
            if (res instanceof String s) return s;
        } catch (Throwable ignored) {}
        try {
            Method m = ce.getClass().getMethod("value");
            Object res = m.invoke(ce);
            if (res instanceof String s) return s;
        } catch (Throwable ignored) {}
        return null;
    }
}
