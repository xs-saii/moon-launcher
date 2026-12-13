package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxMenuScreen;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lunar Client-grade In-Game Pause Menu for Flux Client.
 * Implements authentic Lunar Client architecture:
 * - Centered Lunar-style Crescent Star Emblem & "GAME MENU" header
 * - Centered uniform floating pill buttons (BACK TO GAME, FLUX SETTINGS, OPTIONS, DISCONNECT)
 * - Transparent world overlay so the 3D game world remains visible and vibrant behind the menu
 * - Completely eliminates artificial highlight glow blooms and text truncation bugs
 */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {

    @Shadow
    private ButtonWidget exitButton;

    @Unique
    private static final Identifier LOGO_TEXTURE = FluxRenderUtils.id("textures/gui/icons/logo_flux_64.png");

    @Unique
    private FluxCustomButton returnBtn;
    @Unique
    private FluxCustomButton fluxBtn;
    @Unique
    private FluxCustomButton optionsBtn;
    @Unique
    private FluxCustomButton quitBtn;

    protected GameMenuScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }

        // Hide ALL default vanilla Minecraft widgets
        for (var child : this.children()) {
            if (child instanceof ClickableWidget widget) {
                widget.visible = false;
            }
        }

        layoutLunarPauseWidgets();
    }

    @Unique
    private void layoutLunarPauseWidgets() {
        int screenW = this.width;
        int screenH = this.height;

        int btnW = Math.min(200, screenW - 32);
        int btnH = 22;
        int btnX = (screenW - btnW) / 2;
        int gap = 6;

        int startY = screenH / 2 - 24;

        // Button 1: BACK TO GAME
        if (returnBtn == null) {
            returnBtn = new FluxCustomButton(
                    btnX, startY, btnW, btnH,
                    Text.literal("BACK TO GAME"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(null);
                            this.client.mouse.lockCursor();
                        }
                    }
            ).setPrimary(true);
            this.addDrawableChild(returnBtn);
        } else {
            returnBtn.setX(btnX);
            returnBtn.setY(startY);
            returnBtn.setWidth(btnW);
            returnBtn.setHeight(btnH);
            if (!this.children().contains(returnBtn)) this.addDrawableChild(returnBtn);
        }

        // Button 2: FLUX SETTINGS
        if (fluxBtn == null) {
            fluxBtn = new FluxCustomButton(
                    btnX, startY + (btnH + gap), btnW, btnH,
                    Text.literal("FLUX SETTINGS"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(null);
                            com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
                        }
                    }
            ).setHighlighted(true);
            this.addDrawableChild(fluxBtn);
        } else {
            fluxBtn.setX(btnX);
            fluxBtn.setY(startY + (btnH + gap));
            fluxBtn.setWidth(btnW);
            fluxBtn.setHeight(btnH);
            if (!this.children().contains(fluxBtn)) this.addDrawableChild(fluxBtn);
        }

        // Button 3: OPTIONS
        if (optionsBtn == null) {
            optionsBtn = new FluxCustomButton(
                    btnX, startY + (btnH + gap) * 2, btnW, btnH,
                    Text.literal("OPTIONS"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(new OptionsScreen(this, this.client.options));
                        }
                    }
            );
            this.addDrawableChild(optionsBtn);
        } else {
            optionsBtn.setX(btnX);
            optionsBtn.setY(startY + (btnH + gap) * 2);
            optionsBtn.setWidth(btnW);
            optionsBtn.setHeight(btnH);
            if (!this.children().contains(optionsBtn)) this.addDrawableChild(optionsBtn);
        }

        // Button 4: DISCONNECT / SAVE & QUIT
        Text quitText = (this.client != null && this.client.isInSingleplayer())
                ? Text.literal("SAVE AND QUIT TO TITLE")
                : Text.literal("DISCONNECT");

        if (quitBtn == null) {
            quitBtn = new FluxCustomButton(
                    btnX, startY + (btnH + gap) * 3, btnW, btnH,
                    quitText,
                    b -> {
                        if (this.exitButton != null) {
                            this.exitButton.onPress(null);
                        } else if (this.client != null) {
                            boolean singleplayer = this.client.isInSingleplayer();
                            this.client.disconnect(net.minecraft.client.world.ClientWorld.QUITTING_MULTIPLAYER_TEXT);
                            TitleScreen titleScreen = new TitleScreen();
                            if (singleplayer) {
                                this.client.setScreen(titleScreen);
                            } else {
                                this.client.setScreen(new net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen(titleScreen));
                            }
                        }
                    }
            );
            this.addDrawableChild(quitBtn);
        } else {
            quitBtn.setMessage(quitText);
            quitBtn.setX(btnX);
            quitBtn.setY(startY + (btnH + gap) * 3);
            quitBtn.setWidth(btnW);
            quitBtn.setHeight(btnH);
            if (!this.children().contains(quitBtn)) this.addDrawableChild(quitBtn);
        }
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void onRenderBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (FluxConfigManager.get().masterEnabled) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void onRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }

        // Hide vanilla widgets so the hardware vector Pause Menu renders cleanly
        for (var child : this.children()) {
            if (child instanceof ClickableWidget widget) {
                widget.visible = false;
            }
        }

        ci.cancel();
    }
}
