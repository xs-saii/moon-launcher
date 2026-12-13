package com.fluxlauncher.mod.tools;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Deterministic programmatic pixel art generator for Flux Mod textures.
 * Conforms 100% to project mandate: zero AI art, zero third-party packs,
 * unified Kinetic Flux cyber palette and 16x16 / 32x32 pixel matrices.
 */
public class GeneratePixelIcons {

    private static final int C_TRANS = 0x00000000;
    private static final int C_DARK  = 0xFF0F172A; // Dark slate border
    private static final int C_WHITE = 0xFFF8FAFC; // High contrast white
    private static final int C_MUTED = 0xFF94A3B8; // Slate grey
    private static final int C_CYAN  = 0xFF38BDF8; // Kinetic Flux cyan
    private static final int C_GLOW  = 0xFF7DD3FC; // Highlight light cyan
    private static final int C_DEEP  = 0xFF0284C7; // Shadow deep cyan

    private static final Map<Character, Integer> PALETTE = new HashMap<>();

    static {
        PALETTE.put('.', C_TRANS);
        PALETTE.put('#', C_DARK);
        PALETTE.put('W', C_WHITE);
        PALETTE.put('M', C_MUTED);
        PALETTE.put('C', C_CYAN);
        PALETTE.put('G', C_GLOW);
        PALETTE.put('D', C_DEEP);
    }

