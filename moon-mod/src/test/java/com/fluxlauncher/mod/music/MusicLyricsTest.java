package com.fluxlauncher.mod.music;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MusicLyricsTest {

    @Test
    void testEnhancedLrcWordTimestampsAndOffset() {
        String lrc = "\uFEFF[offset:200]\n[00:10.00]<00:10.00>Hello <00:10.50>world <00:11.00>again\n";
        List<FluxLyricsService.LyricLine> lines = FluxLyricsService.parseLrc(lrc);
        assertEquals(1, lines.size());
        FluxLyricsService.LyricLine line = lines.get(0);
        assertEquals(10200L, line.timeMs);
        assertEquals("Hello world again", line.text);
        assertEquals(3, line.words.size());
        assertEquals(10200L, line.words.get(0).timeMs);
        assertEquals(10700L, line.words.get(1).timeMs);
        assertEquals(11200L, line.words.get(2).timeMs);

        List<FluxLyricsService.LyricWord> resolved = FluxLyricsService.resolveLineWords(lines, 0, 180_000L);
        assertEquals(0, FluxLyricsService.findActiveWordIndex(resolved, 10200L));
        assertEquals(1, FluxLyricsService.findActiveWordIndex(resolved, 10800L));
        assertEquals(2, FluxLyricsService.findActiveWordIndex(resolved, 11300L));
    }

    @Test
    void testStandardLrcProportionalWordResolution() {
        String lrc = "[00:05.00]One two three\n[00:08.00]Next";
        List<FluxLyricsService.LyricLine> lines = FluxLyricsService.parseLrc(lrc);
        assertEquals(2, lines.size());
        List<FluxLyricsService.LyricWord> words = FluxLyricsService.resolveLineWords(lines, 0, 180_000L);
        assertEquals(3, words.size());
        assertEquals("One", words.get(0).text);
        assertEquals("two", words.get(1).text);
        assertEquals("three", words.get(2).text);
        assertEquals(5000L, words.get(0).timeMs);
        assertTrue(words.get(1).timeMs > 5000L && words.get(1).timeMs < 8000L);
        assertEquals(0, FluxLyricsService.findActiveWordIndex(words, 5100L));
        assertEquals(2, FluxLyricsService.findActiveWordIndex(words, 7900L));
    }

    @Test
    void testSrtParsing() {
        String srt = "1\n00:00:02,500 --> 00:00:05,000\nFirst line\n\n2\n00:00:05,200 --> 00:00:08,000\nSecond line\n";
        List<FluxLyricsService.LyricLine> lines = FluxLyricsService.parseSrt(srt);
        assertEquals(2, lines.size());
        assertEquals(2500L, lines.get(0).timeMs);
        assertEquals("First line", lines.get(0).text);
        assertEquals(5200L, lines.get(1).timeMs);
    }

    @Test
    void testUrduScriptPreservationAndShaping() {
        String urdu = "\u0633\u0644\u0627\u0645 \u062F\u0646\u06CC\u0627";
        FluxMusicTrack tr = new FluxMusicTrack("1", urdu, "\u0639\u0627\u0637\u0641", FluxMusicTrack.Source.LOCAL, "a.mp3", "", 180);
        assertEquals(urdu, tr.rawTitle);
        assertTrue(FluxUrduText.containsRtlScript(urdu));
        assertNotEquals("", FluxUrduText.shapeForImGui(urdu));
        assertEquals("Pasoori - Ali Sethi", FluxUrduText.shapeForImGui("Pasoori - Ali Sethi"));
    }

    @Test
    void testFilenameQueryNormalization() {
        assertEquals("Gal Sun", FluxLyricsService.normalizeQuerySegment("01 - Gal Sun Lyrics (Official Audio) [320kbps]"));
    }

    @Test
    void testSilenceStopDuringEmptyLrcOrInstrumentalGap() {
        String lrc = "[00:08.73]Line one\n[00:12.00]\n[00:30.00]Line two\n[00:34.00]Line three";
        List<FluxLyricsService.LyricLine> lines = FluxLyricsService.parseLrc(lrc);
        assertEquals(4, lines.size());
        assertEquals(-1, FluxLyricsService.findActiveLineIndex(lines, 5000L));   // intro
        assertEquals(0, FluxLyricsService.findActiveLineIndex(lines, 10000L));   // singing line 1
        assertEquals(-1, FluxLyricsService.findActiveLineIndex(lines, 14000L));  // silent break [00:12.00]
        assertEquals(2, FluxLyricsService.findActiveLineIndex(lines, 31000L));   // resumed singing line 2
        assertEquals(-1, FluxLyricsService.findActiveLineIndex(lines, 50000L));  // stopped after outro
    }

    @Test
    void testKrcAndNetEaseYrcSyllableMergingAndCreditsFilter() {
        String krc = "[0,2000]<0,500,0>Snow<500,500,0>man <1000,500,0>- <1500,500,0>Sia\n"
                + "[2160,1500]<0,500,0>Lyrics <500,500,0>by: <1000,500,0>Sia\n"
                + "[6500,3200]<0,500,0>Don't <500,700,0>cry <1200,900,0>snow<2100,600,0>man\n";
        List<FluxLyricsService.LyricLine> krcLines = FluxLyricsService.parseKrc(krc, "Sia Snowman");
        assertEquals(1, krcLines.size());
        FluxLyricsService.LyricLine line = krcLines.get(0);
        assertEquals("Don't cry snowman", line.text);
        assertEquals(3, line.words.size());
        assertEquals("snowman", line.words.get(2).text);
        assertEquals(7700L, line.words.get(2).timeMs);

        String yrc = "[1000,1500](1000,500,0)作词 : Test\n"
                + "[3000,2400](3000,400,0)When (3400,300,0)I (3700,500,0)dance\n";
        List<FluxLyricsService.LyricLine> yrcLines = FluxLyricsService.parseNetEaseYrc(yrc, "");
        assertEquals(1, yrcLines.size());
        assertEquals("When I dance", yrcLines.get(0).text);
        assertEquals(3, yrcLines.get(0).words.size());
        assertEquals(3400L, yrcLines.get(0).words.get(1).timeMs);
    }
}
