package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Asynchronous Peer Cosmetics Sync for Flux Client.
 * Syncs active cape + custom skin across local/same-machine Flux instances via
 * ~/.fluxlauncher/cosmetics_peers.json (matched by UUID and username) and optionally
 * via a remote cosmetics relay API.
 */
public final class FluxCosmeticsSync {
    private FluxCosmeticsSync() {}

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Flux-CosmeticsSync");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean HEARTBEAT_STARTED = new AtomicBoolean(false);
    private static final ScheduledExecutorService HEARTBEAT_EXEC = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Flux-PresenceHeartbeat");
        t.setDaemon(true);
        return t;
    });

    /**
     * Starts a 5-minute presence heartbeat so the website & admin panel
     * keep showing this player online without burning KV quota.
     */
    public static void startHeartbeat() {
        if (HEARTBEAT_STARTED.compareAndSet(false, true)) {
            HEARTBEAT_EXEC.scheduleAtFixedRate(() -> {
                try {
                    publishLocalCosmetics();
                    reportPlaytimeHeartbeat(300);
                } catch (Throwable ignored) {}
            }, 300, 300, TimeUnit.SECONDS);
        }
    }

    private static void reportPlaytimeHeartbeat(int deltaSeconds) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getSession() == null || mc.world == null) return;
        String username = mc.getSession().getUsername();
        UUID uuid = mc.getSession().getUuidOrNull();
        if (username == null || username.isBlank()) return;
        String baseUrl = trimSlash(DEFAULT_RELAY_URL);
        if (baseUrl.isBlank()) return;
        JsonObject payload = new JsonObject();
        payload.addProperty("username", username);
        if (uuid != null) payload.addProperty("uuid", uuid.toString());
        payload.addProperty("deltaSeconds", deltaSeconds);
        EXEC.submit(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/leaderboard/heartbeat"))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .header("X-Flux-Token", RELAY_TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
                        .build();
                HTTP.send(req, HttpResponse.BodyHandlers.discarding());
            } catch (Throwable ignored) {}
        });
    }

    private static volatile String lastRemoteSig = "";
    private static volatile long lastRemotePostMs = 0L;

    private static final String SUPABASE_API_URL = "https://gwkxxfovoudlfryovxxt.supabase.co/functions/v1/moon-api";
    private static final String DEFAULT_RELAY_URL = resolveRelayUrl();
    private static final String RELAY_TOKEN = System.getenv("MOON_RELAY_TOKEN") != null && !System.getenv("MOON_RELAY_TOKEN").isBlank()
            ? System.getenv("MOON_RELAY_TOKEN")
            : "flux_sec_8f93a102c7e849204";

    private static String resolveRelayUrl() {
        String env = System.getenv("MOON_RELAY_URL");
        if (env != null && env.contains("supabase.co")) {
            return env.trim();
        }
        return SUPABASE_API_URL;
    }

    private static final Path LOCAL_SYNC_FILE = Paths.get(System.getProperty("user.home"), ".moonlauncher", "cosmetics_peers.json");
    private static volatile long lastLocalReadMs = 0L;
    private static volatile boolean localReadInFlight = false;
    private static final Object LOCAL_FILE_LOCK = new Object();

    private static final Map<String, RemoteCosmetic> LOCAL_PEERS = new ConcurrentHashMap<>();
    private static final Map<UUID, RemoteCosmetic> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, RemoteCosmetic> NAME_CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();

    private static final class RemoteCosmetic {
        int capeIndex = 0;
        boolean slim = false;
        boolean isMoonUser = false;
        long fetchedAtMs = 0L;
        String skinPath = "";
        SkinTextures skinTextures = null;
        Identifier customCapeId = null;
        boolean skinLoading = false;
    }

    public static boolean isFluxPeer(String username) {
        if (username == null || username.isBlank()) return false;
        String clean = username.trim().toLowerCase();
        getLocalPeer(null, username);
        if (LOCAL_PEERS.containsKey("name:" + clean)) return true;
        RemoteCosmetic remote = NAME_CACHE.get(clean);
        long now = System.currentTimeMillis();
        if (remote != null && (now - remote.fetchedAtMs) < (remote.isMoonUser ? 30_000L : 15_000L)) {
            return remote.isMoonUser;
        }
        getOrFetch(UUID.nameUUIDFromBytes(("OfflinePlayer:" + username.trim()).getBytes(StandardCharsets.UTF_8)), username);
        return remote != null && remote.isMoonUser;
    }

    public static Identifier getRemoteCape(UUID uuid) {
        return getRemoteCape(uuid, null);
    }

    public static Identifier getRemoteCape(UUID uuid, String username) {
        if (!FluxConfigManager.get().syncCosmetics) return null;
        RemoteCosmetic rc = getLocalPeer(uuid, username);
        if (rc == null && uuid != null) rc = getOrFetch(uuid, username);
        if (rc == null) return null;
        if (rc.customCapeId != null) return rc.customCapeId;
        if (rc.capeIndex > 0) return FluxCapeManager.getCapeId(rc.capeIndex);
        return null;
    }

    public static SkinTextures getRemoteSkin(UUID uuid) {
        return getRemoteSkin(uuid, null);
    }

    public static SkinTextures getRemoteSkin(UUID uuid, String username) {
        if (!FluxConfigManager.get().syncCosmetics) return null;
        RemoteCosmetic rc = getLocalPeer(uuid, username);
        if (rc == null && uuid != null) rc = getOrFetch(uuid, username);
        return rc != null ? rc.skinTextures : null;
    }

    public static void publishLocalCosmetics() {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.syncCosmetics) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getSession() == null) return;

        UUID uuid = mc.getSession().getUuidOrNull();
        String username = mc.getSession().getUsername();
        int cape = cfg.selectedCape;
        boolean slim = cfg.customSkinSlim;
        String skinPath = FluxSkinManager.getActiveSkinFilePath();
        if (skinPath.isEmpty()) {
            skinPath = cfg.customSkinPath != null ? cfg.customSkinPath : "";
        }
        if (skinPath.isEmpty()) {
            File def = new File("flux_skin.png");
            if (def.exists() && def.isFile()) skinPath = def.getAbsolutePath();
        }
        final String finalSkinPath = skinPath;

        // 1. Always publish to shared ~/.fluxlauncher/cosmetics_peers.json for instant multi-instance sync
        EXEC.submit(() -> {
            synchronized (LOCAL_FILE_LOCK) {
                try {
                    Files.createDirectories(LOCAL_SYNC_FILE.getParent());
                    JsonObject root = new JsonObject();
                    if (Files.exists(LOCAL_SYNC_FILE)) {
                        String raw = Files.readString(LOCAL_SYNC_FILE, StandardCharsets.UTF_8);
                        if (raw != null && !raw.isBlank()) {
                            JsonObject parsed = GSON.fromJson(raw, JsonObject.class);
                            if (parsed != null) root = parsed;
                        }
                    }

                    JsonObject entry = new JsonObject();
                    entry.addProperty("cape", cape);
                    entry.addProperty("slim", slim);
                    entry.addProperty("skinPath", finalSkinPath);
                    entry.addProperty("updatedAt", System.currentTimeMillis());

                    if (username != null && !username.isBlank()) {
                        root.add("name:" + username.trim().toLowerCase(), entry);
                    }
                    if (uuid != null) {
                        root.add("uuid:" + uuid.toString().toLowerCase(), entry);
                    }
                    Files.writeString(LOCAL_SYNC_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
                } catch (Throwable ignored) {}
            }
        });

        // 2. Also publish to Supabase moon-api (only when changed or >= 4m elapsed)
        long skinMod = 0L;
        if (!finalSkinPath.isEmpty()) {
            File sf = new File(finalSkinPath);
            if (sf.exists() && sf.isFile()) skinMod = sf.lastModified();
        }
        String remoteSig = (uuid != null ? uuid.toString() : "") + "|" + (username != null ? username : "")
                + "|" + cape + "|" + slim + "|" + finalSkinPath + "|" + skinMod;
        long nowMs = System.currentTimeMillis();
        if (remoteSig.equals(lastRemoteSig) && nowMs - lastRemotePostMs < 240_000L) {
            return;
        }
        lastRemoteSig = remoteSig;
        lastRemotePostMs = nowMs;

        String configuredUrl = (cfg.cosmeticsApiUrl != null && cfg.cosmeticsApiUrl.contains("supabase.co"))
                ? cfg.cosmeticsApiUrl : DEFAULT_RELAY_URL;
        String baseUrl = trimSlash(configuredUrl);
        if (baseUrl.isBlank()) return;
        JsonObject payload = new JsonObject();
        if (uuid != null) payload.addProperty("uuid", uuid.toString());
        if (username != null) payload.addProperty("username", username);
        payload.addProperty("cape", cape);
        payload.addProperty("slim", slim);
        if (!finalSkinPath.isEmpty()) {
            try {
                File sf = new File(finalSkinPath);
                if (sf.exists() && sf.isFile() && sf.length() > 0 && sf.length() <= 130_000L) {
                    byte[] bytes = Files.readAllBytes(sf.toPath());
                    payload.addProperty("skinBase64", java.util.Base64.getEncoder().encodeToString(bytes));
                }
            } catch (Throwable ignored) {}
        }

        EXEC.submit(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/api/cosmetics"))
                        .timeout(Duration.ofSeconds(6))
                        .header("Content-Type", "application/json")
                        .header("X-Flux-Token", RELAY_TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
                        .build();
                HTTP.send(req, HttpResponse.BodyHandlers.discarding());
            } catch (Throwable ignored) {}
        });
    }

    private static RemoteCosmetic getLocalPeer(UUID uuid, String username) {
        long now = System.currentTimeMillis();
        if (now - lastLocalReadMs > 2000L && !localReadInFlight) {
            localReadInFlight = true;
            lastLocalReadMs = now;
            EXEC.submit(FluxCosmeticsSync::refreshLocalPeers);
        }

        if (username != null && !username.isBlank()) {
            RemoteCosmetic byName = LOCAL_PEERS.get("name:" + username.trim().toLowerCase());
            if (byName != null) return byName;
        }
        if (uuid != null) {
            return LOCAL_PEERS.get("uuid:" + uuid.toString().toLowerCase());
        }
        return null;
    }

    private static void refreshLocalPeers() {
        try {
            if (!Files.exists(LOCAL_SYNC_FILE)) return;
            String raw;
            synchronized (LOCAL_FILE_LOCK) {
                raw = Files.readString(LOCAL_SYNC_FILE, StandardCharsets.UTF_8);
            }
            if (raw == null || raw.isBlank()) return;
            JsonObject root = GSON.fromJson(raw, JsonObject.class);
            if (root == null) return;

            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject obj = e.getValue().getAsJsonObject();
                String key = e.getKey();
                int cape = obj.has("cape") ? obj.get("cape").getAsInt() : 0;
                boolean slim = obj.has("slim") && obj.get("slim").getAsBoolean();
                String skinPath = obj.has("skinPath") ? obj.get("skinPath").getAsString() : "";

                RemoteCosmetic rc = LOCAL_PEERS.computeIfAbsent(key, k -> new RemoteCosmetic());
                rc.capeIndex = cape;
                boolean skinChanged = !skinPath.equals(rc.skinPath) || slim != rc.slim;
                rc.slim = slim;
                if (skinChanged) {
                    rc.skinPath = skinPath;
                    if (skinPath.isBlank()) {
                        rc.skinTextures = null;
                    } else if (!rc.skinLoading) {
                        rc.skinLoading = true;
                        loadLocalSkinFile(key, skinPath, slim, rc);
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            localReadInFlight = false;
        }
    }

    private static void loadLocalSkinFile(String peerKey, String skinPath, boolean slim, RemoteCosmetic rc) {
        try {
            File f = new File(skinPath);
            if (!f.exists() || !f.isFile()) {
                rc.skinTextures = null;
                rc.skinLoading = false;
                return;
            }
            try (InputStream in = new FileInputStream(f)) {
                NativeImage raw = NativeImage.read(in);
                NativeImage normalized = FluxSkinManager.normalizeSkinTo64x64(raw);
                if (normalized != raw) raw.close();
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    String safeKey = peerKey.replaceAll("[^a-z0-9_]", "_");
                    mc.execute(() -> {
                        try {
                            NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux Peer Skin " + safeKey, normalized);
                            tex.upload();
                            Identifier id = Identifier.of("fluxmod", "textures/sync/local_skin_" + safeKey + ".png");
                            mc.getTextureManager().registerTexture(id, tex);
                            rc.skinTextures = new SkinTextures(
                                    new AssetInfo.SkinAssetInfo(id, null),
                                    null,
                                    null,
                                    slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE,
                                    true
                            );
                        } catch (Throwable ignored) {
                        } finally {
                            rc.skinLoading = false;
                        }
                    });
                } else {
                    rc.skinLoading = false;
                }
            }
        } catch (Throwable ignored) {
            rc.skinLoading = false;
        }
    }

    private static RemoteCosmetic getOrFetch(UUID uuid, String username) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.syncCosmetics) return null;

        RemoteCosmetic existing = CACHE.get(uuid);
        long now = System.currentTimeMillis();
        if (existing != null) {
            long ttl = existing.isMoonUser ? 30_000L : 15_000L;
            if (now - existing.fetchedAtMs < ttl) {
                return existing;
            }
        }
        if (!IN_FLIGHT.add(uuid)) return existing;

        String configuredUrl = (cfg.cosmeticsApiUrl != null && cfg.cosmeticsApiUrl.contains("supabase.co"))
                ? cfg.cosmeticsApiUrl : DEFAULT_RELAY_URL;
        String baseUrl = trimSlash(configuredUrl);
        if (baseUrl.isBlank()) {
            IN_FLIGHT.remove(uuid);
            return null;
        }
        String qUser = username != null ? java.net.URLEncoder.encode(username.trim(), StandardCharsets.UTF_8) : "";
        String lookupUrl = baseUrl + "/api/cosmetics/lookup?uuid=" + uuid + (qUser.isEmpty() ? "" : "&username=" + qUser);
        EXEC.submit(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(lookupUrl))
                        .timeout(Duration.ofSeconds(5))
                        .header("X-Flux-Token", RELAY_TOKEN)
                        .GET()
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                RemoteCosmetic rc = new RemoteCosmetic();
                rc.fetchedAtMs = System.currentTimeMillis();
                if (res.statusCode() == 200 && res.body() != null && !res.body().isBlank()) {
                    JsonObject obj = GSON.fromJson(res.body(), JsonObject.class);
                    if (obj != null) {
                        rc.isMoonUser = true;
                        if (obj.has("cape")) rc.capeIndex = obj.get("cape").getAsInt();
                        boolean slim = obj.has("slim") && obj.get("slim").getAsBoolean();
                        rc.slim = slim;
                        if (obj.has("skinBase64") && !obj.get("skinBase64").isJsonNull()) {
                            String b64 = obj.get("skinBase64").getAsString();
                            if (!b64.isBlank()) {
                                registerRemoteSkinBytes(java.util.Base64.getDecoder().decode(b64), "peer_skin_" + uuid, slim, rc);
                            }
                        } else if (obj.has("skinUrl") && !obj.get("skinUrl").getAsString().isBlank()) {
                            downloadTexture(obj.get("skinUrl").getAsString(), "peer_skin_" + uuid, id ->
                                    rc.skinTextures = new SkinTextures(new AssetInfo.SkinAssetInfo(id, null), null, null,
                                            slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE, true));
                        }
                        if (obj.has("capeUrl") && !obj.get("capeUrl").getAsString().isBlank()) {
                            downloadTexture(obj.get("capeUrl").getAsString(), "peer_cape_" + uuid, id -> rc.customCapeId = id);
                        }
                    }
                }
                CACHE.put(uuid, rc);
                if (username != null && !username.isBlank()) {
                    NAME_CACHE.put(username.trim().toLowerCase(), rc);
                }
            } catch (Throwable ignored) {
                RemoteCosmetic miss = new RemoteCosmetic();
                miss.fetchedAtMs = System.currentTimeMillis();
                CACHE.put(uuid, miss);
                if (username != null && !username.isBlank()) {
                    NAME_CACHE.put(username.trim().toLowerCase(), miss);
                }
            } finally {
                IN_FLIGHT.remove(uuid);
            }
        });
        return existing;
    }

    private static void registerRemoteSkinBytes(byte[] bytes, String key, boolean slim, RemoteCosmetic rc) {
        if (bytes == null || bytes.length == 0 || bytes.length > 2 * 1024 * 1024) return;
        try {
            NativeImage raw = NativeImage.read(new ByteArrayInputStream(bytes));
            NativeImage normalized = FluxSkinManager.normalizeSkinTo64x64(raw);
            if (normalized != raw) raw.close();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null) {
                String safeKey = key.replaceAll("[^a-z0-9_]", "_");
                mc.execute(() -> {
                    try {
                        NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> safeKey, normalized);
                        tex.upload();
                        Identifier id = Identifier.of("fluxmod", "textures/sync/" + safeKey + ".png");
                        mc.getTextureManager().registerTexture(id, tex);
                        rc.skinTextures = new SkinTextures(
                                new AssetInfo.SkinAssetInfo(id, null),
                                null,
                                null,
                                slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE,
                                true
                        );
                    } catch (Throwable ignored) {}
                });
            }
        } catch (Throwable ignored) {}
    }

    private static void downloadTexture(String url, String key, java.util.function.Consumer<Identifier> onReady) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return;
            HttpRequest req = HttpRequest.newBuilder().uri(uri).timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (res.statusCode() == 200 && res.body() != null && res.body().length > 0 && res.body().length <= 4 * 1024 * 1024) {
                byte[] bytes = res.body();
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc != null) {
                    mc.execute(() -> {
                        try {
                            NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes));
                            NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> key, img);
                            tex.upload();
                            Identifier id = Identifier.of("fluxmod", "textures/sync/" + key + ".png");
                            mc.getTextureManager().registerTexture(id, tex);
                            onReady.accept(id);
                        } catch (Throwable ignored) {}
                    });
                }
            }
        } catch (Throwable ignored) {}
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
