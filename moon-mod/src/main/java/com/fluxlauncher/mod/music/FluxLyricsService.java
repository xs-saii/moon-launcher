package com.fluxlauncher.mod.music;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.InflaterInputStream;

/**
 * Multi-Engine High-Precision Synced Lyrics Engine:
 * Runs KuGou KRC (millisecond syllable/word sync), NetEase YRC/LRC, and LRCLIB concurrently,
 * picking the highest-precision duration-matched source, while checking local sidecar & ID3 tags first.
 */
public final class FluxLyricsService {
    private FluxLyricsService() {}

    public static final class LyricWord {
        public final long timeMs;
        public final long endMs;
        public final String text;

        public LyricWord(long timeMs, long endMs, String text) {
            this.timeMs = Math.max(0L, timeMs);
            this.endMs = Math.max(this.timeMs + 1L, endMs);
            this.text = text != null ? text : "";
        }
    }

    public static final class LyricLine {
        public final long timeMs;
        public final long endMs;
        public final String text;
        public final List<LyricWord> words;
        public final boolean rtl;
        public final boolean wordTimed;

        public LyricLine(long timeMs, String text) {
            this(timeMs, 0L, text, Collections.emptyList());
        }

        public LyricLine(long timeMs, String text, List<LyricWord> words) {
            this(timeMs, 0L, text, words);
        }

        public LyricLine(long timeMs, long endMs, String text, List<LyricWord> words) {
            this.timeMs = Math.max(0L, timeMs);
            this.endMs = Math.max(0L, endMs);
            this.text = text != null ? text : "";
            this.words = words != null ? words : Collections.emptyList();
            this.rtl = FluxUrduText.containsRtlScript(this.text);
            this.wordTimed = !this.words.isEmpty();
        }
    }

    public static final class LyricResult {
        public final List<LyricLine> lines;
        public final boolean synced;
        public final boolean wordLevel;
        public final String provider;

        public LyricResult(List<LyricLine> lines, boolean synced) {
            this(lines, synced, false, "");
        }

        public LyricResult(List<LyricLine> lines, boolean synced, boolean wordLevel, String provider) {
            this.lines = lines != null ? lines : Collections.emptyList();
            this.synced = synced;
            this.wordLevel = wordLevel;
            this.provider = provider != null ? provider : "";
        }
    }

    private static final class ScoredCandidate {
        final LyricResult result;
        final double score;

