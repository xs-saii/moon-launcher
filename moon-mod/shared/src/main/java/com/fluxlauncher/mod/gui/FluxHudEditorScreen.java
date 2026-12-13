package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import com.fluxlauncher.mod.vector.FluxHudLayout;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Interactive Drag-and-Drop HUD Position & Layout Editor.
 * Features dynamic anchor resolution (-1 for auto screen pinning),
 * accurate bounding boxes, and collision-free layout defaults.
 */
public class FluxHudEditorScreen extends Screen {

    private final Screen parent;
    private final boolean returnToDashboard;
    private int draggingModuleIndex = -1; // -1=none, 0=FPS, 1=CPS, 2=Ping, 3=Armor, 4=Keystrokes, 5=Coords, 6=Clock, 7=Perf, 8=Potion, 9=Inspector, 10=Stats, 11=Health
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public FluxHudEditorScreen(Screen parent) {
        this(parent, false);
    }

    public FluxHudEditorScreen(Screen parent, boolean returnToDashboard) {
        super(Text.literal("Flux HUD Editor"));
        this.parent = parent;
        this.returnToDashboard = returnToDashboard;
    }

    @Override
    protected void init() {
        super.init();
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg != null) {
            cfg.hudLayoutWidth = this.width;
            cfg.hudLayoutHeight = this.height;
        }
    }

    public int getResolvedClockX(FluxConfig cfg) {
        return (cfg.clock.x <= 0) ? this.width - 124 : cfg.clock.x;
    }

    public int getResolvedPerfX(FluxConfig cfg) {
        int w = Math.max(80, cfg.perfGraph.width);
        return (cfg.perfGraph.x <= 0) ? this.width - w - 8 : cfg.perfGraph.x;
    }

    public int getResolvedPerfY(FluxConfig cfg) {
        int h = Math.max(30, cfg.perfGraph.height);
        return (cfg.perfGraph.y <= 0) ? this.height - h - 8 : cfg.perfGraph.y;
    }

    public int getResolvedPotionX(FluxConfig cfg) {
        return (cfg.potionEffects.x <= 0) ? this.width - 110 : cfg.potionEffects.x;
    }

    public int getResolvedPotionY(FluxConfig cfg) {
        return (cfg.potionEffects.y <= 0) ? 8 : cfg.potionEffects.y;
    }

    public int getResolvedStatsX(FluxConfig cfg) {
        return (cfg.sessionStats.x <= 0) ? this.width - 134 : cfg.sessionStats.x;
    }

    public int getResolvedStatsY(FluxConfig cfg) {
        return (cfg.sessionStats.y <= 0) ? this.height - 100 : cfg.sessionStats.y;
    }

    public int getFpsPreviewWidth(FluxConfig cfg) {
        return cfg.fps.showFrameTime ? 130 : 78;
    }

    public int draggingModuleIndex() {
        return draggingModuleIndex;
    }

    public void resetDefaults() {
        FluxConfig c = FluxConfigManager.get();
        c.fps.x = 6; c.fps.y = 6;
        c.cps.x = 6; c.cps.y = 34;
        c.ping.x = 6; c.ping.y = 62;
        c.coords.x = 6; c.coords.y = 90;
        c.healthIndicator.x = 6; c.healthIndicator.y = 118;
        c.movement.indicatorX = 6; c.movement.indicatorY = 118;
        c.armor.x = 6; c.armor.y = 150;
        c.keystrokes.x = 6; c.keystrokes.y = 210;
        c.clock.x = -1; c.clock.y = 6;
        c.perfGraph.x = -1; c.perfGraph.y = -1;
        c.potionEffects.x = -1; c.potionEffects.y = 8;
        c.blockInspector.x = (this.width - 130) / 2; c.blockInspector.y = this.height / 2 + 30;
        c.sessionStats.x = -1; c.sessionStats.y = -1;
        FluxConfigManager.save();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean bl) {
        if (click.button() == 0) { // LMB
            double mouseX = click.x();
            double mouseY = click.y();
            FluxConfig cfg = FluxConfigManager.get();
            float[][] bounds = com.fluxlauncher.mod.vector.FluxVectorHudEditor.previewBounds(this, cfg);

            if (com.fluxlauncher.mod.vector.FluxVectorHudEditor.handleToolbarClick(this, mouseX, mouseY)) {
                return true;
            }

            if (bounds[0] != null && isInside(mouseX, mouseY, bounds[0])) {
                draggingModuleIndex = 0;
                dragOffsetX = (int) mouseX - (int) bounds[0][0];
                dragOffsetY = (int) mouseY - (int) bounds[0][1];
                return true;
            }
            if (bounds[1] != null && isInside(mouseX, mouseY, bounds[1])) {
                draggingModuleIndex = 1;
                dragOffsetX = (int) mouseX - (int) bounds[1][0];
                dragOffsetY = (int) mouseY - (int) bounds[1][1];
                return true;
            }
            if (bounds[2] != null && isInside(mouseX, mouseY, bounds[2])) {
                draggingModuleIndex = 2;
                dragOffsetX = (int) mouseX - (int) bounds[2][0];
                dragOffsetY = (int) mouseY - (int) bounds[2][1];
                return true;
            }
            if (bounds[3] != null && isInside(mouseX, mouseY, bounds[3])) {
                draggingModuleIndex = 3;
                dragOffsetX = (int) mouseX - (int) bounds[3][0];
                dragOffsetY = (int) mouseY - (int) bounds[3][1];
                return true;
            }
            if (bounds[4] != null && isInside(mouseX, mouseY, bounds[4])) {
                draggingModuleIndex = 4;
                dragOffsetX = (int) mouseX - (int) bounds[4][0];
                dragOffsetY = (int) mouseY - (int) bounds[4][1];
                return true;
            }
            if (bounds[5] != null && isInside(mouseX, mouseY, bounds[5])) {
                draggingModuleIndex = 5;
                dragOffsetX = (int) mouseX - (int) bounds[5][0];
                dragOffsetY = (int) mouseY - (int) bounds[5][1];
                return true;
            }
            if (bounds[11] != null && isInside(mouseX, mouseY, bounds[11])) {
                draggingModuleIndex = 11;
                dragOffsetX = (int) mouseX - (int) bounds[11][0];
                dragOffsetY = (int) mouseY - (int) bounds[11][1];
                return true;
            }
            if (bounds[8] != null && isInside(mouseX, mouseY, bounds[8])) {
                draggingModuleIndex = 8;
                dragOffsetX = (int) mouseX - (int) bounds[8][0];
                dragOffsetY = (int) mouseY - (int) bounds[8][1];
                return true;
            }
            if (bounds[7] != null && isInside(mouseX, mouseY, bounds[7])) {
                draggingModuleIndex = 7;
                dragOffsetX = (int) mouseX - (int) bounds[7][0];
                dragOffsetY = (int) mouseY - (int) bounds[7][1];
                return true;
            }
            if (bounds[9] != null && isInside(mouseX, mouseY, bounds[9])) {
                draggingModuleIndex = 9;
                dragOffsetX = (int) mouseX - (int) bounds[9][0];
                dragOffsetY = (int) mouseY - (int) bounds[9][1];
                return true;
            }
            if (bounds[10] != null && isInside(mouseX, mouseY, bounds[10])) {
                draggingModuleIndex = 10;
                dragOffsetX = (int) mouseX - (int) bounds[10][0];
                dragOffsetY = (int) mouseY - (int) bounds[10][1];
                return true;
            }
            if (bounds[6] != null && isInside(mouseX, mouseY, bounds[6])) {
                draggingModuleIndex = 6;
                dragOffsetX = (int) mouseX - (int) bounds[6][0];
                dragOffsetY = (int) mouseY - (int) bounds[6][1];
                return true;
            }
        }
        return super.mouseClicked(click, bl);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        if (draggingModuleIndex != -1) {
            draggingModuleIndex = -1;
            FluxConfigManager.save();
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (com.fluxlauncher.mod.vector.FluxVectorHudEditor.resizeAt(this, mouseX, mouseY, verticalAmount)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) {
        if (draggingModuleIndex != -1) {
            FluxConfig cfg = FluxConfigManager.get();
            int targetX = (int) click.x() - dragOffsetX;
            int targetY = (int) click.y() - dragOffsetY;
            float[][] bounds = com.fluxlauncher.mod.vector.FluxVectorHudEditor.previewBounds(this, cfg);

            switch (draggingModuleIndex) {
                case 0 -> { cfg.fps.x = saveX(cfg, targetX, bounds[0], getFpsPreviewWidth(cfg)); cfg.fps.y = saveY(cfg, targetY, bounds[0], 22); }
                case 1 -> { cfg.cps.x = saveX(cfg, targetX, bounds[1], 76); cfg.cps.y = saveY(cfg, targetY, bounds[1], 22); }
                case 2 -> { cfg.ping.x = saveX(cfg, targetX, bounds[2], 100); cfg.ping.y = saveY(cfg, targetY, bounds[2], 22); }
                case 3 -> {
                    int w = bounds[3] != null ? Math.max(1, Math.round(bounds[3][2])) : (cfg.armor.horizontal ? 112 : 64);
                    int h = bounds[3] != null ? Math.max(1, Math.round(bounds[3][3])) : (cfg.armor.horizontal ? 32 : 98);
                    cfg.armor.x = saveX(cfg, targetX, bounds[3], w);
                    cfg.armor.y = saveY(cfg, targetY, bounds[3], h);
                }
                case 4 -> {
                    int w = bounds[4] != null ? Math.max(1, Math.round(bounds[4][2])) : 82;
                    int h = bounds[4] != null ? Math.max(1, Math.round(bounds[4][3])) : 106;
                    cfg.keystrokes.x = saveX(cfg, targetX, bounds[4], w);
                    cfg.keystrokes.y = saveY(cfg, targetY, bounds[4], h);
                }
                case 5 -> { cfg.coords.x = saveX(cfg, targetX, bounds[5], 140); cfg.coords.y = saveY(cfg, targetY, bounds[5], 22); }
                case 6 -> { cfg.clock.x = saveX(cfg, targetX, bounds[6], 116); cfg.clock.y = saveY(cfg, targetY, bounds[6], 22); }
                case 7 -> {
                    cfg.perfGraph.x = saveX(cfg, targetX, bounds[7], cfg.perfGraph.width);
                    cfg.perfGraph.y = saveY(cfg, targetY, bounds[7], cfg.perfGraph.height);
                }
                case 8 -> { cfg.potionEffects.x = saveX(cfg, targetX, bounds[8], 100); cfg.potionEffects.y = saveY(cfg, targetY, bounds[8], 60); }
                case 9 -> {
                    cfg.blockInspector.x = saveX(cfg, targetX, bounds[9], 120);
                    cfg.blockInspector.y = saveY(cfg, targetY, bounds[9], 30);
                }
                case 10 -> {
                    cfg.sessionStats.x = saveX(cfg, targetX, bounds[10], 134);
                    cfg.sessionStats.y = saveY(cfg, targetY, bounds[10], 22);
                }
                case 11 -> { cfg.healthIndicator.x = saveX(cfg, targetX, bounds[11], 92); cfg.healthIndicator.y = saveY(cfg, targetY, bounds[11], 22); }
            }
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    private boolean isInside(double mx, double my, float[] bounds) {
        return mx >= bounds[0] && mx <= bounds[0] + bounds[2]
                && my >= bounds[1] && my <= bounds[1] + bounds[3];
    }

    private int saveX(FluxConfig cfg, int target, float[] bounds, int fallbackWidth) {
        int itemWidth = bounds == null ? fallbackWidth : Math.max(1, Math.round(bounds[2]));
        int current = FluxRenderUtils.clampX(target, itemWidth, this.width);
        if (cfg.hudLayoutWidth <= 0 || cfg.hudLayoutWidth == this.width) {
            return current;
        }
        return FluxHudLayout.storeX(cfg, current, itemWidth, this.width);
    }

    private int saveY(FluxConfig cfg, int target, float[] bounds, int fallbackHeight) {
        int itemHeight = bounds == null ? fallbackHeight : Math.max(1, Math.round(bounds[3]));
        int current = FluxRenderUtils.clampY(target, itemHeight, this.height);
        if (cfg.hudLayoutHeight <= 0 || cfg.hudLayoutHeight == this.height) {
            return current;
        }
        return FluxHudLayout.storeY(cfg, current, itemHeight, this.height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // The physical-resolution vector renderer draws the complete editor surface.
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
            this.client.setScreen(this.parent);
            if (this.returnToDashboard) {
                com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
            }
        }
    }
}