    private static BufferedImage renderMatrix(String[] rows, int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            String row = (y < rows.length) ? rows[y] : "";
            for (int x = 0; x < width; x++) {
                char ch = (x < row.length()) ? row.charAt(x) : '.';
                int color = PALETTE.getOrDefault(ch, C_TRANS);
                img.setRGB(x, y, color);
            }
        }
        return img;
    }

    public static void generateAll(Path outputDir) throws IOException {
        Files.createDirectories(outputDir);

        // 1. icon_fps.png (16x16)
        String[] fpsMatrix = {
            "................",
            ".##############.",
            ".#WWWWWWWWWWWW#.",
            ".#W..........W#.",
            ".#W..G.......W#.",
            ".#W.G.G...G..W#.",
            ".#W.C..G.C.G.W#.",
            ".#W.C...C...CW#.",
            ".#W.D.......CW#.",
            ".#W..........W#.",
            ".#WWWWWWWWWWWW#.",
            ".##############.",
            "......####......",
            ".....#CCCC#.....",
            "....#CCCCCC#....",
            "................"
        };
        save(outputDir, "icon_fps.png", renderMatrix(fpsMatrix, 16, 16));

        // 2. icon_cps.png (16x16)
        String[] cpsMatrix = {
            ".....####.......",
            "....#CGCG#..G...",
            "...#CGGGGC#..C..",
            "...#CGCCC#...G..",
            "...#CDDDC#......",
            "...#C#WW#W#.....",
            "..#WW#WW#WW#....",
            "..#WW#WW#WW#....",
            "..#WWWWWWWW#....",
            "..#WWWWWWWW#....",
            "..#WWWWWWWW#....",
            "..#WWWWWWWW#....",
            "...#WWWWWW#.....",
            "....######......",
            "................",
            "................"
        };
        save(outputDir, "icon_cps.png", renderMatrix(cpsMatrix, 16, 16));

        // 3. icon_keystrokes.png (16x16)
        String[] keystrokesMatrix = {
            "................",
            ".....######.....",
            ".....#CGGC#.....",
            ".....#CCCC#.....",
            ".....######.....",
            ".####.####.####.",
            ".#WW#.#WW#.#WW#.",
            ".#WW#.#WW#.#WW#.",
            ".####.####.####.",
            "................",
            "..############..",
            "..#WWWWWWWWWW#..",
            "..############..",
            "................",
            "................",
            "................"
        };
        save(outputDir, "icon_keystrokes.png", renderMatrix(keystrokesMatrix, 16, 16));

        // 4. icon_coords.png (16x16)
        String[] coordsMatrix = {
            ".......##.......",
            ".......#G#......",
            ".......#G#......",
            ".......#C#......",
            ".......#C#......",
            "..##...#C#...##.",
            ".#GG####D####GG#",
            ".#GCDDDDCDDDDC#.",
            ".#GG####D####GG#",
            "..##...#C#...##.",
            ".......#C#......",
            ".......#C#......",
            ".......#G#......",
            ".......#G#......",
            ".......##.......",
            "................"
        };
        save(outputDir, "icon_coords.png", renderMatrix(coordsMatrix, 16, 16));

        // 5. icon_freelook.png (16x16)
        String[] freelookMatrix = {
            "......#GG#......",
            "....#C....C#....",
            "...G........G...",
            "..#..######..#..",
            ".#..#WWWWWW#..#.",
            ".#.#WW#GG#WW#.#.",
            ".##WW#G##G#WW##.",
            ".#.##W#GG#W##.#.",
            ".#..#WWWWWW#..#.",
            "..#..######..#..",
            "...C........C...",
            "....#G....G#....",
            "......#CC#......",
            ".......##.......",
            "................",
            "................"
        };
        save(outputDir, "icon_freelook.png", renderMatrix(freelookMatrix, 16, 16));

        // 6. icon_zoom.png (16x16)
        String[] zoomMatrix = {
            "...######.......",
            "..#CGGGGC#......",
            ".#CG....GC#.....",
            ".#GG....GG#.....",
            ".#GG.GG.GG#.....",
            ".#CG....GC#.....",
            "..#CGGGGC#......",
            "...######C#.....",
            "........#DC#....",
            ".........#DC#...",
            "..........#DC#..",
            "...........#DC#.",
            "............#DC#",
            ".............##.",
            "................",
            "................"
        };
        save(outputDir, "icon_zoom.png", renderMatrix(zoomMatrix, 16, 16));

        // 7. icon_movement.png (16x16)
        String[] movementMatrix = {
            "................",
            "....#G..........",
            "..#CCCG#........",
            ".#CGGCCC#.......",
            "..#CCCCG#.......",
            "...#CCCC#.......",
            "....#CCC######..",
            "....#CC#WWWWWW#.",
            "....#C#WWWWWWWW#",
            "....#C#WWWWWWWW#",
            "...#CC#WWWWWWWW#",
            "..#CCC#WWWWWWWW#",
            "..#CCCCCCCCCCCC#",
            "...############.",
            "................",
            "................"
        };
        save(outputDir, "icon_movement.png", renderMatrix(movementMatrix, 16, 16));

        // 8. icon_ping.png (16x16)
        String[] pingMatrix = {
            "................",
            ".............##.",
            ".............#G#",
            ".........##..#C#",
            ".........#G#.#C#",
            ".....##..#C#.#C#",
            ".....#G#.#C#.#C#",
            ".##..#C#.#C#.#C#",
            ".#G#.#C#.#C#.#C#",
            ".#C#.#C#.#C#.#C#",
            ".#C#.#C#.#C#.#C#",
            ".#D#.#D#.#D#.#D#",
            ".##..##..##..##.",
            "................",
            "................",
            "................"
        };
        save(outputDir, "icon_ping.png", renderMatrix(pingMatrix, 16, 16));

        // 9. icon_armor.png (16x16)
        String[] armorMatrix = {
            ".##############.",
            ".#WWWWWWWWWWWW#.",
            ".#WWWW#GG#WWWW#.",
            ".#WWW#GCCC#WWW#.",
            ".#WW#GCCGGC#WW#.",
            ".#WW#CGCCGC#WW#.",
            ".#WW#CGDDGC#WW#.",
            ".#WWW#GDDG#WWW#.",
            "..#WWW#GG#WWW#..",
            "...#WWWWWWWW#...",
            "....#WWWWWW#....",
            ".....#WWWW#.....",
            "......#WW#......",
            ".......##.......",
            "................",
            "................"
        };
        save(outputDir, "icon_armor.png", renderMatrix(armorMatrix, 16, 16));

        // 10. icon_screenshot.png (16x16)
        String[] screenshotMatrix = {
            "................",
            ".....####.......",
            ".....#GG#.......",
            "..##########....",
            ".#WWWWWWWWWW#...",
            ".#W..####..W#...",
            ".#W.#CGGC#.W#...",
            ".#W#CG##GC#W#...",
            ".#W#CG##GC#W#...",
            ".#W.#CGGC#.W#...",
            ".#W..####..W#...",
            ".#WWWWWWWWWW#...",
            "..##########....",
            "................",
            "................",
            "................"
        };
        save(outputDir, "icon_screenshot.png", renderMatrix(screenshotMatrix, 16, 16));

        // 11. icon_hud_editor.png (16x16)
        String[] hudEditorMatrix = {
            ".......##.......",
            "......#GG#......",
            ".....#CCCC#.....",
            "......#DD#......",
            "..#....##....#..",
            ".#G#...##...#G#.",
            "#CCC####D####CCC#",
            ".#D#...##...#D#.",
            "..#....##....#..",
            "......#DD#......",
            ".....#CCCC#.....",
            "......#GG#......",
            ".......##.......",
            "................",
            "................",
            "................"
        };
        save(outputDir, "icon_hud_editor.png", renderMatrix(hudEditorMatrix, 16, 16));

        // 12. icon_settings.png (16x16)
        String[] settingsMatrix = {
            ".....######.....",
            ".....#WWWW#.....",
            "..##..#WW#..##..",
            ".#WW###WW###WW#.",
            ".#WW#WWWWWW#WW#.",
            "..##WW#GG#WW##..",
            ".####W#GG#W####.",
            ".#WWWWGGGGWWWW#.",
            ".#WWWWGGGGWWWW#.",
            ".####W#GG#W####.",
            "..##WW#GG#WW##..",
            ".#WW#WWWWWW#WW#.",
            ".#WW###WW###WW#.",
            "..##..#WW#..##..",
            ".....#WWWW#.....",
            ".....######....."
        };
        save(outputDir, "icon_settings.png", renderMatrix(settingsMatrix, 16, 16));

        // 13. icon_language.png (16x16)
        String[] langMatrix = {
            "......####......",
            "....##CCCC##....",
            "...#CCG##GCC#...",
            "..#CCG#..#GCC#..",
            ".#CCCG#..#GCCC#.",
            ".#CCCC####CCCC#.",
            "#CCCCCC##CCCCCC#",
            "#CCCCCC##CCCCCC#",
            "#CCCCCC##CCCCCC#",
            "#CCCCCC##CCCCCC#",
            ".#CCCC####CCCC#.",
            ".#CCCG#..#GCCC#.",
            "..#CCG#..#GCC#..",
            "...#CCG##GCC#...",
            "....##CCCC##....",
            "......####......"
        };
        save(outputDir, "icon_language.png", renderMatrix(langMatrix, 16, 16));

        // 14. icon_realms.png (16x16)
        String[] realmsMatrix = {
            "................",
            ".#..#......#..#.",
            ".#CC#..##..#CC#.",
            ".#CC#.#CC#.#CC#.",
            ".#CC###CC###CC#.",
            ".#CCCCCCCCCCCC#.",
            ".#CGGGGGGGGGGC#.",
            ".#CGCC#CC#CCGC#.",
            ".#CGCC#CC#CCGC#.",
            ".#CGCCCCCCCCGC#.",
            ".#CGGGGGGGGGGC#.",
            ".#CCCCCCCCCCCC#.",
            ".#CGCCCCCCCCGC#.",
            "..############..",
            "................",
            "................"
        };
        save(outputDir, "icon_realms.png", renderMatrix(realmsMatrix, 16, 16));

        // 15. icon_accessibility.png (16x16)
        String[] accessMatrix = {
            "......####......",
            ".....#CCCC#.....",
            ".....#CGGC#.....",
            "......####......",
            "................",
            ".##############.",
            "#CCCCCCCCCCCCCC#",
            "#CGGGGGGGGGGGGC#",
            ".####CC##CC####.",
            "....#CC##CC#....",
            "....#CC##CC#....",
            "....#CC##CC#....",
            "...#CCC##CCC#...",
            "...#CC#..#CC#...",
            "...##......##...",
            "................"
        };
        save(outputDir, "icon_accessibility.png", renderMatrix(accessMatrix, 16, 16));

        // 16. icon_close.png (16x16)
        String[] closeMatrix = {
            "................",
            "..##........##..",
            ".#CC#......#CC#.",
            "..#CC#....#CC#..",
            "...#CC#..#CC#...",
            "....#CCCCCD#....",
            ".....#CGGC#.....",
            ".....#CGGC#.....",
            "....#DCCCCC#....",
            "...#CC#..#CC#...",
            "..#CC#....#CC#..",
            ".#CC#......#CC#.",
            "..##........##..",
            "................",
            "................",
            "................"
        };
        save(outputDir, "icon_close.png", renderMatrix(closeMatrix, 16, 16));

        // 17. logo_flux_32.png (32x32)
        BufferedImage logo = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        String[] logoMatrix = {
            "................................",
            ".........##############.........",
            "........#CGGGGGGGGGGGGC#........",
            ".......#CGGGGGGGGGGGGGGC#.......",
            "......#CGCCCCCCCCCCCCCCGC#......",
            ".....#CGCC############CCGC#.....",
            "....#CGCC#............#CCGC#....",
            "...#CGCC#..............#CCGC#...",
            "...#CGCC#...########...#CCGC#...",
            "...#CGCC#..#CGGGGGGC#..#CCGC#...",
            "...#CGCC#.#CGCCCCCCGC#.#CCGC#...",
            "...#CGCC#.#CGCC####CC#.#CCGC#...",
            "...#CGCC#.#CGCC#.......#CCGC#...",
            "...#CGCC#.#CGCC#................",
            "...#CGCC#.#CGCC#######..........",
            "...#CGCC#.#CGCCCCCCCCC#.........",
            "...#CGCC#.#CGGGGGGGGGGC#........",
            "...#CGCC#..###########CC#.......",
            "...#CGCC#............#CC#.......",
            "...#CGCC#...#######..#CC#.......",
            "...#CGCC#..#CGCCCC#..#CC#.......",
            "...#CGCC#.#CGCCCC#...#CC#.......",
            "...#CGCC#.#CGCC##....#CC#.......",
            "...#CGCC#.#CGCC#.....#CC#.......",
            "...#CGCC#.#CGCC#.....#CC#.......",
            "...#CGCC#.#CGCC#.....#CC#.......",
            "...#CGCC#..####......#CC#.......",
            "...#CGCC#............#CC#.......",
            "...#CGCCC############CCC#.......",
            "....#CGGGGGGGGGGGGGGGGC#........",
            ".....#CDDDDDDDDDDDDDDC#.........",
            "......################.........."
        };
        save(outputDir, "logo_flux_32.png", renderMatrix(logoMatrix, 32, 32));
    }

    private static void save(Path dir, String fileName, BufferedImage img) throws IOException {
        File file = dir.resolve(fileName).toFile();
        ImageIO.write(img, "PNG", file);
    }

    @Test
    void testGenerateAllIcons() throws IOException {
        Path target = Paths.get("build/tmp/test-icons");
        Files.createDirectories(target);
        generateAll(target);

        // Verify all exist in build target
        String[] expected = {
            "icon_fps.png", "icon_cps.png", "icon_keystrokes.png",
            "icon_coords.png", "icon_freelook.png", "icon_zoom.png",
            "icon_movement.png", "icon_ping.png", "icon_armor.png",
            "icon_screenshot.png", "icon_hud_editor.png", "icon_settings.png",
            "icon_language.png", "icon_realms.png", "icon_accessibility.png",
            "icon_close.png", "logo_flux_32.png"
        };

        for (String name : expected) {
            Path p = target.resolve(name);
            assertTrue(Files.exists(p), "Missing expected generated icon: " + name);
        }
    }
}