        ScoredCandidate(LyricResult result, double score) {
            this.result = result;
            this.score = score;
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final ExecutorService EXEC = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "FluxMusic-Lyrics");
        t.setDaemon(true);
        return t;
    });

    private static final byte[] KRC_XOR_KEY = new byte[]{
            64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, (byte) 206, (byte) 210, 110, 105
    };

    private static final Pattern LRC_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern WORD_TAG = Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern KRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)\\](.*)$");
    private static final Pattern KRC_WORD = Pattern.compile("<(\\d+),(\\d+),\\d+>([^<]*)");
    private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)\\](.*)$");
    private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+),\\d+\\)([^\\(]*)");
    private static final Pattern OFFSET_TAG = Pattern.compile("(?i)\\[offset:([+-]?\\d+)\\]");
    private static final Pattern SRT_TIME = Pattern.compile("(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})");
    private static final Pattern CREDIT_LINE = Pattern.compile("(?i)^(?:\\s*(?:作词|作曲|编曲|制作人?|混音|母带|歌词|lyrics?\\s*by|composed\\s*by|written\\s*by|produced\\s*by|arranged\\s*by|music\\s*by)\\s*[:：]|\\s*(?:lyricist|composer)\\s*[:：]).*$");
    private static final Pattern CLEAN_PAREN = Pattern.compile("\\s*[\\(\\[][^\\)\\]]*(?:official|lyrics?|audio|video|hd|4k|hq|ncs|remix|flip|bootleg|visualizer|explicit|clean|slowed|reverb|bass|prod\\.?|ft\\.?|feat\\.?|kbps|320|128|y2mate)[^\\)\\]]*[\\)\\]]", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLEAN_BRACKET_ANY = Pattern.compile("\\s*\\[[^\\]]+\\]");
    private static final Pattern CLEAN_NOISE_WORDS = Pattern.compile("(?i)\\b(?:official\\s*(?:music\\s*)?(?:video|audio)|lyric\\s*video|lyrics?|full\\s*song|hd\\s*video|4k|hq|320\\s*kbps|128\\s*kbps|256\\s*kbps|audio\\s*only|mp3)\\b");
    private static final Pattern CLEAN_FEAT = Pattern.compile("(?i)\\s*(?:ft\\.?|feat\\.?|featuring)\\s+.*$");
    private static final Pattern TRACK_NUM_PREFIX = Pattern.compile("^\\s*\\d{1,3}\\s*(?:\\.|-)\\s+");

    private static final Map<String, LyricResult> CACHE = new ConcurrentHashMap<>();
    private static volatile String activeKey = "";
    private static volatile LyricResult activeResult = null;
    private static volatile boolean loading = false;

    public static void loadForTrackAsync(FluxMusicTrack track) {
        loadForTrackAsync(track, false);
    }

    public static void reloadForTrackAsync(FluxMusicTrack track) {
        loadForTrackAsync(track, true);
    }

    private static void loadForTrackAsync(FluxMusicTrack track, boolean forceReload) {
        if (track == null) {
            activeKey = "";
            activeResult = null;
            loading = false;
            return;
        }
        String key = track.source.name() + ":" + track.id;
        activeKey = key;
        if (forceReload) {
            CACHE.remove(key);
        } else {
            LyricResult cached = CACHE.get(key);
            if (cached != null) {
                activeResult = cached;
                loading = false;
                return;
            }
        }
        activeResult = null;
        loading = true;
        EXEC.submit(() -> {
            LyricResult res = fetchLyrics(track);
            CACHE.put(key, res);
            if (key.equals(activeKey)) {
                activeResult = res;
                loading = false;
            }
        });
    }

    public static LyricResult getActiveResult() {
        return activeResult;
    }

    public static boolean isLoading() {
        return loading;
    }

    public static int findActiveLineIndex(List<LyricLine> lines, long elapsedMs) {
        if (lines == null || lines.isEmpty()) return -1;
        int lo = 0;
        int hi = lines.size() - 1;
        int best = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMs <= elapsedMs) {
                best = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        if (best < 0) return -1;
        LyricLine active = lines.get(best);
        if (active.text.isBlank()) return -1;
        long effectiveEnd = effectiveEndMs(lines, best, 0L);
        if (elapsedMs >= effectiveEnd) return -1;
        return best;
    }

    public static long effectiveEndMs(List<LyricLine> lines, int lineIdx, long trackDurationMs) {
        if (lines == null || lineIdx < 0 || lineIdx >= lines.size()) return 0L;
        LyricLine line = lines.get(lineIdx);
        if (line.endMs > line.timeMs) {
            if (lineIdx + 1 < lines.size()) {
                return Math.min(line.endMs, Math.max(line.timeMs + 200L, lines.get(lineIdx + 1).timeMs));
            }
            return line.endMs;
        }
        long t0 = line.timeMs;
        long nextMs = (lineIdx + 1 < lines.size()) ? lines.get(lineIdx + 1).timeMs : -1L;
        if (nextMs > t0 && (nextMs - t0) <= 6500L) {
            return nextMs;
        }
        long vocalEst = estimateVocalWindowMs(line);
        long end = t0 + vocalEst;
        if (nextMs > t0) end = Math.min(end, nextMs);
        else if (trackDurationMs > t0) end = Math.min(end, trackDurationMs);
        return Math.max(t0 + 400L, end);
    }

    private static long estimateVocalWindowMs(LyricLine line) {
        if (line.words != null && !line.words.isEmpty()) {
            long lastWordEnd = line.words.get(line.words.size() - 1).endMs;
            if (lastWordEnd > line.timeMs) {
                return Math.max(1200L, Math.min(6800L, (lastWordEnd - line.timeMs) + 320L));
            }
        }
        String t = line.text != null ? line.text.trim() : "";
        if (t.isEmpty()) return 0L;
        int tokens = t.split("\\s+").length;
        return Math.max(2200L, Math.min(6000L, tokens * 480L + 750L));
    }

    public static List<LyricWord> resolveLineWords(List<LyricLine> lines, int lineIdx, long trackDurationMs) {
        if (lines == null || lineIdx < 0 || lineIdx >= lines.size()) return Collections.emptyList();
        LyricLine line = lines.get(lineIdx);
        if (line.words != null && !line.words.isEmpty()) {
            return line.words;
        }
        String text = line.text != null ? line.text.trim() : "";
        if (text.isEmpty()) return Collections.emptyList();

        String[] tokens = text.split("\\s+");
        if (tokens.length == 0) return Collections.emptyList();

        long t0 = line.timeMs;
        long tEnd = effectiveEndMs(lines, lineIdx, trackDurationMs);
        long rawSpan = Math.max(400L, tEnd - t0);
        // Natural singing cadence finishes before breath gaps between line-level LRC bars
        long vocalCap = Math.max(1150L, Math.min(Math.round(rawSpan * 0.78f), tokens.length * 420L + 520L));
        long activeSpan = rawSpan > 1600L ? vocalCap : rawSpan;

        int[] weights = new int[tokens.length];
        int totalWeight = 0;
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            int w = Math.max(1, tok.replaceAll("[^\\p{L}\\p{N}]", "").length());
            if (tok.endsWith(",") || tok.endsWith(";") || tok.endsWith(".") || tok.endsWith("!") || tok.endsWith("?")
                    || tok.endsWith("\u060C") || tok.endsWith("\u061F")) {
                w += 1;
            }
            weights[i] = w;
            totalWeight += w;
        }
        totalWeight = Math.max(1, totalWeight);

        List<LyricWord> out = new ArrayList<>(tokens.length);
        long accWeight = 0;
        for (int i = 0; i < tokens.length; i++) {
            long start = t0 + (activeSpan * accWeight) / totalWeight;
            accWeight += weights[i];
            long end = (i == tokens.length - 1)
                    ? t0 + activeSpan
                    : t0 + (activeSpan * accWeight) / totalWeight;
            out.add(new LyricWord(start, Math.max(start + 1L, end), tokens[i]));
        }
        return out;
    }

    public static int findActiveWordIndex(List<LyricWord> words, long elapsedMs) {
        if (words == null || words.isEmpty()) return -1;
        if (elapsedMs < words.get(0).timeMs) return 0;
        int best = 0;
        for (int i = 0; i < words.size(); i++) {
            if (elapsedMs >= words.get(i).timeMs) {
                best = i;
            } else {
                break;
            }
        }
        return best;
    }

    private static LyricResult fetchLyrics(FluxMusicTrack track) {
        // 0. User-configured LRC override (works for LOCAL, CUSTOM, or AUDIUS)
        String key = track.source.name() + ":" + track.id;
        FluxConfig cfg = FluxConfigManager.get();
        String overridePath = track.lrcPath;
        if ((overridePath == null || overridePath.isBlank())
                && cfg != null && cfg.music != null && cfg.music.trackLyricsOverrides != null) {
            overridePath = cfg.music.trackLyricsOverrides.get(key);
        }
        if (overridePath != null && !overridePath.isBlank()) {
            LyricResult fromOverride = loadLyricsFromFile(Path.of(overridePath), track.durationSec);
            if (fromOverride != null && !fromOverride.lines.isEmpty()) return fromOverride;
        }

        // 1. Local sidecar files & embedded ID3v2 USLT lyrics
        if (!FluxMusicService.isHttpUrl(track.streamUrl) && !track.streamUrl.isBlank()) {
            LyricResult sidecar = findSidecarLyrics(Path.of(track.streamUrl), track, track.durationSec);
            if (sidecar != null && !sidecar.lines.isEmpty() && sidecar.synced) return sidecar;

            if (track.streamUrl.toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                FluxMusicService.Mp3Metadata meta = FluxMusicService.readMp3Metadata(track.streamUrl);
                if (meta != null && !meta.embeddedLyrics.isBlank()) {
                    LyricResult embedded = parseGenericLyricsText(meta.embeddedLyrics, track.durationSec, "ID3");
                    if (embedded != null && !embedded.lines.isEmpty() && embedded.synced) return embedded;
                }
            }
        }

        // 2. Build clean canonical search metadata (handles spammy ID3 artists like "LatinHype" on "Sia - Snowman")
        String rawTitle = track.rawTitle != null && !track.rawTitle.isBlank() ? track.rawTitle : track.title;
        String rawArtist = track.rawArtist != null && !track.rawArtist.isBlank() ? track.rawArtist : track.artist;
        boolean genericArtist = rawArtist.equalsIgnoreCase("Local Music")
                || rawArtist.equalsIgnoreCase("Custom Song")
                || rawArtist.equalsIgnoreCase("Custom Track")
                || rawArtist.equalsIgnoreCase("Custom URL")
                || rawArtist.equalsIgnoreCase("Audius Artist")
                || rawArtist.equalsIgnoreCase("Unknown Artist");

        String cleanedTitle = normalizeQuerySegment(rawTitle);
        String cleanedArtist = genericArtist ? "" : normalizeQuerySegment(rawArtist);

        List<String[]> pairs = new ArrayList<>();
        Set<String> queries = new LinkedHashSet<>();

        String titleSplitSrc = rawTitle.replace('_', ' ');
        if (titleSplitSrc.contains(" - ") || titleSplitSrc.contains(" | ")) {
            String[] parts = titleSplitSrc.contains(" - ")
                    ? titleSplitSrc.split("\\s+-\\s+", 2)
                    : titleSplitSrc.split("\\s+\\|\\s+", 2);
            String left = normalizeQuerySegment(parts[0]);
            String right = normalizeQuerySegment(parts[1]);
            if (!left.isEmpty() && !right.isEmpty()) {
                pairs.add(new String[]{left, right});
                pairs.add(new String[]{right, left});
                queries.add(left + " " + right);
                queries.add(right + " " + left);
                // If filename already contains "Artist - Title" and ID3 artist is unrelated uploader junk, deprioritize ID3 artist
                if (!cleanedArtist.isEmpty()
                        && !left.toLowerCase(Locale.ROOT).contains(cleanedArtist.toLowerCase(Locale.ROOT))
                        && !right.toLowerCase(Locale.ROOT).contains(cleanedArtist.toLowerCase(Locale.ROOT))) {
                    cleanedArtist = "";
                }
            }
        }

        if (!cleanedArtist.isEmpty() && !cleanedTitle.isEmpty()) {
            pairs.add(0, new String[]{cleanedArtist, cleanedTitle});
            queries.add(cleanedArtist + " " + cleanedTitle);
        }
        if (!cleanedTitle.isEmpty()) {
            queries.add(cleanedTitle);
        }
        String superCleanTitle = CLEAN_FEAT.matcher(cleanedTitle).replaceAll("").trim();
        if (!superCleanTitle.isEmpty() && !superCleanTitle.equals(cleanedTitle)) {
            if (!cleanedArtist.isEmpty()) {
                String cleanArtistNoFeat = CLEAN_FEAT.matcher(cleanedArtist).replaceAll("").trim();
                pairs.add(new String[]{cleanArtistNoFeat, superCleanTitle});
                queries.add(cleanArtistNoFeat + " " + superCleanTitle);
            }
            queries.add(superCleanTitle);
        }

        String primaryQuery = queries.isEmpty() ? cleanedTitle : queries.iterator().next();
        String matchRef = (!cleanedArtist.isEmpty() ? cleanedArtist + " " : "") + cleanedTitle;
        boolean preferRtl = FluxUrduText.containsRtlScript(rawTitle + " " + rawArtist);
        int durSec = track.durationSec;

        // 3. Race all 3 providers concurrently: KuGou KRC (word), NetEase YRC/LRC, and LRCLIB
        CompletableFuture<ScoredCandidate> kugouFut = CompletableFuture.supplyAsync(
                () -> queryKuGouBest(primaryQuery, matchRef, durSec), EXEC);
        CompletableFuture<ScoredCandidate> neteaseFut = CompletableFuture.supplyAsync(
                () -> queryNetEaseBest(primaryQuery, matchRef, durSec), EXEC);
        CompletableFuture<ScoredCandidate> lrclibFut = CompletableFuture.supplyAsync(
                () -> queryLrcLibBest(pairs, queries, matchRef, durSec, preferRtl), EXEC);

        try {
            CompletableFuture.allOf(kugouFut, neteaseFut, lrclibFut).get(4500, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {}

        ScoredCandidate best = null;
        for (CompletableFuture<ScoredCandidate> f : List.of(kugouFut, neteaseFut, lrclibFut)) {
            if (f.isDone() && !f.isCompletedExceptionally()) {
                try {
                    ScoredCandidate c = f.getNow(null);
                    if (c != null && c.result != null && c.result.synced && !c.result.lines.isEmpty()) {
                        if (best == null || c.score > best.score) {
                            best = c;
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (best != null) {
            return best.result;
        }
        return new LyricResult(Collections.emptyList(), false, false, "");
    }

    // ==================== ENGINE A: KUGOU KRC (WORD-BY-WORD) ====================

    private static ScoredCandidate queryKuGouBest(String query, String matchRef, int durSec) {
        if (query == null || query.isBlank()) return null;
        try {
            String searchUrl = "https://mobileservice.kugou.com/api/v3/search/song?keyword="
                    + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8) + "&pagesize=6";
            HttpRequest sReq = HttpRequest.newBuilder()
                    .uri(URI.create(searchUrl))
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "Mozilla/5.0")
                    .GET()
                    .build();
            HttpResponse<String> sRes = HTTP.send(sReq, HttpResponse.BodyHandlers.ofString());
            if (sRes.statusCode() != 200) return null;

            JsonObject root = JsonParser.parseString(sRes.body()).getAsJsonObject();
            JsonObject data = root.has("data") && root.get("data").isJsonObject() ? root.getAsJsonObject("data") : null;
            JsonArray info = data != null && data.has("info") && data.get("info").isJsonArray() ? data.getAsJsonArray("info") : null;
            if (info == null || info.isEmpty()) return null;

            Set<String> refTokens = tokenize(matchRef);
            String bestHash = "";
            String bestSong = "";
            int bestDur = 0;
            double bestSongScore = Double.NEGATIVE_INFINITY;

            for (JsonElement el : info) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String hash = obj.has("hash") && !obj.get("hash").isJsonNull() ? obj.get("hash").getAsString() : "";
                if (hash.isEmpty()) continue;
                String sName = obj.has("songname") && !obj.get("songname").isJsonNull() ? obj.get("songname").getAsString() : "";
                String arName = obj.has("singername") && !obj.get("singername").isJsonNull() ? obj.get("singername").getAsString() : "";
                int d = obj.has("duration") && !obj.get("duration").isJsonNull() ? obj.get("duration").getAsInt() : 0;

                if (durSec > 0 && d > 0 && Math.abs(d - durSec) > 12) continue;

                double score = scoreCandidate(refTokens, sName, arName, durSec, d, 0.0);
                if (score > bestSongScore) {
                    bestSongScore = score;
                    bestHash = hash;
                    bestSong = sName;
                    bestDur = d;
                }
            }
            if (bestHash.isEmpty()) return null;

            String candUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword="
                    + URLEncoder.encode(!bestSong.isEmpty() ? bestSong : query.trim(), StandardCharsets.UTF_8)
                    + "&duration=" + (bestDur > 0 ? bestDur * 1000 : durSec * 1000)
                    + "&hash=" + bestHash;
            HttpRequest lReq = HttpRequest.newBuilder().uri(URI.create(candUrl)).timeout(Duration.ofSeconds(4)).GET().build();
            HttpResponse<String> lRes = HTTP.send(lReq, HttpResponse.BodyHandlers.ofString());
            if (lRes.statusCode() != 200) return null;

            JsonObject lRoot = JsonParser.parseString(lRes.body()).getAsJsonObject();
            JsonArray cands = lRoot.has("candidates") && lRoot.get("candidates").isJsonArray() ? lRoot.getAsJsonArray("candidates") : null;
            if (cands == null || cands.isEmpty()) return null;

            JsonObject c = cands.get(0).getAsJsonObject();
            String cid = c.has("id") ? c.get("id").getAsString() : "";
            String ckey = c.has("accesskey") ? c.get("accesskey").getAsString() : "";
            int cDurMs = c.has("duration") ? c.get("duration").getAsInt() : 0;
            if (cid.isEmpty() || ckey.isEmpty()) return null;
            if (durSec > 0 && cDurMs > 0 && Math.abs((cDurMs / 1000.0) - durSec) > 13.0) return null;

            String dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=" + cid + "&accesskey=" + ckey + "&fmt=krc&charset=utf8";
            HttpRequest dReq = HttpRequest.newBuilder().uri(URI.create(dlUrl)).timeout(Duration.ofSeconds(4)).GET().build();
            HttpResponse<String> dRes = HTTP.send(dReq, HttpResponse.BodyHandlers.ofString());
            if (dRes.statusCode() != 200) return null;

            JsonObject dObj = JsonParser.parseString(dRes.body()).getAsJsonObject();
            String b64 = dObj.has("content") && !dObj.get("content").isJsonNull() ? dObj.get("content").getAsString() : "";
            String krcText = decodeKrcBase64(b64);
            List<LyricLine> parsed = parseKrc(krcText, matchRef);
            if (parsed.isEmpty()) return null;

            // +52 word-level precision bonus
            return new ScoredCandidate(new LyricResult(parsed, true, true, "KuGou KRC"), bestSongScore + 52.0);
        } catch (Throwable ignored) {}
        return null;
    }

    public static String decodeKrcBase64(String b64) {
        if (b64 == null || b64.isBlank()) return "";
        try {
            byte[] raw = Base64.getDecoder().decode(b64.trim());
            if (raw.length <= 4) return "";
            byte[] xored = new byte[raw.length - 4];
            for (int i = 0; i < xored.length; i++) {
                xored[i] = (byte) (raw[i + 4] ^ KRC_XOR_KEY[i % 16]);
            }
            try (InflaterInputStream inf = new InflaterInputStream(new ByteArrayInputStream(xored));
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = inf.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
                return out.toString(StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {}
        return "";
    }

    public static List<LyricLine> parseKrc(String krc, String titleRef) {
        if (krc == null || krc.isBlank()) return Collections.emptyList();
        if (krc.startsWith("\uFEFF")) krc = krc.substring(1);

        long offsetMs = 0L;
        Matcher om = OFFSET_TAG.matcher(krc);
        if (om.find()) {
            try { offsetMs = Long.parseLong(om.group(1)); } catch (Throwable ignored) {}
        }

        List<LyricLine> out = new ArrayList<>();
        String[] rows = krc.split("\\r?\\n");
        for (String raw : rows) {
            String row = raw.trim();
            if (row.isEmpty()) continue;
            Matcher lm = KRC_LINE.matcher(row);
            if (!lm.matches()) continue;

            long lineStart = Math.max(0L, Long.parseLong(lm.group(1)) + offsetMs);
            long lineDur = Math.max(1L, Long.parseLong(lm.group(2)));
            long lineEnd = lineStart + Math.min(lineDur, 10_000L);
            String body = lm.group(3);

            List<LyricWord> rawSyllables = new ArrayList<>();
            Matcher wm = KRC_WORD.matcher(body);
            while (wm.find()) {
                long wOff = Long.parseLong(wm.group(1));
                long wDur = Math.max(1L, Math.min(4000L, Long.parseLong(wm.group(2))));
                String wTxt = wm.group(3);
                long ws = lineStart + wOff;
                long we = Math.min(lineEnd, ws + wDur);
                rawSyllables.add(new LyricWord(ws, Math.max(ws + 1L, we), wTxt));
            }
            List<LyricWord> merged = mergeSyllablesIntoWords(rawSyllables);
            if (merged.isEmpty()) continue;

            StringBuilder full = new StringBuilder();
            for (int i = 0; i < merged.size(); i++) {
                if (i > 0) full.append(' ');
                full.append(merged.get(i).text);
            }
            String lineText = full.toString().trim();
            if (lineText.isEmpty() || isCreditOrIntroHeader(lineText, lineStart, titleRef)) continue;

            long cappedEnd = Math.min(lineEnd, merged.get(merged.size() - 1).endMs + 250L);
            out.add(new LyricLine(lineStart, Math.max(lineStart + 200L, cappedEnd), lineText, merged));
        }
        out.sort(Comparator.comparingLong(a -> a.timeMs));
        return out;
    }

    // ==================== ENGINE B: NETEASE CLOUD MUSIC (YRC / LRC) ====================

    private static ScoredCandidate queryNetEaseBest(String query, String matchRef, int durSec) {
        if (query == null || query.isBlank()) return null;
        try {
            String url = "https://music.163.com/api/search/get?s="
                    + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8) + "&type=1&limit=6";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(4))
                    .header("Referer", "https://music.163.com/")
                    .header("User-Agent", "Mozilla/5.0")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return null;

            JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
            JsonObject result = root.has("result") && root.get("result").isJsonObject() ? root.getAsJsonObject("result") : null;
            JsonArray songs = result != null && result.has("songs") && result.get("songs").isJsonArray() ? result.getAsJsonArray("songs") : null;
            if (songs == null || songs.isEmpty()) return null;

            Set<String> refTokens = tokenize(matchRef);
            long bestId = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (JsonElement el : songs) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                long sid = obj.has("id") ? obj.get("id").getAsLong() : -1;
                if (sid <= 0) continue;
                String sName = obj.has("name") && !obj.get("name").isJsonNull() ? obj.get("name").getAsString() : "";
                int d = obj.has("duration") && !obj.get("duration").isJsonNull()
                        ? (int) Math.round(obj.get("duration").getAsLong() / 1000.0) : 0;
                if (durSec > 0 && d > 0 && Math.abs(d - durSec) > 12) continue;

                StringBuilder arSb = new StringBuilder();
                if (obj.has("artists") && obj.get("artists").isJsonArray()) {
                    for (JsonElement ae : obj.getAsJsonArray("artists")) {
                        if (ae.isJsonObject() && ae.getAsJsonObject().has("name")) {
                            if (arSb.length() > 0) arSb.append(' ');
                            arSb.append(ae.getAsJsonObject().get("name").getAsString());
                        }
                    }
                }
                double score = scoreCandidate(refTokens, sName, arSb.toString(), durSec, d, 0.0);
                if (score > bestScore) {
                    bestScore = score;
                    bestId = sid;
                }
            }
            if (bestId <= 0) return null;

            String lyUrl = "https://music.163.com/api/song/lyric?id=" + bestId + "&lv=1&yv=1&tv=1";
            HttpRequest lReq = HttpRequest.newBuilder()
                    .uri(URI.create(lyUrl))
                    .timeout(Duration.ofSeconds(4))
                    .header("Referer", "https://music.163.com/")
                    .header("User-Agent", "Mozilla/5.0")
                    .GET()
                    .build();
            HttpResponse<String> lRes = HTTP.send(lReq, HttpResponse.BodyHandlers.ofString());
            if (lRes.statusCode() != 200) return null;

            JsonObject lyRoot = JsonParser.parseString(lRes.body()).getAsJsonObject();
            if (lyRoot.has("yrc") && lyRoot.get("yrc").isJsonObject()) {
                JsonObject yrc = lyRoot.getAsJsonObject("yrc");
                if (yrc.has("lyric") && !yrc.get("lyric").isJsonNull()) {
                    List<LyricLine> yrcLines = parseNetEaseYrc(yrc.get("lyric").getAsString(), matchRef);
                    if (!yrcLines.isEmpty()) {
                        return new ScoredCandidate(new LyricResult(yrcLines, true, true, "NetEase YRC"), bestScore + 50.0);
                    }
                }
            }
            if (lyRoot.has("lrc") && lyRoot.get("lrc").isJsonObject()) {
                JsonObject lrc = lyRoot.getAsJsonObject("lrc");
                if (lrc.has("lyric") && !lrc.get("lyric").isJsonNull()) {
                    List<LyricLine> lrcLines = parseLrc(lrc.get("lyric").getAsString(), matchRef);
                    if (!lrcLines.isEmpty()) {
                        return new ScoredCandidate(new LyricResult(lrcLines, true, false, "NetEase LRC"), bestScore + 26.0);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static List<LyricLine> parseNetEaseYrc(String yrc, String titleRef) {
        if (yrc == null || yrc.isBlank()) return Collections.emptyList();
        List<LyricLine> out = new ArrayList<>();
        for (String raw : yrc.split("\\r?\\n")) {
            String row = raw.trim();
            if (row.isEmpty() || row.startsWith("{")) continue;
            Matcher lm = YRC_LINE.matcher(row);
            if (!lm.matches()) continue;
            long lineStart = Long.parseLong(lm.group(1));
            long lineDur = Math.max(1L, Long.parseLong(lm.group(2)));
            long lineEnd = lineStart + Math.min(lineDur, 10_000L);
            String body = lm.group(3);

            List<LyricWord> rawSyl = new ArrayList<>();
            Matcher wm = YRC_WORD.matcher(body);
            while (wm.find()) {
                long ws = Long.parseLong(wm.group(1));
                long wd = Math.max(1L, Math.min(4000L, Long.parseLong(wm.group(2))));
                String wt = wm.group(3);
                rawSyl.add(new LyricWord(ws, Math.min(lineEnd, ws + wd), wt));
            }
            List<LyricWord> merged = mergeSyllablesIntoWords(rawSyl);
            if (merged.isEmpty()) continue;

            StringBuilder full = new StringBuilder();
            for (int i = 0; i < merged.size(); i++) {
                if (i > 0) full.append(' ');
                full.append(merged.get(i).text);
            }
            String lineText = full.toString().trim();
            if (lineText.isEmpty() || isCreditOrIntroHeader(lineText, lineStart, titleRef)) continue;

            out.add(new LyricLine(lineStart, lineEnd, lineText, merged));
        }
        out.sort(Comparator.comparingLong(a -> a.timeMs));
        return out;
    }

    // ==================== ENGINE C: LRCLIB ====================

    private static ScoredCandidate queryLrcLibBest(List<String[]> pairs, Set<String> queries, String matchRef, int durSec, boolean preferRtl) {
        Set<String> refTokens = tokenize(matchRef);
        ScoredCandidate best = null;

        if (durSec > 0) {
            for (String[] pair : pairs) {
                ScoredCandidate sc = queryLrcLibGet(pair[0], pair[1], durSec, refTokens, matchRef, preferRtl);
                if (sc != null && (best == null || sc.score > best.score)) {
                    best = sc;
                }
            }
        }

        for (String q : queries) {
            ScoredCandidate sc = queryLrcLibSearch(q, refTokens, matchRef, durSec, preferRtl);
            if (sc != null && (best == null || sc.score > best.score)) {
                best = sc;
            }
            if (best != null && best.score >= 45.0) break;
        }
        return best;
    }

    private static ScoredCandidate queryLrcLibGet(String artist, String title, int durationSec,
                                                  Set<String> refTokens, String matchRef, boolean preferRtl) {
        if (artist.isBlank() || title.isBlank()) return null;
        try {
            String url = "https://lrclib.net/api/get?artist_name="
                    + URLEncoder.encode(artist, StandardCharsets.UTF_8)
                    + "&track_name=" + URLEncoder.encode(title, StandardCharsets.UTF_8)
                    + "&duration=" + durationSec;
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "MoonClient/3.0 (https://moonlauncher.xyz)")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonObject obj = JsonParser.parseString(res.body()).getAsJsonObject();
                return buildLrcLibCandidate(obj, refTokens, matchRef, durationSec, preferRtl);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static ScoredCandidate queryLrcLibSearch(String query, Set<String> refTokens,
                                                     String matchRef, int durationSec, boolean preferRtl) {
        if (query == null || query.isBlank()) return null;
        try {
            String url = "https://lrclib.net/api/search?q=" + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "MoonClient/3.0 (https://moonlauncher.xyz)")
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return null;

            JsonArray arr = JsonParser.parseString(res.body()).getAsJsonArray();
            ScoredCandidate best = null;
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                ScoredCandidate sc = buildLrcLibCandidate(el.getAsJsonObject(), refTokens, matchRef, durationSec, preferRtl);
                if (sc != null && (best == null || sc.score > best.score)) {
                    best = sc;
                }
            }
            return best;
        } catch (Throwable ignored) {}
        return null;
    }

    private static ScoredCandidate buildLrcLibCandidate(JsonObject obj, Set<String> refTokens, String matchRef,
                                                        int durationSec, boolean preferRtl) {
        if (!obj.has("syncedLyrics") || obj.get("syncedLyrics").isJsonNull()) return null;
        String synced = obj.get("syncedLyrics").getAsString();
        if (synced.isBlank()) return null;

        int d = obj.has("duration") && !obj.get("duration").isJsonNull()
                ? (int) Math.round(obj.get("duration").getAsDouble()) : 0;
        if (durationSec > 0 && d > 0 && Math.abs(d - durationSec) > 12) return null;

        String tName = obj.has("trackName") && !obj.get("trackName").isJsonNull() ? obj.get("trackName").getAsString() : "";
        String aName = obj.has("artistName") && !obj.get("artistName").isJsonNull() ? obj.get("artistName").getAsString() : "";
        double scriptBonus = (preferRtl && FluxUrduText.containsRtlScript(synced)) ? 14.0 : 0.0;
        double baseScore = scoreCandidate(refTokens, tName, aName, durationSec, d, scriptBonus);

        List<LyricLine> lines = parseLrc(synced, matchRef);
        if (lines.isEmpty()) return null;
        boolean hasWordTags = false;
        for (LyricLine l : lines) {
            if (l.wordTimed) { hasWordTags = true; break; }
        }
        double tierBonus = hasWordTags ? 48.0 : 25.0;
        return new ScoredCandidate(new LyricResult(lines, true, hasWordTags, "LRCLIB"), baseScore + tierBonus);
    }

    private static double scoreCandidate(Set<String> refTokens, String title, String artist,
                                         int targetDurSec, int candDurSec, double extraBonus) {
        Set<String> candTokens = tokenize(artist + " " + title);
        int overlap = 0;
        for (String rt : refTokens) {
            if (candTokens.contains(rt)) overlap++;
        }
        double tokenScore = refTokens.isEmpty() ? 0.0 : (overlap * 32.0) / refTokens.size();
        double durPenalty = (targetDurSec > 0 && candDurSec > 0) ? Math.abs(candDurSec - targetDurSec) * 2.2 : 0.0;
        double exactDurBonus = (targetDurSec > 0 && candDurSec > 0 && Math.abs(candDurSec - targetDurSec) <= 2) ? 10.0 : 0.0;
        return tokenScore + exactDurBonus + extraBonus - durPenalty;
    }

    // ==================== SHARED PARSERS & HELPERS ====================

    private static List<LyricWord> mergeSyllablesIntoWords(List<LyricWord> raw) {
        List<LyricWord> out = new ArrayList<>();
        long curStart = -1L;
        long curEnd = 0L;
        StringBuilder buf = new StringBuilder();

        for (LyricWord syl : raw) {
            String t = syl.text;
            if (t == null || t.isEmpty()) continue;
            // Leading space finishes previous buffered word
            if (Character.isWhitespace(t.charAt(0)) && buf.length() > 0) {
                String done = buf.toString().trim();
                if (!done.isEmpty()) out.add(new LyricWord(curStart, curEnd, done));
                buf.setLength(0);
                curStart = -1L;
            }
            String trimmed = t.trim();
            if (!trimmed.isEmpty()) {
                if (curStart < 0) curStart = syl.timeMs;
                curEnd = Math.max(curEnd, syl.endMs);
                buf.append(trimmed);
            }
            // Trailing space finishes current buffered word
            if (Character.isWhitespace(t.charAt(t.length() - 1)) && buf.length() > 0) {
                String done = buf.toString().trim();
                if (!done.isEmpty()) out.add(new LyricWord(curStart, curEnd, done));
                buf.setLength(0);
                curStart = -1L;
            }
        }
        if (buf.length() > 0 && curStart >= 0) {
            String done = buf.toString().trim();
            if (!done.isEmpty()) out.add(new LyricWord(curStart, curEnd, done));
        }
        return out;
    }

    private static boolean isCreditOrIntroHeader(String text, long startMs, String titleRef) {
        if (text == null || text.isBlank()) return false;
        if (CREDIT_LINE.matcher(text).matches()) return true;
        if (startMs < 6500L && titleRef != null && !titleRef.isBlank()) {
            Set<String> ref = tokenize(titleRef);
            Set<String> lt = tokenize(text);
            if (!lt.isEmpty() && ref.containsAll(lt) && text.contains(" - ")) {
                return true;
            }
        }
        return false;
    }

    private static LyricResult findSidecarLyrics(Path audioPath, FluxMusicTrack track, int durationSec) {
        try {
            Path dir = audioPath.getParent();
            if (dir == null) return null;
            String fileName = audioPath.getFileName().toString();
            int dot = fileName.lastIndexOf('.');
            String base = dot > 0 ? fileName.substring(0, dot) : fileName;

            List<String> stems = new ArrayList<>();
            stems.add(base);
            if (track.rawTitle != null && !track.rawTitle.isBlank()) {
                stems.add(track.rawTitle);
                if (track.rawArtist != null && !track.rawArtist.isBlank() && !track.rawArtist.equalsIgnoreCase("Local Music")) {
                    stems.add(track.rawArtist + " - " + track.rawTitle);
                }
            }

            List<Path> dirsToCheck = new ArrayList<>();
            dirsToCheck.add(dir);
            Path subLyrics = dir.resolve("lyrics");
            if (Files.isDirectory(subLyrics)) dirsToCheck.add(subLyrics);

            String[] exts = {".lrc", ".LRC", ".krc", ".srt", ".SRT", ".txt"};
            for (Path d : dirsToCheck) {
                for (String stem : stems) {
                    for (String ext : exts) {
                        Path candidate = d.resolve(stem + ext);
                        if (Files.isRegularFile(candidate)) {
                            LyricResult res = loadLyricsFromFile(candidate, durationSec);
                            if (res != null && !res.lines.isEmpty()) return res;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static LyricResult loadLyricsFromFile(Path path, int durationSec) {
        try {
            if (!Files.isRegularFile(path)) return null;
            String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".krc")) {
                byte[] bytes = Files.readAllBytes(path);
                if (bytes.length > 4 && bytes[0] == 'k' && bytes[1] == 'r' && bytes[2] == 'c') {
                    String decoded = decodeKrcBase64(Base64.getEncoder().encodeToString(bytes));
                    List<LyricLine> krcLines = parseKrc(decoded, "");
                    if (!krcLines.isEmpty()) return new LyricResult(krcLines, true, true, "Local KRC");
                }
            }
            String content = Files.readString(path, StandardCharsets.UTF_8);
            if (name.endsWith(".srt")) {
                List<LyricLine> srt = parseSrt(content);
                if (!srt.isEmpty()) return new LyricResult(srt, true, false, "Local SRT");
            }
            return parseGenericLyricsText(content, durationSec, "Local LRC");
        } catch (Throwable ignored) {}
        return null;
    }

    private static LyricResult parseGenericLyricsText(String content, int durationSec, String provider) {
        if (content == null || content.isBlank()) return null;
        if (content.startsWith("\uFEFF")) content = content.substring(1);
        List<LyricLine> lrc = parseLrc(content);
        if (!lrc.isEmpty()) {
            boolean wl = lrc.stream().anyMatch(l -> l.wordTimed);
            return new LyricResult(lrc, true, wl, provider);
        }
        List<LyricLine> srt = parseSrt(content);
        if (!srt.isEmpty()) return new LyricResult(srt, true, false, provider);
        return null;
    }

    private static Set<String> tokenize(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (s == null) return out;
        for (String tok : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (tok.length() >= 2) out.add(tok);
        }
        return out;
    }

    public static List<LyricLine> parseLrc(String lrc) {
        return parseLrc(lrc, "");
    }

    public static List<LyricLine> parseLrc(String lrc, String titleRef) {
        if (lrc == null || lrc.isBlank()) return Collections.emptyList();
        if (lrc.startsWith("\uFEFF")) lrc = lrc.substring(1);

        long offsetMs = 0L;
        Matcher om = OFFSET_TAG.matcher(lrc);
        if (om.find()) {
            try { offsetMs = Long.parseLong(om.group(1)); } catch (Throwable ignored) {}
        }

        List<LyricLine> out = new ArrayList<>();
        String[] rawLines = lrc.split("\\r?\\n");
        for (String raw : rawLines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = LRC_TAG.matcher(line);
            List<Long> timestamps = new ArrayList<>(2);
            int lastEnd = 0;
            while (m.find()) {
                long ts = parseTimestampMs(m.group(1), m.group(2), m.group(3));
                timestamps.add(Math.max(0L, ts + offsetMs));
                lastEnd = m.end();
            }
            if (timestamps.isEmpty()) continue;

            String body = line.substring(lastEnd).trim();
            if (body.isEmpty()) {
                for (long ts : timestamps) {
                    out.add(new LyricLine(ts, 0L, "", Collections.emptyList()));
                }
                continue;
            }

            Matcher wm = WORD_TAG.matcher(body);
            if (wm.find()) {
                List<Long> wStarts = new ArrayList<>();
                List<String> wTexts = new ArrayList<>();
                wm.reset();
                int prevEnd = -1;
                long curWTime = -1L;
                while (wm.find()) {
                    if (prevEnd >= 0 && curWTime >= 0) {
                        String seg = body.substring(prevEnd, wm.start()).trim();
                        if (!seg.isEmpty()) {
                            wStarts.add(curWTime);
                            wTexts.add(seg);
                        }
                    }
                    curWTime = Math.max(0L, parseTimestampMs(wm.group(1), wm.group(2), wm.group(3)) + offsetMs);
                    prevEnd = wm.end();
                }
                if (prevEnd >= 0 && curWTime >= 0) {
                    String seg = body.substring(prevEnd).trim();
                    if (!seg.isEmpty()) {
                        wStarts.add(curWTime);
                        wTexts.add(seg);
                    }
                }
                String cleanLine = WORD_TAG.matcher(body).replaceAll(" ").replaceAll("\\s{2,}", " ").trim();
                if (cleanLine.isEmpty()) continue;

                for (long ts : timestamps) {
                    if (isCreditOrIntroHeader(cleanLine, ts, titleRef)) continue;
                    List<LyricWord> wordList = new ArrayList<>(wTexts.size());
                    long delta = ts - timestamps.get(0);
                    for (int i = 0; i < wTexts.size(); i++) {
                        long ws = Math.max(0L, wStarts.get(i) + delta);
                        long we = (i + 1 < wStarts.size()) ? Math.max(ws + 1L, wStarts.get(i + 1) + delta) : ws + 550L;
                        wordList.add(new LyricWord(ws, we, wTexts.get(i)));
                    }
                    out.add(new LyricLine(ts, cleanLine, wordList));
                }
            } else {
                for (long ts : timestamps) {
                    if (isCreditOrIntroHeader(body, ts, titleRef)) continue;
                    out.add(new LyricLine(ts, body));
                }
            }
        }
        out.sort(Comparator.comparingLong(a -> a.timeMs));
        return out;
    }

    public static List<LyricLine> parseSrt(String srt) {
        if (srt == null || srt.isBlank()) return Collections.emptyList();
        if (srt.startsWith("\uFEFF")) srt = srt.substring(1);
        List<LyricLine> out = new ArrayList<>();
        String[] blocks = srt.trim().split("\\r?\\n\\s*\\r?\\n");
        for (String block : blocks) {
            String[] lines = block.split("\\r?\\n");
            long startMs = -1L;
            long endMs = 0L;
            StringBuilder text = new StringBuilder();
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty()) continue;
                Matcher tm = SRT_TIME.matcher(line);
                if (startMs < 0 && tm.find()) {
                    startMs = Long.parseLong(tm.group(1)) * 3600_000L
                            + Long.parseLong(tm.group(2)) * 60_000L
                            + Long.parseLong(tm.group(3)) * 1000L
                            + Long.parseLong(tm.group(4));
                    endMs = Long.parseLong(tm.group(5)) * 3600_000L
                            + Long.parseLong(tm.group(6)) * 60_000L
                            + Long.parseLong(tm.group(7)) * 1000L
                            + Long.parseLong(tm.group(8));
                } else if (startMs >= 0) {
                    if (text.length() > 0) text.append(' ');
                    text.append(line.replaceAll("<[^>]+>", ""));
                }
            }
            String clean = text.toString().trim();
            if (startMs >= 0 && !clean.isEmpty()) {
                out.add(new LyricLine(startMs, endMs, clean, Collections.emptyList()));
            }
        }
        out.sort(Comparator.comparingLong(a -> a.timeMs));
        return out;
    }

    private static long parseTimestampMs(String minStr, String secStr, String fracStr) {
        long min = Long.parseLong(minStr);
        long sec = Long.parseLong(secStr);
        long ms = 0;
        if (fracStr != null) {
            if (fracStr.length() == 1) ms = Long.parseLong(fracStr) * 100L;
            else if (fracStr.length() == 2) ms = Long.parseLong(fracStr) * 10L;
            else ms = Long.parseLong(fracStr.substring(0, 3));
        }
        return min * 60_000L + sec * 1_000L + ms;
    }

    static String normalizeQuerySegment(String s) {
        if (s == null) return "";
        String cleaned = s.replace('_', ' ');
        cleaned = TRACK_NUM_PREFIX.matcher(cleaned).replaceFirst("");
        cleaned = CLEAN_PAREN.matcher(cleaned).replaceAll("");
        cleaned = CLEAN_BRACKET_ANY.matcher(cleaned).replaceAll("");
        cleaned = CLEAN_NOISE_WORDS.matcher(cleaned).replaceAll("");
        cleaned = cleaned.replaceAll("\\s*\\|\\s*.*$", "");
        return cleaned.replaceAll("\\s{2,}", " ").trim();
    }
}
