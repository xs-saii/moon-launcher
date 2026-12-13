package com.fluxlauncher.mod.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import java.nio.ByteBuffer;

/**
 * High-performance 2-pass hardware Gaussian backdrop blur for Flux Client.
 * Directly ported from ApertureMod / Star Client vector engine.
 * Downsamples the game framebuffer and applies separable horizontal and vertical
 * Gaussian convolution kernels via GLSL 330 shaders to produce authentic frosted glass.
 */
public final class FluxBackdropBlur {
    private static boolean inited = false;
    private static boolean failed = false;

    private static int fboA = 0, texA = 0;
    private static int fboB = 0, texB = 0;
    private static int texWidth = 0, texHeight = 0;

    private static int shaderProgram = 0;
    private static int uDirectionLoc = -1;
    private static int uRadiusLoc = -1;
    private static int quadVao = 0;
    private static int quadVbo = 0;

    private FluxBackdropBlur() {}

    public static int getGameColorTexture() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.getFramebuffer() != null) {
                var attachment = mc.getFramebuffer().getColorAttachment();
                if (attachment instanceof GlTexture glTex) {
                    return glTex.getGlId();
                }
            }
        } catch (Throwable t) {
            // Fallback handled in renderTexture
        }
        return 0;
    }

    private static final String VERTEX_SHADER =
        "#version 330 core\n" +
        "layout (location = 0) in vec2 aPos;\n" +
        "out vec2 vUv;\n" +
        "void main() {\n" +
        "    vUv = aPos * 0.5 + 0.5;\n" +
        "    gl_Position = vec4(aPos, 0.0, 1.0);\n" +
        "}\n";

    private static final String FRAGMENT_SHADER =
        "#version 330 core\n" +
        "uniform sampler2D uTex;\n" +
        "uniform vec2 uDirection;\n" +
        "uniform float uRadius;\n" +
        "in vec2 vUv;\n" +
        "out vec4 fragColor;\n" +
        "float hash12(vec2 p) {\n" +
        "    vec3 p3 = fract(vec3(p.xyx) * 0.1031);\n" +
        "    p3 += dot(p3, p3.yzx + 33.33);\n" +
        "    return fract((p3.x + p3.y) * p3.z);\n" +
        "}\n" +
        "void main() {\n" +
        "    vec2 texelSize = 1.0 / textureSize(uTex, 0);\n" +
        "    vec2 step = texelSize * uDirection;\n" +
        "    vec3 sum = vec3(0.0);\n" +
        "    float totalWeight = 0.0;\n" +
        "    float sigma = max(1.0, uRadius * 0.50);\n" +
        "    float twoSigmaSq = 2.0 * sigma * sigma;\n" +
        "    for (float i = -uRadius; i <= uRadius; i += 1.0) {\n" +
        "        float w = exp(-(i * i) / twoSigmaSq);\n" +
        "        sum += texture(uTex, clamp(vUv + step * i, vec2(0.001), vec2(0.999))).rgb * w;\n" +
        "        totalWeight += w;\n" +
        "    }\n" +
        "    vec3 col = sum / totalWeight;\n" +
        "    float dither = (hash12(gl_FragCoord.xy) - 0.5) / 255.0;\n" +
        "    fragColor = vec4(clamp(col + dither, 0.0, 1.0), 1.0);\n" +
        "}\n";

    public static void init() {
        if (inited || failed) return;
        try {
            int vert = compileShader(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int frag = compileShader(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            shaderProgram = GL20.glCreateProgram();
            GL20.glAttachShader(shaderProgram, vert);
            GL20.glAttachShader(shaderProgram, frag);
            GL20.glLinkProgram(shaderProgram);
            GL20.glDeleteShader(vert);
            GL20.glDeleteShader(frag);
            if (GL20.glGetProgrami(shaderProgram, GL20.GL_LINK_STATUS) == 0) {
                throw new IllegalStateException("Blur shader link failed: " + GL20.glGetProgramInfoLog(shaderProgram));
            }

            uDirectionLoc = GL20.glGetUniformLocation(shaderProgram, "uDirection");
            uRadiusLoc = GL20.glGetUniformLocation(shaderProgram, "uRadius");
            int uTexLoc = GL20.glGetUniformLocation(shaderProgram, "uTex");
            GL20.glUseProgram(shaderProgram);
            GL20.glUniform1i(uTexLoc, 0);
            GL20.glUseProgram(0);

            // Create Fullscreen Quad
            float[] quadVertices = {
                -1f,  1f,
                -1f, -1f,
                 1f,  1f,
                 1f, -1f
            };
            quadVao = GL30.glGenVertexArrays();
            quadVbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(quadVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, quadVertices, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 0, 0);
            GL30.glBindVertexArray(0);

            inited = true;
            System.out.println("[FluxBackdropBlur] Hardware backdrop blur shaders initialized successfully!");
        } catch (Throwable t) {
            System.err.println("[FluxBackdropBlur] Backdrop blur init failed: " + t);
            failed = true;
        }
    }

    private static int compileShader(int type, String src) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, src);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
            String log = GL20.glGetShaderInfoLog(shader);
            GL20.glDeleteShader(shader);
            throw new RuntimeException("Shader compilation failed: " + log);
        }
        return shader;
    }

    private static void setupTargets(int w, int h) {
        if (texWidth == w && texHeight == h && fboA != 0) return;
        texWidth = w;
        texHeight = h;

        if (fboA != 0) GL30.glDeleteFramebuffers(fboA);
        if (texA != 0) GL11.glDeleteTextures(texA);
        if (fboB != 0) GL30.glDeleteFramebuffers(fboB);
        if (texB != 0) GL11.glDeleteTextures(texB);

        fboA = GL30.glGenFramebuffers();
        texA = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texA);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboA);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texA, 0);
        checkFramebuffer();

        fboB = GL30.glGenFramebuffers();
        texB = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texB);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboB);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texB, 0);
        checkFramebuffer();

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    public static int renderBlur(int fbW, int fbH) {
        return renderTexture(getGameColorTexture(), fbW, fbH, 11f);
    }

    public static int renderMenuBlur(int fbW, int fbH) {
        return renderBlur(fbW, fbH);
    }

    public static int renderTexture(int inputTex, int fbW, int fbH) {
        return renderTexture(inputTex, fbW, fbH, 11f);
    }

    public static void applyBlurToCurrentFramebuffer(int fbW, int fbH) {
        if (failed || fbW <= 0 || fbH <= 0) return;
        GlState previous = new GlState();
        try {
            int blurredTex = renderBlur(fbW, fbH);
            if (blurredTex == 0) return;
            int targetW = Math.max(1, fbW / 2), targetH = Math.max(1, fbH / 2);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fboA);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previous.drawFbo);
            GL30.glBlitFramebuffer(0, 0, targetW, targetH, 0, 0, fbW, fbH,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        } catch (Throwable t) {
            System.err.println("[FluxBackdropBlur] applyBlurToCurrentFramebuffer failed: " + t);
        } finally {
            previous.restore();
        }
    }

    public static int renderTexture(int inputTex, int fbW, int fbH, float radius) {
        if (failed || fbW <= 0 || fbH <= 0) return 0;
        GlState previous = new GlState();
        try {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            if (!inited) init();
            if (failed) return 0;
            int targetW = Math.max(1, fbW / 2), targetH = Math.max(1, fbH / 2);
            setupTargets(targetW, targetH);
            // Scale blur radius proportionally to viewport size so frosted glass looks identical at any window size
            float resScale = Math.max(0.65f, Math.min(2.25f, Math.max(fbW, fbH) / 1280f));
            float effRadius = radius * resScale;
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
            GL11.glColorMask(true, true, true, true);
            GL33.glBindSampler(0, 0);

            // Clean 2x bilinear downsample into fboA first so no texels are skipped
            if (inputTex == 0) {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous.readFbo);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fboA);
                GL30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, targetW, targetH,
                        GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
                inputTex = texA;
            } else {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, inputTex);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboA);
                GL11.glViewport(0, 0, targetW, targetH);
                GL20.glUseProgram(shaderProgram);
                GL20.glUniform2f(uDirectionLoc, 0f, 0f);
                GL20.glUniform1f(uRadiusLoc, 0f);
                GL30.glBindVertexArray(quadVao);
                GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
                inputTex = texA;
            }

            GL11.glViewport(0, 0, targetW, targetH);
            GL20.glUseProgram(shaderProgram);
            GL30.glBindVertexArray(quadVao);

            // Iteration 1: Tight 1.0px step Gaussian H + V (zero pixelation)
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboB);
            GL20.glUniform2f(uDirectionLoc, 1.0f, 0f);
            GL20.glUniform1f(uRadiusLoc, effRadius);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, inputTex);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboA);
            GL20.glUniform2f(uDirectionLoc, 0f, 1.0f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texB);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

            // Iteration 2: Wide 1.65px step Gaussian H + V (creamy frosted glass)
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboB);
            GL20.glUniform2f(uDirectionLoc, 1.65f, 0f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texA);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboA);
            GL20.glUniform2f(uDirectionLoc, 0f, 1.65f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texB);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
            return texA;
        } catch (RuntimeException error) {
            failed = true;
            System.err.println("[FluxBackdropBlur] Backdrop blur disabled: " + error.getMessage());
            return 0;
        } finally {
            previous.restore();
        }
    }

    private static void checkFramebuffer() {
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete blur framebuffer: " + status);
        }
    }

    public static void dispose() {
        if (fboA != 0) GL30.glDeleteFramebuffers(fboA);
        if (fboB != 0) GL30.glDeleteFramebuffers(fboB);
        if (texA != 0) GL11.glDeleteTextures(texA);
        if (texB != 0) GL11.glDeleteTextures(texB);
        if (quadVbo != 0) GL15.glDeleteBuffers(quadVbo);
        if (quadVao != 0) GL30.glDeleteVertexArrays(quadVao);
        if (shaderProgram != 0) GL20.glDeleteProgram(shaderProgram);
        fboA = fboB = texA = texB = quadVbo = quadVao = shaderProgram = 0;
        texWidth = texHeight = 0;
        inited = failed = false;
    }

    private static final class GlState {
        final int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        final int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        final int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        final int buffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        final int[] viewport = new int[4];
        final ByteBuffer colorMask = BufferUtils.createByteBuffer(4);
        final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        final boolean srgb = GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
        final int texture, sampler;

        GlState() {
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            sampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            GL13.glActiveTexture(activeTexture);
        }

        void restore() {
            set(GL11.GL_BLEND, blend); set(GL11.GL_DEPTH_TEST, depth);
            set(GL11.GL_CULL_FACE, cull); set(GL11.GL_SCISSOR_TEST, scissor);
            set(GL30.GL_FRAMEBUFFER_SRGB, srgb);
            GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                    colorMask.get(2) != 0, colorMask.get(3) != 0);
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            GL20.glUseProgram(program);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL33.glBindSampler(0, sampler);
            GL13.glActiveTexture(activeTexture);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }

        private static void set(int capability, boolean enabled) {
            if (enabled) GL11.glEnable(capability); else GL11.glDisable(capability);
        }
    }
}
