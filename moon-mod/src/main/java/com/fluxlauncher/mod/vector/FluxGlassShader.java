package com.fluxlauncher.mod.vector;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import java.nio.ByteBuffer;

/**
 * Single-Pass Rounded-Rectangle Signed-Distance-Field (SDF) Glass Shader for Flux Client.
 * 
 * Accurately implements the material specification:
 * - Anti-aliased rounded geometry via screen-space signed-distance-field
 * - Translucent charcoal base fill: RGBA(38, 38, 42, 190) -> RGBA(65, 65, 69, 210) -> RGBA(30, 30, 34, 220)
 * - Vertical surface shine: Top +5%/+12%, Mid +2%/+5%, Bottom -4%/+1%
 * - Clipped internal illumination: Soft 6.5% white glow fading inward from upper edge
 * - Directional specular edge highlight: White 20%/45% outline with 8%/18% upper-edge shine
 * - Single-pass evaluation without separate framebuffers or per-button blur passes
 */
public final class FluxGlassShader {
    private static boolean inited = false;
    private static boolean failed = false;

    private static int program = 0;
    private static int uResolutionLoc = -1;
    private static int uRectLoc = -1;
    private static int uRadiusLoc = -1;
    private static int uHoverLoc = -1;
    private static int uPressedLoc = -1;

    private static int quadVao = 0;
    private static int quadVbo = 0;

    private FluxGlassShader() {}

    private static final String VERTEX_SHADER =
        "#version 330 core\n" +
        "layout (location = 0) in vec2 aPos;\n" +
        "void main() {\n" +
        "    gl_Position = vec4(aPos, 0.0, 1.0);\n" +
        "}\n";

    private static final String FRAGMENT_SHADER =
        "#version 330 core\n" +
        "uniform vec2 uResolution;\n" +
        "uniform vec4 uRect; // x, y, w, h\n" +
        "uniform float uRadius;\n" +
        "uniform float uHover;\n" +
        "uniform float uPressed;\n" +
        "out vec4 fragColor;\n" +
        "\n" +
        "float roundedBoxSDF(vec2 p, vec2 b, float r) {\n" +
        "    vec2 q = abs(p) - b + vec2(r);\n" +
        "    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n" +
        "}\n" +
        "\n" +
        "void main() {\n" +
        "    vec2 pos = gl_FragCoord.xy;\n" +
        "    pos.y = uResolution.y - pos.y; // Match screen-space top-left coordinate system\n" +
        "\n" +
        "    vec2 halfSize = uRect.zw * 0.5;\n" +
        "    vec2 rectCenter = uRect.xy + halfSize;\n" +
        "\n" +
        "    float d = roundedBoxSDF(pos - rectCenter, halfSize, uRadius);\n" +
        "    if (d > 1.5) discard;\n" +
        "\n" +
        "    float edgeAlpha = clamp(0.5 - d, 0.0, 1.0);\n" +
        "    float yNorm = clamp((pos.y - uRect.y) / max(1.0, uRect.w), 0.0, 1.0);\n" +
        "\n" +
        "    // 1. Base Charcoal Fill\n" +
        "    vec4 colDefault = vec4(38.0 / 255.0, 38.0 / 255.0, 42.0 / 255.0, 190.0 / 255.0);\n" +
        "    vec4 colHover   = vec4(65.0 / 255.0, 65.0 / 255.0, 69.0 / 255.0, 210.0 / 255.0);\n" +
        "    vec4 colPressed = vec4(30.0 / 255.0, 30.0 / 255.0, 34.0 / 255.0, 220.0 / 255.0);\n" +
        "    vec4 baseCol = mix(colDefault, colHover, uHover);\n" +
        "    baseCol = mix(baseCol, colPressed, uPressed);\n" +
        "\n" +
        "    // 2. Internal Surface Lighting & Clipped Inner Glow\n" +
        "    float innerGlow = (1.0 - smoothstep(0.0, 0.18, yNorm)) * 0.065 * uHover;\n" +
        "    float topShine = mix(0.05, 0.12, uHover) + innerGlow;\n" +
        "    float midShine = mix(0.02, 0.05, uHover);\n" +
        "    float botShine = mix(-0.04, 0.01, uHover);\n" +
        "\n" +
        "    float shine = yNorm <= 0.5 ? mix(topShine, midShine, yNorm * 2.0) : mix(midShine, botShine, (yNorm - 0.5) * 2.0);\n" +
        "    if (shine >= 0.0) {\n" +
        "        baseCol.rgb = mix(baseCol.rgb, vec3(1.0), shine);\n" +
        "        baseCol.a = min(1.0, baseCol.a + shine * 0.5);\n" +
        "    } else {\n" +
        "        baseCol.rgb = mix(baseCol.rgb, vec3(0.0), -shine);\n" +
        "    }\n" +
        "\n" +
        "    // 3. Directional Specular Edge Highlight and Thin Outer Border\n" +
        "    float borderDist = abs(d + 0.5) - 0.5;\n" +
        "    float borderMask = clamp(0.5 - borderDist, 0.0, 1.0);\n" +
        "\n" +
        "    float outlineAlpha = mix(0.20, 0.45, uHover);\n" +
        "    if (uPressed > 0.0) outlineAlpha = mix(outlineAlpha, 0.28, uPressed);\n" +
        "\n" +
        "    float upperAlpha = mix(0.08, 0.18, uHover) * (1.0 - uPressed * 0.7);\n" +
        "    float topFactor = clamp((rectCenter.y - pos.y + uRadius) / max(1.0, halfSize.y), 0.0, 1.0);\n" +
        "    float finalBorderAlpha = outlineAlpha + upperAlpha * topFactor;\n" +
        "\n" +
        "    vec4 finalColor = mix(baseCol, vec4(1.0, 1.0, 1.0, 1.0), borderMask * finalBorderAlpha);\n" +
        "    fragColor = vec4(finalColor.rgb, finalColor.a * edgeAlpha);\n" +
        "}\n";

