package com.fluxlauncher.mod.adapter;

/**
 * Global registry for active version-specific adapters.
 * Initialized during client mod initialization by the active version adapter.
 */
public final class FluxAdapters {
    private static IFluxRenderAdapter renderAdapter;
    private static IFluxScreenAdapter screenAdapter;
    private static IFluxTextAdapter textAdapter;
    private static IFluxInputAdapter inputAdapter;

    private FluxAdapters() {}

    public static void setRenderAdapter(IFluxRenderAdapter adapter) {
        renderAdapter = adapter;
    }

    public static IFluxRenderAdapter getRender() {
        return renderAdapter;
    }

    public static void setScreenAdapter(IFluxScreenAdapter adapter) {
        screenAdapter = adapter;
    }

    public static IFluxScreenAdapter getScreen() {
        return screenAdapter;
    }

    public static void setTextAdapter(IFluxTextAdapter adapter) {
        textAdapter = adapter;
    }

    public static IFluxTextAdapter getText() {
        return textAdapter;
    }

    public static void setInputAdapter(IFluxInputAdapter adapter) {
        inputAdapter = adapter;
    }

    public static IFluxInputAdapter getInput() {
        return inputAdapter;
    }
}
