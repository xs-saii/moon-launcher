package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.vector.FluxVectorHudEditor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Interactive Drag-and-Drop HUD Position & Layout Editor for Flux Client.
 * Visuals, backdrop blur, and mouse interactions are rendered via FluxVectorHudEditor
 * using the shared ImGui smoked obsidian glass pipeline.
 */
public class FluxHudEditorScreen extends Screen {
    private final Screen parent;

    public FluxHudEditorScreen(Screen parent) {
        super(Text.literal("Flux HUD Editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        FluxConfig c = FluxConfigManager.get();
        boolean modified = false;
        if (c.perfGraph.enabled) {
            c.perfGraph.enabled = false;
            modified = true;
        }
        if (c.blockInspector.enabled) {
            c.blockInspector.enabled = false;
            modified = true;
        }
        if (c.sessionStats.enabled && c.sessionStats.y > this.height - 40) {
            c.sessionStats.y = this.height - 60;
            modified = true;
        }
        if (modified) {
            FluxConfigManager.save();
        }
        FluxVectorHudEditor.onOpen();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Rendered entirely by FluxVectorHudEditor in FluxImGuiEngine for anti-aliased vector corners & backdrop blur.
    }

    @Override
    public boolean shouldPause() {
        return true;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Handled by FluxVectorHudEditor
    }

    @Override
    protected void applyBlur(DrawContext context) {
        // Handled by FluxBackdropBlur in FluxImGuiEngine
    }

    @Override
    public void close() {
        FluxConfigManager.save();
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }
}
