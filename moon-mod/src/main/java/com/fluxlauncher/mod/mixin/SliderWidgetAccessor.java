package com.fluxlauncher.mod.mixin;

import net.minecraft.client.gui.widget.SliderWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SliderWidget.class)
public interface SliderWidgetAccessor {
    @Accessor("value")
    double flux$getValue();

    @Accessor("value")
    void flux$setValue(double value);

    @Invoker("applyValue")
    void flux$applyValue();

    @Invoker("updateMessage")
    void flux$updateMessage();
}
