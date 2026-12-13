package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.CrosshairManager;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.gui.components.FluxCustomIconButton;
import com.fluxlauncher.mod.gui.components.FluxSwitch;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import com.fluxlauncher.mod.util.FluxSoundManager;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Openprestige & Lunar-grade Dedicated Module Settings Screen.
 * Opened by right-clicking or clicking any module card in FluxMenuScreen.
 * Provides interactive real-time controls, steppers, color pills, shape selectors,
 * and live previews with zero pixelation and custom DM Sans typography.
 */
public class FluxModuleSettingsScreen extends Screen {

    private static final Identifier ICON_CLOSE = FluxRenderUtils.id("textures/gui/icons/icon_close.png");
    private static final int MODAL_MAX_WIDTH = 620;
    private static final int MODAL_MAX_HEIGHT = 410;
    private static final int CONTENT_TOP = 68;

    private final Screen parent;
    private final String moduleId;

    private long openStartTime = 0L;
    private static final float OPEN_ANIM_DURATION_MS = 220.0f;

    public FluxModuleSettingsScreen(Screen parent, String moduleId) {
        super(Text.literal("Module Settings"));
        this.parent = parent;
        this.moduleId = moduleId;
    }

    private String moduleTitle() {
        return switch (moduleId) {
            case "fps" -> "FPS Display";
            case "cps" -> "CPS Counter";
            case "keystrokes" -> "Key Strokes";
            case "coords" -> "Coordinates";
            case "ping" -> "Ping & Server";
            case "armor" -> "Armor Status";
            case "clock" -> "Clock HUD";
            case "healthIndicator" -> "Health Indicator";
            case "perfGraph" -> "Performance Graph";
            case "potionEffects" -> "Potion Effects";
            case "animations" -> "Animations";
            case "crosshair" -> "Custom Crosshair";
            case "zoom" -> "Cinematic Zoom";
            case "scoreboardTab" -> "Scoreboard";
            case "motionblur" -> "Motion Blur";
            case "smoothhud" -> "Smooth Scrolling";
            case "worldControls" -> "World Controls";
            case "freelook" -> "Freelook";
            case "toggleSprint" -> "Toggle Sprint";
            case "toggleSneak" -> "Toggle Sneak";
            case "blockInspector" -> "Block Inspector";
            case "betterGrass" -> "Better Grass";
            case "waypoints" -> "Waypoints";
            case "toasts" -> "Alert Toasts";
            case "sessionStats" -> "Session Stats";
            case "customFont" -> "Custom Typography";
            case "theme" -> "Theme";
            default -> {
                String spaced = moduleId.replaceAll("([a-z])([A-Z])", "$1 $2");
                yield spaced.isEmpty() ? "Module" : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
            }
        };
    }

    @Override
    protected void init() {
        super.init();
        if (openStartTime == 0L) {
            openStartTime = System.currentTimeMillis();
        }
        rebuildUI();
    }

