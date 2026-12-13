package com.fluxlauncher.mod.gui;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.gui.components.FluxCustomButton;
import com.fluxlauncher.mod.gui.components.FluxCustomIconButton;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import com.fluxlauncher.mod.util.FluxSoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Lunar Client-grade Mod Menu for Flux Client.
 * Implements authentic Lunar Client architecture:
 * - Transparent glass backdrop over Minecraft world
 * - Proportional top bar (Brand Logo, Categories, Search Capsule, HUD Editor, Close) with ZERO overlapping
 * - Translucent glass mod cards with centered pure white vector icons
 * - Sleek modern slider toggle switches replacing bulky button blocks
 * - Direct Options button with gear icon
 */
public class FluxMenuScreen extends Screen {

    private final Screen parent;
    private FluxCustomButton menuKeyBtn;
    private boolean listeningForMenuKey = false;
    private static final Identifier LOGO_TEXTURE    = FluxRenderUtils.id("textures/gui/icons/logo_flux_64.png");
    private static final Identifier ICON_ARMOR       = FluxRenderUtils.id("textures/gui/icons/icon_armor.png");
    private static final Identifier ICON_KEYSTROKES  = FluxRenderUtils.id("textures/gui/icons/icon_keystrokes.png");
    private static final Identifier ICON_FPS        = FluxRenderUtils.id("textures/gui/icons/icon_fps.png");
    private static final Identifier ICON_CPS        = FluxRenderUtils.id("textures/gui/icons/icon_cps.png");
    private static final Identifier ICON_COORDS     = FluxRenderUtils.id("textures/gui/icons/icon_coords.png");
    private static final Identifier ICON_PING       = FluxRenderUtils.id("textures/gui/icons/icon_ping.png");
    private static final Identifier ICON_CROSSHAIR  = FluxRenderUtils.id("textures/gui/icons/icon_crosshair.png");
    private static final Identifier ICON_FREELOOK   = FluxRenderUtils.id("textures/gui/icons/icon_freelook.png");
    private static final Identifier ICON_ZOOM       = FluxRenderUtils.id("textures/gui/icons/icon_zoom.png");
    private static final Identifier ICON_MOVEMENT   = FluxRenderUtils.id("textures/gui/icons/icon_movement.png");
    private static final Identifier ICON_SETTINGS   = FluxRenderUtils.id("textures/gui/icons/icon_settings.png");
    private static final Identifier ICON_CLOSE      = FluxRenderUtils.id("textures/gui/icons/icon_close.png");
    private static final Identifier ICON_CLOCK      = FluxRenderUtils.id("textures/gui/icons/icon_clock.png");
    private static final Identifier ICON_GRAPH      = FluxRenderUtils.id("textures/gui/icons/icon_graph.png");
    private static final Identifier ICON_POTION     = FluxRenderUtils.id("textures/gui/icons/icon_potion.png");
    private static final Identifier ICON_SCOREBOARD = FluxRenderUtils.id("textures/gui/icons/icon_scoreboard.png");
    private static final Identifier ICON_BLOCK      = FluxRenderUtils.id("textures/gui/icons/icon_block.png");
    private static final Identifier ICON_WAYPOINT   = FluxRenderUtils.id("textures/gui/icons/icon_waypoint.png");
    private static final Identifier ICON_CHAT       = FluxRenderUtils.id("textures/gui/icons/icon_chat.png");
    private static final Identifier ICON_TOAST      = FluxRenderUtils.id("textures/gui/icons/icon_toast.png");
    private static final Identifier ICON_STATS      = FluxRenderUtils.id("textures/gui/icons/icon_stats.png");
    private static final Identifier ICON_MOTIONBLUR = FluxRenderUtils.id("textures/gui/icons/icon_motionblur.png");
    private static final Identifier ICON_FULLBRIGHT = FluxRenderUtils.id("textures/gui/icons/icon_fullbright.png");
    private static final Identifier ICON_ANIMATIONS = FluxRenderUtils.id("textures/gui/icons/icon_animations.png");

    public static final String[] CATEGORY_NAMES = {"ALL", "HUD", "VISUAL", "MECHANIC", "UTILITY"};
    private int selectedCategory = 0; // 0 = ALL

    private TextFieldWidget searchField;
    private String searchQuery = "";

    private float targetScroll = 0.0f;
    private float smoothScroll = 0.0f;
    private long lastRenderNanos = 0;

    private final float[] categoryHoverAnim = new float[CATEGORY_NAMES.length];
    private final Map<String, Float> cardHoverAnimMap = new HashMap<>();
    private final Map<String, Float> toggleAnimMap = new HashMap<>();

    public int getSelectedCategory() { return this.selectedCategory; }
    public void setSelectedCategory(int cat) {
        this.selectedCategory = cat;
        this.searchQuery = "";
        if (this.searchField != null) {
            this.searchField.setText("");
            this.searchField.setFocused(false);
        }
        this.targetScroll = 0.0f;
    }

    public String getSearchQuery() { return this.searchQuery; }
    public void setSearchQuery(String query) {
        this.searchQuery = query;
        this.targetScroll = 0.0f;
    }

