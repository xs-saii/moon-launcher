package com.fluxlauncher.mod.music;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clean, ToS-compliant music provider combining:
 * 1. Audius Open Music API (Global Trending, Search, & Urdu/Pakistani Discovery)
 * 2. Local Music Folders (%USERPROFILE%\Music + custom user folders) with ID3v2/v1 metadata & VBR probing
 * 3. Custom Songs (any local audio file or direct HTTP(S) audio URL + custom .lrc overrides)
 */
public final class FluxMusicService {
    private FluxMusicService() {}

    public static final class Mp3Metadata {
        public final String title;
        public final String artist;
        public final int durationSec;
        public final String embeddedLyrics;
        public final int id3HeaderSize;

        public Mp3Metadata(String title, String artist, int durationSec, String embeddedLyrics, int id3HeaderSize) {
            this.title = title != null ? title : "";
            this.artist = artist != null ? artist : "";
            this.durationSec = Math.max(0, durationSec);
            this.embeddedLyrics = embeddedLyrics != null ? embeddedLyrics : "";
            this.id3HeaderSize = Math.max(0, id3HeaderSize);
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final Set<String> AUDIO_EXTS = Set.of(".mp3", ".wav", ".ogg", ".flac", ".m4a", ".aac");
    private static volatile String cachedAudiusHost = null;
    private static volatile String cachedFfmpegPath = null;
    private static volatile boolean ffmpegLookedUp = false;
    private static final ConcurrentHashMap<String, Integer> LOCAL_DURATION_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Mp3Metadata> MP3_META_CACHE = new ConcurrentHashMap<>();

    public static String getAudiusHost() {
        if (cachedAudiusHost != null) return cachedAudiusHost;
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.audius.co"))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "MoonClient/3.0")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonObject obj = JsonParser.parseString(res.body()).getAsJsonObject();
                JsonArray data = obj.getAsJsonArray("data");
                if (data != null && !data.isEmpty()) {
                    cachedAudiusHost = data.get(0).getAsString();
                    return cachedAudiusHost;
                }
            }
        } catch (Throwable ignored) {}
        cachedAudiusHost = "https://discoveryprovider.audius.co";
        return cachedAudiusHost;
    }

    public static List<FluxMusicTrack> fetchAudiusTrending() {
        List<FluxMusicTrack> out = new ArrayList<>();
        try {
            String host = getAudiusHost();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(host + "/v1/tracks/trending?app_name=MoonClient&limit=20"))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "MoonClient/3.0")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                parseAudiusTracks(res.body(), host, out);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static List<FluxMusicTrack> searchAudius(String query) {
        return searchAudius(query, 20);
    }

