package com.fluxlauncher.mod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.fluxlauncher.mod.util.FluxLogger;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

/**
 * Manages loading, caching, saving, and fail-safe recovery of FluxConfig.
 * Keeps an in-memory instance cached so that tick and render loops perform zero I/O.
 */
public class FluxConfigManager {
    private static final FluxLogger LOGGER = FluxLogger.getLogger("FluxMod/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static FluxConfig currentConfig = new FluxConfig();
    private static Path configFilePath;

    public static FluxConfig get() {
        return currentConfig;
    }

    public static void setConfig(FluxConfig config) {
        if (config != null) {
            currentConfig = config;
            com.fluxlauncher.mod.theme.FluxTheme.applyTheme(currentConfig.getThemeEnum());
        }
    }

    public static void init(Path baseConfigDir) {
        configFilePath = baseConfigDir.resolve("fluxmod.json");
        loadOrCreate();
    }

    public static synchronized void loadOrCreate() {
        if (configFilePath == null) {
            LOGGER.warn("Config file path not initialized, using default memory config.");
            return;
        }

        File file = configFilePath.toFile();
        if (!file.exists()) {
            LOGGER.info("No fluxmod.json found, creating default configuration...");
            currentConfig = new FluxConfig();
            com.fluxlauncher.mod.theme.FluxTheme.applyTheme(currentConfig.getThemeEnum());
            save();
            return;
        }

        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            FluxConfig loaded = GSON.fromJson(reader, FluxConfig.class);
            if (loaded == null) {
                throw new IllegalStateException("Deserialized config was null");
            }
            if (loaded.notch == null) loaded.notch = new FluxConfig.NotchConfig();
            if (loaded.zoom == null) loaded.zoom = new FluxConfig.ZoomConfig();
            if (loaded.elytraEffects == null) loaded.elytraEffects = new FluxConfig.ElytraEffectsConfig();
            if (loaded.toasts == null) loaded.toasts = new FluxConfig.ToastConfig();
            if (loaded.combo == null) loaded.combo = new FluxConfig.ComboConfig();
            if (loaded.reach == null) loaded.reach = new FluxConfig.ReachConfig();
            if (loaded.bps == null) loaded.bps = new FluxConfig.BpsConfig();
            if (loaded.biome == null) loaded.biome = new FluxConfig.BiomeConfig();
            if (loaded.itemCounter == null) loaded.itemCounter = new FluxConfig.ItemCounterConfig();
            if (loaded.blockOutline == null) loaded.blockOutline = new FluxConfig.BlockOutlineConfig();
            if (loaded.favoriteModules == null) loaded.favoriteModules = new java.util.ArrayList<>();
            currentConfig = loaded;
            com.fluxlauncher.mod.theme.FluxTheme.applyTheme(currentConfig.getThemeEnum());
            LOGGER.info("Successfully loaded fluxmod.json config (theme: {}).", currentConfig.theme);
        } catch (Exception e) {
            LOGGER.error("Failed to parse fluxmod.json! Recovering by backing up corrupt config and restoring defaults.", e);
            handleCorruptConfigFile(file);
            currentConfig = new FluxConfig();
            com.fluxlauncher.mod.theme.FluxTheme.applyTheme(currentConfig.getThemeEnum());
            save();
        }
    }

    private static final java.util.concurrent.ExecutorService SAVE_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "FluxConfig-Save");
                t.setDaemon(true);
                return t;
            });

    public static void save() {
        final Path targetPath = configFilePath;
        if (targetPath == null) {
            return;
        }
        final String jsonSnapshot;
        synchronized (FluxConfigManager.class) {
            jsonSnapshot = GSON.toJson(currentConfig);
        }
        Runnable writeTask = () -> {
            synchronized (FluxConfigManager.class) {
                try {
                    Path parent = targetPath.getParent();
                    if (parent != null && !Files.exists(parent)) {
                        Files.createDirectories(parent);
                    }
                    Path tmpPath = targetPath.resolveSibling(targetPath.getFileName() + ".tmp");
                    Files.writeString(tmpPath, jsonSnapshot, StandardCharsets.UTF_8);
                    Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
                    LOGGER.debug("Saved fluxmod.json successfully.");
                } catch (IOException e) {
                    LOGGER.error("Failed to save fluxmod.json: {}", e.getMessage(), e);
                }
            }
        };
        if ("Render thread".equals(Thread.currentThread().getName())) {
            SAVE_EXEC.submit(writeTask);
        } else {
            writeTask.run();
        }
    }

    private static void handleCorruptConfigFile(File corruptFile) {
        try {
            long timestamp = Instant.now().toEpochMilli();
            Path backupPath = corruptFile.toPath().resolveSibling("fluxmod.json.corrupt_" + timestamp);
            Files.move(corruptFile.toPath(), backupPath, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Corrupt config preserved at: {}", backupPath.getFileName());
        } catch (IOException e) {
            LOGGER.error("Could not rename corrupt config file: {}", e.getMessage());
        }
    }

    public static void resetToDefaults() {
        currentConfig = new FluxConfig();
        save();
    }
}
