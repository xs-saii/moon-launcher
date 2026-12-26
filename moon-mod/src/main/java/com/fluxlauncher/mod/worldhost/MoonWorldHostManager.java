package com.fluxlauncher.mod.worldhost;

import com.fluxlauncher.mod.vector.FluxVectorNotch;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.NetworkUtils;
import net.minecraft.world.GameMode;

import java.io.File;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Built-in Moon Client World Hosting manager (Local Multiplayer).
 * - Opens active singleplayer world to LAN (max 8 players)
 * - Starts built-in e4mc (MIT) QUIC relay tunnel (no port forwarding)
 * - Issues one-time Session IDs (MOON-XXXXXX) via Supabase moon-api
 * - Rotates Session ID automatically every time the host accepts a friend
 * - Supports pending Join Requests with Accept / Reject + offline-mode whitelist
 */
public final class MoonWorldHostManager {
    private MoonWorldHostManager() {}

    public enum HostState { IDLE, STARTING, HOSTING, ERROR }
    public enum JoinState { IDLE, SENDING, WAITING, ACCEPTED, REJECTED, ERROR }

    public static final class JoinRequestItem {
        public final String id;
        public final String username;
        public final String uuid;
        public final long ts;

        public JoinRequestItem(String id, String username, String uuid, long ts) {
            this.id = id;
            this.username = username;
            this.uuid = uuid;
            this.ts = ts;
        }
    }

