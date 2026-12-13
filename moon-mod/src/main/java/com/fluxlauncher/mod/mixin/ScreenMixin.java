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

    @org.spongepowered.asm.mixin.Shadow
    protected abstract void applyBlur(DrawContext context);

    @org.spongepowered.asm.mixin.Unique
    private boolean flux$motionPushed = false;

    @org.spongepowered.asm.mixin.Unique
    private static boolean flux$shouldAnimateVanillaScreen(Screen screen) {
        if (screen == null || !com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(screen)) {
            return false;
        }
        if (screen instanceof net.minecraft.client.gui.screen.TitleScreen
                || screen instanceof net.minecraft.client.gui.screen.GameMenuScreen
                || screen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen
                || screen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>
                || screen instanceof net.minecraft.client.gui.screen.ChatScreen
                || screen instanceof net.minecraft.client.gui.screen.world.LevelLoadingScreen
                || screen instanceof net.minecraft.client.gui.screen.MessageScreen
                || screen instanceof net.minecraft.client.gui.screen.ProgressScreen
                || screen instanceof net.minecraft.client.gui.screen.option.OptionsScreen) {
            return false;
        }
        if (screen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                && !(screen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)
                && !(screen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)) {
            return false;
        }
        return true;
    }

    @Inject(
            method = "renderWithTooltip",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V")
    )
    private void flux$pushVanillaScreenMotion(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        flux$motionPushed = false;
        if (!com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) return;
        Screen s = (Screen) (Object) this;
        if (!flux$shouldAnimateVanillaScreen(s)) return;
        com.fluxlauncher.mod.vector.FluxMenuMotion.stepScreen(s);
        float sc = com.fluxlauncher.mod.vector.FluxMenuMotion.getScreenScale(s);
        float dy = com.fluxlauncher.mod.vector.FluxMenuMotion.getScreenOffsetY(s);
        if (Math.abs(sc - 1.0f) < 0.0005f && Math.abs(dy) < 0.05f) return;
        float cx = s.width * 0.5f;
        float cy = s.height * 0.5f;
        org.joml.Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(cx, cy + dy);
        matrices.scale(sc, sc);
        matrices.translate(-cx, -cy);
        flux$motionPushed = true;
    }

    @Inject(
            method = "renderWithTooltip",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V", shift = At.Shift.AFTER)
    )
    private void flux$popVanillaScreenMotion(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (flux$motionPushed) {
            context.getMatrices().popMatrix();
            flux$motionPushed = false;
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void flux$renderVectorOptions(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        if (!com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) return;
        if (!com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(screen)) return;
        if (screen instanceof net.minecraft.client.gui.screen.world.LevelLoadingScreen
                || screen instanceof net.minecraft.client.gui.screen.MessageScreen
                || screen instanceof net.minecraft.client.gui.screen.ProgressScreen) {
            ci.cancel();
            return;
        }
        if (!(screen instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (screen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(screen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)
                    && !(screen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)))) return;
        ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void flux$renderScreenBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!com.fluxlauncher.mod.config.FluxConfigManager.get().masterEnabled) return;
        Screen s = (Screen) (Object) this;
        String cls = s.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        boolean isSodium = cls.startsWith("net.caffeinemc.mods.sodium.")
                || cls.startsWith("me.jellysquid.mods.sodium.");
        if (!com.fluxlauncher.mod.vector.FluxVectorOverlay.isVanillaOrFluxScreen(s) && !isSodium) return;
        if (s instanceof net.minecraft.client.gui.screen.option.OptionsScreen
                || (s instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                    && !(s instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)
                    && !(s instanceof net.minecraft.client.gui.screen.option.KeybindsScreen))
                || s instanceof net.minecraft.client.gui.screen.GameMenuScreen) {
            ci.cancel();
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.world == null) {
            net.minecraft.util.Identifier menuBg = net.minecraft.util.Identifier.of("fluxmod", "textures/gui/moon_menu_bg_blurred.png");
            context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, menuBg, 0, 0, 0f, 0f, s.width, s.height, s.width, s.height, s.width, s.height, 0xFFFFFFFF);
            context.fill(0, 0, s.width, s.height, 0x57040408);
            com.fluxlauncher.mod.vector.FluxVectorMainMenu.renderMenuWindGui(context, s.width, s.height);
            ci.cancel();
        }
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
                client.inGameHud.getChatHud().addMessage(Text.literal("§b[Moon] §aScreenshot copied to clipboard! (Ready to paste)"));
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
                client.inGameHud.getChatHud().addMessage(Text.literal("§b[Moon] §eOpening screenshots folder in Explorer..."));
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