    public void focusSearch() {
        if (this.searchField != null) {
            this.searchField.setFocused(true);
        }
    }

    public float getSmoothScroll() { return this.smoothScroll; }
    public void setSmoothScroll(float s) { this.smoothScroll = s; }
    public float getTargetScroll() { return this.targetScroll; }
    public void setTargetScroll(float s) { this.targetScroll = s; }

    public float getCardHoverAnim(String id) {
        return cardHoverAnimMap.getOrDefault(id, 0.0f);
    }
    public void setCardHoverAnim(String id, float val) {
        cardHoverAnimMap.put(id, val);
    }

    public float getToggleAnim(String id, boolean active) {
        return toggleAnimMap.getOrDefault(id, active ? 1.0f : 0.0f);
    }
    public void setToggleAnim(String id, float val) {
        toggleAnimMap.put(id, val);
    }

    public void openSettings(String modId) {
        if (this.client != null) {
            com.fluxlauncher.mod.vector.FluxVectorDashboard.openSettings(modId);
        }
    }

    public void openHudEditor() {
        if (this.client != null) {
            FluxSoundManager.playOpen();
            this.client.setScreen(new FluxHudEditorScreen(this));
        }
    }

    public static class ModEntry {
        public final String id;
        public final String name;
        public final java.util.function.Supplier<String> descSupplier;
        public final int category; // 0=HUD, 1=VISUAL, 2=MECHANIC, 3=UTILITY
        public final Identifier icon;
        public final BooleanSupplier getter;
        public final Consumer<Boolean> setter;

        public ModEntry(String id, String name, String staticDesc, int category, Identifier icon,
                        BooleanSupplier getter, Consumer<Boolean> setter) {
            this(id, name, () -> staticDesc, category, icon, getter, setter);
        }

        public ModEntry(String id, String name, java.util.function.Supplier<String> descSupplier, int category,
                        Identifier icon, BooleanSupplier getter, Consumer<Boolean> setter) {
            this.id = id;
            this.name = name;
            this.descSupplier = descSupplier;
            this.category = category;
            this.icon = icon;
            this.getter = getter;
            this.setter = setter;
        }

        public String getDescription() {
            return descSupplier.get();
        }
    }

    private final List<ModEntry> allMods = new ArrayList<>();

    public FluxMenuScreen(Screen parent) {
        super(Text.literal("Flux Client Mods"));
        this.parent = parent;
        registerAllMods();
    }

