package com.fluxlauncher.mod.mixin;

import net.minecraft.client.gui.widget.ScrollableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ScrollableWidget.class)
public interface ScrollableWidgetAccessor {
    @Accessor("scrollbarDragged")
    boolean flux$isScrollbarDragged();

    @Invoker("overflows")
    boolean flux$overflows();

    @Invoker("getScrollbarX")
    int flux$getScrollbarX();

    @Invoker("getScrollbarThumbHeight")
    int flux$getScrollbarThumbHeight();

    @Invoker("getScrollbarThumbY")
    int flux$getScrollbarThumbY();
}
