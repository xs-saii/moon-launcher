package com.fluxlauncher.mod.music;

import com.fluxlauncher.mod.config.FluxConfigManager;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Threaded PCM audio playback, queue, search, and live visualizer engine for Flux Client.
 */
public final class FluxMusicManager {
    private FluxMusicManager() {}

    private static final ExecutorService SEARCH_EXEC = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "FluxMusic-Search");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService STOP_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "FluxMusic-Stop");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicInteger PLAY_GEN = new AtomicInteger(0);
    private static volatile Process activeFfmpeg = null;
    private static volatile Thread activePlayerThread = null;
    private static volatile SourceDataLine activeLine = null;

    private static final List<FluxMusicTrack> queue = new CopyOnWriteArrayList<>();
    private static final List<FluxMusicTrack> searchResults = new CopyOnWriteArrayList<>();
    private static final List<FluxMusicTrack> trendingTracks = new CopyOnWriteArrayList<>();

    private static volatile int queueIndex = -1;
    private static volatile FluxMusicTrack currentTrack = null;
    private static volatile String cachedResolvedTrackKey = "";
    private static volatile String cachedResolvedUrl = "";
    private static volatile boolean playing = false;
    private static volatile boolean paused = false;
    private static volatile boolean loading = false;
    private static volatile boolean searching = false;
    private static volatile String statusText = "Ready";
    private static volatile long playedSamples = 0;
    private static volatile long seekBaseSamples = 0;
    private static volatile int activeSampleRate = 44100;
    private static volatile float[] visualizerBands = new float[5];
    private static volatile boolean trendingLoaded = false;
    private static volatile long silentAudioSinceMs = 0L;
    private static volatile boolean vocalSilent = false;
    private static double hpPrevX = 0.0, hpPrevY = 0.0, lpPrevY = 0.0;

    public static void init() {
        if (!trendingLoaded) {
            trendingLoaded = true;
            SEARCH_EXEC.submit(() -> {
                List<FluxMusicTrack> trending = FluxMusicService.fetchAudiusTrending();
                trendingTracks.clear();
                trendingTracks.addAll(trending);
                if (searchResults.isEmpty()) {
                    searchResults.addAll(FluxMusicService.getCustomTracks(""));
                    searchResults.addAll(FluxMusicService.scanLocalMusic(""));
                    searchResults.addAll(trending);
                }
            });
        }
    }

    public static void searchAsync(String query, String sourceFilter) {
        searchAsync(query, sourceFilter, "ANY");
    }

    public static void searchAsync(String query, String sourceFilter, String lengthFilter) {
        String q = query != null ? query.trim() : "";
        searching = true;
        statusText = q.isEmpty() ? "Loading songs..." : "Searching...";
        SEARCH_EXEC.submit(() -> {
            try {
                List<FluxMusicTrack> raw = new ArrayList<>();
                if ("CUSTOM".equals(sourceFilter)) {
                    raw.addAll(FluxMusicService.getCustomTracks(q));
                } else if (q.isEmpty()) {
                    if ("LOCAL".equals(sourceFilter)) {
                        raw.addAll(FluxMusicService.scanLocalMusic(""));
                    } else if ("AUDIUS".equals(sourceFilter)) {
                        if (trendingTracks.isEmpty()) trendingTracks.addAll(FluxMusicService.fetchAudiusTrending());
                        raw.addAll(trendingTracks);
                    } else {
                        raw.addAll(FluxMusicService.getCustomTracks(""));
                        raw.addAll(FluxMusicService.scanLocalMusic(""));
                        if (trendingTracks.isEmpty()) trendingTracks.addAll(FluxMusicService.fetchAudiusTrending());
                        raw.addAll(trendingTracks);
                    }
                } else {
                    if ("LOCAL".equals(sourceFilter)) {
                        raw.addAll(FluxMusicService.scanLocalMusic(q));
                    } else if ("AUDIUS".equals(sourceFilter)) {
                        raw.addAll(FluxMusicService.searchAudius(q));
                    } else {
                        raw.addAll(FluxMusicService.getCustomTracks(q));
                        raw.addAll(FluxMusicService.scanLocalMusic(q));
                        raw.addAll(FluxMusicService.searchAudius(q));
                    }
                }
                List<FluxMusicTrack> results = new ArrayList<>();
                for (FluxMusicTrack tr : raw) {
                    if (matchesLength(tr, lengthFilter)) {
                        results.add(tr);
                    }
                }
                searchResults.clear();
                searchResults.addAll(results);
                statusText = results.isEmpty() ? "No matching songs" : results.size() + " songs";
            } catch (Throwable t) {
                statusText = "Search error";
            } finally {
                searching = false;
            }
        });
    }

    private static boolean matchesLength(FluxMusicTrack tr, String lengthFilter) {
        if (tr == null) return false;
        if ((tr.source == FluxMusicTrack.Source.LOCAL || tr.source == FluxMusicTrack.Source.CUSTOM) && tr.durationSec <= 0) {
            return "ANY".equals(lengthFilter);
        }
        if (tr.durationSec <= 0) return false;
        if ("SHORT".equals(lengthFilter)) return tr.durationSec < 120;
        if ("NORMAL".equals(lengthFilter)) return tr.durationSec >= 120 && tr.durationSec <= 300;
        if ("LONG".equals(lengthFilter)) return tr.durationSec > 300;
        return true;
    }

    public static void playTrack(FluxMusicTrack track, List<FluxMusicTrack> contextList) {
        if (track == null) return;
        queue.clear();
        if (contextList != null && !contextList.isEmpty()) {
            queue.addAll(contextList);
            int idx = -1;
            for (int i = 0; i < queue.size(); i++) {
                if (queue.get(i).id.equals(track.id) && queue.get(i).source == track.source) {
                    idx = i;
                    break;
                }
            }
            queueIndex = Math.max(0, idx);
        } else {
            queue.add(track);
            queueIndex = 0;
        }
        startPlayback(track);
    }

    public static void addToQueue(FluxMusicTrack track) {
        if (track == null) return;
        queue.add(track);
        if (currentTrack == null) {
            queueIndex = queue.size() - 1;
            startPlayback(track);
        } else {
            statusText = "Added to queue";
        }
    }

    public static void togglePlayPause() {
        if (currentTrack == null) {
            if (!queue.isEmpty()) {
                queueIndex = Math.max(0, Math.min(queueIndex, queue.size() - 1));
                startPlayback(queue.get(queueIndex));
            } else if (!searchResults.isEmpty()) {
                playTrack(searchResults.get(0), searchResults);
            }
            return;
        }
        paused = !paused;
        statusText = paused ? "Paused" : "Playing";
    }

    public static void next() {
        if (queue.isEmpty()) return;
        if (FluxConfigManager.get().music.shuffle && queue.size() > 1) {
            Random r = new Random();
            int nextIdx = queueIndex;
            while (nextIdx == queueIndex) {
                nextIdx = r.nextInt(queue.size());
            }
            queueIndex = nextIdx;
        } else {
            queueIndex = (queueIndex + 1) % queue.size();
        }
        startPlayback(queue.get(queueIndex));
    }

    public static void previous() {
        if (queue.isEmpty()) return;
        if (getElapsedSec() > 4 && currentTrack != null) {
            startPlayback(currentTrack);
            return;
        }
        queueIndex = (queueIndex - 1 + queue.size()) % queue.size();
        startPlayback(queue.get(queueIndex));
    }

    public static void stop() {
        PLAY_GEN.incrementAndGet();
        stopActiveProcess();
        playing = false;
        paused = false;
        loading = false;
        playedSamples = 0;
        seekBaseSamples = 0;
        for (int i = 0; i < visualizerBands.length; i++) visualizerBands[i] = 0f;
        statusText = "Stopped";
    }

    private static void stopActiveProcess() {
        final Process p = activeFfmpeg;
        activeFfmpeg = null;
        final SourceDataLine line = activeLine;
        activeLine = null;
        final Thread t = activePlayerThread;
        activePlayerThread = null;
        if (t != null && t != Thread.currentThread()) {
            t.interrupt();
        }
        if (p != null || line != null) {
            STOP_EXEC.submit(() -> {
                if (p != null) {
                    try { p.destroyForcibly(); } catch (Throwable ignored) {}
                }
                if (line != null) {
                    try {
                        line.stop();
                        line.flush();
                        line.close();
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    public static void seekTo(int targetSec) {
        FluxMusicTrack track = currentTrack;
        if (track == null || track.durationSec <= 0) return;
        int clamped = Math.max(0, Math.min(track.durationSec - 1, targetSec));
        startPlayback(track, clamped);
    }

    private static void startPlayback(FluxMusicTrack track) {
        startPlayback(track, 0);
    }

    private static void startPlayback(FluxMusicTrack track, int startSec) {
        final int gen = PLAY_GEN.incrementAndGet();
        stopActiveProcess();

        currentTrack = track;
        playing = true;
        paused = false;
        loading = true;
        playedSamples = (long) startSec * 44100L;
        seekBaseSamples = playedSamples;
        activeSampleRate = 44100;
        silentAudioSinceMs = 0L;
        vocalSilent = false;
        hpPrevX = 0.0;
        hpPrevY = 0.0;
        lpPrevY = 0.0;
        statusText = startSec > 0 ? "Seeking..." : "Buffering...";
        FluxLyricsService.loadForTrackAsync(track);

        Thread t = new Thread(() -> runStream(gen, track, startSec), "FluxMusic-Player-" + gen);
        t.setDaemon(true);
        activePlayerThread = t;
        t.start();
    }

    private static void runStream(int gen, FluxMusicTrack track, int startSec) {
        try {
            String streamUrl = track.streamUrl;
            if (PLAY_GEN.get() != gen) return;
            if (streamUrl == null || streamUrl.isBlank()) {
                statusText = "Audio stream unavailable";
                loading = false;
                playing = false;
                return;
            }

            if (!FluxMusicService.isHttpUrl(streamUrl) && track.durationSec <= 0) {
                int probed = FluxMusicService.probeDurationSec(streamUrl);
                if (probed > 0) track.durationSec = probed;
            }

            String lower = streamUrl.toLowerCase(java.util.Locale.ROOT);
            boolean isHttp = FluxMusicService.isHttpUrl(streamUrl);
            boolean isMp3 = track.source == FluxMusicTrack.Source.AUDIUS
                    || lower.endsWith(".mp3")
                    || lower.contains(".mp3?");
            boolean isWav = !isHttp
                    && (lower.endsWith(".wav") || lower.endsWith(".aiff") || lower.endsWith(".au"));

            if (isMp3) {
                if (track.source == FluxMusicTrack.Source.AUDIUS) {
                    List<String> candidates = FluxMusicService.resolveAudiusStreamUrls(track.id, streamUrl);
                    Throwable lastErr = null;
                    boolean played = false;
                    for (String candidateUrl : candidates) {
                        if (PLAY_GEN.get() != gen) break;
                        try {
                            playMp3Stream(gen, track, candidateUrl, startSec);
                            played = true;
                            break;
                        } catch (InterruptedException ie) {
                            throw ie;
                        } catch (Throwable err) {
                            lastErr = err;
                            System.err.println("[FluxMusic] Audius mirror failed (" + candidateUrl + "): " + err.getMessage());
                        }
                    }
                    if (!played && PLAY_GEN.get() == gen) {
                        throw lastErr != null ? lastErr : new java.io.IOException("All Audius stream mirrors failed");
                    }
                } else {
                    playMp3Stream(gen, track, streamUrl, startSec);
                }
            } else if (isWav) {
                playWavStream(gen, track, streamUrl, startSec);
            } else {
                String ffmpeg = FluxMusicService.findFfmpeg();
                if (ffmpeg == null) {
                    statusText = "Use MP3 or WAV (no FFmpeg)";
                    loading = false;
                    playing = false;
                    return;
                }
                playFfmpegStream(gen, track, streamUrl, startSec, ffmpeg);
            }

            if (PLAY_GEN.get() == gen && playing) {
                SourceDataLine line = activeLine;
                if (line != null) {
                    try { line.drain(); } catch (Throwable ignored) {}
                }
                loading = false;
                if (FluxConfigManager.get().music.loop) {
                    startPlayback(track);
                } else if (queue.size() > 1) {
                    next();
                } else {
                    playing = false;
                    statusText = "Finished";
                    for (int i = 0; i < visualizerBands.length; i++) visualizerBands[i] = 0f;
                }
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            System.err.println("[FluxMusic] Playback error: " + t);
            t.printStackTrace();
            if (PLAY_GEN.get() == gen) {
                loading = false;
                playing = false;
                statusText = "Playback error";
            }
        }
    }

    private static void playMp3Stream(int gen, FluxMusicTrack track, String streamUrl, int startSec) throws Exception {
        try (InputStream rawIn = FluxMusicService.openAudioStream(streamUrl);
             var bufIn = new java.io.BufferedInputStream(rawIn, 65536)) {
            javazoom.jl.decoder.Bitstream bitstream = new javazoom.jl.decoder.Bitstream(bufIn);
            javazoom.jl.decoder.Decoder decoder = new javazoom.jl.decoder.Decoder();
            SourceDataLine line = null;
            float[] smoothGain = new float[]{0f};
            boolean firstAudio = true;
            double skippedMs = 0.0;
            double targetSeekMs = startSec * 1000.0;

            try {
                while (PLAY_GEN.get() == gen) {
                    if (paused) {
                        if (line != null && line.isRunning()) line.stop();
                        for (int i = 0; i < visualizerBands.length; i++) visualizerBands[i] *= 0.85f;
                        Thread.sleep(25);
                        continue;
                    }
                    if (line != null && !line.isRunning()) line.start();

                    javazoom.jl.decoder.Header header = bitstream.readFrame();
                    if (header == null) break;

                    if (startSec > 0 && skippedMs < targetSeekMs) {
                        skippedMs += header.ms_per_frame();
                        bitstream.closeFrame();
                        continue;
                    }

                    javazoom.jl.decoder.SampleBuffer output =
                            (javazoom.jl.decoder.SampleBuffer) decoder.decodeFrame(header, bitstream);
                    int sampleRate = output.getSampleFrequency();
                    int channels = output.getChannelCount();
                    int sampleCount = output.getBufferLength();
                    short[] samples = output.getBuffer();

                    if (line == null) {
                        activeSampleRate = Math.max(8000, sampleRate);
                        playedSamples = (long) Math.round((skippedMs / 1000.0) * activeSampleRate);
                        seekBaseSamples = playedSamples;
                        AudioFormat fmt = new AudioFormat((float) activeSampleRate, 16, channels, true, false);
                        DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
                        line = (SourceDataLine) AudioSystem.getLine(info);
                        line.open(fmt, 65536);
                        line.start();
                        activeLine = line;
                    }

                    if (firstAudio) {
                        firstAudio = false;
                        loading = false;
                        statusText = "Playing";
                    }

                    int byteLen = sampleCount * 2;
                    byte[] pcm = new byte[byteLen];
                    for (int i = 0; i < sampleCount; i++) {
                        short s = samples[i];
                        pcm[i * 2] = (byte) (s & 0xFF);
                        pcm[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
                    }
                    applyGainAndWritePcm(pcm, byteLen, channels, line, smoothGain);
                    bitstream.closeFrame();
                }
            } finally {
                try { bitstream.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void playWavStream(int gen, FluxMusicTrack track, String streamUrl, int startSec) throws Exception {
        try (var fileIn = new java.io.BufferedInputStream(java.nio.file.Files.newInputStream(java.nio.file.Path.of(streamUrl)), 65536);
             var rawAis = AudioSystem.getAudioInputStream(fileIn)) {
            AudioFormat baseFmt = rawAis.getFormat();
            int channels = Math.max(1, Math.min(2, baseFmt.getChannels()));
            int sampleRate = (int) Math.max(8000, baseFmt.getSampleRate());
            AudioFormat pcmFmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sampleRate, 16, channels, channels * 2, sampleRate, false);
            try (var ais = AudioSystem.getAudioInputStream(pcmFmt, rawAis)) {
                activeSampleRate = sampleRate;
                DataLine.Info info = new DataLine.Info(SourceDataLine.class, pcmFmt);
                SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
                line.open(pcmFmt, 65536);
                line.start();
                activeLine = line;

                if (startSec > 0) {
                    long bytesToSkip = (long) startSec * sampleRate * pcmFmt.getFrameSize();
                    long remaining = bytesToSkip;
                    while (remaining > 0 && PLAY_GEN.get() == gen) {
                        long skipped = ais.skip(remaining);
                        if (skipped <= 0) break;
                        remaining -= skipped;
                    }
                    playedSamples = (long) startSec * sampleRate;
                }
                seekBaseSamples = (long) startSec * sampleRate;

                byte[] buf = new byte[4096];
                float[] smoothGain = new float[]{0f};
                boolean firstAudio = true;
                while (PLAY_GEN.get() == gen) {
                    if (paused) {
                        if (line.isRunning()) line.stop();
                        for (int i = 0; i < visualizerBands.length; i++) visualizerBands[i] *= 0.85f;
                        Thread.sleep(25);
                        continue;
                    }
                    if (!line.isRunning()) line.start();
                    int read = ais.read(buf);
                    if (read < 0) break;
                    if (read == 0) continue;
                    if (firstAudio) {
                        firstAudio = false;
                        loading = false;
                        statusText = "Playing";
                    }
                    applyGainAndWritePcm(buf, read, channels, line, smoothGain);
                }
            }
        }
    }

    private static void playFfmpegStream(int gen, FluxMusicTrack track, String streamUrl, int startSec, String ffmpeg) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpeg);
        if (startSec > 0) {
            cmd.add("-ss");
            cmd.add(String.valueOf(startSec));
        }
        Collections.addAll(cmd, "-loglevel", "error", "-i", streamUrl, "-f", "s16le", "-ac", "2", "-ar", "44100", "-vn", "pipe:1");
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(false);
        Process proc = pb.start();
        activeFfmpeg = proc;

        activeSampleRate = 44100;
        seekBaseSamples = (long) startSec * 44100L;
        AudioFormat fmt = new AudioFormat(44100f, 16, 2, true, false);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
        SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
        line.open(fmt, 65536);
        line.start();
        activeLine = line;

        InputStream in = proc.getInputStream();
        byte[] buf = new byte[4096];
        float[] smoothGain = new float[]{0f};
        boolean firstAudio = true;

        while (PLAY_GEN.get() == gen) {
            if (paused) {
                if (line.isRunning()) line.stop();
                for (int i = 0; i < visualizerBands.length; i++) visualizerBands[i] *= 0.85f;
                Thread.sleep(25);
                continue;
            }
            if (!line.isRunning()) line.start();
            int read = in.read(buf);
            if (read < 0) break;
            if (read == 0) continue;
            if (firstAudio) {
                firstAudio = false;
                loading = false;
                statusText = "Playing";
            }
            applyGainAndWritePcm(buf, read, 2, line, smoothGain);
        }
    }

    private static void applyGainAndWritePcm(byte[] buf, int read, int channels, SourceDataLine line, float[] smoothGainRef) {
        float targetVol = FluxConfigManager.get().music.enabled
                ? Math.max(0f, Math.min(1f, FluxConfigManager.get().music.volume))
                : 0f;
        float targetGain = targetVol * targetVol;
        smoothGainRef[0] += (targetGain - smoothGainRef[0]) * 0.25f;
        float smoothGain = smoothGainRef[0];

        int frameBytes = Math.max(2, channels * 2);
        int frames = read / frameBytes;
        double energySum = 0.0;
        double vocalEnergySum = 0.0;
        for (int i = 0; i + frameBytes - 1 < read; i += frameBytes) {
            short l = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
            double monoNorm;
            int nl = Math.max(-32768, Math.min(32767, Math.round(l * smoothGain)));
            buf[i] = (byte) (nl & 0xFF);
            buf[i + 1] = (byte) ((nl >> 8) & 0xFF);

            if (channels >= 2) {
                short r = (short) ((buf[i + 2] & 0xFF) | (buf[i + 3] << 8));
                int nr = Math.max(-32768, Math.min(32767, Math.round(r * smoothGain)));
                buf[i + 2] = (byte) (nr & 0xFF);
                buf[i + 3] = (byte) ((nr >> 8) & 0xFF);
                monoNorm = (l + (double) r) / 65536.0;
                energySum += (Math.abs((double) l) + Math.abs((double) r)) / 65536.0;
            } else {
                monoNorm = l / 32768.0;
                energySum += Math.abs(monoNorm);
            }

            // Lightweight vocal-band (300Hz-3.4kHz) envelope independent of user volume
            double hp = 0.94 * (hpPrevY + monoNorm - hpPrevX);
            hpPrevX = monoNorm;
            hpPrevY = hp;
            double bp = lpPrevY + 0.35 * (hp - lpPrevY);
            lpPrevY = bp;
            vocalEnergySum += Math.abs(bp);
        }

        float rms = frames > 0 ? (float) Math.min(1.0, (energySum / frames) * 3.2) : 0f;
        double avgTotal = frames > 0 ? (energySum / frames) : 0.0;
        double avgVocal = frames > 0 ? (vocalEnergySum / frames) : 0.0;
        long nowMs = System.currentTimeMillis();
        if (avgTotal < 0.008 && avgVocal < 0.004) {
            if (silentAudioSinceMs == 0L) silentAudioSinceMs = nowMs;
            else if (nowMs - silentAudioSinceMs >= 420L) vocalSilent = true;
        } else {
            silentAudioSinceMs = 0L;
            vocalSilent = false;
        }
        for (int b = 0; b < visualizerBands.length; b++) {
            float mod = 0.60f + 0.40f * (float) Math.sin(nowMs * 0.008 + b * 1.45);
            float targetB = rms * mod;
            visualizerBands[b] = visualizerBands[b] * 0.65f + targetB * 0.35f;
        }

        line.write(buf, 0, frames * frameBytes);
        playedSamples += frames;
    }

    public static FluxMusicTrack getCurrentTrack() { return currentTrack; }
    public static boolean isPlaying() { return playing; }
    public static boolean isPaused() { return paused; }
    public static boolean isVocalSilent() { return vocalSilent; }
    public static boolean isLoading() { return loading; }
    public static boolean isSearching() { return searching; }
    public static String getStatusText() { return statusText; }
    public static int getElapsedSec() { return (int) (getElapsedMs() / 1000L); }
    public static long getElapsedMs() {
        SourceDataLine line = activeLine;
        int sr = Math.max(8000, activeSampleRate);
        if (line != null && line.isOpen()) {
            long posSamples = seekBaseSamples + line.getLongFramePosition();
            return (posSamples * 1000L) / sr;
        }
        return (playedSamples * 1000L) / sr;
    }
    public static float[] getVisualizerBands() { return visualizerBands; }
    public static List<FluxMusicTrack> getSearchResults() { return Collections.unmodifiableList(searchResults); }
    public static List<FluxMusicTrack> getQueue() { return Collections.unmodifiableList(queue); }
    public static int getQueueIndex() { return queueIndex; }
}