    private void rebuildUI() {
        this.clearChildren();

        int modalWidth = Math.min(MODAL_MAX_WIDTH, this.width - 32);
        int modalHeight = Math.min(MODAL_MAX_HEIGHT, this.height - 32);
        int modalX = (this.width - modalWidth) / 2;
        int modalY = (this.height - modalHeight) / 2;

        // Top-right Close Button
        FluxCustomIconButton closeBtn = new FluxCustomIconButton(modalX + modalWidth - 28, modalY + 10, 20, ICON_CLOSE, Text.literal("Close"), b -> close()).setCloseStyle(true);
        this.addDrawableChild(closeBtn);

        // Top-right Back Button
        FluxCustomButton backBtn = new FluxCustomButton(modalX + modalWidth - 96, modalY + 9, 64, 22, Text.literal("< Back"), b -> close());
        this.addDrawableChild(backBtn);

        FluxConfig cfg = FluxConfigManager.get();
        int contentY = modalY + CONTENT_TOP;
        int rowHeight = 28;

        switch (moduleId) {
            case "animations" -> {
                // Row 1: Enable Animations
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.animations.enabled, val -> {
                    cfg.animations.enabled = val;
                    FluxConfigManager.save();
                }));

                // Row 2: Mode Selector (1.7 Classic, Smooth Slide, 1.7 Blockhit)
                String[] modes = {"1.7 Classic", "Smooth Slide", "1.7 Blockhit"};
                int modeBtnW = (modalWidth - 48) / modes.length;
                int modeBtnY = contentY + 50;
                for (int i = 0; i < modes.length; i++) {
                    final int modeIndex = i + 1;
                    FluxCustomButton mBtn = new FluxCustomButton(modalX + 24 + i * modeBtnW, modeBtnY, modeBtnW - 4, 20, Text.literal(modes[i]), b -> {
                        cfg.animations.mode = modeIndex;
                        FluxConfigManager.save();
                        FluxSoundManager.playSlide();
                        rebuildUI();
                    });
                    if (cfg.animations.mode == modeIndex) {
                        mBtn.setHighlighted(true);
                    }
                    this.addDrawableChild(mBtn);
                }

                // Row 3: Static Hand Height (Old Re-equip Dip)
                int reequipY = contentY + 84;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, reequipY + 4, cfg.animations.oldReequip, val -> {
                    cfg.animations.oldReequip = val;
                    FluxConfigManager.save();
                }));
            }
            case "crosshair" -> {
                // Row 1: Enable Toggle
                this.addDrawableChild(new FluxSwitch(modalX + 270, contentY + 4, cfg.crosshair.enabled, val -> {
                    cfg.crosshair.enabled = val;
                    FluxConfigManager.save();
                }));

                // Row 2: Reticle Shapes (2 rows of 4 pill buttons)
                String[] shapes = {"CROSS", "DOT", "CIRCLE", "ARROW", "T_SHAPE", "SQUARE", "HOLLOW", "CHEVRON"};
                String[] shapeInternal = {"CROSS", "DOT", "CIRCLE", "ARROW", "T_SHAPE", "SQUARE", "HOLLOW_CROSS", "CHEVRON"};
                int shapeBtnW = 68;
                int shapeBtnH = 17;
                int shapeStartY = contentY + 28;
                for (int i = 0; i < 8; i++) {
                    final String shapeName = shapeInternal[i];
                    int col = i % 4;
                    int row = i / 4;
                    FluxCustomButton sBtn = new FluxCustomButton(modalX + 20 + col * (shapeBtnW + 4), shapeStartY + row * 21, shapeBtnW, shapeBtnH, Text.literal(shapes[i]), b -> {
                        cfg.crosshair.shape = shapeName;
                        FluxConfigManager.save();
                        FluxSoundManager.playSlide();
                        rebuildUI();
                    });
                    if (cfg.crosshair.shape.equalsIgnoreCase(shapeName)) {
                        sBtn.setHighlighted(true);
                    }
                    this.addDrawableChild(sBtn);
                }

                // Row 3: Colors (7 colors)
                int[] colors = {0xFFFFFFFF, 0xFF4ADE80, 0xFFF87171, 0xFFFBBF24, 0xFF38BDF8, 0xFFA855F7, 0xFFF472B6};
                String[] colorNames = {"White", "Green", "Red", "Gold", "Cyan", "Purple", "Pink"};
                int colorBtnW = 38;
                int colorBtnY = shapeStartY + 46;
                for (int i = 0; i < colors.length; i++) {
                    final int colVal = colors[i];
                    FluxCustomButton cBtn = new FluxCustomButton(modalX + 20 + i * (colorBtnW + 3), colorBtnY, colorBtnW, 16, Text.literal(colorNames[i]), b -> {
                        cfg.crosshair.color = colVal;
                        FluxConfigManager.save();
                        FluxSoundManager.playSlide();
                        rebuildUI();
                    });
                    if (cfg.crosshair.color == colVal) {
                        cBtn.setHighlighted(true);
                    }
                    this.addDrawableChild(cBtn);
                }

                // Row 4: Steppers
                int adjustY = colorBtnY + 22;
                int stepH = 20;
                addIntStepper(modalX + 200, adjustY, cfg.crosshair.size, 2, 16, 1, newVal -> {
                    cfg.crosshair.size = newVal;
                    FluxConfigManager.save();
                });
                addIntStepper(modalX + 200, adjustY + stepH, cfg.crosshair.gap, 0, 14, 1, newVal -> {
                    cfg.crosshair.gap = newVal;
                    FluxConfigManager.save();
                });
                addIntStepper(modalX + 200, adjustY + stepH * 2, cfg.crosshair.thickness, 1, 5, 1, newVal -> {
                    cfg.crosshair.thickness = newVal;
                    FluxConfigManager.save();
                });
                addIntStepper(modalX + 200, adjustY + stepH * 3, cfg.crosshair.dotSize, 1, 5, 1, newVal -> {
                    cfg.crosshair.dotSize = newVal;
                    FluxConfigManager.save();
                });
                addFloatStepper(modalX + 200, adjustY + stepH * 4, cfg.crosshair.opacity, 0.2f, 1.0f, 0.1f, newVal -> {
                    cfg.crosshair.opacity = newVal;
                    FluxConfigManager.save();
                });

                // Row 5: Toggles
                int toggleY = adjustY + stepH * 5 + 4;
                this.addDrawableChild(new FluxSwitch(modalX + 75, toggleY, cfg.crosshair.dot, v -> { cfg.crosshair.dot = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + 175, toggleY, cfg.crosshair.outline, v -> { cfg.crosshair.outline = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + 275, toggleY, cfg.crosshair.dynamic, v -> { cfg.crosshair.dynamic = v; FluxConfigManager.save(); }));
            }
            case "freelook" -> {
                // Row 1: Enable Toggle
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.freelook.enabled, v -> {
                    cfg.freelook.enabled = v;
                    FluxConfigManager.save();
                }));

                // Row 2: Invert Vertical Pitch
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight, cfg.freelook.invertPitch, v -> {
                    cfg.freelook.invertPitch = v;
                    FluxConfigManager.save();
                }));

                // Row 3: Sensitivity Stepper
                addFloatStepper(modalX + modalWidth - 110, contentY + rowHeight * 2, cfg.freelook.sensitivity, 0.5f, 2.5f, 0.25f, v -> {
                    cfg.freelook.sensitivity = v;
                    FluxConfigManager.save();
                });
            }
            case "armor" -> {
                // Enable switch
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.armor.enabled, v -> { cfg.armor.enabled = v; FluxConfigManager.save(); }));

                // Layout Selector Pills (Vertical vs Horizontal)
                FluxCustomButton vertBtn = new FluxCustomButton(modalX + 24, contentY + rowHeight, 110, 20, Text.literal("Vertical Column"), b -> {
                    cfg.armor.horizontal = false;
                    FluxConfigManager.save();
                    FluxSoundManager.playSlide();
                    rebuildUI();
                });
                if (!cfg.armor.horizontal) vertBtn.setHighlighted(true);
                this.addDrawableChild(vertBtn);

                FluxCustomButton horizBtn = new FluxCustomButton(modalX + 142, contentY + rowHeight, 110, 20, Text.literal("Horizontal Row"), b -> {
                    cfg.armor.horizontal = true;
                    FluxConfigManager.save();
                    FluxSoundManager.playSlide();
                    rebuildUI();
                });
                if (cfg.armor.horizontal) horizBtn.setHighlighted(true);
                this.addDrawableChild(horizBtn);

                // Toggles
                int tY = contentY + rowHeight * 2 + 10;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.armor.showDurabilityText, v -> { cfg.armor.showDurabilityText = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.armor.showDurabilityBar, v -> { cfg.armor.showDurabilityBar = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.armor.showOffhand, v -> { cfg.armor.showOffhand = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 3, cfg.armor.background, v -> { cfg.armor.background = v; FluxConfigManager.save(); }));
            }
            case "coords" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.coords.enabled, v -> { cfg.coords.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.coords.colorCodedAxes, v -> { cfg.coords.colorCodedAxes = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.coords.showDirection, v -> { cfg.coords.showDirection = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.coords.showChunkCoords, v -> { cfg.coords.showChunkCoords = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 3, cfg.coords.background, v -> { cfg.coords.background = v; FluxConfigManager.save(); }));
            }
            case "fps" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.fps.enabled, v -> { cfg.fps.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.fps.showFrameTime, v -> { cfg.fps.showFrameTime = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.fps.background, v -> { cfg.fps.background = v; FluxConfigManager.save(); }));
            }
            case "cps" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.cps.enabled, v -> { cfg.cps.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.cps.showRmb, v -> { cfg.cps.showRmb = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.cps.background, v -> { cfg.cps.background = v; FluxConfigManager.save(); }));
            }
            case "ping" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.ping.enabled, v -> { cfg.ping.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.ping.showServerAddress, v -> { cfg.ping.showServerAddress = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.ping.background, v -> { cfg.ping.background = v; FluxConfigManager.save(); }));
            }
            case "keystrokes" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.keystrokes.enabled, v -> { cfg.keystrokes.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.keystrokes.showSpace, v -> { cfg.keystrokes.showSpace = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.keystrokes.showMouseButtons, v -> { cfg.keystrokes.showMouseButtons = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.keystrokes.showCps, v -> { cfg.keystrokes.showCps = v; FluxConfigManager.save(); }));
            }
            case "zoom" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.zoom.enabled, v -> { cfg.zoom.enabled = v; FluxConfigManager.save(); }));
                addIntStepper(modalX + modalWidth - 110, contentY + rowHeight, (int) cfg.zoom.zoomFactor, 2, 10, 1, v -> { cfg.zoom.zoomFactor = (float) v; FluxConfigManager.save(); });
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 2, cfg.zoom.smoothInterpolation, v -> { cfg.zoom.smoothInterpolation = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 3, cfg.zoom.scrollZoom, v -> { cfg.zoom.scrollZoom = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 4, cfg.zoom.reduceMouseSensitivity, v -> { cfg.zoom.reduceMouseSensitivity = v; FluxConfigManager.save(); }));
            }
            case "movement", "toggleSprint", "toggleSneak" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.movement.toggleSprint, v -> { cfg.movement.toggleSprint = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.movement.toggleSneak, v -> { cfg.movement.toggleSneak = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.movement.showHudIndicator, v -> { cfg.movement.showHudIndicator = v; FluxConfigManager.save(); }));
            }
            case "clock" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.clock.enabled, v -> { cfg.clock.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.clock.showInGame, v -> { cfg.clock.showInGame = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.clock.showRealTime, v -> { cfg.clock.showRealTime = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.clock.use24Hour, v -> { cfg.clock.use24Hour = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 3, cfg.clock.showDay, v -> { cfg.clock.showDay = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 4, cfg.clock.background, v -> { cfg.clock.background = v; FluxConfigManager.save(); }));
            }
            case "perfGraph" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.perfGraph.enabled, v -> { cfg.perfGraph.enabled = v; FluxConfigManager.save(); }));
                addIntStepper(modalX + modalWidth - 110, contentY + rowHeight, cfg.perfGraph.width, 80, 240, 20, v -> { cfg.perfGraph.width = v; FluxConfigManager.save(); });
                addIntStepper(modalX + modalWidth - 110, contentY + rowHeight * 2, cfg.perfGraph.height, 30, 80, 10, v -> { cfg.perfGraph.height = v; FluxConfigManager.save(); });
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 3, cfg.perfGraph.background, v -> { cfg.perfGraph.background = v; FluxConfigManager.save(); }));
            }
            case "potionEffects" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.potionEffects.enabled, v -> { cfg.potionEffects.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.potionEffects.blinkExpiring, v -> { cfg.potionEffects.blinkExpiring = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.potionEffects.background, v -> { cfg.potionEffects.background = v; FluxConfigManager.save(); }));
            }
            case "blockInspector" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.blockInspector.enabled, v -> { cfg.blockInspector.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.blockInspector.showHardness, v -> { cfg.blockInspector.showHardness = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.blockInspector.showHarvestTool, v -> { cfg.blockInspector.showHarvestTool = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.blockInspector.background, v -> { cfg.blockInspector.background = v; FluxConfigManager.save(); }));
            }
            case "toasts" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.toasts.enabled, v -> { cfg.toasts.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.toasts.lowDurability, v -> { cfg.toasts.lowDurability = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.toasts.lowHealth, v -> { cfg.toasts.lowHealth = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.toasts.lowHunger, v -> { cfg.toasts.lowHunger = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 3, cfg.toasts.sound, v -> { cfg.toasts.sound = v; FluxConfigManager.save(); }));
            }
            case "waypoints" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.waypoints.enabled, v -> { cfg.waypoints.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.waypoints.showDistance, v -> { cfg.waypoints.showDistance = v; FluxConfigManager.save(); }));

                // Action buttons: Add Current Position & Clear All
                int btnY = tY + rowHeight + 10;
                FluxCustomButton addBtn = new FluxCustomButton(modalX + 24, btnY, 150, 20, Text.literal("+ Add Current Pos"), b -> {
                    if (this.client != null && this.client.player != null) {
                        int count = (cfg.waypoints.list != null) ? cfg.waypoints.list.size() + 1 : 1;
                        if (cfg.waypoints.list == null) cfg.waypoints.list = new java.util.ArrayList<>();
                        cfg.waypoints.list.add(new FluxConfig.Waypoint("Point " + count, this.client.player.getX(), this.client.player.getY(), this.client.player.getZ(), 0xFFFFFFFF));
                        FluxConfigManager.save();
                        FluxSoundManager.playClick();
                        rebuildUI();
                    }
                }).setHighlighted(true);
                this.addDrawableChild(addBtn);

                FluxCustomButton clearBtn = new FluxCustomButton(modalX + 182, btnY, 110, 20, Text.literal("Clear All"), b -> {
                    if (cfg.waypoints.list != null) {
                        cfg.waypoints.list.clear();
                        FluxConfigManager.save();
                        FluxSoundManager.playClick();
                        rebuildUI();
                    }
                });
                this.addDrawableChild(clearBtn);
            }
            case "scoreboardTab" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.scoreboardTab.restyleScoreboard, v -> { cfg.scoreboardTab.restyleScoreboard = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.scoreboardTab.restyleTabList, v -> { cfg.scoreboardTab.restyleTabList = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.scoreboardTab.customFont, v -> { cfg.scoreboardTab.customFont = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 2, cfg.scoreboardTab.hideNumbers, v -> { cfg.scoreboardTab.hideNumbers = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight * 3, cfg.scoreboardTab.roundedBackground, v -> { cfg.scoreboardTab.roundedBackground = v; FluxConfigManager.save(); }));
            }
            case "chat" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.chat.timestamps, v -> { cfg.chat.timestamps = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.chat.expandedHistory, v -> { cfg.chat.expandedHistory = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY + rowHeight, cfg.chat.filterSpam, v -> { cfg.chat.filterSpam = v; FluxConfigManager.save(); }));
            }
            case "sessionStats" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.sessionStats.enabled, v -> { cfg.sessionStats.enabled = v; FluxConfigManager.save(); }));
                int tY = contentY + rowHeight;
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, tY, cfg.sessionStats.showInHud, v -> { cfg.sessionStats.showInHud = v; FluxConfigManager.save(); }));

                // Reset Session Stats Button
                int btnY = tY + rowHeight + 10;
                FluxCustomButton resetStatsBtn = new FluxCustomButton(modalX + 24, btnY, 140, 20, Text.literal("Reset Stats"), b -> {
                    com.fluxlauncher.mod.feature.SessionStatsManager.resetSession();
                    FluxSoundManager.playClick();
                    rebuildUI();
                });
                this.addDrawableChild(resetStatsBtn);
            }
            case "motionblur" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.motionBlur.enabled, v -> { cfg.motionBlur.enabled = v; FluxConfigManager.save(); }));
                int currentLvl = Math.clamp(Math.round(cfg.motionBlur.blurStrength * 10f), 1, 10);
                addIntStepper(modalX + modalWidth - 110, contentY + rowHeight, currentLvl, 1, 10, 1, v -> {
                    cfg.motionBlur.blurStrength = v / 10f;
                    FluxConfigManager.save();
                });
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 2 + 4, cfg.motionBlur.adaptiveBlur, v -> {
                    cfg.motionBlur.adaptiveBlur = v;
                    FluxConfigManager.save();
                }));
            }
            case "smoothhud" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.smoothHud.enabled, v -> {
                    cfg.smoothHud.enabled = v;
                    FluxConfigManager.save();
                }));
                addIntStepper(modalX + modalWidth - 110, contentY + rowHeight, cfg.smoothHud.scrollSpeed, 1, 10, 1, v -> {
                    cfg.smoothHud.scrollSpeed = v;
                    FluxConfigManager.save();
                });
            }
            case "customFont" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.customFont, v -> {
                    cfg.customFont = v;
                    FluxConfigManager.save();
                }));

                int fontBtnY = contentY + rowHeight + 10;
                String[] fonts = {"OUTFIT", "POPPINS", "INTER"};
                String[] labels = {"Outfit (Modern)", "Poppins (Round)", "Inter (Clean)"};
                int fontBtnW = (modalWidth - 48 - 12) / 3;

                for (int i = 0; i < fonts.length; i++) {
                    final String fKey = fonts[i];
                    FluxCustomButton fBtn = new FluxCustomButton(modalX + 24 + i * (fontBtnW + 6), fontBtnY, fontBtnW, 20, Text.literal(labels[i]), b -> {
                        cfg.fontChoice = fKey;
                        FluxConfigManager.save();
                        if (this.client != null) {
                            this.client.setScreen(new FluxModuleSettingsScreen(this.parent, "customFont"));
                        }
                    });
                    if (fKey.equalsIgnoreCase(cfg.fontChoice != null ? cfg.fontChoice : "OUTFIT")) {
                        fBtn.setPrimary(true);
                    }
                    this.addDrawableChild(fBtn);
                }
            }
            case "fullbright" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.fullbright.enabled, v -> {
                    cfg.fullbright.enabled = v;
                    FluxConfigManager.save();
                }));
            }
            case "betterGrass" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.betterGrass.enabled, v -> {
                    cfg.betterGrass.enabled = v;
                    FluxConfigManager.save();
                }));
            }
            case "screenshot" -> {
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.screenshot.enabled, v -> { cfg.screenshot.enabled = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight, cfg.screenshot.copyToClipboard, v -> { cfg.screenshot.copyToClipboard = v; FluxConfigManager.save(); }));
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + rowHeight * 2, cfg.screenshot.showNotificationToast, v -> { cfg.screenshot.showNotificationToast = v; FluxConfigManager.save(); }));
            }
            case "theme" -> {
                FluxTheme.Theme[] themes = FluxTheme.Theme.values();
                int cardW = (modalWidth - 48 - 16) / 3;
                int cardH = 150;
                int cardStartY = contentY + 28;

                for (int i = 0; i < themes.length; i++) {
                    final FluxTheme.Theme t = themes[i];
                    final boolean isActive = FluxTheme.getActiveTheme() == t;
                    int cardX = modalX + 24 + i * (cardW + 8);

                    FluxCustomButton selBtn = new FluxCustomButton(
                        cardX + 12,
                        cardStartY + cardH - 28,
                        cardW - 24,
                        20,
                        Text.literal(isActive ? "Active" : "Apply"),
                        b -> {
                            cfg.theme = t.name();
                            FluxTheme.applyTheme(t);
                            FluxConfigManager.save();
                            FluxSoundManager.playSlide();
                            rebuildUI();
                        }
                    );
                    if (isActive) {
                        selBtn.setHighlighted(true);
                    }
                    this.addDrawableChild(selBtn);
                }
            }
            default -> {
                // Master or Generic
                this.addDrawableChild(new FluxSwitch(modalX + modalWidth - 48, contentY + 4, cfg.masterEnabled, v -> {
                    cfg.masterEnabled = v;
                    FluxConfigManager.save();
                }));
            }
        }
    }

    private void addIntStepper(int x, int y, int currentVal, int min, int max, int step, java.util.function.IntConsumer onValChanged) {
        FluxCustomButton decBtn = new FluxCustomButton(x, y, 22, 18, Text.literal("-"), b -> {
            int n = Math.max(min, currentVal - step);
            if (n != currentVal) {
                onValChanged.accept(n);
                FluxSoundManager.playSlide();
                rebuildUI();
            }
        });
        FluxCustomButton incBtn = new FluxCustomButton(x + 58, y, 22, 18, Text.literal("+"), b -> {
            int n = Math.min(max, currentVal + step);
            if (n != currentVal) {
                onValChanged.accept(n);
                FluxSoundManager.playSlide();
                rebuildUI();
            }
        });
        this.addDrawableChild(decBtn);
        this.addDrawableChild(incBtn);
    }

    private void addFloatStepper(int x, int y, float currentVal, float min, float max, float step, java.util.function.Consumer<Float> onValChanged) {
        FluxCustomButton decBtn = new FluxCustomButton(x, y, 22, 18, Text.literal("-"), b -> {
            float n = Math.max(min, currentVal - step);
            if (Math.abs(n - currentVal) > 0.001f) {
                onValChanged.accept(n);
                FluxSoundManager.playSlide();
                rebuildUI();
            }
        });
        FluxCustomButton incBtn = new FluxCustomButton(x + 58, y, 22, 18, Text.literal("+"), b -> {
            float n = Math.min(max, currentVal + step);
            if (Math.abs(n - currentVal) > 0.001f) {
                onValChanged.accept(n);
                FluxSoundManager.playSlide();
                rebuildUI();
            }
        });
        this.addDrawableChild(decBtn);
        this.addDrawableChild(incBtn);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int modalWidth = Math.min(MODAL_MAX_WIDTH, this.width - 32);
        int modalHeight = Math.min(MODAL_MAX_HEIGHT, this.height - 32);
        int modalX = (this.width - modalWidth) / 2;
        int modalY = (this.height - modalHeight) / 2;

        float animProgress = 1.0f;
        if (openStartTime > 0L) {
            long elapsed = System.currentTimeMillis() - openStartTime;
            float raw = Math.min(1.0f, elapsed / OPEN_ANIM_DURATION_MS);
            animProgress = com.fluxlauncher.mod.util.FluxAnimationUtils.easeOutBack(raw);
        }

        // Use Flux's branded ambient backdrop in-world as well as from the title screen.
        // The prior in-world path only dimmed the game view, making this screen look vanilla.
        FluxAnimatedBackground.getInstance().render(context, this.width, this.height, mouseX, mouseY, delta);
        int veilAlpha = (int) (0x78 * Math.min(1.0f, Math.max(0.0f, animProgress)));
        context.fill(0, 0, this.width, this.height, (veilAlpha << 24) | 0x050914);

        // Smooth cubic ease-out zoom and entrance pop
        boolean animated = animProgress < 0.999f;
        if (animated) {
            float scale = 0.90f + 0.10f * animProgress;
            float cx = modalX + modalWidth / 2.0f;
            float cy = modalY + modalHeight / 2.0f;
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(cx, cy);
            context.getMatrices().scale(scale, scale);
            context.getMatrices().translate(-cx, -cy);
        }

        // High-Fidelity Chassis: 7-Pass Gaussian Ambient Shadow, Subpixel AA Arc, Inset Refraction, Top Specular Hairline
        FluxRenderUtils.drawChassis(context, modalX, modalY, modalWidth, modalHeight, 14);

        // Branded module header, clearly distinct from vanilla screens.
        FluxFont.draw(context, this.textRenderer, "FLUX MODULE CONTROL", modalX + 24, modalY + 9, FluxTheme.ACCENT_CYAN, true);
        FluxFont.draw(context, this.textRenderer, moduleTitle(), modalX + 24, modalY + 22, FluxTheme.TEXT_TITLE, true);
        FluxFont.draw(context, this.textRenderer, "Customize " + moduleTitle() + " for this client", modalX + 24, modalY + 39, FluxTheme.TEXT_MUTED);
        context.fill(modalX + 18, modalY + 58, modalX + modalWidth - 18, modalY + 59, 0x36FFFFFF);

        FluxConfig cfg = FluxConfigManager.get();
        int contentY = modalY + CONTENT_TOP;
        int rowHeight = 28;

        // Dedicated content well gives every module's controls a consistent custom surface.
        FluxRenderUtils.drawAnalyticalRoundedRect(
                context,
                modalX + 14,
                contentY - 6,
                modalWidth - 28,
                modalHeight - CONTENT_TOP - 12,
                9,
                0x68101622,
                0x1CFFFFFF,
                false
        );

        switch (moduleId) {
            case "animations" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Attack & Swing Animations", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Attack Animation Style", modalX + 24, contentY + 34, FluxTheme.TEXT_DIM);
                int reequipY = contentY + 84;
                FluxFont.draw(context, this.textRenderer, "Static Hand Height (No Re-equip Dip)", modalX + 24, reequipY + 6, FluxTheme.TEXT_TITLE);
                int infoY = contentY + 118;
                FluxFont.draw(context, this.textRenderer, "Modes Description:", modalX + 24, infoY, FluxTheme.TEXT_ACCENT);
                FluxFont.draw(context, this.textRenderer, "- 1.7 Classic: Authentic 1.7 sword slash with responsive rotation", modalX + 24, infoY + 16, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "- Smooth Slide: Clean horizontal slide with zero pitch dip", modalX + 24, infoY + 30, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "- 1.7 Blockhit: Classic 1.7 sword blockhit swipe animation", modalX + 24, infoY + 44, FluxTheme.TEXT_MUTED);
            }
            case "crosshair" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Custom Crosshair", modalX + 20, contentY + 6, FluxTheme.TEXT_TITLE);

                int shapeStartY = contentY + 28;
                FluxFont.draw(context, this.textRenderer, "Reticle Shape", modalX + 20, shapeStartY - 10, FluxTheme.TEXT_MUTED);

                int adjustY = shapeStartY + 46 + 22;
                int stepH = 20;
                FluxFont.draw(context, this.textRenderer, "Size: " + cfg.crosshair.size, modalX + 20, adjustY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Gap: " + cfg.crosshair.gap, modalX + 20, adjustY + stepH + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Thickness: " + cfg.crosshair.thickness + "px", modalX + 20, adjustY + stepH * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Dot Size: " + cfg.crosshair.dotSize + "px", modalX + 20, adjustY + stepH * 3 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Opacity: " + (int)(cfg.crosshair.opacity * 100) + "%", modalX + 20, adjustY + stepH * 4 + 4, FluxTheme.TEXT_TITLE);

                int toggleY = adjustY + stepH * 5 + 4;
                FluxFont.draw(context, this.textRenderer, "Dot", modalX + 20, toggleY + 2, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Outline", modalX + 120, toggleY + 2, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Dynamic", modalX + 220, toggleY + 2, FluxTheme.TEXT_TITLE);

                // Right Column: Dedicated High-Contrast Live Reticle Preview Card
                int prevBoxSize = 130;
                int prevBoxX = modalX + modalWidth - prevBoxSize - 20;
                int prevBoxY = contentY + 28;
                FluxRenderUtils.drawSmoothRoundedRect(context, prevBoxX, prevBoxY, prevBoxSize, prevBoxSize, 8, 0xE00C0E14, FluxTheme.BORDER_FOCUS);
                // Subtle crosshair preview grid lines
                int midX = prevBoxX + prevBoxSize / 2;
                int midY = prevBoxY + prevBoxSize / 2;
                context.fill(prevBoxX + 10, midY, prevBoxX + prevBoxSize - 10, midY + 1, 0x18FFFFFF);
                context.fill(midX, prevBoxY + 10, midX + 1, prevBoxY + prevBoxSize - 10, 0x18FFFFFF);
                FluxFont.drawCentered(context, this.textRenderer, "LIVE PREVIEW", midX, prevBoxY + 8, FluxTheme.ACCENT_CYAN);

                // Render crosshair at center of preview box
                CrosshairManager.renderPreview(context, midX, midY, cfg.crosshair);

                // Details badge under preview box
                int badgeY = prevBoxY + prevBoxSize + 10;
                FluxRenderUtils.drawSmoothRoundedRect(context, prevBoxX, badgeY, prevBoxSize, 42, 6, 0x900C0E14, FluxTheme.BORDER_GLASS);
                FluxFont.drawCentered(context, this.textRenderer, cfg.crosshair.shape, midX, badgeY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.drawCentered(context, this.textRenderer, cfg.crosshair.size + "px / gap " + cfg.crosshair.gap, midX, badgeY + 18, FluxTheme.TEXT_MUTED);
                FluxFont.drawCentered(context, this.textRenderer, (int)(cfg.crosshair.opacity * 100) + "% Opacity", midX, badgeY + 30, FluxTheme.ACCENT_SKY);
            }
            case "freelook" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Freelook Perspective", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Invert Vertical Pitch (Y-Axis)", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Camera Sensitivity: " + (int)(cfg.freelook.sensitivity * 100) + "%", modalX + 24, contentY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);

                int infoY = contentY + rowHeight * 3 + 12;
                FluxFont.draw(context, this.textRenderer, "Usage Guide:", modalX + 24, infoY, FluxTheme.ACCENT_CYAN);
                FluxFont.draw(context, this.textRenderer, "- Hold Left-Alt in-game to look 360° around your character", modalX + 24, infoY + 16, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "- Releases camera back to crosshair upon key release", modalX + 24, infoY + 30, FluxTheme.TEXT_DIM);
            }
            case "armor" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Armor Status HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight * 2 + 10;
                FluxFont.draw(context, this.textRenderer, "Show Numeric Durability", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Durability Progress Bar", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Off-Hand Equipment", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
            }
            case "coords" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Coordinates HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Color-Coded Axes (X: Red, Y: Green, Z: Cyan)", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Facing Direction (e.g. East)", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Chunk Coordinates", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
            }
            case "fps" -> {
                FluxFont.draw(context, this.textRenderer, "Enable FPS Display", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Frame-Time (ms)", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "cps" -> {
                FluxFont.draw(context, this.textRenderer, "Enable CPS Counter", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Right Mouse Button (RMB)", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "ping" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Ping & Server Info", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Server Address Domain", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "keystrokes" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Keystrokes Display", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Spacebar Neon Bar", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Mouse Buttons (LMB / RMB)", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Live CPS in Mouse Buttons", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
            }
            case "zoom" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Cinematic Zoom", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Base Zoom Factor: " + (int) cfg.zoom.zoomFactor + "x", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Smooth FOV Interpolation", modalX + 24, contentY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Scroll Wheel Zoom Tuning", modalX + 24, contentY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Stabilize Mouse Sensitivity", modalX + 24, contentY + rowHeight * 4 + 4, FluxTheme.TEXT_TITLE);

                int infoY = contentY + rowHeight * 5 + 8;
                FluxFont.draw(context, this.textRenderer, "Cinematic Zoom Controls:", modalX + 24, infoY, FluxTheme.ACCENT_CYAN);
                FluxFont.draw(context, this.textRenderer, "- Hold C to smoothly zoom in with exponential easing", modalX + 24, infoY + 16, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "- Scroll mouse wheel while zooming to adjust scope depth", modalX + 24, infoY + 30, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "- Mouse sensitivity proportionally scales to keep crosshair steady", modalX + 24, infoY + 44, FluxTheme.TEXT_DIM);
            }
            case "movement", "toggleSprint", "toggleSneak" -> {
                FluxFont.draw(context, this.textRenderer, "Toggle Sprint Mode", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Toggle Sneak Mode", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show HUD Status Indicator Badge", modalX + 24, contentY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
            }
            case "clock" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Clock HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show In-Game World Time", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Real-World System Time", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Use 24-Hour Military Format", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Day Count (Day 1)", modalX + 24, tY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Pill", modalX + 24, tY + rowHeight * 4 + 4, FluxTheme.TEXT_TITLE);
            }
            case "perfGraph" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Performance Graph HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Graph Width: " + cfg.perfGraph.width + "px", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Graph Height: " + cfg.perfGraph.height + "px", modalX + 24, contentY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Glass Panel", modalX + 24, contentY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
            }
            case "potionEffects" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Potion Effects HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Flash Red Alert When Expiring (< 10s)", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Card", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "blockInspector" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Block Inspector HUD", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Block Hardness Value", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Required Harvest Tool", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Frosted Background Card", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
            }
            case "toasts" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Notification Toasts", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Low Durability Alerts (< 10%)", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Low Health Alerts (< 3 Hearts)", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Low Hunger Alerts (< 3 Food)", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Tactile Audio Alerts", modalX + 24, tY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
            }
            case "waypoints" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Waypoints System", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Distance Indicator Badge", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                int count = (cfg.waypoints.list != null) ? cfg.waypoints.list.size() : 0;
                FluxFont.draw(context, this.textRenderer, "Active Waypoints: " + count + " saved", modalX + 24, tY + rowHeight + 4, FluxTheme.ACCENT_CYAN);
            }
            case "scoreboardTab" -> {
                FluxFont.draw(context, this.textRenderer, "Restyle Scoreboard Sidebar", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Restyle Tab Player List", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Enable Geometric TrueType Font", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Hide Score Numbers (1-15)", modalX + 24, tY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Rounded Cyber-Glass Card", modalX + 24, tY + rowHeight * 3 + 4, FluxTheme.TEXT_TITLE);
            }
            case "chat" -> {
                FluxFont.draw(context, this.textRenderer, "Show Message Timestamps [HH:mm]", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Expanded 1,000-Line History Buffer", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Client-Side Anti-Spam Filter", modalX + 24, tY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "sessionStats" -> {
                FluxFont.draw(context, this.textRenderer, "Track Session Playtime & Stats", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int tY = contentY + rowHeight;
                FluxFont.draw(context, this.textRenderer, "Show Stats Badge in HUD", modalX + 24, tY + 4, FluxTheme.TEXT_TITLE);
                String playTime = com.fluxlauncher.mod.feature.SessionStatsManager.getPlaytimeFormatted();
                int mined = com.fluxlauncher.mod.feature.SessionStatsManager.getBlocksBroken();
                String dist = com.fluxlauncher.mod.feature.SessionStatsManager.getDistanceFormatted();
                FluxFont.draw(context, this.textRenderer, "Playtime: " + playTime + "  |  Mined: " + mined + "  |  Traveled: " + dist, modalX + 24, tY + rowHeight + 4, FluxTheme.ACCENT_CYAN);
            }
            case "motionblur" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Motion Blur", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                int currentLvl = Math.clamp(Math.round(cfg.motionBlur.blurStrength * 10f), 1, 10);
                FluxFont.draw(context, this.textRenderer, "Blur Strength (1 - 10): " + currentLvl, modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Adaptive Flick Attenuation", modalX + 24, contentY + rowHeight * 2 + 6, FluxTheme.TEXT_TITLE);
            }
            case "smoothhud" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Smooth Scrolling", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Scroll Smoothness (1 - 10): " + cfg.smoothHud.scrollSpeed, modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
            }
            case "customFont" -> {
                FluxFont.draw(context, this.textRenderer, "Smooth Modern Typography", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Toggle between crisp modern geometric sans and classic Minecraft pixel font", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_MUTED);
                FluxFont.draw(context, this.textRenderer, "Active Font: " + (cfg.fontChoice != null ? cfg.fontChoice : "OUTFIT"), modalX + 24, contentY + rowHeight * 2 + 16, FluxTheme.TEXT_TITLE);
            }
            case "fullbright" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Fullbright (Max Brightness)", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Overrides darkness shaders and cave lighting", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_MUTED);
            }
            case "betterGrass" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Fast Better Grass", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Renders full grass texture on block sides", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_MUTED);
            }
            case "screenshot" -> {
                FluxFont.draw(context, this.textRenderer, "Enable Screenshot Utilities", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Auto Copy to System Clipboard", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Show Notification Toast Popup", modalX + 24, contentY + rowHeight * 2 + 4, FluxTheme.TEXT_TITLE);
            }
            case "theme" -> {
                FluxFont.draw(context, this.textRenderer, "THEME SELECTION", modalX + 24, contentY + 2, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "Select your visual theme. Changes apply in real time and sync with launcher.", modalX + 24, contentY + 14, FluxTheme.TEXT_MUTED);

                FluxTheme.Theme[] themes = FluxTheme.Theme.values();
                int cardW = (modalWidth - 48 - 16) / 3;
                int cardH = 150;
                int cardStartY = contentY + 28;

                for (int i = 0; i < themes.length; i++) {
                    FluxTheme.Theme t = themes[i];
                    boolean isActive = FluxTheme.getActiveTheme() == t;
                    int cardX = modalX + 24 + i * (cardW + 8);

                    // Card background & outline (AppleMC Squircle Card)
                    if (isActive) {
                        FluxRenderUtils.drawSmoothRoundedRect(context, cardX - 1, cardStartY - 1, cardW + 2, cardH + 2, 7, 0, 0x90FFFFFF);
                    }
                    Identifier tTex = isActive ? FluxRenderUtils.TEX_MOD_CARD_ACTIVE : FluxRenderUtils.TEX_MOD_CARD_IDLE;
                    FluxRenderUtils.drawNineSliceTexture(context, tTex, cardX, cardStartY, cardW, cardH, 6, 32, 256, 256, 0xFFFFFFFF);

                    // Theme title
                    FluxFont.draw(context, this.textRenderer, t.displayName, cardX + 12, cardStartY + 10, FluxTheme.TEXT_TITLE, true);
                    // Tagline
                    FluxFont.draw(context, this.textRenderer, t.tagline, cardX + 12, cardStartY + 22, t.accentPreview);

                    // 3-Bar Color Swatch Preview
                    int swatchY = cardStartY + 38;
                    int swatchH = 22;
                    int swatchW = cardW - 24;
                    int barW = swatchW / 3;

                    context.fill(cardX + 12, swatchY, cardX + 12 + barW, swatchY + swatchH, t.bgPreview);
                    context.fill(cardX + 12 + barW, swatchY, cardX + 12 + barW * 2, swatchY + swatchH, t.panelPreview);
                    context.fill(cardX + 12 + barW * 2, swatchY, cardX + 12 + swatchW, swatchY + swatchH, t.accentPreview);
                    FluxRenderUtils.drawGlassPanel(context, cardX + 12, swatchY, swatchW, swatchH, 0, FluxTheme.BORDER_GLASS);

                    FluxFont.draw(context, this.textRenderer, "Base  Panel  Accent", cardX + 14, swatchY + swatchH + 5, FluxTheme.TEXT_DIM);

                    String brief = t.tagline;
                    FluxFont.draw(context, this.textRenderer, brief, cardX + 12, swatchY + swatchH + 18, FluxTheme.TEXT_MUTED);
                }
            }
            default -> {
                FluxFont.draw(context, this.textRenderer, "Global Master Suite Enabled", modalX + 24, contentY + 6, FluxTheme.TEXT_TITLE);
                FluxFont.draw(context, this.textRenderer, "When disabled, all client modules and HUDs are completely deactivated.", modalX + 24, contentY + rowHeight + 4, FluxTheme.TEXT_MUTED);
            }
        }

        super.render(context, mouseX, mouseY, delta);

        if (animated) {
            context.getMatrices().popMatrix();
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        if ("theme".equals(moduleId) && click.button() == 0) {
            int modalWidth = Math.min(MODAL_MAX_WIDTH, this.width - 32);
            int modalHeight = Math.min(MODAL_MAX_HEIGHT, this.height - 32);
            int modalX = (this.width - modalWidth) / 2;
            int modalY = (this.height - modalHeight) / 2;
            int contentY = modalY + CONTENT_TOP;
            int cardW = (modalWidth - 48 - 16) / 3;
            int cardH = 150;
            int cardStartY = contentY + 28;
            double mx = click.x();
            double my = click.y();

            FluxTheme.Theme[] themes = FluxTheme.Theme.values();
            for (int i = 0; i < themes.length; i++) {
                int cardX = modalX + 24 + i * (cardW + 8);
                if (mx >= cardX && mx <= cardX + cardW && my >= cardStartY && my <= cardStartY + cardH) {
                    FluxConfig cfg = FluxConfigManager.get();
                    FluxTheme.Theme t = themes[i];
                    if (FluxTheme.getActiveTheme() != t) {
                        cfg.theme = t.name();
                        FluxTheme.applyTheme(t);
                        FluxConfigManager.save();
                        FluxSoundManager.playSlide();
                        rebuildUI();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Suppress vanilla screen blur pass
    }

    @Override
    protected void applyBlur(DrawContext context) {
        // Suppress vanilla blur shader pass
    }

    @Override
    public void close() {
        if (this.client != null) {
            FluxSoundManager.playClick();
            this.client.setScreen(this.parent);
        }
    }
}
