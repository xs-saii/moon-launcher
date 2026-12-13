package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import javax.imageio.ImageIO;
import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Enhanced screenshot manager for Flux Mod.
 * Provides interactive chat feedback: "Screen Shot Taken DATE / TIME [COPY] [OPEN FOLDER]",
 * automatic OS clipboard copying (both raw image & file transfer), and on-screen Flux notification toasts.
 */
public class ScreenshotManager {

    private static final DateTimeFormatter FILE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Extracts the saved screenshot File from vanilla's screenshot completion message.
     */
    public static File extractFileFromMessage(Text message) {
        if (message == null) return null;
        File fromEvent = extractFileFromClickEvent(message.getStyle() != null ? message.getStyle().getClickEvent() : null);
        if (fromEvent != null) return fromEvent;
        for (Text sibling : message.getSiblings()) {
            File f = extractFileFromMessage(sibling);
            if (f != null) return f;
        }
        // Fallback: search screenshots directory for the latest file created recently
        try {
            File runDir = MinecraftClient.getInstance().runDirectory;
            if (runDir != null) {
                File ssDir = new File(runDir, "screenshots");
                if (ssDir.exists()) {
                    File[] files = ssDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
                    if (files != null && files.length > 0) {
                        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
                        if (System.currentTimeMillis() - files[0].lastModified() < 30000) {
                            return files[0];
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static File extractFileFromClickEvent(ClickEvent ce) {
        if (ce == null) return null;
        try {
            Method m = ce.getClass().getMethod("file");
            Object res = m.invoke(ce);
            if (res instanceof File f && f.exists()) return f;
            if (res instanceof Path p && Files.exists(p)) return p.toFile();
        } catch (Throwable ignored) {}
        try {
            Method m = ce.getClass().getMethod("getValue");
            Object res = m.invoke(ce);
            if (res instanceof String pathStr) {
                File f = new File(pathStr);
                if (f.exists()) return f;
            }
        } catch (Throwable ignored) {}
        try {
            Method m = ce.getClass().getMethod("value");
            Object res = m.invoke(ce);
            if (res instanceof String pathStr) {
                File f = new File(pathStr);
                if (f.exists()) return f;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Formats the screenshot completion text into an interactive Lunar-style Flux widget:
     * Screen Shot Taken DATE / TIME [COPY] [OPEN FOLDER]
     */
    public static Text formatScreenshotMessage(Text originalMessage) {
        File file = extractFileFromMessage(originalMessage);
        if (file == null) {
            return originalMessage;
        }

        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.screenshot.copyToClipboard) {
            copyImageToClipboard(file);
        }

        String dateTimeStr = LocalDateTime.now().format(DISPLAY_FORMATTER);

        if (cfg.screenshot.showNotificationToast) {
            try {
                FluxToastManager.show("Screenshot Taken", dateTimeStr);
            } catch (Throwable ignored) {}
        }

        MutableText root = Text.empty();

        ClickEvent viewEvent = new ClickEvent.RunCommand("/flux_open_file:" + file.getAbsolutePath());
        ClickEvent copyEvent = new ClickEvent.RunCommand("/flux_copy_ss:" + file.getAbsolutePath());
        ClickEvent folderEvent = new ClickEvent.RunCommand("/flux_open_folder:" + file.getAbsolutePath());

        // 1. Title with Date & Time (Clickable to view image in OS viewer)
        MutableText titlePart = Text.literal("§b[Moon] §fScreen Shot Taken §b" + dateTimeStr + " ");
        titlePart.styled(s -> s.withClickEvent(viewEvent).withHoverEvent(new HoverEvent.ShowText(Text.literal("§7Click to open image: §f" + file.getName()))));
        root.append(titlePart);

        // 2. [COPY] Button (Clickable to copy screenshot to clipboard)
        MutableText copyPart = Text.literal("§8[§a§lCOPY§8] ");
        copyPart.styled(s -> s.withClickEvent(copyEvent).withHoverEvent(new HoverEvent.ShowText(Text.literal("§aClick to copy screenshot to clipboard"))));
        root.append(copyPart);

        // 3. [OPEN FOLDER] Button (Clickable to highlight screenshot in Explorer)
        MutableText folderPart = Text.literal("§8[§e§lOPEN FOLDER§8]");
        folderPart.styled(s -> s.withClickEvent(folderEvent).withHoverEvent(new HoverEvent.ShowText(Text.literal("§eClick to open screenshots folder in Explorer"))));
        root.append(folderPart);

        return root;
    }

    /**
     * Copies the image directly to the system clipboard with dual image and file-drop formats.
     * Compatible with Discord, Telegram, Windows Explorer, Chrome, and desktop apps.
     */
    public static void copyImageToClipboard(File file) {
        if (file == null || !file.exists()) return;

        new Thread(() -> {
            // Layer 1: Java AWT Clipboard with MultiTransferable (imageFlavor + javaFileListFlavor)
            try {
                BufferedImage bImage = ImageIO.read(file);
                if (bImage != null) {
                    MultiTransferable transferable = new MultiTransferable(bImage, file);
                    for (int attempt = 0; attempt < 5; attempt++) {
                        try {
                            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
                            clipboard.setContents(transferable, null);
                            break;
                        } catch (IllegalStateException e) {
                            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
                        }
                    }
                }
            } catch (Throwable ignored) {}

            // Layer 2: Windows PowerShell Set-Clipboard -Path for native Win32 CF_HDROP file list registration
            if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
                try {
                    ProcessBuilder pb = new ProcessBuilder(
                        "powershell.exe",
                        "-NoProfile",
                        "-NonInteractive",
                        "-WindowStyle", "Hidden",
                        "-Command",
                        "Set-Clipboard -Path '" + file.getAbsolutePath().replace("'", "''") + "'"
                    );
                    pb.redirectErrorStream(true);
                    pb.start();
                } catch (Throwable ignored) {}
            }
        }, "Flux-Clipboard-Copy").start();
    }

    /**
     * Opens the screenshot directory in Windows Explorer with the screenshot file highlighted.
     */
    public static void openFolder(File file) {
        if (file == null) return;
        new Thread(() -> {
            try {
                if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
                    new ProcessBuilder("explorer.exe", "/select,", file.getAbsolutePath()).start();
                } else {
                    File dir = file.isDirectory() ? file : file.getParentFile();
                    if (dir != null && Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(dir);
                    }
                }
            } catch (Throwable ignored) {}
        }, "Flux-Open-Folder").start();
    }

    /**
     * Opens the image file directly in the system image viewer.
     */
    public static void openFile(File file) {
        if (file == null || !file.exists()) return;
        new Thread(() -> {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(file);
                } else if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
                    new ProcessBuilder("cmd.exe", "/c", "start", "", file.getAbsolutePath()).start();
                }
            } catch (Throwable ignored) {}
        }, "Flux-Open-File").start();
    }

    public static void captureScreenshot(Path gameDir, Framebuffer framebuffer) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.screenshot.enabled) {
            return;
        }

        try {
            Path fluxScreenshotsDir = gameDir.resolve("screenshots").resolve(cfg.screenshot.subFolder);
            Files.createDirectories(fluxScreenshotsDir);

            String timestamp = LocalDateTime.now().format(FILE_FORMATTER);
            String fileName = "Moon_" + timestamp + ".png";
            File targetFile = fluxScreenshotsDir.resolve(fileName).toFile();

            NativeImage nativeImage = new NativeImage(framebuffer.textureWidth, framebuffer.textureHeight, false);
            nativeImage.writeTo(targetFile);

            if (cfg.screenshot.copyToClipboard) {
                copyImageToClipboard(targetFile);
            }

            if (cfg.screenshot.showNotificationToast) {
                FluxToastManager.show("Screenshot Saved", fileName);
            }
        } catch (Exception ignored) {}
    }

    /**
     * Dual-flavor transferable providing both raw BufferedImage bitmap and File list.
     */
    private static class MultiTransferable implements Transferable {
        private final BufferedImage image;
        private final List<File> files;

        public MultiTransferable(BufferedImage image, File file) {
            this.image = image;
            this.files = Collections.singletonList(file);
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.imageFlavor, DataFlavor.javaFileListFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor) || DataFlavor.javaFileListFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (DataFlavor.imageFlavor.equals(flavor)) {
                return image;
            }
            if (DataFlavor.javaFileListFlavor.equals(flavor)) {
                return files;
            }
            throw new UnsupportedFlavorException(flavor);
        }
    }
}
