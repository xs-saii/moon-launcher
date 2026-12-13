package com.fluxlauncher.mod.music;

public final class FluxMusicTrack {
    public enum Source {
        AUDIUS("AUDIUS"),
        LOCAL("LOCAL"),
        CUSTOM("CUSTOM");

        public final String badge;

        Source(String badge) {
            this.badge = badge;
        }
    }

    public final String id;
    public final String title;
    public final String artist;
    public final String rawTitle;
    public final String rawArtist;
    public final Source source;
    public final String streamUrl;
    public final String pageUrl;
    public volatile int durationSec;
    public final String thumbnailUrl;
    public final String lrcPath;

    public FluxMusicTrack(String id, String title, String artist, Source source,
                          String streamUrl, String pageUrl, int durationSec) {
        this(id, title, artist, source, streamUrl, pageUrl, durationSec, "", "");
    }

    public FluxMusicTrack(String id, String title, String artist, Source source,
                          String streamUrl, String pageUrl, int durationSec, String thumbnailUrl) {
        this(id, title, artist, source, streamUrl, pageUrl, durationSec, thumbnailUrl, "");
    }

    public FluxMusicTrack(String id, String title, String artist, Source source,
                          String streamUrl, String pageUrl, int durationSec, String thumbnailUrl, String lrcPath) {
        this.id = id != null ? id : "";
        String rTitle = sanitizeDisplay(title);
        String rArtist = sanitizeDisplay(artist);
        this.rawTitle = !rTitle.isEmpty() ? rTitle : "Unknown Track";
        this.rawArtist = !rArtist.isEmpty() ? rArtist : "Unknown Artist";
        this.title = FluxUrduText.shapeForImGui(this.rawTitle);
        this.artist = FluxUrduText.shapeForImGui(this.rawArtist);
        this.source = source != null ? source : Source.AUDIUS;
        this.streamUrl = streamUrl != null ? streamUrl : "";
        this.pageUrl = pageUrl != null ? pageUrl : "";
        this.durationSec = Math.max(0, durationSec);
        this.thumbnailUrl = thumbnailUrl != null ? thumbnailUrl : "";
        this.lrcPath = lrcPath != null ? lrcPath : "";
    }

    public String formattedDuration() {
        if (durationSec <= 0) {
            return "--:--";
        }
        return formatSeconds(durationSec);
    }

    public static String formatSeconds(int totalSec) {
        int sec = Math.max(0, totalSec);
        int m = sec / 60;
        int s = sec % 60;
        return String.format("%d:%02d", m, s);
    }

    /**
     * Normalizes typographic punctuation and removes surrogate emojis/control characters
     * while preserving Latin, Urdu/Perso-Arabic (U+0600..U+06FF), and presentation characters.
     */
    public static String sanitizeDisplay(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String s = raw
                .replace('\u2014', '-')
                .replace('\u2013', '-')
                .replace('\u2022', '-')
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace('\uFF5C', '|')
                .replace('\u00A0', ' ');
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if ((cp >= 0x20 && cp <= 0x7E)
                    || (cp >= 0x00A1 && cp <= 0x024F)
                    || (cp >= 0x0600 && cp <= 0x06FF)
                    || (cp >= 0x0750 && cp <= 0x077F)
                    || (cp >= 0x08A0 && cp <= 0x08FF)
                    || (cp >= 0xFB50 && cp <= 0xFDFF)
                    || (cp >= 0xFE70 && cp <= 0xFEFF)) {
                out.appendCodePoint(cp);
            }
        }
        return out.toString().replaceAll("\\s{2,}", " ").trim();
    }

    public static String sanitizeAscii(String raw) {
        return sanitizeDisplay(raw);
    }
}