    private void registerAllMods() {
        allMods.clear();
        var cfg = FluxConfigManager.get();

        // --- Category 0: HUD ---
        allMods.add(new ModEntry("fps", "FPS Display", "Live Frame Counter", 0,
                ICON_FPS, () -> cfg.fps.enabled, v -> cfg.fps.enabled = v));

        allMods.add(new ModEntry("cps", "CPS Counter", "LMB + RMB Speed", 0,
                ICON_CPS, () -> cfg.cps.enabled, v -> cfg.cps.enabled = v));

        allMods.add(new ModEntry("keystrokes", "Key Strokes", "WASD & Mouse HUD", 0,
                ICON_KEYSTROKES, () -> cfg.keystrokes.enabled, v -> cfg.keystrokes.enabled = v));

        allMods.add(new ModEntry("coords", "Coordinates", "Position & Biome", 0,
                ICON_COORDS, () -> cfg.coords.enabled, v -> cfg.coords.enabled = v));

        allMods.add(new ModEntry("ping", "Ping & Server", "Latency & TPS", 0,
                ICON_PING, () -> cfg.ping.enabled, v -> cfg.ping.enabled = v));

        allMods.add(new ModEntry("armor", "Armor Status", "Durability Tracker", 0,
                ICON_ARMOR, () -> cfg.armor.enabled, v -> cfg.armor.enabled = v));

        allMods.add(new ModEntry("clock", "Clock HUD", "Real-World Time", 0,
                ICON_CLOCK, () -> cfg.clock.enabled, v -> cfg.clock.enabled = v));

        allMods.add(new ModEntry("perfGraph", "Perf Graph", "Frame-Time Meter", 0,
                ICON_GRAPH, () -> cfg.perfGraph.enabled, v -> cfg.perfGraph.enabled = v));

        allMods.add(new ModEntry("potionEffects", "Potion Effects", "Status Timers", 0,
                ICON_POTION, () -> cfg.potionEffects.enabled, v -> cfg.potionEffects.enabled = v));

        // --- Category 1: VISUAL ---
        allMods.add(new ModEntry("animations", "Animations", () -> {
            int m = FluxConfigManager.get().animations.mode;
            return m == 1 ? "1.7 Classic Slash" : (m == 2 ? "Smooth Slide" : "1.7 Blockhit");
        }, 1, ICON_ANIMATIONS, () -> cfg.animations.enabled, v -> cfg.animations.enabled = v));
        allMods.add(new ModEntry("crosshair", "Custom Crosshair", "Shape & Reticle", 1,
                ICON_CROSSHAIR, () -> cfg.crosshair.enabled, v -> cfg.crosshair.enabled = v));

        allMods.add(new ModEntry("zoom", "Cinematic Zoom", "Smooth Camera Zoom", 1,
                ICON_ZOOM, () -> cfg.zoom.enabled, v -> cfg.zoom.enabled = v));

        allMods.add(new ModEntry("scoreboardTab", "Scoreboard", "Glass Overlay", 1,
                ICON_SCOREBOARD, () -> cfg.scoreboardTab.restyleScoreboard, v -> {
                    cfg.scoreboardTab.restyleScoreboard = v;
                    cfg.scoreboardTab.restyleTabList = v;
                }));

        allMods.add(new ModEntry("motionblur", "Motion Blur", "Photorealistic Dilation", 1,
                ICON_MOTIONBLUR, () -> cfg.motionBlur.enabled, v -> cfg.motionBlur.enabled = v));

        allMods.add(new ModEntry("smoothhud", "Smooth Scrolling", "Fluid Inventory Scrolling", 1,
                ICON_SCOREBOARD, () -> cfg.smoothHud.enabled, v -> cfg.smoothHud.enabled = v));

        allMods.add(new ModEntry("fullbright", "Fullbright", "Maximum Night Vision", 1,
                ICON_FULLBRIGHT, () -> cfg.fullbright.enabled, v -> cfg.fullbright.enabled = v));

        allMods.add(new ModEntry("betterGrass", "Better Grass", "Clean Block Sides", 1,
                ICON_BLOCK, () -> cfg.betterGrass.enabled, v -> cfg.betterGrass.enabled = v));

        // --- Category 2: MECHANIC ---
        allMods.add(new ModEntry("freelook", "Freelook 360", "Perspective Orbit", 2,
                ICON_FREELOOK, () -> cfg.freelook.enabled, v -> cfg.freelook.enabled = v));

        allMods.add(new ModEntry("toggleSprint", "Toggle Sprint", "One-Tap Sprint", 2,
                ICON_MOVEMENT, () -> cfg.movement.toggleSprint, v -> cfg.movement.toggleSprint = v));

        allMods.add(new ModEntry("toggleSneak", "Toggle Sneak", "One-Tap Sneak", 2,
                ICON_MOVEMENT, () -> cfg.movement.toggleSneak, v -> cfg.movement.toggleSneak = v));

        // --- Category 3: UTILITY ---
        allMods.add(new ModEntry("blockInspector", "Block Inspector", "Block Properties", 3,
                ICON_BLOCK, () -> cfg.blockInspector.enabled, v -> cfg.blockInspector.enabled = v));

        allMods.add(new ModEntry("waypoints", "Waypoints", "Spatial Markers", 3,
                ICON_WAYPOINT, () -> cfg.waypoints.enabled, v -> cfg.waypoints.enabled = v));

        allMods.add(new ModEntry("chat", "Clean Chat", "Infinite History & Blur", 3,
                ICON_CHAT, () -> cfg.chat.timestamps, v -> {
                    cfg.chat.timestamps = v;
                    cfg.chat.expandedHistory = v;
                }));

        allMods.add(new ModEntry("toasts", "Alert Toasts", "Low Health & Hunger", 3,
                ICON_TOAST, () -> cfg.toasts.enabled, v -> cfg.toasts.enabled = v));

        allMods.add(new ModEntry("sessionStats", "Session Stats", "Live Playtime Tracker", 3,
                ICON_STATS, () -> cfg.sessionStats.enabled, v -> cfg.sessionStats.enabled = v));
    }

    public List<ModEntry> getFilteredMods() {
        List<ModEntry> list = new ArrayList<>();
        for (ModEntry mod : allMods) {
            if (selectedCategory > 0 && mod.category != (selectedCategory - 1)) {
                continue;
            }
            if (!searchQuery.isEmpty() && !mod.name.toLowerCase().contains(searchQuery)) {
                continue;
            }
            list.add(mod);
        }
        return list;
    }

