package com.fluxlauncher.mod.adapter;

/**
 * Version-independent Minecraft text and component creation abstraction.
 */
public interface IFluxTextAdapter {
    Object literal(String text);
    Object translatable(String key, Object... args);
}
