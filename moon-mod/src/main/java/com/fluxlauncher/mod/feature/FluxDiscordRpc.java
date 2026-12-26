package com.fluxlauncher.mod.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Lightweight in-game Discord Rich Presence client.
 * 1. Writes live game state to ~/.moonlauncher/game_rpc.json so Moon Launcher stays in sync.
 * 2. Directly connects to Discord's local IPC named pipe (\\.\pipe\discord-ipc-0..9) on Windows
 *    so Rich Presence works even when running standalone (e.g. gradlew runClient).
 */
public final class FluxDiscordRpc {
    private FluxDiscordRpc() {}

    private static final String CLIENT_ID = "1563834173268033597";
    private static final String MC_VERSION = "1.21.11";
    private static final long START_TS_SECS = System.currentTimeMillis() / 1000L;

    private static volatile long lastCheckMs = 0L;
    private static volatile long lastFileWriteMs = 0L;
    private static volatile String lastKey = "";
    private static volatile boolean stopped = false;

    private static RandomAccessFile pipe = null;
    private static boolean handshaked = false;
    private static final java.util.concurrent.ExecutorService RPC_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Flux-DiscordRpc");
                t.setDaemon(true);
                return t;
            });

    public static void tick(MinecraftClient mc) {
        if (mc == null || stopped) return;
        long now = System.currentTimeMillis();
        if (now - lastCheckMs < 2500L) return;
        lastCheckMs = now;

        final String stateCode;
        final String detail;
        final String dimension;
        final String rpcDetails;
        final String rpcState;

        if (mc.world == null || mc.player == null) {
            stateCode = "MENU";
            detail = "Main Menu";
            dimension = "";
            rpcDetails = "In Main Menu";
            rpcState = "Minecraft " + MC_VERSION + " · Moon Client";
        } else {
            dimension = formatDimension(mc.world.getRegistryKey().getValue().getPath());
            ServerInfo sInfo = mc.getCurrentServerEntry();
            if (sInfo != null && sInfo.address != null && !sInfo.address.isBlank()) {
                String addr = sInfo.address.trim();
                if (addr.endsWith(":25565")) addr = addr.substring(0, addr.length() - 6);
                stateCode = "PLAYING_MP";
                detail = addr;
                rpcDetails = "Playing on " + addr;
                rpcState = "Minecraft " + MC_VERSION + " · Moon Client";
            } else {
                stateCode = "PLAYING_SP";
                detail = "Singleplayer";
                rpcDetails = "In Singleplayer";
                rpcState = "Minecraft " + MC_VERSION + " · " + dimension;
            }
        }

        String key = stateCode + "|" + detail + "|" + dimension;
        final boolean changed = !key.equals(lastKey);
        if (!changed && now - lastFileWriteMs < 5000L) return;
        lastKey = key;
        lastFileWriteMs = now;

        // Run both file sync and IPC update on single reusable background thread (zero main-thread stall)
        RPC_EXEC.execute(() -> {
            if (stopped) return;
            writeGameRpcJson(stateCode, detail, dimension, now);
            if (changed || !handshaked) {
                sendIpcUpdate(rpcDetails, rpcState);
            }
        });
    }

    public static void shutdown() {
        stopped = true;
        try {
            Path p = Path.of(System.getProperty("user.home"), ".moonlauncher", "game_rpc.json");
            Files.deleteIfExists(p);
        } catch (Throwable ignored) {}
        closePipe();
    }

    private static String formatDimension(String path) {
        if (path == null) return "Overworld";
        return switch (path) {
            case "the_nether" -> "The Nether";
            case "the_end" -> "The End";
            default -> "Overworld";
        };
    }

    private static void writeGameRpcJson(String state, String detail, String dimension, long ts) {
        try {
            Path dir = Path.of(System.getProperty("user.home"), ".moonlauncher");
            if (!Files.exists(dir)) Files.createDirectories(dir);
            JsonObject obj = new JsonObject();
            obj.addProperty("state", state);
            obj.addProperty("detail", detail);
            obj.addProperty("dimension", dimension);
            obj.addProperty("version", MC_VERSION);
            obj.addProperty("ts", ts);
            Path tmp = dir.resolve("game_rpc.json.tmp");
            Path target = dir.resolve("game_rpc.json");
            Files.writeString(tmp, obj.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {}
    }

    private static synchronized void sendIpcUpdate(String details, String state) {
        if (stopped) return;
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (!os.contains("win")) return;

        try {
            if (pipe == null) {
                for (int i = 0; i < 10; i++) {
                    try {
                        pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
                        handshaked = false;
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            if (pipe == null) return;

            if (!handshaked) {
                JsonObject hs = new JsonObject();
                hs.addProperty("v", 1);
                hs.addProperty("client_id", CLIENT_ID);
                writePacket(pipe, 0, hs.toString());
                String readyResp = readPacket(pipe);
                handshaked = true;
                System.out.println("[FluxDiscordRpc] Connected: " + (readyResp.length() > 80 ? readyResp.substring(0, 80) : readyResp));
            }

            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", "moon_logo");
            assets.addProperty("large_text", "Moon Client · Winter Edition");

            JsonObject timestamps = new JsonObject();
            timestamps.addProperty("start", START_TS_SECS);

            JsonObject btn = new JsonObject();
            btn.addProperty("label", "Join Discord");
            btn.addProperty("url", "https://discord.gg/uuM3wkPrfS");
            JsonArray buttons = new JsonArray();
            buttons.add(btn);

            JsonObject activity = new JsonObject();
            activity.addProperty("details", details);
            activity.addProperty("state", state);
            activity.add("timestamps", timestamps);
            activity.add("assets", assets);
            activity.add("buttons", buttons);

            JsonObject args = new JsonObject();
            args.addProperty("pid", ProcessHandle.current().pid());
            args.add("activity", activity);

            JsonObject frame = new JsonObject();
            frame.addProperty("cmd", "SET_ACTIVITY");
            frame.add("args", args);
            frame.addProperty("nonce", String.valueOf(System.nanoTime()));

            writePacket(pipe, 1, frame.toString());
            String resp = readPacket(pipe);
            if (resp.contains("\"ERROR\"")) {
                System.out.println("[FluxDiscordRpc] SET_ACTIVITY error: " + resp);
            }
        } catch (Throwable t) {
            System.out.println("[FluxDiscordRpc] IPC error: " + t.getMessage());
            closePipe();
        }
    }

    private static void writePacket(RandomAccessFile p, int op, String json) throws Exception {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op);
        buf.putInt(data.length);
        buf.put(data);
        p.write(buf.array());
    }

    private static String readPacket(RandomAccessFile p) throws Exception {
        byte[] hdr = new byte[8];
        p.readFully(hdr);
        int len = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN).getInt(4);
        if (len > 0 && len < 65536) {
            byte[] body = new byte[len];
            p.readFully(body);
            return new String(body, StandardCharsets.UTF_8);
        }
        return "";
    }

    private static synchronized void closePipe() {
        handshaked = false;
        if (pipe != null) {
            try {
                pipe.close();
            } catch (Throwable ignored) {}
            pipe = null;
        }
    }
}