    public static final int MAX_PLAYERS = 8;
    private static volatile int maxPlayers = 8;
    private static volatile boolean allowCheats = false;
    private static volatile boolean autoAccept = false;
    private static volatile GameMode defaultGameMode = GameMode.SURVIVAL;
    private static final String API_BASE = "https://gwkxxfovoudlfryovxxt.supabase.co/functions/v1/moon-api";
    private static final String API_TOKEN = "flux_sec_8f93a102c7e849204";
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Moon-WorldHost");
        t.setDaemon(true);
        return t;
    });

    private static volatile HostState hostState = HostState.IDLE;
    private static volatile JoinState joinState = JoinState.IDLE;
    private static volatile String statusText = "";
    private static volatile String joinStatusText = "";
    private static volatile String publicAddress = "";
    private static volatile String sessionId = "";
    private static volatile int lanPort = 0;
    private static volatile String pendingAutoHostWorld = null;

    private static volatile String activeJoinSessionId = "";
    private static volatile String activeJoinRequestId = "";
    private static volatile long lastPollMs = 0L;
    private static volatile boolean pollInFlight = false;

    private static volatile QuiclimeTunnel tunnel = null;
    private static final List<JoinRequestItem> pendingRequests = new CopyOnWriteArrayList<>();
    private static final Set<String> acceptedUsernames = ConcurrentHashMap.newKeySet();
    private static final Set<String> notifiedRequestIds = ConcurrentHashMap.newKeySet();

    public static HostState getHostState() { return hostState; }
    public static JoinState getJoinState() { return joinState; }
    public static String getStatusText() { return statusText; }
    public static String getJoinStatusText() { return joinStatusText; }
    public static String getPublicAddress() { return publicAddress; }
    public static String getSessionId() { return sessionId; }
    public static List<JoinRequestItem> getPendingRequests() { return pendingRequests; }
    public static boolean isHosting() { return hostState == HostState.HOSTING || hostState == HostState.STARTING; }
    public static int getMaxPlayers() { return maxPlayers; }
    public static boolean isAllowCheats() { return allowCheats; }
    public static boolean isAutoAccept() { return autoAccept; }
    public static GameMode getDefaultGameMode() { return defaultGameMode; }

    public static void setMaxPlayers(int n) {
        maxPlayers = Math.max(2, Math.min(8, n));
    }

    public static void setAllowCheats(boolean v) {
        allowCheats = v;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getServer() != null) {
            try {
                mc.getServer().getPlayerManager().setCheatsAllowed(v);
            } catch (Throwable ignored) {}
        }
    }

    public static void setAutoAccept(boolean v) {
        autoAccept = v;
    }

    public static void setDefaultGameMode(GameMode mode) {
        if (mode == null) return;
        defaultGameMode = mode;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getServer() != null) {
            try {
                mc.getServer().setDefaultGameMode(mode);
            } catch (Throwable ignored) {}
        }
    }

    public static List<String> getConnectedPlayers() {
        List<String> out = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getServer() != null && mc.getServer().getPlayerManager() != null) {
            for (var p : mc.getServer().getPlayerManager().getPlayerList()) {
                out.add(p.getName().getString());
            }
        }
        return out;
    }

    public static void kickPlayer(String username) {
        if (username == null || username.isBlank()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getServer() == null) return;
        String host = mc.getSession() != null ? mc.getSession().getUsername() : "";
        if (username.equalsIgnoreCase(host)) return;
        acceptedUsernames.remove(username.trim().toLowerCase(Locale.ROOT));
        mc.getServer().execute(() -> {
            try {
                var p = mc.getServer().getPlayerManager().getPlayer(username);
                if (p != null && p.networkHandler != null) {
                    p.networkHandler.disconnect(net.minecraft.text.Text.literal("Removed from hosted world by the host."));
                }
            } catch (Throwable ignored) {}
        });
        statusText = "Removed " + username + ".";
    }

    public static boolean isAcceptedPlayer(String username) {
        if (!isHosting() || username == null) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSession() != null && username.equalsIgnoreCase(mc.getSession().getUsername())) {
            return true;
        }
        return acceptedUsernames.contains(username.trim().toLowerCase(Locale.ROOT));
    }

    public static List<String> listLocalWorlds() {
        List<String> out = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.runDirectory == null) return out;
        File saves = new File(mc.runDirectory, "saves");
        if (!saves.isDirectory()) return out;
        File[] dirs = saves.listFiles(f -> f.isDirectory() && new File(f, "level.dat").isFile());
        if (dirs == null) return out;
        for (File d : dirs) out.add(d.getName());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static void hostWorldFromMenu(String worldFolder) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || worldFolder == null || worldFolder.isBlank()) return;
        pendingAutoHostWorld = worldFolder;
        statusText = "Opening world...";
        hostState = HostState.STARTING;
        mc.execute(() -> {
            try {
                mc.createIntegratedServerLoader().start(worldFolder, () -> {});
            } catch (Throwable t) {
                pendingAutoHostWorld = null;
                hostState = HostState.ERROR;
                statusText = "Failed to open world: " + t.getMessage();
            }
        });
    }

    public static void startHostingCurrentWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        IntegratedServer server = mc.getServer();
        if (server == null) {
            hostState = HostState.ERROR;
            statusText = "Load a singleplayer world first.";
            return;
        }
        if (hostState == HostState.STARTING || hostState == HostState.HOSTING) return;

        hostState = HostState.STARTING;
        statusText = "Opening world & connecting relay...";
        acceptedUsernames.clear();
        pendingRequests.clear();
        notifiedRequestIds.clear();

        try {
            // Allow offline/cracked friends to reach the login handler; our mixin gates on acceptedUsernames
            server.setOnlineMode(false);
        } catch (Throwable ignored) {}

        int port = server.isRemote() ? server.getServerPort() : (server.getServerPort() > 0 ? server.getServerPort() : NetworkUtils.findLocalPort());
        if (!server.isRemote() && server.getServerPort() <= 0) {
            boolean ok = server.openToLan(defaultGameMode, allowCheats, port);
            if (!ok) {
                hostState = HostState.ERROR;
                statusText = "Could not open LAN port.";
                return;
            }
        }
        lanPort = port;

        stopTunnelOnly();
        tunnel = new QuiclimeTunnel(
                port,
                domain -> {
                    publicAddress = domain;
                    statusText = "Registering Session ID...";
                    registerSessionAsync(domain);
                },
                err -> {
                    hostState = HostState.ERROR;
                    statusText = err;
                }
        );
        tunnel.startAsync();
    }

    private static void registerSessionAsync(String address) {
        MinecraftClient mc = MinecraftClient.getInstance();
        String hostName = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "Host";
        UUID hostUuid = (mc != null && mc.getSession() != null) ? mc.getSession().getUuidOrNull() : null;
        String mcVer = (mc != null && mc.getGameVersion() != null) ? mc.getGameVersion() : "1.21.11";

        EXEC.submit(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("address", address);
                body.addProperty("hostName", hostName);
                body.addProperty("hostUuid", hostUuid != null ? hostUuid.toString() : "");
                body.addProperty("mcVersion", mcVer);
                body.addProperty("maxPlayers", MAX_PLAYERS);
                JsonObject res = postJson("/api/worldhost/host", body);
                if (res != null && res.has("ok") && res.get("ok").getAsBoolean()) {
                    sessionId = res.get("sessionId").getAsString();
                    hostState = HostState.HOSTING;
                    statusText = "Live! Share Session ID with one friend.";
                    FluxVectorNotch.pushAlert("World Live", "ID: " + sessionId, new float[]{0.25f, 0.90f, 0.55f, 1f}, 4500L);
                } else {
                    hostState = HostState.ERROR;
                    statusText = "Session registration failed.";
                }
            } catch (Throwable t) {
                hostState = HostState.ERROR;
                statusText = "API error: " + t.getMessage();
            }
        });
    }

    public static void rotateSessionId() {
        final String cur = sessionId;
        if (cur == null || cur.isBlank() || hostState != HostState.HOSTING) return;
        statusText = "Resetting Session ID...";
        EXEC.submit(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("sessionId", cur);
                JsonObject res = postJson("/api/worldhost/rotate", body);
                if (res != null && res.has("sessionId")) {
                    sessionId = res.get("sessionId").getAsString();
                    pendingRequests.clear();
                    statusText = "New Session ID ready.";
                }
            } catch (Throwable t) {
                statusText = "Rotate failed: " + t.getMessage();
            }
        });
    }

    public static void decideRequest(String requestId, boolean accept) {
        final String cur = sessionId;
        if (cur == null || cur.isBlank() || requestId == null || requestId.isBlank()) return;
        pendingRequests.removeIf(r -> r.id.equals(requestId));
        EXEC.submit(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("sessionId", cur);
                body.addProperty("requestId", requestId);
                body.addProperty("accept", accept);
                JsonObject res = postJson("/api/worldhost/decide", body);
                if (res != null && res.has("ok") && res.get("ok").getAsBoolean()) {
                    if (accept) {
                        String uname = res.has("username") ? res.get("username").getAsString() : "";
                        if (!uname.isBlank()) {
                            acceptedUsernames.add(uname.trim().toLowerCase(Locale.ROOT));
                        }
                        if (res.has("newSessionId")) {
                            sessionId = res.get("newSessionId").getAsString();
                            statusText = "Accepted " + uname + ". ID reset!";
                        }
                        FluxVectorNotch.pushAlert("Accepted", uname + " can now join", new float[]{0.25f, 0.90f, 0.55f, 1f}, 3800L);
                    } else {
                        statusText = "Join request declined.";
                    }
                }
            } catch (Throwable ignored) {}
        });
    }

    public static void sendJoinRequest(String input) {
        if (input == null || input.isBlank()) {
            joinState = JoinState.ERROR;
            joinStatusText = "Enter a Session ID or address.";
            return;
        }
        String clean = input.trim();
        // Direct address (e.g. abc.e4mc.link or ip:port)
        if (clean.contains(".") || clean.contains(":")) {
            joinState = JoinState.ACCEPTED;
            joinStatusText = "Connecting to " + clean + "...";
            connectToAddress(clean);
            return;
        }

        String sid = clean.toUpperCase(Locale.ROOT);
        MinecraftClient mc = MinecraftClient.getInstance();
        String uname = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "Player";
        UUID uuid = (mc != null && mc.getSession() != null) ? mc.getSession().getUuidOrNull() : null;

        joinState = JoinState.SENDING;
        joinStatusText = "Sending request to " + sid + "...";
        activeJoinSessionId = sid;
        activeJoinRequestId = "";

        EXEC.submit(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("sessionId", sid);
                body.addProperty("username", uname);
                body.addProperty("uuid", uuid != null ? uuid.toString() : "");
                JsonObject res = postJson("/api/worldhost/request", body);
                if (res != null && res.has("ok") && res.get("ok").getAsBoolean()) {
                    activeJoinRequestId = res.get("requestId").getAsString();
                    joinState = JoinState.WAITING;
                    String hostName = res.has("hostName") ? res.get("hostName").getAsString() : "host";
                    joinStatusText = "Waiting for " + hostName + " to accept...";
                } else {
                    joinState = JoinState.ERROR;
                    joinStatusText = (res != null && res.has("error")) ? res.get("error").getAsString() : "Session not found.";
                }
            } catch (Throwable t) {
                joinState = JoinState.ERROR;
                joinStatusText = "Network error: " + t.getMessage();
            }
        });
    }

    public static void cancelJoin() {
        joinState = JoinState.IDLE;
        joinStatusText = "";
        activeJoinSessionId = "";
        activeJoinRequestId = "";
    }

    public static void stopHosting() {
        final String cur = sessionId;
        stopTunnelOnly();
        hostState = HostState.IDLE;
        statusText = "";
        publicAddress = "";
        sessionId = "";
        lanPort = 0;
        pendingAutoHostWorld = null;
        pendingRequests.clear();
        acceptedUsernames.clear();
        notifiedRequestIds.clear();
        if (cur != null && !cur.isBlank()) {
            EXEC.submit(() -> {
                try {
                    JsonObject body = new JsonObject();
                    body.addProperty("sessionId", cur);
                    postJson("/api/worldhost/stop", body);
                } catch (Throwable ignored) {}
            });
        }
    }

    private static void stopTunnelOnly() {
        QuiclimeTunnel t = tunnel;
        tunnel = null;
        if (t != null) t.stop();
    }

    public static void tick(MinecraftClient mc) {
        if (mc == null) return;

        // Auto-start hosting after clicking a world in Main Menu's World Host modal
        if (pendingAutoHostWorld != null && mc.getServer() != null && mc.world != null) {
            pendingAutoHostWorld = null;
            hostState = HostState.IDLE;
            startHostingCurrentWorld();
        }

        // Stop hosting cleanly if player exited their singleplayer world
        if (isHosting() && pendingAutoHostWorld == null && mc.getServer() == null) {
            stopHosting();
        }

        long now = System.currentTimeMillis();
        if (now - lastPollMs < 2000L || pollInFlight) return;

        // Host polling pending requests
        if (hostState == HostState.HOSTING && !sessionId.isBlank()) {
            lastPollMs = now;
            pollInFlight = true;
            final String sid = sessionId;
            EXEC.submit(() -> {
                try {
                    JsonObject res = getJson("/api/worldhost/poll?sessionId=" + URLEncoder.encode(sid, StandardCharsets.UTF_8));
                    if (res != null && res.has("pending") && res.get("pending").isJsonArray()) {
                        JsonArray arr = res.getAsJsonArray("pending");
                        List<JoinRequestItem> next = new ArrayList<>();
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            JsonObject o = el.getAsJsonObject();
                            String rid = o.has("id") ? o.get("id").getAsString() : "";
                            String u = o.has("username") ? o.get("username").getAsString() : "Player";
                            String uid = o.has("uuid") ? o.get("uuid").getAsString() : "";
                            long ts = o.has("ts") ? o.get("ts").getAsLong() : now;
                            next.add(new JoinRequestItem(rid, u, uid, ts));
                            if (autoAccept) {
                                decideRequest(rid, true);
                            } else if (notifiedRequestIds.add(rid)) {
                                FluxVectorNotch.pushAlert("Join Request", u + " wants to join", new float[]{1.0f, 0.72f, 0.18f, 1f}, 6000L);
                            }
                        }
                        pendingRequests.clear();
                        pendingRequests.addAll(next);
                    }
                } catch (Throwable ignored) {
                } finally {
                    pollInFlight = false;
                }
            });
            return;
        }

        // Joiner polling approval status
        if (joinState == JoinState.WAITING && !activeJoinSessionId.isBlank() && !activeJoinRequestId.isBlank()) {
            lastPollMs = now;
            pollInFlight = true;
            final String sid = activeJoinSessionId;
            final String rid = activeJoinRequestId;
            EXEC.submit(() -> {
                try {
                    String path = "/api/worldhost/status?sessionId=" + URLEncoder.encode(sid, StandardCharsets.UTF_8)
                            + "&requestId=" + URLEncoder.encode(rid, StandardCharsets.UTF_8);
                    JsonObject res = getJson(path);
                    if (res == null) return;
                    String st = res.has("status") ? res.get("status").getAsString() : "pending";
                    if ("accepted".equals(st)) {
                        String addr = res.has("address") ? res.get("address").getAsString() : "";
                        if (!addr.isBlank()) {
                            joinState = JoinState.ACCEPTED;
                            joinStatusText = "Accepted! Connecting...";
                            connectToAddress(addr);
                        }
                    } else if ("rejected".equals(st)) {
                        joinState = JoinState.REJECTED;
                        joinStatusText = "Host declined your request.";
                    } else if ("expired".equals(st)) {
                        joinState = JoinState.ERROR;
                        joinStatusText = "Session expired.";
                    }
                } catch (Throwable ignored) {
                } finally {
                    pollInFlight = false;
                }
            });
        }
    }

    private static void connectToAddress(String addr) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            try {
                ServerAddress sa = ServerAddress.parse(addr);
                ServerInfo info = new ServerInfo("Moon World Host", addr, ServerInfo.ServerType.OTHER);
                ConnectScreen.connect(mc.currentScreen, mc, sa, info, false, null);
                joinState = JoinState.IDLE;
                activeJoinSessionId = "";
                activeJoinRequestId = "";
            } catch (Throwable t) {
                joinState = JoinState.ERROR;
                joinStatusText = "Connect failed: " + t.getMessage();
            }
        });
    }

    private static JsonObject postJson(String path, JsonObject body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API_BASE + path))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .header("X-Flux-Token", API_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.body() == null || res.body().isBlank()) return null;
        return GSON.fromJson(res.body(), JsonObject.class);
    }

    private static JsonObject getJson(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(API_BASE + path))
                .timeout(Duration.ofSeconds(8))
                .header("X-Flux-Token", API_TOKEN)
                .GET()
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.body() == null || res.body().isBlank()) return null;
        return GSON.fromJson(res.body(), JsonObject.class);
    }
}
