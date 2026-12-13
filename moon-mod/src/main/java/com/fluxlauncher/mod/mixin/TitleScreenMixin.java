package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.FluxAnimatedBackground;
import com.fluxlauncher.mod.gui.FluxMenuScreen;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.gui.components.FluxCustomIconButton;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lunar Client-grade Main Menu Screen for Flux Client.
 * Eliminates artificial box containers and implements authentic floating pill architecture:
 * - Centered Lunar-style Flux Emblem & "FLUX CLIENT" header
 * - Centered floating pill action buttons (SINGLEPLAYER, MULTIPLAYER, FLUX SETTINGS)
 * - Centered quick-action icon dock (Options, Quit)
 * - Pure monochrome obsidian stardust background with twinkling stars
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {

    @Unique
    private static final Identifier LOGO_TEXTURE    = FluxRenderUtils.id("textures/gui/icons/logo_flux_64.png");
    @Unique
    private static final Identifier ICON_SETTINGS   = FluxRenderUtils.id("textures/gui/icons/icon_settings.png");
    @Unique
    private static final Identifier ICON_CLOSE      = FluxRenderUtils.id("textures/gui/icons/icon_close.png");

    @Unique
    private static final Identifier TEX_BTN_SP_IDLE = FluxRenderUtils.id("textures/gui/buttons/btn_singleplayer_idle.png");
    @Unique
    private static final Identifier TEX_BTN_SP_HOVER = FluxRenderUtils.id("textures/gui/buttons/btn_singleplayer_hover.png");
    @Unique
    private static final Identifier TEX_BTN_MP_IDLE = FluxRenderUtils.id("textures/gui/buttons/btn_multiplayer_idle.png");
    @Unique
    private static final Identifier TEX_BTN_MP_HOVER = FluxRenderUtils.id("textures/gui/buttons/btn_multiplayer_hover.png");
    @Unique
    private static final Identifier TEX_BTN_FLUX_IDLE = FluxRenderUtils.id("textures/gui/buttons/btn_flux_settings_idle.png");
    @Unique
    private static final Identifier TEX_BTN_FLUX_HOVER = FluxRenderUtils.id("textures/gui/buttons/btn_flux_settings_hover.png");

    @Unique
    private FluxCustomButton singleplayerBtn;
    @Unique
    private FluxCustomButton multiplayerBtn;
    @Unique
    private FluxCustomButton fluxBtn;
    @Unique
    private FluxCustomIconButton optionsIconBtn;
    @Unique
    private FluxCustomIconButton quitIconBtn;

    protected TitleScreenMixin(Text title) {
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

        layoutLunarTitleWidgets();
    }

    @Unique
    private void layoutLunarTitleWidgets() {
        int screenW = this.width;
        int screenH = this.height;

        int btnW = Math.min(204, screenW - 32);
        int btnH = 22;
        int btnX = (screenW - btnW) / 2;

        int startY = screenH / 2 - 20;

        // Button 1: SINGLEPLAYER
        if (singleplayerBtn == null) {
            singleplayerBtn = new FluxCustomButton(
                    btnX, startY, btnW, btnH,
                    Text.literal("SINGLEPLAYER"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(new SelectWorldScreen(this));
                        }
                    }
            ).setPreRendered(TEX_BTN_SP_IDLE, TEX_BTN_SP_HOVER);
            this.addDrawableChild(singleplayerBtn);
        } else {
            singleplayerBtn.setPreRendered(TEX_BTN_SP_IDLE, TEX_BTN_SP_HOVER);
            singleplayerBtn.setX(btnX);
            singleplayerBtn.setY(startY);
            singleplayerBtn.setWidth(btnW);
            singleplayerBtn.setHeight(btnH);
            if (!this.children().contains(singleplayerBtn)) {
                this.addDrawableChild(singleplayerBtn);
            }
        }

        // Button 2: MULTIPLAYER
        if (multiplayerBtn == null) {
            multiplayerBtn = new FluxCustomButton(
                    btnX, startY + 28, btnW, btnH,
                    Text.literal("MULTIPLAYER"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(new MultiplayerScreen(this));
                        }
                    }
            ).setPreRendered(TEX_BTN_MP_IDLE, TEX_BTN_MP_HOVER);
            this.addDrawableChild(multiplayerBtn);
        } else {
            multiplayerBtn.setPreRendered(TEX_BTN_MP_IDLE, TEX_BTN_MP_HOVER);
            multiplayerBtn.setX(btnX);
            multiplayerBtn.setY(startY + 28);
            multiplayerBtn.setWidth(btnW);
            multiplayerBtn.setHeight(btnH);
            if (!this.children().contains(multiplayerBtn)) {
                this.addDrawableChild(multiplayerBtn);
            }
        }

        // Button 3: FLUX SETTINGS
        if (fluxBtn == null) {
            fluxBtn = new FluxCustomButton(
                    btnX, startY + 56, btnW, btnH,
                    Text.literal("FLUX SETTINGS"),
                    b -> {
                        if (this.client != null) {
                            com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
                        }
                    }
            ).setPreRendered(TEX_BTN_FLUX_IDLE, TEX_BTN_FLUX_HOVER);
            this.addDrawableChild(fluxBtn);
        } else {
            fluxBtn.setPreRendered(TEX_BTN_FLUX_IDLE, TEX_BTN_FLUX_HOVER);
            fluxBtn.setX(btnX);
            fluxBtn.setY(startY + 56);
            fluxBtn.setWidth(btnW);
            fluxBtn.setHeight(btnH);
            if (!this.children().contains(fluxBtn)) {
                this.addDrawableChild(fluxBtn);
            }
        }

        // Small Icon Dock: Options & Quit
        int dockSize = 22;
        int dockGap = 8;
        int totalDockW = dockSize * 2 + dockGap;
        int dockStartX = (screenW - totalDockW) / 2;
        int dockY = startY + 86;

        if (optionsIconBtn == null) {
            optionsIconBtn = new FluxCustomIconButton(
                    dockStartX, dockY, dockSize, ICON_SETTINGS, Text.literal("Options"),
                    b -> {
                        if (this.client != null) {
                            this.client.setScreen(new OptionsScreen(this, this.client.options));
                        }
                    }
            );
            this.addDrawableChild(optionsIconBtn);
        } else {
            optionsIconBtn.setX(dockStartX);
            optionsIconBtn.setY(dockY);
            if (!this.children().contains(optionsIconBtn)) {
                this.addDrawableChild(optionsIconBtn);
            }
        }

        if (quitIconBtn == null) {
            quitIconBtn = new FluxCustomIconButton(
                    dockStartX + dockSize + dockGap, dockY, dockSize, ICON_CLOSE, Text.literal("Quit Game"),
                    b -> {
                        if (this.client != null) {
                            this.client.scheduleStop();
                        }
                    }
            );
            this.addDrawableChild(quitIconBtn);
        } else {
            quitIconBtn.setX(dockStartX + dockSize + dockGap);
            quitIconBtn.setY(dockY);
            if (!this.children().contains(quitIconBtn)) {
                this.addDrawableChild(quitIconBtn);
            }
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void onRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) {
            return;
        }

        // Render vanilla 3D rotating panoramic skybox into the game framebuffer
        this.renderPanoramaBackground(context, delta);

        // Hide vanilla widgets so the hardware vector Main Menu renders cleanly
        for (var child : this.children()) {
            if (child instanceof ClickableWidget widget) {
                widget.visible = false;
            }
        }

        ci.cancel();
    }
}
