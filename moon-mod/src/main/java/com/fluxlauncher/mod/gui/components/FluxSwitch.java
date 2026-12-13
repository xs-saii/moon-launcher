package com.fluxlauncher.mod.gui.components;

import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/**
 * Modern iOS / Lunar style toggle switch widget.
 * Width: 28px, Height: 14px.
 */
public class FluxSwitch extends ClickableWidget {

    public interface ToggleAction {
        void onToggle(boolean newState);
    }

    private boolean checked;
    private final ToggleAction toggleAction;
    private float knobProgress;
    private float hoverAnim = 0.0f;
    private long lastRenderNanos = 0;

    public FluxSwitch(int x, int y, boolean initialValue, ToggleAction action) {
        super(x, y, 28, 14, Text.empty());
        this.checked = initialValue;
        this.toggleAction = action;
        this.knobProgress = initialValue ? 1.0f : 0.0f;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked) {
        this.checked = checked;
    }

    @Override
    public void onClick(Click click, boolean bl) {
        this.checked = !this.checked;
        com.fluxlauncher.mod.util.FluxSoundManager.playToggle(this.checked);
        if (toggleAction != null) {
            toggleAction.onToggle(this.checked);
        }
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        if (lastRenderNanos == 0) {
            lastRenderNanos = now;
        }
        float dt = (now - lastRenderNanos) / 1_000_000_000.0f;
        lastRenderNanos = now;

        float target = this.checked ? 1.0f : 0.0f;
        this.knobProgress = com.fluxlauncher.mod.util.FluxAnimationUtils.damp(this.knobProgress, target, 22.0f, dt);

        boolean hovered = this.isHovered() && this.active;
        this.hoverAnim = com.fluxlauncher.mod.util.FluxAnimationUtils.damp(this.hoverAnim, hovered ? 1.0f : 0.0f, 16.0f, dt);

        FluxRenderUtils.drawAnimatedSwitch(context, getX(), getY(), this.knobProgress);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
