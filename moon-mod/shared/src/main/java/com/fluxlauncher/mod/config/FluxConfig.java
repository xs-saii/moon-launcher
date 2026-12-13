package com.fluxlauncher.mod.config;

import java.io.Serializable;

/**
 * Memory-cached configuration for Flux Mod.
 * Direct field access ensures zero allocation and zero I/O during render/tick loops.
 */
public class FluxConfig implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final String ANTI_CHEAT_WARNING =
            "Some competitive servers may restrict certain client features (e.g. Freelook). Always verify your server's rules before playing.";

    // Master switch
    public boolean masterEnabled = true;
    public boolean antiCheatWarningAcknowledged = false;
    public String menuKeyName = "key.keyboard.right.shift";
    public int accentColor = 0xFFFFFF; // Pure Monochrome Starlight
    /** GUI-space viewport dimensions used to keep HUD widget positions responsive across resizes. */
    public int hudLayoutWidth = -1;
    public int hudLayoutHeight = -1;

    // Active Theme ("FLUX", "BLACK", "ROSE")
    public String theme = "FLUX";
    public boolean customFont = true;
    public String fontChoice = "OUTFIT"; // "OUTFIT", "POPPINS", "INTER"

    public com.fluxlauncher.mod.theme.FluxTheme.Theme getThemeEnum() {
        return com.fluxlauncher.mod.theme.FluxTheme.Theme.fromString(theme);
    }

    // 1. FPS & Frame-Time
    public FpsConfig fps = new FpsConfig();

    // 2. CPS Counter
    public CpsConfig cps = new CpsConfig();

    // 3. Keystrokes
    public KeystrokesConfig keystrokes = new KeystrokesConfig();

    // 4. Coordinates & Facing
    public CoordsConfig coords = new CoordsConfig();

    // 5. Ping & Server Info
    public PingConfig ping = new PingConfig();

    // 6. Armor & Durability HUD
    public ArmorConfig armor = new ArmorConfig();

    // 7. Freelook
    public FreelookConfig freelook = new FreelookConfig();

    // 8. Zoom
    public ZoomConfig zoom = new ZoomConfig();

    // 9. Toggle Sprint & Sneak
    public MovementConfig movement = new MovementConfig();

    // 10. Screenshot Tools
    public ScreenshotConfig screenshot = new ScreenshotConfig();

    // 11. HUD Editor Settings
    public HudEditorConfig hudEditor = new HudEditorConfig();

    // 12. Custom Crosshair
    public CrosshairConfig crosshair = new CrosshairConfig();

    // 13. Clock HUD
    public ClockConfig clock = new ClockConfig();

    // 14. Performance Graph
    public PerformanceGraphConfig perfGraph = new PerformanceGraphConfig();

    // 15. Potion Effects HUD
    public PotionEffectsConfig potionEffects = new PotionEffectsConfig();

    // 16. Block Inspector
    public BlockInspectorConfig blockInspector = new BlockInspectorConfig();

    // 17. Notification Toasts
    public ToastConfig toasts = new ToastConfig();

    // 18. Waypoints
    public WaypointsConfig waypoints = new WaypointsConfig();

    // 19. Scoreboard & Tab Restyle
    public ScoreboardTabConfig scoreboardTab = new ScoreboardTabConfig();

    // 20. Chat Enhancements
    public ChatConfig chat = new ChatConfig();

    // 21. Session Stats Tracker
    public SessionStatsConfig sessionStats = new SessionStatsConfig();

    // Optional: Dynamic Adaptive Motion Blur
    public MotionBlurConfig motionBlur = new MotionBlurConfig();
    public SmoothHudConfig smoothHud = new SmoothHudConfig();
    public HealthIndicatorConfig healthIndicator = new HealthIndicatorConfig();
    public WorldControlsConfig worldControls = new WorldControlsConfig();

    // 22. Fullbright
    public FullbrightConfig fullbright = new FullbrightConfig();

    // 23. Better Grass
    public BetterGrassConfig betterGrass = new BetterGrassConfig();

    // 24. Maximum Performance & FPS Boost Engine
    public FpsBoostConfig fpsBoost = new FpsBoostConfig();

    // 25. Custom Attack & Swing Animations
    public AnimationsConfig animations = new AnimationsConfig();

    // ----------------- SUB-CONFIGS -----------------

    public static class FpsConfig implements Serializable {
        public boolean enabled = true;
        public int x = 6;
        public int y = 6;
        public boolean showFrameTime = true;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class CpsConfig implements Serializable {
        public boolean enabled = true;
        public int x = 8;
        public int y = 34;
        public boolean showRmb = true;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class KeystrokesConfig implements Serializable {
        public boolean enabled = true;
        public int x = 8;
        public int y = 220;
        public boolean showSpace = true;
        public boolean showMouseButtons = true;
        public boolean showCps = true;
        public int activeColor = 0xFF09090B;
        public int normalColor = 0xFFFFFFFF;
        public int keyBackgroundColor = 0xD0070A11;
        public int activeBackgroundColor = 0xD0FFFFFF;
        public float scale = 1.0f;
    }

    public static class CoordsConfig implements Serializable {
        public boolean enabled = true;
        public int x = 8;
        public int y = 86;
        public boolean showDirection = true;
        public boolean showChunkCoords = false;
        public boolean showNetherCoords = false;
        public boolean colorCodedAxes = true;
        public int decimalPrecision = 0;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class PingConfig implements Serializable {
        public boolean enabled = true;
        public int x = 8;
        public int y = 60;
        public boolean showServerAddress = true;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class ArmorConfig implements Serializable {
        public boolean enabled = true;
        public int x = 6;
        public int y = 120;
        public boolean horizontal = false;
        public boolean showOffhand = true;
        public boolean showDurabilityBar = true;
        public boolean showDurabilityText = true;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class FreelookConfig implements Serializable {
        public boolean enabled = true;
        public boolean invertPitch = false;
        public float sensitivity = 1.0f;
        public String keyName = "key.keyboard.left.alt";
    }

    public static class ZoomConfig implements Serializable {
        public boolean enabled = true;
        public float zoomFactor = 4.0f;
        public boolean smoothInterpolation = true;
        public float smoothSpeed = 0.2f;
        public boolean scrollZoom = true;
        public boolean reduceMouseSensitivity = true;
        public String keyName = "key.keyboard.c";
    }

    public static class MovementConfig implements Serializable {
        public boolean toggleSprint = true;
        public boolean toggleSneak = false;
        public boolean sprintActive = false;
        public boolean sneakActive = false;
        public boolean showHudIndicator = true;
        public int indicatorX = 6;
        public int indicatorY = 94;
        public String sprintKeyName = "key.keyboard.v";
        public String sneakKeyName = "key.keyboard.b";
    }

    public static class ScreenshotConfig implements Serializable {
        public boolean enabled = true;
        public boolean copyToClipboard = true;
        public boolean showNotificationToast = true;
        public String subFolder = "flux";
    }

    public static class HudEditorConfig implements Serializable {
        public boolean snapToGrid = true;
        public int snapThreshold = 6;
    }

    public static class CrosshairConfig implements Serializable {
        public boolean enabled = true;
        public String shape = "CROSS"; // CROSS, DOT, CIRCLE, ARROW, T_SHAPE, SQUARE, HOLLOW_CROSS, CHEVRON
        public int color = 0xFFFFFFFF; // Default White Reticle
        public int size = 5;          // Arm length
        public int thickness = 2;     // Line thickness
        public int gap = 3;           // Center gap
        public boolean dot = false;   // Center dot
        public int dotSize = 2;       // Dot size
        public boolean outline = true;// Black outline for high contrast
        public int outlineColor = 0xFF000000;
        public int outlineThickness = 1;
        public float opacity = 1.0f;  // Reticle opacity 0.2 to 1.0
        public boolean dynamic = false;// Expand on attack / hit
        public boolean showThirdPerson = false;
    }

    public static class MotionBlurConfig implements Serializable {
        public boolean enabled = false;
        public float blurStrength = 0.35f;
        public int autoDisableBelowFps = 60;
        public int quality = 1; // 0 = Performance, 1 = Balanced, 2 = Quality
        public boolean adaptiveBlur = true;
    }

    public static class SmoothHudConfig implements Serializable {
        public boolean enabled = true;
        public int scrollSpeed = 5; // 1 to 10
    }

    public static class HealthIndicatorConfig implements Serializable {
        public boolean enabled = true;
        public int x = 8;
        public int y = 118;
        public boolean showAbsorption = true;
        public float scale = 1.0f;
    }

    public static class WorldControlsConfig implements Serializable {
        public boolean enabled = true;
        public String timePreset = "NOON";
        public String weatherPreset = "CLEAR";
    }

    public static class ClockConfig implements Serializable {
        public boolean enabled = true;
        public int x = -1;
        public int y = 6;
        public boolean showInGame = true;
        public boolean showRealTime = true;
        public boolean use24Hour = false;
        public boolean showDay = true;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public int backgroundColor = 0xD0070A11;
        public float scale = 1.0f;
    }

    public static class PerformanceGraphConfig implements Serializable {
        public boolean enabled = false;
        public int x = 6;
        public int y = 300;
        public int width = 120;
        public int height = 40;
        public boolean showFps = true;
        public boolean showMinMax = true;
        public int targetFps = 60;
        public boolean background = true;
        public float scale = 1.0f;
    }

    public static class PotionEffectsConfig implements Serializable {
        public boolean enabled = true;
        public int x = 500;
        public int y = 6;
        public boolean compact = false;
        public boolean blinkExpiring = true;
        public boolean showName = true;
        public boolean showDuration = true;
        public boolean background = true;
        public float scale = 1.0f;
    }

    public static class BlockInspectorConfig implements Serializable {
        public boolean enabled = true;
        public int x = 6;
        public int y = 350;
        public boolean showHardness = true;
        public boolean showHarvestTool = true;
        public boolean showRegistryId = false;
        public boolean background = true;
        public float scale = 1.0f;
    }

    public static class ToastConfig implements Serializable {
        public boolean enabled = true;
        public boolean lowDurability = true;
        public boolean lowHealth = true;
        public boolean lowHunger = true;
        public boolean sound = true;
    }

    public static class WaypointsConfig implements Serializable {
        public boolean enabled = true;
        public boolean showDistance = true;
        public boolean showMarker = true;
        public java.util.List<Waypoint> list = new java.util.ArrayList<>();
    }

    public static class Waypoint implements Serializable {
        public String name = "Marker";
        public double x = 0;
        public double y = 64;
        public double z = 0;
        public int color = 0xFFFFFFFF;
        public boolean visible = true;

        public Waypoint() {}

        public Waypoint(String name, double x, double y, double z, int color) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            this.visible = true;
        }
    }

    public static class ScoreboardTabConfig implements Serializable {
        public boolean restyleScoreboard = true;
        public boolean restyleTabList = true;
        public boolean customFont = true;
        public boolean smoothGlass = true;
        public boolean hideNumbers = true;
        public boolean roundedBackground = true;
    }

    public static class ChatConfig implements Serializable {
        public boolean timestamps = true;
        public boolean expandedHistory = true;
        public boolean filterSpam = false;
        public String spamFilterRegex = "";
    }

    public static class SessionStatsConfig implements Serializable {
        public boolean enabled = true;
        public int x = 6;
        public int y = 235;
        public boolean showInHud = false;
        public boolean persistent = false;
        public long sessionStartTime = 0L;
        public int blocksBroken = 0;
        public double distanceTraveled = 0.0;
        public int textColor = 0xFFFFFFFF;
        public boolean background = true;
        public float scale = 1.0f;
    }

    public static class FullbrightConfig implements Serializable {
        public boolean enabled = false;
        public float gamma = 15.0f;
    }

    public static class BetterGrassConfig implements Serializable {
        public boolean enabled = false;
    }

    public static class AnimationsConfig implements Serializable {
        private static final long serialVersionUID = 1L;
        public boolean enabled = true;
        public int mode = 1; // 1 = 1.7 Classic Slash, 2 = Smooth Slide, 3 = 1.7 Blockhit
        public boolean oldReequip = true; // Static hand height (no re-equip drop)
        public boolean swordBlocking = true; // 1.7 Left + Right Click Sword Blocking
    }

    public static class FpsBoostConfig implements Serializable {
        public boolean enabled = true;
        public boolean entityCulling = true;
        public int entityDistance = 64;
        public boolean noFog = false;
        public boolean disableClouds = false;
        public boolean dynamicFps = false;
        public boolean highThreadPriority = false;
        public boolean particleCulling = true;
        public int maxParticles = 500;

        // Genuine Flux Mod Original Optimizations
        public boolean hudCaching = true;
        public boolean smartUpdateIntervals = true;
        public boolean menuBatching = true;
        public boolean lazyAssetLoading = true;
    }
}