    public static List<FluxMusicTrack> searchAudius(String query, int limit) {
        List<FluxMusicTrack> out = new ArrayList<>();
        if (query == null || query.isBlank()) return out;
        try {
            String host = getAudiusHost();
            String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(host + "/v1/tracks/search?query=" + encoded + "&app_name=MoonClient&limit=" + limit))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "MoonClient/3.0")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                parseAudiusTracks(res.body(), host, out);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void parseAudiusTracks(String json, String host, List<FluxMusicTrack> out) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray data = root.getAsJsonArray("data");
        if (data == null) return;
        for (JsonElement el : data) {
            if (!el.isJsonObject()) continue;
            JsonObject t = el.getAsJsonObject();
            String id = t.has("id") ? t.get("id").getAsString() : "";
            if (id.isEmpty()) continue;
            String title = t.has("title") && !t.get("title").isJsonNull() ? t.get("title").getAsString() : "Untitled";
            String artist = "Audius Artist";
            if (t.has("user") && t.get("user").isJsonObject()) {
                JsonObject u = t.getAsJsonObject("user");
                if (u.has("name") && !u.get("name").isJsonNull()) {
                    artist = u.get("name").getAsString();
                }
            }
            if (t.has("is_streamable") && !t.get("is_streamable").isJsonNull() && !t.get("is_streamable").getAsBoolean()) {
                continue;
            }
            int dur = t.has("duration") && !t.get("duration").isJsonNull() ? t.get("duration").getAsInt() : 0;
            if (dur < 20 || dur > 3600) continue;
            String streamUrl = "";
            if (t.has("stream") && t.get("stream").isJsonObject()) {
                JsonObject st = t.getAsJsonObject("stream");
                if (st.has("url") && !st.get("url").isJsonNull()) {
                    streamUrl = st.get("url").getAsString();
                }
            }
            if (streamUrl.isEmpty()) {
                streamUrl = host + "/v1/tracks/" + id + "/stream?app_name=MoonClient";
            }
            String permalink = t.has("permalink") && !t.get("permalink").isJsonNull()
                    ? "https://audius.co" + t.get("permalink").getAsString()
                    : "";
            String thumb = "";
            if (t.has("artwork") && t.get("artwork").isJsonObject()) {
                JsonObject art = t.getAsJsonObject("artwork");
                if (art.has("150x150") && !art.get("150x150").isJsonNull()) {
                    thumb = art.get("150x150").getAsString();
                } else if (art.has("480x480") && !art.get("480x480").isJsonNull()) {
                    thumb = art.get("480x480").getAsString();
                }
            }
            out.add(new FluxMusicTrack(id, title, artist, FluxMusicTrack.Source.AUDIUS, streamUrl, permalink, dur, thumb));
        }
    }

    public static List<FluxMusicTrack> scanLocalMusic(String query) {
        Map<String, FluxMusicTrack> dedup = new LinkedHashMap<>();
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        List<Path> dirs = new ArrayList<>();
        dirs.add(Path.of(System.getProperty("user.home"), "Music"));
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg != null && cfg.music != null && cfg.music.customFolders != null) {
            for (String f : cfg.music.customFolders) {
                if (f != null && !f.isBlank()) dirs.add(Path.of(f.trim()));
            }
        }
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (var stream = Files.walk(dir, 3)) {
                stream.filter(Files::isRegularFile).forEach(p -> {
                    if (dedup.size() >= 120) return;
                    String name = p.getFileName().toString();
                    int dot = name.lastIndexOf('.');
                    if (dot < 0) return;
                    String ext = name.substring(dot).toLowerCase(Locale.ROOT);
                    if (!AUDIO_EXTS.contains(ext)) return;
                    String base = name.substring(0, dot);
                    String absPath = p.toAbsolutePath().toString();

                    String title = base;
                    String artist = "Local Music";
                    Mp3Metadata meta = ext.equals(".mp3") ? readMp3Metadata(absPath) : null;
                    if (meta != null) {
                        if (!meta.title.isBlank()) title = meta.title;
                        if (!meta.artist.isBlank()) artist = meta.artist;
                    }
                    if (!q.isEmpty()) {
                        String hay = (base + " " + title + " " + artist).toLowerCase(Locale.ROOT);
                        if (!hay.contains(q)) return;
                    }
                    int dur = meta != null && meta.durationSec > 0 ? meta.durationSec : probeDurationFast(absPath);
                    dedup.putIfAbsent(absPath.toLowerCase(Locale.ROOT), new FluxMusicTrack(
                            absPath,
                            title,
                            artist,
                            FluxMusicTrack.Source.LOCAL,
                            absPath,
                            "",
                            dur,
                            ""
                    ));
                });
            } catch (Throwable ignored) {}
        }
        return new ArrayList<>(dedup.values());
    }

    public static List<FluxMusicTrack> getCustomTracks(String query) {
        List<FluxMusicTrack> out = new ArrayList<>();
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg == null || cfg.music == null || cfg.music.customTracks == null) return out;
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        for (FluxConfig.CustomTrackConfig ct : cfg.music.customTracks) {
            if (ct == null || ct.source == null || ct.source.isBlank()) continue;
            String title = ct.title != null && !ct.title.isBlank() ? ct.title : ct.source;
            String artist = ct.artist != null && !ct.artist.isBlank() ? ct.artist : "Custom Track";
            if (!q.isEmpty()) {
                String hay = (title + " " + artist + " " + ct.source).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            int dur = ct.durationSec;
            if (dur <= 0 && !isHttpUrl(ct.source)) {
                dur = probeDurationFast(ct.source);
                if (dur > 0) ct.durationSec = dur;
            }
            String id = ct.id != null && !ct.id.isBlank() ? ct.id : ct.source;
            out.add(new FluxMusicTrack(
                    id, title, artist, FluxMusicTrack.Source.CUSTOM,
                    ct.source, "", dur, "", ct.lrcPath != null ? ct.lrcPath : ""
            ));
        }
        return out;
    }

    public static FluxMusicTrack addCustomFileTrack(File file) {
        if (file == null || !file.isFile()) return null;
        String absPath = file.getAbsolutePath();
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";

        String title = base;
        String artist = "Custom Song";
        Mp3Metadata meta = ext.equals(".mp3") ? readMp3Metadata(absPath) : null;
        if (meta != null) {
            if (!meta.title.isBlank()) title = meta.title;
            if (!meta.artist.isBlank()) artist = meta.artist;
        }
        int dur = meta != null && meta.durationSec > 0 ? meta.durationSec : probeDurationSec(absPath);

        // Look for sidecar .lrc next to file
        String sidecarLrc = "";
        if (dot > 0) {
            Path cand = Path.of(absPath.substring(0, absPath.lastIndexOf('.')) + ".lrc");
            if (Files.isRegularFile(cand)) sidecarLrc = cand.toString();
        }

        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.music.customTracks == null) cfg.music.customTracks = new ArrayList<>();
        for (FluxConfig.CustomTrackConfig existing : cfg.music.customTracks) {
            if (existing != null && absPath.equalsIgnoreCase(existing.source)) {
                return new FluxMusicTrack(existing.id, existing.title, existing.artist,
                        FluxMusicTrack.Source.CUSTOM, existing.source, "", existing.durationSec, "", existing.lrcPath);
            }
        }
        FluxConfig.CustomTrackConfig added = new FluxConfig.CustomTrackConfig(absPath, title, artist, absPath, sidecarLrc, dur);
        cfg.music.customTracks.add(0, added);
        FluxConfigManager.save();
        return new FluxMusicTrack(added.id, added.title, added.artist, FluxMusicTrack.Source.CUSTOM,
                added.source, "", added.durationSec, "", added.lrcPath);
    }

    public static FluxMusicTrack addCustomUrlTrack(String rawUrl, String titleOverride, String artistOverride) {
        if (rawUrl == null) return null;
        String url = rawUrl.trim();
        if (!isHttpUrl(url)) return null;
        String title = titleOverride != null ? titleOverride.trim() : "";
        if (title.isEmpty()) {
            try {
                String path = URI.create(url).getPath();
                if (path != null && !path.isBlank()) {
                    String seg = path.substring(path.lastIndexOf('/') + 1);
                    int dot = seg.lastIndexOf('.');
                    title = java.net.URLDecoder.decode(dot > 0 ? seg.substring(0, dot) : seg, StandardCharsets.UTF_8);
                }
            } catch (Throwable ignored) {}
            if (title.isEmpty()) title = "Custom Stream";
        }
        String artist = (artistOverride != null && !artistOverride.isBlank()) ? artistOverride.trim() : "Custom URL";

        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.music.customTracks == null) cfg.music.customTracks = new ArrayList<>();
        for (FluxConfig.CustomTrackConfig existing : cfg.music.customTracks) {
            if (existing != null && url.equalsIgnoreCase(existing.source)) {
                return new FluxMusicTrack(existing.id, existing.title, existing.artist,
                        FluxMusicTrack.Source.CUSTOM, existing.source, "", existing.durationSec, "", existing.lrcPath);
            }
        }
        FluxConfig.CustomTrackConfig added = new FluxConfig.CustomTrackConfig(url, title, artist, url, "", 0);
        cfg.music.customTracks.add(0, added);
        FluxConfigManager.save();
        return new FluxMusicTrack(added.id, added.title, added.artist, FluxMusicTrack.Source.CUSTOM,
                added.source, "", 0, "", "");
    }

    public static void addCustomFolder(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.music.customFolders == null) cfg.music.customFolders = new ArrayList<>();
        String abs = dir.getAbsolutePath();
        for (String existing : cfg.music.customFolders) {
            if (abs.equalsIgnoreCase(existing)) return;
        }
        cfg.music.customFolders.add(abs);
        FluxConfigManager.save();
    }

    public static boolean removeCustomTrack(String trackId) {
        if (trackId == null || trackId.isBlank()) return false;
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.music.customTracks == null) return false;
        boolean removed = cfg.music.customTracks.removeIf(t -> t != null && (trackId.equals(t.id) || trackId.equals(t.source)));
        if (removed) FluxConfigManager.save();
        return removed;
    }

    public static void attachLyricsFile(FluxMusicTrack track, File lrcFile) {
        if (track == null || lrcFile == null || !lrcFile.isFile()) return;
        String lrcPath = lrcFile.getAbsolutePath();
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.music.trackLyricsOverrides == null) cfg.music.trackLyricsOverrides = new LinkedHashMap<>();
        cfg.music.trackLyricsOverrides.put(track.source.name() + ":" + track.id, lrcPath);
        if (track.source == FluxMusicTrack.Source.CUSTOM && cfg.music.customTracks != null) {
            for (FluxConfig.CustomTrackConfig ct : cfg.music.customTracks) {
                if (ct != null && (track.id.equals(ct.id) || track.streamUrl.equals(ct.source))) {
                    ct.lrcPath = lrcPath;
                }
            }
        }
        FluxConfigManager.save();
        FluxLyricsService.reloadForTrackAsync(track);
    }

    public static boolean isHttpUrl(String s) {
        if (s == null) return false;
        String low = s.trim().toLowerCase(Locale.ROOT);
        return low.startsWith("http://") || low.startsWith("https://");
    }

    public static List<String> resolveAudiusStreamUrls(String trackId, String fallbackUrl) {
        List<String> urls = new ArrayList<>();
        if (trackId != null && !trackId.isBlank()) {
            try {
                String host = getAudiusHost();
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(host + "/v1/tracks/" + URLEncoder.encode(trackId, StandardCharsets.UTF_8) + "?app_name=MoonClient"))
                        .timeout(Duration.ofSeconds(8))
                        .header("User-Agent", "MoonClient/3.0")
                        .GET()
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                    JsonObject data = root.has("data") && root.get("data").isJsonObject() ? root.getAsJsonObject("data") : null;
                    if (data != null && data.has("stream") && data.get("stream").isJsonObject()) {
                        JsonObject st = data.getAsJsonObject("stream");
                        String primary = st.has("url") && !st.get("url").isJsonNull() ? st.get("url").getAsString() : "";
                        if (!primary.isEmpty()) {
                            urls.add(primary);
                            if (st.has("mirrors") && st.get("mirrors").isJsonArray()) {
                                URI primaryUri = URI.create(primary);
                                String pathAndQuery = primaryUri.getRawPath()
                                        + (primaryUri.getRawQuery() != null ? "?" + primaryUri.getRawQuery() : "");
                                for (JsonElement m : st.getAsJsonArray("mirrors")) {
                                    if (m.isJsonPrimitive()) {
                                        String base = m.getAsString().replaceAll("/+$", "");
                                        urls.add(base + pathAndQuery);
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (fallbackUrl != null && !fallbackUrl.isBlank() && !urls.contains(fallbackUrl)) {
            urls.add(fallbackUrl);
        }
        return urls;
    }

    public static InputStream openAudioStream(String streamUrl) throws java.io.IOException {
        if (streamUrl == null || streamUrl.isBlank()) {
            throw new java.io.IOException("Empty stream URL");
        }
        if (isHttpUrl(streamUrl)) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(streamUrl))
                    .header("User-Agent", "MoonClient/3.0")
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            try {
                HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                    resp.body().close();
                    throw new java.io.IOException("HTTP " + resp.statusCode());
                }
                return resp.body();
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException("Interrupted", ie);
            }
        }
        return Files.newInputStream(Path.of(streamUrl));
    }

    public static Mp3Metadata readMp3Metadata(String filePath) {
        if (filePath == null || filePath.isBlank() || isHttpUrl(filePath)) return null;
        Mp3Metadata cached = MP3_META_CACHE.get(filePath);
        if (cached != null) return cached;
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) return null;

        String title = "";
        String artist = "";
        String uslt = "";
        int tagLenSec = 0;
        int id3Size = 0;

        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            long fileLen = raf.length();
            if (fileLen >= 10) {
                byte[] hdr = new byte[10];
                raf.readFully(hdr);
                if (hdr[0] == 'I' && hdr[1] == 'D' && hdr[2] == '3') {
                    int major = hdr[3] & 0xFF;
                    int flags = hdr[5] & 0xFF;
                    int tagBodySize = synchsafe(hdr[6], hdr[7], hdr[8], hdr[9]);
                    id3Size = 10 + tagBodySize + ((flags & 0x10) != 0 ? 10 : 0);
                    int readLimit = (int) Math.min(tagBodySize, Math.min(512 * 1024, fileLen - 10));
                    if (readLimit > 0) {
                        byte[] body = new byte[readLimit];
                        raf.readFully(body);
                        int pos = 0;
                        if (major >= 3 && (flags & 0x40) != 0 && body.length >= 4) {
                            int extSize = major == 4 ? synchsafe(body[0], body[1], body[2], body[3]) : bigEndianInt(body, 0);
                            pos += Math.max(0, extSize);
                        }
                        if (major == 2) {
                            while (pos + 6 <= body.length) {
                                if (body[pos] == 0) break;
                                String fid = new String(body, pos, 3, StandardCharsets.ISO_8859_1);
                                int fsize = ((body[pos + 3] & 0xFF) << 16) | ((body[pos + 4] & 0xFF) << 8) | (body[pos + 5] & 0xFF);
                                pos += 6;
                                if (fsize <= 0 || pos + fsize > body.length) break;
                                if ("TT2".equals(fid) && title.isEmpty()) title = decodeId3Text(body, pos, fsize);
                                else if ("TP1".equals(fid) && artist.isEmpty()) artist = decodeId3Text(body, pos, fsize);
                                else if ("ULT".equals(fid) && uslt.isEmpty()) uslt = decodeId3Lyrics(body, pos, fsize);
                                pos += fsize;
                            }
                        } else if (major == 3 || major == 4) {
                            while (pos + 10 <= body.length) {
                                if (body[pos] == 0) break;
                                String fid = new String(body, pos, 4, StandardCharsets.ISO_8859_1);
                                int fsize = major == 4
                                        ? synchsafe(body[pos + 4], body[pos + 5], body[pos + 6], body[pos + 7])
                                        : bigEndianInt(body, pos + 4);
                                pos += 10;
                                if (fsize <= 0 || pos + fsize > body.length) break;
                                if ("TIT2".equals(fid) && title.isEmpty()) title = decodeId3Text(body, pos, fsize);
                                else if ("TPE1".equals(fid) && artist.isEmpty()) artist = decodeId3Text(body, pos, fsize);
                                else if ("USLT".equals(fid) && uslt.isEmpty()) uslt = decodeId3Lyrics(body, pos, fsize);
                                else if ("TLEN".equals(fid) && tagLenSec <= 0) {
                                    String tlen = decodeId3Text(body, pos, fsize).replaceAll("[^0-9]", "");
                                    if (!tlen.isEmpty()) {
                                        try { tagLenSec = (int) Math.round(Long.parseLong(tlen) / 1000.0); } catch (Throwable ignored) {}
                                    }
                                }
                                pos += fsize;
                            }
                        }
                    }
                }
            }
            // ID3v1 fallback at tail of file
            if ((title.isEmpty() || artist.isEmpty()) && fileLen >= 128) {
                raf.seek(fileLen - 128);
                byte[] tail = new byte[128];
                raf.readFully(tail);
                if (tail[0] == 'T' && tail[1] == 'A' && tail[2] == 'G') {
                    if (title.isEmpty()) title = new String(tail, 3, 30, StandardCharsets.ISO_8859_1).replace("\0", "").trim();
                    if (artist.isEmpty()) artist = new String(tail, 33, 30, StandardCharsets.ISO_8859_1).replace("\0", "").trim();
                }
            }
        } catch (Throwable ignored) {}

        int probedDur = tagLenSec > 0 ? tagLenSec : probeMp3DurationWithOffset(path, id3Size);
        Mp3Metadata meta = new Mp3Metadata(title, artist, probedDur, uslt, id3Size);
        MP3_META_CACHE.put(filePath, meta);
        if (probedDur > 0) LOCAL_DURATION_CACHE.put(filePath, probedDur);
        return meta;
    }

    private static int synchsafe(byte b0, byte b1, byte b2, byte b3) {
        return ((b0 & 0x7F) << 21) | ((b1 & 0x7F) << 14) | ((b2 & 0x7F) << 7) | (b3 & 0x7F);
    }

    private static int bigEndianInt(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static String decodeId3Text(byte[] b, int off, int len) {
        if (len <= 1) return "";
        int enc = b[off] & 0xFF;
        return decodeStringByEnc(b, off + 1, len - 1, enc).replace("\0", "").trim();
    }

    private static String decodeId3Lyrics(byte[] b, int off, int len) {
        if (len <= 5) return "";
        int enc = b[off] & 0xFF;
        // Skip 1 byte encoding + 3 byte language code
        int pos = off + 4;
        int end = off + len;
        // Skip null-terminated content descriptor
        if (enc == 1 || enc == 2) {
            while (pos + 1 < end && !(b[pos] == 0 && b[pos + 1] == 0)) pos += 2;
            pos += 2;
        } else {
            while (pos < end && b[pos] != 0) pos++;
            pos += 1;
        }
        if (pos >= end) return "";
        return decodeStringByEnc(b, pos, end - pos, enc).replace("\0", "").trim();
    }

    private static String decodeStringByEnc(byte[] b, int off, int len, int enc) {
        if (len <= 0) return "";
        Charset cs = switch (enc) {
            case 1 -> StandardCharsets.UTF_16;
            case 2 -> StandardCharsets.UTF_16BE;
            case 3 -> StandardCharsets.UTF_8;
            default -> StandardCharsets.ISO_8859_1;
        };
        return new String(b, off, len, cs);
    }

    private static int probeMp3DurationWithOffset(Path path, int id3Size) {
        try {
            long fileSize = Files.size(path);
            long audioBytes = Math.max(0L, fileSize - id3Size);
            try (var raf = new RandomAccessFile(path.toFile(), "r")) {
                if (id3Size > 0 && id3Size < fileSize) raf.seek(id3Size);
                byte[] probe = new byte[(int) Math.min(4096, Math.max(0, fileSize - id3Size))];
                raf.readFully(probe);
                int xingIdx = indexOfAscii(probe, "Xing");
                if (xingIdx < 0) xingIdx = indexOfAscii(probe, "Info");
                if (xingIdx >= 0 && xingIdx + 12 <= probe.length) {
                    int flags = bigEndianInt(probe, xingIdx + 4);
                    if ((flags & 1) != 0) {
                        long vbrFrames = bigEndianInt(probe, xingIdx + 8) & 0xFFFFFFFFL;
                        if (vbrFrames > 0) {
                            try (var in = new java.io.BufferedInputStream(Files.newInputStream(path), 32768)) {
                                if (id3Size > 0) in.skipNBytes(id3Size);
                                javazoom.jl.decoder.Bitstream bs = new javazoom.jl.decoder.Bitstream(in);
                                javazoom.jl.decoder.Header h = bs.readFrame();
                                if (h != null) {
                                    int sec = Math.max(0, Math.round((vbrFrames * h.ms_per_frame()) / 1000.0f));
                                    bs.closeFrame();
                                    try { bs.close(); } catch (Throwable ignored) {}
                                    if (sec > 0) return sec;
                                }
                            }
                        }
                    }
                }
            }
            try (var in = new java.io.BufferedInputStream(Files.newInputStream(path), 65536)) {
                if (id3Size > 0) in.skipNBytes(id3Size);
                javazoom.jl.decoder.Bitstream bs = new javazoom.jl.decoder.Bitstream(in);
                javazoom.jl.decoder.Header h = bs.readFrame();
                if (h != null) {
                    int totalMs = Math.round(h.total_ms((int) Math.min(Integer.MAX_VALUE, audioBytes)));
                    bs.closeFrame();
                    try { bs.close(); } catch (Throwable ignored) {}
                    return Math.max(0, Math.round(totalMs / 1000.0f));
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int indexOfAscii(byte[] buf, String tag) {
        byte[] t = tag.getBytes(StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i <= buf.length - t.length; i++) {
            for (int j = 0; j < t.length; j++) {
                if (buf[i + j] != t[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    public static int probeDurationFast(String filePath) {
        if (filePath == null || filePath.isBlank() || isHttpUrl(filePath)) return 0;
        Integer cached = LOCAL_DURATION_CACHE.get(filePath);
        if (cached != null && cached > 0) return cached;
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) return 0;

        String lower = filePath.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mp3")) {
            Mp3Metadata meta = readMp3Metadata(filePath);
            if (meta != null && meta.durationSec > 0) {
                LOCAL_DURATION_CACHE.put(filePath, meta.durationSec);
                return meta.durationSec;
            }
        } else if (lower.endsWith(".wav") || lower.endsWith(".aiff") || lower.endsWith(".au")) {
            try (var in = new java.io.BufferedInputStream(Files.newInputStream(path), 32768);
                 var ais = javax.sound.sampled.AudioSystem.getAudioInputStream(in)) {
                long frames = ais.getFrameLength();
                float rate = ais.getFormat().getFrameRate();
                if (frames > 0 && rate > 0) {
                    int sec = Math.max(1, Math.round(frames / rate));
                    LOCAL_DURATION_CACHE.put(filePath, sec);
                    return sec;
                }
            } catch (Throwable ignored) {}
        }
        return 0;
    }

    public static int probeDurationSec(String filePath) {
        int fast = probeDurationFast(filePath);
        if (fast > 0) return fast;
        if (filePath == null || filePath.isBlank() || isHttpUrl(filePath)) return 0;
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) return 0;

        String ffmpeg = findFfmpeg();
        if (ffmpeg == null) return 0;
        try {
            ProcessBuilder pb = new ProcessBuilder(ffmpeg, "-i", filePath);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String output;
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                output = sb.toString();
            }
            p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            p.destroyForcibly();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("Duration:\\s*(\\d{2}):(\\d{2}):(\\d{2})").matcher(output);
            if (m.find()) {
                int h = Integer.parseInt(m.group(1));
                int min = Integer.parseInt(m.group(2));
                int sec = Integer.parseInt(m.group(3));
                int total = h * 3600 + min * 60 + sec;
                if (total > 0) {
                    LOCAL_DURATION_CACHE.put(filePath, total);
                    return total;
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    public static String findFfmpeg() {
        if (cachedFfmpegPath != null && Files.exists(Path.of(cachedFfmpegPath))) {
            return cachedFfmpegPath;
        }
        if (ffmpegLookedUp) return null;
        ffmpegLookedUp = true;
        String onPath = findOnPath("ffmpeg.exe");
        if (onPath != null) {
            cachedFfmpegPath = onPath;
            return onPath;
        }
        Path localBin = getBinDir().resolve("ffmpeg.exe");
        if (Files.isRegularFile(localBin)) {
            cachedFfmpegPath = localBin.toString();
            return cachedFfmpegPath;
        }
        try {
            String localApp = System.getenv("LOCALAPPDATA");
            if (localApp != null) {
                Path winget = Path.of(localApp, "Microsoft", "WinGet", "Packages");
                if (Files.isDirectory(winget)) {
                    try (var stream = Files.walk(winget, 4)) {
                        var found = stream.filter(p -> p.getFileName().toString().equalsIgnoreCase("ffmpeg.exe")).findFirst();
                        if (found.isPresent()) {
                            cachedFfmpegPath = found.get().toString();
                            return cachedFfmpegPath;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Path getBinDir() {
        String localApp = System.getenv("LOCALAPPDATA");
        if (localApp == null || localApp.isBlank()) {
            localApp = System.getProperty("user.home");
        }
        return Path.of(localApp, "FluxLauncher", "bin");
    }

    private static String findOnPath(String exeName) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(File.pathSeparator)) {
            if (dir == null || dir.isBlank()) continue;
            Path candidate = Path.of(dir.trim(), exeName);
            if (Files.isRegularFile(candidate)) {
                return candidate.toString();
            }
        }
        return null;
    }
}
