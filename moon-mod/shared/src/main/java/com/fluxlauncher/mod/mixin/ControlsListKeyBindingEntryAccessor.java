package com.fluxlauncher.mod.mixin;

import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.screen.option.ControlsListWidget$KeyBindingEntry")
public interface ControlsListKeyBindingEntryAccessor {
    @Accessor("bindingName")
    Text flux$getBindingName();

    @Accessor("editButton")
    ButtonWidget flux$getEditButton();

    @Accessor("resetButton")
    ButtonWidget flux$getResetButton();
}
