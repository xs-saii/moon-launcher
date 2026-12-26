package com.fluxlauncher.mod.music;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Asynchronous album/video thumbnail loader and OpenGL texture cache for Music UI.
 * Supports JPEG/PNG natively via STBImage and falls back to FFmpeg for WebP/AVIF.
 */
public final class FluxMusicThumbnailCache {
    private FluxMusicThumbnailCache() {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final ExecutorService EXEC = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "FluxMusic-Thumb");
        t.setDaemon(true);
        return t;
    });

    private static final Map<String, byte[]> PENDING_BYTES = new ConcurrentHashMap<>();
    private static final Map<String, Integer> GL_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static long lastUploadNs = 0L;

    public static int getTextureId(String url) {
        if (url == null || url.isBlank()) return 0;
        Integer existing = GL_CACHE.get(url);
        if (existing != null) return existing;

        long now = System.nanoTime();
        if (now - lastUploadNs >= 16_000_000L) {
            byte[] raw = PENDING_BYTES.remove(url);
            if (raw != null) {
                lastUploadNs = now;
                int glId = uploadTexture(raw);
                GL_CACHE.put(url, glId);
                return glId;
            }
        }

        if (IN_FLIGHT.add(url)) {
            EXEC.submit(() -> {
                try {
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .timeout(Duration.ofSeconds(8))
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/125.0.0.0")
                            .GET()
                            .build();
                    HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                    if (res.statusCode() == 200 && res.body() != null && res.body().length > 64) {
                        byte[] imgBytes = res.body();
                        if (!canDecodeStb(imgBytes)) {
                            byte[] png = transcodeToPng(imgBytes);
                            if (png != null && png.length > 64) {
                                imgBytes = png;
                            }
                        }
                        PENDING_BYTES.put(url, imgBytes);
                    } else {
                        GL_CACHE.put(url, 0);
                    }
                } catch (Throwable t) {
                    GL_CACHE.put(url, 0);
                }
            });
        }
        return 0;
    }

    private static boolean canDecodeStb(byte[] data) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer rawBuf = BufferUtils.createByteBuffer(data.length);
            rawBuf.put(data).flip();
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer comp = stack.mallocInt(1);
            return STBImage.stbi_info_from_memory(rawBuf, w, h, comp);
        } catch (Throwable t) {
            return false;
        }
    }

    private static byte[] transcodeToPng(byte[] input) {
        String ffmpeg = FluxMusicService.findFfmpeg();
        if (ffmpeg == null) return null;
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    ffmpeg, "-y", "-loglevel", "error",
                    "-i", "pipe:0",
                    "-vf", "scale=128:128:force_original_aspect_ratio=increase,crop=128:128",
                    "-f", "image2pipe", "-vcodec", "png", "pipe:1"
            );
            Process p = pb.start();
            try (OutputStream os = p.getOutputStream()) {
                os.write(input);
                os.flush();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream is = p.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
            }
            p.waitFor(5, TimeUnit.SECONDS);
            return out.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int uploadTexture(byte[] data) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer rawBuf = BufferUtils.createByteBuffer(data.length);
            rawBuf.put(data).flip();

            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer comp = stack.mallocInt(1);
            STBImage.stbi_set_flip_vertically_on_load(false);
            ByteBuffer pixels = STBImage.stbi_load_from_memory(rawBuf, w, h, comp, 4);
            if (pixels == null) return 0;

            int width = w.get(0);
            int height = h.get(0);
            if (width <= 0 || height <= 0 || width > 4096 || height > 4096) {
                STBImage.stbi_image_free(pixels);
                return 0;
            }

            int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            int prevUnpackBuf = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            int prevRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            int prevSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
            int prevSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            int prevAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            int texId = GL11.glGenTextures();
            try {
                if (prevUnpackBuf != 0) {
                    GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
                }
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlign);
                if (prevUnpackBuf != 0) {
                    GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, prevUnpackBuf);
                }
                GL13.glActiveTexture(prevActiveTex);
                STBImage.stbi_image_free(pixels);
            }
            return texId;
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