    public static synchronized void init() {
        if (inited || failed) return;
        try {
            int vert = compileShader(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int frag = compileShader(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);

            program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vert);
            GL20.glAttachShader(program, frag);
            GL20.glLinkProgram(program);
            GL20.glDeleteShader(vert);
            GL20.glDeleteShader(frag);

            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
                throw new IllegalStateException("Glass SDF shader link failed: " + GL20.glGetProgramInfoLog(program));
            }

            uResolutionLoc = GL20.glGetUniformLocation(program, "uResolution");
            uRectLoc = GL20.glGetUniformLocation(program, "uRect");
            uRadiusLoc = GL20.glGetUniformLocation(program, "uRadius");
            uHoverLoc = GL20.glGetUniformLocation(program, "uHover");
            uPressedLoc = GL20.glGetUniformLocation(program, "uPressed");

            // Fullscreen quad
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
            System.out.println("[FluxGlassShader] Hardware single-pass glass SDF shader initialized successfully!");
        } catch (Throwable t) {
            failed = true;
            System.err.println("[FluxGlassShader] Failed to initialize SDF glass shader: " + t);
        }
    }

    public static void drawGlassRect(float x, float y, float w, float h, float radius,
                                     float hover, float pressed, float screenW, float screenH) {
        if (!inited && !failed) {
            init();
        }
        if (!inited) return;

        GlState prev = new GlState();
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GL20.glUseProgram(program);
            GL20.glUniform2f(uResolutionLoc, screenW, screenH);
            GL20.glUniform4f(uRectLoc, x, y, w, h);
            GL20.glUniform1f(uRadiusLoc, radius);
            GL20.glUniform1f(uHoverLoc, hover);
            GL20.glUniform1f(uPressedLoc, pressed);

            GL30.glBindVertexArray(quadVao);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
            GL30.glBindVertexArray(0);
        } finally {
            prev.restore();
        }
    }

    private static int compileShader(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == 0) {
            String log = GL20.glGetShaderInfoLog(id);
            GL20.glDeleteShader(id);
            throw new IllegalStateException("Shader compilation failed: " + log);
        }
        return id;
    }

    public static synchronized void dispose() {
        if (quadVbo != 0) GL15.glDeleteBuffers(quadVbo);
        if (quadVao != 0) GL30.glDeleteVertexArrays(quadVao);
        if (program != 0) GL20.glDeleteProgram(program);
        quadVbo = quadVao = program = 0;
        inited = false;
        failed = false;
    }

    private static final class GlState {
        final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        final int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        final int buffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        GlState() {}

        void restore() {
            if (blend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
            if (depth) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (cull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            GL20.glUseProgram(program);
        }
    }
}