    @Override
    protected void init() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
            com.fluxlauncher.mod.vector.FluxVectorOverlay.open();
            return;
        }
        int modalWidth = Math.min(640, this.width - 24);
        int modalHeight = Math.min(390, this.height - 24);
        int modalX = (this.width - modalWidth) / 2;
        int modalY = (this.height - modalHeight) / 2;

        // Row 1 Right: Close Button
        FluxCustomIconButton closeBtn = new FluxCustomIconButton(
                modalX + modalWidth - 24, modalY + 9, 16, ICON_CLOSE, Text.literal("Close"),
                b -> {
                    if (this.client != null) {
                        this.client.setScreen(this.parent);
                    }
                }
        );
        this.addDrawableChild(closeBtn);

        // Row 1 Right: HUD Layout Editor button
        int hudBtnW = 72;
        int hudBtnX = modalX + modalWidth - 28 - hudBtnW;
        int hudBtnY = modalY + 8;
        int hudBtnH = 18;
        FluxCustomButton hudEditorBtn = new FluxCustomButton(
                hudBtnX, hudBtnY, hudBtnW, hudBtnH, Text.literal("HUD Editor"),
                b -> {
                    if (this.client != null) {
                        this.client.setScreen(new FluxHudEditorScreen(this));
                    }
                }
        );
        this.addDrawableChild(hudEditorBtn);

        // Row 1 Right: Menu Keybind selector (Dynamically sized to eliminate text cutoff)
        String keyLabel = getKeyButtonLabel();
        int keyBtnW = Math.max(78, FluxFont.getWidth(this.textRenderer, keyLabel) + 14);
        int keyBtnX = hudBtnX - keyBtnW - 6;
        int keyBtnY = modalY + 8;
        int keyBtnH = 18;
        menuKeyBtn = new FluxCustomButton(
                keyBtnX, keyBtnY, keyBtnW, keyBtnH, Text.literal(keyLabel),
                b -> {
                    listeningForMenuKey = !listeningForMenuKey;
                    updateMenuKeyButton();
                    FluxSoundManager.playClick();
                }
        );
        this.addDrawableChild(menuKeyBtn);

        // Row 2 Right: Search capsule pill (Height 18, right aligned on row 2)
        int searchPillW = 104;
        int searchPillX = modalX + modalWidth - searchPillW - 14;
        int searchPillY = modalY + 32;
        searchField = new TextFieldWidget(this.textRenderer, searchPillX + 18, searchPillY + 4, searchPillW - 22, 10, Text.empty());
        searchField.setPlaceholder(Text.literal("Search...").formatted(net.minecraft.util.Formatting.GRAY));
        searchField.setDrawsBackground(false);
        searchField.setEditableColor(0xFFFFFFFF);
        searchField.setUneditableColor(0xFFA1A1AA);
        searchField.setText(searchQuery);
        searchField.setChangedListener(query -> {
            this.searchQuery = query.toLowerCase().trim();
            this.targetScroll = 0.0f;
            this.smoothScroll = 0.0f;
        });
        this.addDrawableChild(searchField);
    }
    private String getKeyButtonLabel() {
        if (listeningForMenuKey) {
            return "> Key <";
        }
        var cfg = FluxConfigManager.get();
        return "Key: " + formatKeyName(cfg.menuKeyName);
    }

    private void updateMenuKeyButton() {
        if (menuKeyBtn != null) {
            String label = getKeyButtonLabel();
            menuKeyBtn.setMessage(Text.literal(label));
            menuKeyBtn.setHighlighted(listeningForMenuKey);
            int newW = Math.max(78, FluxFont.getWidth(this.textRenderer, label) + 14);
            int hudBtnW = 72;
            int modalWidth = Math.min(520, this.width - 24);
            int modalX = (this.width - modalWidth) / 2;
            int hudBtnX = modalX + modalWidth - 28 - hudBtnW;
            menuKeyBtn.setWidth(newW);
            menuKeyBtn.setX(hudBtnX - newW - 6);
        }
    }

    private String formatKeyName(String translationKey) {
        if (translationKey == null || translationKey.isEmpty()) {
            return "RSHIFT";
        }
        String lower = translationKey.toLowerCase();
        if (lower.contains("right.control") || lower.contains("right_control") || lower.contains("rctrl")) return "RCTRL";
        if (lower.contains("left.control") || lower.contains("left_control") || lower.contains("lctrl")) return "LCTRL";
        if (lower.contains("right.shift") || lower.contains("right_shift") || lower.contains("rshift")) return "RSHIFT";
        if (lower.contains("left.shift") || lower.contains("left_shift") || lower.contains("lshift")) return "LSHIFT";
        if (lower.contains("right.alt") || lower.contains("right_alt") || lower.contains("ralt")) return "RALT";
        if (lower.contains("left.alt") || lower.contains("left_alt") || lower.contains("lalt")) return "LALT";
        try {
            InputUtil.Key key = InputUtil.fromTranslationKey(translationKey);
            String name = key.getLocalizedText().getString().toUpperCase();
            if (name.contains("RIGHT CONTROL") || name.contains("R. CONTROL") || name.contains("RCTRL")) return "RCTRL";
            if (name.contains("LEFT CONTROL") || name.contains("L. CONTROL") || name.contains("LCTRL")) return "LCTRL";
            if (name.contains("RIGHT SHIFT") || name.contains("R. SHIFT") || name.contains("RSHIFT")) return "RSHIFT";
            if (name.contains("LEFT SHIFT") || name.contains("L. SHIFT") || name.contains("LSHIFT")) return "LSHIFT";
            if (name.contains("RIGHT ALT") || name.contains("R. ALT") || name.contains("RALT")) return "RALT";
            if (name.contains("LEFT ALT") || name.contains("L. ALT") || name.contains("LALT")) return "LALT";
            return name;
        } catch (Exception ignored) {
            return translationKey.replace("key.keyboard.", "").toUpperCase();
        }
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listeningForMenuKey) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                listeningForMenuKey = false;
                updateMenuKeyButton();
                FluxSoundManager.playClick();
                return true;
            }
            InputUtil.Key boundKey = InputUtil.fromKeyCode(input);
            String transKey = boundKey.getTranslationKey();
            var cfg = FluxConfigManager.get();
            cfg.menuKeyName = transKey;
            FluxConfigManager.save();
            com.fluxlauncher.mod.keybinds.FluxKeyBinds.updateMenuKey(boundKey);
            listeningForMenuKey = false;
            updateMenuKeyButton();
            FluxSoundManager.playToggle(true);
            return true;
        }

        if (searchField != null && searchField.keyPressed(input)) {
            return true;
        }

        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        if (listeningForMenuKey) {
            listeningForMenuKey = false;
            updateMenuKeyButton();
        }

        Window w = MinecraftClient.getInstance().getWindow();
        double[] cx = new double[1], cy = new double[1];
        GLFW.glfwGetCursorPos(w.getHandle(), cx, cy);
        double mousePxX = cx[0] * w.getFramebufferWidth() / Math.max(1, w.getWidth());
        double mousePxY = cy[0] * w.getFramebufferHeight() / Math.max(1, w.getHeight());

        if (com.fluxlauncher.mod.vector.FluxVectorEngine.handleMouseClick(this, mousePxX, mousePxY, click.button())) {
            return true;
        }

        double mx = click.x();
        double my = click.y();

        int modalWidth = Math.min(640, this.width - 24);
        int modalHeight = Math.min(390, this.height - 24);
        int modalX = (this.width - modalWidth) / 2;
        int modalY = (this.height - modalHeight) / 2;

        // 1. Check Search capsule click (Row 2 Right)
        int searchPillW = 104;
        int searchPillX = modalX + modalWidth - searchPillW - 14;
        int searchPillY = modalY + 32;
        int searchPillH = 18;
        if (mx >= searchPillX && mx <= searchPillX + searchPillW && my >= searchPillY && my <= searchPillY + searchPillH) {
            if (searchField != null) {
                searchField.setFocused(true);
            }
        }

        // 2. Category Tab Pills Clicks (Row 2 Left)
        int tabStartX = modalX + 14;
        int tabY = modalY + 32;
        int tabH = 18;
        int curTabX = tabStartX;
        for (int c = 0; c < CATEGORY_NAMES.length; c++) {
            int tabW = FluxFont.getWidth(this.textRenderer, CATEGORY_NAMES[c]) + 12;
            if (mx >= curTabX && mx <= curTabX + tabW && my >= tabY && my <= tabY + tabH) {
                if (selectedCategory != c || !searchQuery.isEmpty()) {
                    selectedCategory = c;
                    searchQuery = "";
                    if (searchField != null) {
                        searchField.setText("");
                        searchField.setFocused(false);
                    }
                    targetScroll = 0.0f;
                    FluxSoundManager.playClick();
                }
                return true;
            }
            curTabX += tabW + 4;
        }

        // 3. Card Grid Interactions (Below Row 2)
        int gridX = modalX + 12;
        int gridY = modalY + 60;
        int gridW = modalWidth - 24;
        int gridH = modalHeight - 68;

        if (mx >= gridX && mx <= gridX + gridW && my >= gridY && my <= gridY + gridH) {
            int gap = 8;
            int numCols = Math.max(2, Math.min(5, (gridW + gap) / (122 + gap)));
            int colWidth = (gridW - (numCols - 1) * gap) / numCols;
            int cardHeight = 114;

            List<ModEntry> filteredMods = getFilteredMods();
            for (int i = 0; i < filteredMods.size(); i++) {
                ModEntry mod = filteredMods.get(i);
                int row = i / numCols;
                int col = i % numCols;

                int cardX = gridX + col * (colWidth + gap);
                int cardY = gridY + row * (cardHeight + gap) - Math.round(smoothScroll);

                if (mx >= cardX && mx <= cardX + colWidth && my >= cardY && my <= cardY + cardHeight) {
                    int footerY = cardY + 75;

                    // Right-click always opens settings
                    if (click.button() == 1) {
                        if (this.client != null) {
                            FluxSoundManager.playOpen();
                            openSettings(mod.id);
                        }
                        return true;
                    }

                    if (click.button() == 0) {
                        // Click on Slider Toggle Switch (Right side of footer)
                        if (my >= footerY && mx >= cardX + colWidth - 34) {
                            boolean current = mod.getter.getAsBoolean();
                            boolean next = !current;
                            mod.setter.accept(next);
                            FluxConfigManager.save();
                            FluxSoundManager.playToggle(next);
                            return true;
                        }

                        // Click on Options Button (Left side of footer) or Upper Card opens settings
                        if (this.client != null) {
                            FluxSoundManager.playOpen();
                            openSettings(mod.id);
                        }
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(click, bl);
    }
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (com.fluxlauncher.mod.vector.FluxVectorEngine.handleMouseScroll(this, verticalAmount)) {
            return true;
        }

        int modalWidth = Math.min(640, this.width - 24);
        int modalHeight = Math.min(390, this.height - 24);
        int gridW = modalWidth - 24;
        int gridH = modalHeight - 68;
        int gap = 8;
        int numCols = Math.max(2, Math.min(5, (gridW + gap) / (122 + gap)));
        int cardHeight = 114;

        int totalRows = (getFilteredMods().size() + numCols - 1) / numCols;
        int totalContentHeight = totalRows * (cardHeight + gap) - gap;
        float maxScroll = Math.max(0.0f, (float) (totalContentHeight - gridH));

        if (maxScroll > 0) {
            targetScroll = Math.max(0.0f, Math.min(maxScroll, targetScroll - (float) verticalAmount * 40.0f));
            FluxSoundManager.playSlide();
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Suppress vanilla screen blur pass so high-DPI vector graphics remain needle-sharp
    }

    @Override
    protected void applyBlur(DrawContext context) {
        // Suppress vanilla blur shader pass so high-DPI vector graphics remain needle-sharp
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = (lastRenderNanos == 0) ? 0.016f : Math.min((now - lastRenderNanos) / 1_000_000_000.0f, 0.1f);
        lastRenderNanos = now;

        smoothScroll = FluxAnimationUtils.damp(smoothScroll, targetScroll, 20.0f, dt);

        Window w = MinecraftClient.getInstance().getWindow();
        double[] cx = new double[1], cy = new double[1];
        GLFW.glfwGetCursorPos(w.getHandle(), cx, cy);
        double mousePxX = cx[0] * w.getFramebufferWidth() / Math.max(1, w.getWidth());
        double mousePxY = cy[0] * w.getFramebufferHeight() / Math.max(1, w.getHeight());

        if (com.fluxlauncher.mod.vector.FluxVectorEngine.renderMenu(this, mousePxX, mousePxY, delta)) {
            return;
        }

        renderFallback(context, mouseX, mouseY, delta, dt);
    }

    public void renderFallback(DrawContext context, int mouseX, int mouseY, float delta, float dt) {
        int modalWidth = Math.min(640, this.width - 24);
        int modalHeight = Math.min(390, this.height - 24);
        int modalX = (this.width - modalWidth) / 2;
        int modalY = (this.height - modalHeight) / 2;

        // 0. Transparent Backdrop: In-world maintains vibrant transparent view over Minecraft; in main menu renders continuous stardust
        if (this.client != null && this.client.world == null) {
            FluxAnimatedBackground.getInstance().render(context, this.width, this.height, mouseX, mouseY, delta);
            context.fill(0, 0, this.width, this.height, 0x60000000);
        } else {
            context.fill(0, 0, this.width, this.height, 0x30000000);
        }

        // 1. High-Fidelity Chassis: 7-Pass Gaussian Ambient Shadow, Subpixel AA Arc, Inset Refraction, Top Specular Hairline
        FluxRenderUtils.drawChassis(context, modalX, modalY, modalWidth, modalHeight, 14);

        // 2. Row 1: Logo + Brand (Centered vertically at modalY + 9)
        FluxRenderUtils.drawIcon(context, LOGO_TEXTURE, modalX + 14, modalY + 9, 16);
        FluxFont.draw(context, this.textRenderer, "FLUX CLIENT", modalX + 34, modalY + 13, 0xFFFFFFFF, true);
        int clientTitleW = FluxFont.getWidth(this.textRenderer, "FLUX CLIENT");
        int badgeX = modalX + 34 + clientTitleW + 8;
        int badgeY = modalY + 11;
        int badgeW = FluxFont.getWidth(this.textRenderer, "v2.0.0") + 10;
        int badgeH = 13;
        FluxRenderUtils.drawSmoothRoundedRect(context, badgeX, badgeY, badgeW, badgeH, badgeH / 2, 0x30FFFFFF, 0x60FFFFFF);
        FluxFont.drawCentered(context, this.textRenderer, "v2.0.0", badgeX + badgeW / 2, badgeY + 3, 0xFFE2E8F0, false, true);

        // 3. Row 2 Left: Category Tab Pills (Horizontal Lunar Layout with zero overlapping)
        int tabStartX = modalX + 14;
        int tabY = modalY + 32;
        int tabH = 18;
        int curTabX = tabStartX;

        for (int c = 0; c < CATEGORY_NAMES.length; c++) {
            String tabName = CATEGORY_NAMES[c];
            int tabW = FluxFont.getWidth(this.textRenderer, tabName) + 14;
            boolean isSelected = (selectedCategory == c) && searchQuery.isEmpty();
            boolean isHovered = (mouseX >= curTabX && mouseX <= curTabX + tabW && mouseY >= tabY && mouseY <= tabY + tabH);

            categoryHoverAnim[c] = FluxAnimationUtils.damp(categoryHoverAnim[c], (isHovered && !isSelected) ? 1.0f : 0.0f, 18.0f, dt);
            float hAnim = categoryHoverAnim[c];

            int pillBg;
            int pillBorder;
            int textColor;

            if (isSelected) {
                pillBg = 0xFFFFFFFF; // Solid crisp white active pill
                pillBorder = 0xFFFFFFFF;
                textColor = 0xFF09090B; // High-contrast crisp text
                FluxRenderUtils.drawSmoothRoundedRect(context, curTabX - 1, tabY - 1, tabW + 2, tabH + 2, tabH / 2 + 1, 0, 0x50FFFFFF);
            } else {
                // Sleek Lunar-grade frosted cyber glass pill with pure white glow on hover
                if (hAnim > 0.02f) {
                    int glowAlpha = (int) (hAnim * 120);
                    FluxRenderUtils.drawSmoothRoundedRect(context, curTabX - 1, tabY - 1, tabW + 2, tabH + 2, tabH / 2 + 1, 0, (glowAlpha << 24) | 0xFFFFFF);
                }
                pillBg = FluxTheme.lerpColor(hAnim, 0x40101522, 0x651C2436);
                pillBorder = FluxTheme.lerpColor(hAnim, 0x35FFFFFF, 0x85FFFFFF);
                textColor = FluxTheme.lerpColor(hAnim, 0xFFCBD5E1, 0xFFFFFFFF);
            }

            FluxRenderUtils.drawPill(context, curTabX, tabY, tabW, tabH, pillBg, pillBorder);
            FluxFont.drawCentered(context, this.textRenderer, tabName, curTabX + tabW / 2, tabY + 5, textColor, false, true); // Bold

            curTabX += tabW + 5;
        }

        // 4. Row 2 Right: Search Box Capsule Pill (Symmetrically aligned and vertically centered)
        int searchPillW = 104;
        int searchPillX = modalX + modalWidth - searchPillW - 14;
        int searchPillY = modalY + 32;
        int searchPillH = 18;

        boolean searchFocused = searchField != null && searchField.isFocused();
        int searchBg = 0x800D0D10;
        int searchBorder = searchFocused ? 0xFFFFFFFF : 0x35FFFFFF;

        if (searchFocused) {
            FluxRenderUtils.drawSmoothRoundedRect(context, searchPillX - 1, searchPillY - 1, searchPillW + 2, searchPillH + 2, searchPillH / 2 + 1, 0, 0x80FFFFFF);
        }
        FluxRenderUtils.drawSmoothRoundedRect(context, searchPillX, searchPillY, searchPillW, searchPillH, searchPillH / 2, searchBg, searchBorder);

        // Crisp vector search magnifying glass icon
        int sIconX = searchPillX + 7;
        int sIconY = searchPillY + 5;
        int sIconColor = searchFocused ? 0xFFFFFFFF : 0x80A1A1AA;
        // Lens circle (5x5 outline)
        context.fill(sIconX + 1, sIconY, sIconX + 4, sIconY + 1, sIconColor);     // Top
        context.fill(sIconX + 1, sIconY + 4, sIconX + 4, sIconY + 5, sIconColor); // Bottom
        context.fill(sIconX, sIconY + 1, sIconX + 1, sIconY + 4, sIconColor);     // Left
        context.fill(sIconX + 4, sIconY + 1, sIconX + 5, sIconY + 4, sIconColor); // Right
        // Handle
        context.fill(sIconX + 4, sIconY + 4, sIconX + 6, sIconY + 5, sIconColor);
        context.fill(sIconX + 5, sIconY + 5, sIconX + 7, sIconY + 6, sIconColor);
        context.fill(sIconX + 6, sIconY + 6, sIconX + 8, sIconY + 7, sIconColor);

        // 5. Specular Line Divider Below Row 2 Filter Bar
        context.fill(modalX + 8, modalY + 54, modalX + modalWidth - 8, modalY + 55, 0x18FFFFFF);

        // 6. Render Mod Cards Grid with Scissor Clipping
        int gridX = modalX + 12;
        int gridY = modalY + 60;
        int gridW = modalWidth - 24;
        int gridH = modalHeight - 68;

        int gap = 8;
        int numCols = Math.max(2, Math.min(5, (gridW + gap) / (122 + gap)));
        int colWidth = (gridW - (numCols - 1) * gap) / numCols;
        int cardHeight = 114;

        List<ModEntry> filteredMods = getFilteredMods();
        int totalRows = (filteredMods.size() + numCols - 1) / numCols;
        int totalContentHeight = totalRows * (cardHeight + gap) - gap;
        float maxScroll = Math.max(0.0f, (float) (totalContentHeight - gridH));

        context.enableScissor(gridX - 2, gridY, gridX + gridW + 2, gridY + gridH);

        for (int i = 0; i < filteredMods.size(); i++) {
            ModEntry mod = filteredMods.get(i);
            int row = i / numCols;
            int col = i % numCols;

            int cardX = gridX + col * (colWidth + gap);
            int cardY = gridY + row * (cardHeight + gap) - Math.round(smoothScroll);

            if (cardY + cardHeight < gridY - 10 || cardY > gridY + gridH + 10) {
                continue;
            }

            boolean active = mod.getter.getAsBoolean();
            boolean isHovered = mouseX >= cardX && mouseX <= cardX + colWidth && mouseY >= cardY && mouseY <= cardY + cardHeight;

            float currentHover = cardHoverAnimMap.getOrDefault(mod.id, 0.0f);
            float cardHover = FluxAnimationUtils.damp(currentHover, isHovered ? 1.0f : 0.0f, 18.0f, dt);
            cardHoverAnimMap.put(mod.id, cardHover);

            // Smooth toggle transition animation for knob position
            float currentToggle = toggleAnimMap.getOrDefault(mod.id, active ? 1.0f : 0.0f);
            float toggleAnim = FluxAnimationUtils.damp(currentToggle, active ? 1.0f : 0.0f, 18.0f, dt);
            toggleAnimMap.put(mod.id, toggleAnim);

            // 1. Pure White Specular Contour Aura Bloom on hover
            int cardCorner = 7;
            if (cardHover > 0.02f) {
                int glowAlpha1 = (int) (cardHover * 140);
                int glowColor1 = (glowAlpha1 << 24) | 0xFFFFFF;
                FluxRenderUtils.drawAnalyticalRoundedRect(context, cardX - 1, cardY - 1, colWidth + 2, cardHeight + 2, cardCorner + 1, 0, glowColor1, false);

                int glowAlpha2 = (int) (cardHover * 70);
                int glowColor2 = (glowAlpha2 << 24) | 0xFFFFFF;
                FluxRenderUtils.drawAnalyticalRoundedRect(context, cardX - 2, cardY - 2, colWidth + 4, cardHeight + 4, cardCorner + 2, 0, glowColor2, false);
            }

            // 2. High-Fidelity Card: 4-Pass Ambient Shadow, Analytical Subpixel Arc, Inset Refraction, Top Specular Hairline
            FluxRenderUtils.drawCard(context, cardX, cardY, colWidth, cardHeight, cardCorner, active, cardHover);

            // Mod Icon Centered: Pure white vector icon with subtle hover lift
            if (mod.icon != null) {
                int iconLift = Math.round(cardHover * 2.0f);
                int iconX = cardX + (colWidth - 24) / 2;
                int iconY = cardY + 12 - iconLift;
                int iconColor = active ? 0xFFFFFFFF : FluxTheme.lerpColor(cardHover, 0xFFCBD5E1, 0xFFFFFFFF);
                FluxRenderUtils.drawIcon(context, mod.icon, iconX, iconY, 24, iconColor);
            }

            // Mod Title Centered (Raised to 36 for zero overlap with subtitle descenders)
            int titleY = cardY + 36;
            int titleColor = active ? 0xFFFFFFFF : FluxTheme.lerpColor(cardHover, 0xFFCBD5E1, 0xFFFFFFFF);
            String title = FluxFont.trimToWidth(this.textRenderer, mod.name, colWidth - 8);
            FluxFont.drawCentered(context, this.textRenderer, title, cardX + colWidth / 2, titleY, titleColor, false, true); // Bold mod title

            // Mod Subtitle Centered (Positioned at 53 for clean breathing room)
            int descY = cardY + 53;
            int descColor = FluxTheme.lerpColor(cardHover, 0xFF8E8E93, 0xFFA1A1AA);
            String desc = FluxFont.trimToWidth(this.textRenderer, mod.getDescription(), colWidth - 10);
            FluxFont.drawCentered(context, this.textRenderer, desc, cardX + colWidth / 2, descY, descColor, false);

            // Card Footer Anchor
            int footerY = cardY + 75;

            // Footer Left: "OPTIONS" Squircle Card Button with Analytical AA Geometry
            int optX = cardX + 6;
            int optY = footerY + 6;
            int optW = colWidth - 42;
            int optH = 20;
            boolean optHover = isHovered && mouseX >= optX && mouseX <= optX + optW && mouseY >= optY && mouseY <= optY + optH;

            if (optHover) {
                FluxRenderUtils.drawAnalyticalRoundedRect(context, optX - 1, optY - 1, optW + 2, optH + 2, 6, 0, 0x80FFFFFF, false);
            }

            int optBg = optHover ? 0xFFFFFFFF : 0x221B2232;
            int optBorder = optHover ? 0xFFFFFFFF : 0x2EFFFFFF;
            FluxRenderUtils.drawAnalyticalRoundedRect(context, optX, optY, optW, optH, 5, optBg, optBorder, !optHover);

            int optTextColor = optHover ? 0xFF09090B : 0xFFCBD5E1;
            int optLabelW = FluxFont.getWidth(this.textRenderer, "OPTIONS");
            int optContentX = optX + (optW - optLabelW) / 2;
            FluxFont.draw(context, this.textRenderer, "OPTIONS", optContentX, optY + 6, optTextColor, true); // Bold OPTIONS

            // Footer Right: iOS / Lunar Style Pill Toggle Switch
            int sliderX = cardX + colWidth - 32;
            int sliderY = footerY + 9;
            FluxRenderUtils.drawAnimatedSwitch(context, sliderX, sliderY, toggleAnim);
        }

        context.disableScissor();

        // 7. Render Interactive Widgets (HUD Editor, Close, Search)
        super.render(context, mouseX, mouseY, delta);
    }
}
