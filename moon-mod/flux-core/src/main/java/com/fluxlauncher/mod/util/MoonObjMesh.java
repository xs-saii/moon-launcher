package com.fluxlauncher.mod.util;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight Wavefront .obj triangle mesh loader for sculpted 3D accessories.
 * Shared across 1.21.11 and 26.1-26.4 in flux-core.
 */
public final class MoonObjMesh {
    public final float[] vx;
    public final float[] vy;
    public final float[] vz;
    public final float[] nx;
    public final float[] ny;
    public final float[] nz;
    public final float[] r;
    public final float[] g;
    public final float[] b;
    public final int triCount;

    private static final Map<String, MoonObjMesh> CACHE = new ConcurrentHashMap<String, MoonObjMesh>();

    private MoonObjMesh(float[] vx, float[] vy, float[] vz,
                        float[] nx, float[] ny, float[] nz,
                        float[] r, float[] g, float[] b, int triCount) {
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.r = r;
        this.g = g;
        this.b = b;
        this.triCount = triCount;
    }

    public static MoonObjMesh loadResource(String id) {
        if (id == null || id.isEmpty()) return null;
        MoonObjMesh cached = CACHE.get(id);
        if (cached != null) return cached;

        String path = "/assets/fluxmod/models/accessories/" + id + ".obj";
        try (InputStream in = MoonObjMesh.class.getResourceAsStream(path)) {
            if (in == null) return null;
            MoonObjMesh mesh = parse(in);
            if (mesh != null) {
                CACHE.put(id, mesh);
            }
            return mesh;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static MoonObjMesh parse(InputStream in) throws Exception {
        List<Float> verts = new ArrayList<Float>(1024);
        List<Float> norms = new ArrayList<Float>(1024);
        List<Integer> faces = new ArrayList<Integer>(2048); // v0,v1,v2, n0,n1,n2, cr,cg,cb (scaled 0..1000)

        float curR = 1.0f, curG = 1.0f, curB = 1.0f;
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("usemtl ")) {
                String mat = line.substring(7).trim();
                // Format: mat_RRGGBB or named presets
                int idx = mat.lastIndexOf('_');
                if (idx >= 0 && mat.length() - idx - 1 == 6) {
                    try {
                        int rgb = Integer.parseInt(mat.substring(idx + 1), 16);
                        curR = ((rgb >> 16) & 0xFF) / 255.0f;
                        curG = ((rgb >> 8) & 0xFF) / 255.0f;
                        curB = (rgb & 0xFF) / 255.0f;
                    } catch (NumberFormatException ignored) {}
                }
            } else if (line.startsWith("v ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 4) {
                    verts.add(Float.parseFloat(parts[1]));
                    verts.add(Float.parseFloat(parts[2]));
                    verts.add(Float.parseFloat(parts[3]));
                }
            } else if (line.startsWith("vn ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 4) {
                    norms.add(Float.parseFloat(parts[1]));
                    norms.add(Float.parseFloat(parts[2]));
                    norms.add(Float.parseFloat(parts[3]));
                }
            } else if (line.startsWith("f ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 4) {
                    int nVerts = parts.length - 1;
                    int[] vi = new int[nVerts];
                    int[] ni = new int[nVerts];
                    for (int i = 0; i < nVerts; i++) {
                        String[] sub = parts[i + 1].split("/");
                        vi[i] = Integer.parseInt(sub[0]) - 1;
                        ni[i] = (sub.length >= 3 && !sub[2].isEmpty()) ? (Integer.parseInt(sub[2]) - 1) : -1;
                    }
                    for (int i = 1; i + 1 < nVerts; i++) {
                        faces.add(vi[0]); faces.add(vi[i]); faces.add(vi[i + 1]);
                        faces.add(ni[0]); faces.add(ni[i]); faces.add(ni[i + 1]);
                        faces.add(Math.round(curR * 1000f));
                        faces.add(Math.round(curG * 1000f));
                        faces.add(Math.round(curB * 1000f));
                    }
                }
            }
        }

        int triCount = faces.size() / 9;
        if (triCount == 0) return null;

        float[] vx = new float[triCount * 3];
        float[] vy = new float[triCount * 3];
        float[] vz = new float[triCount * 3];
        float[] nx = new float[triCount];
        float[] ny = new float[triCount];
        float[] nz = new float[triCount];
        float[] r = new float[triCount];
        float[] g = new float[triCount];
        float[] b = new float[triCount];

        for (int t = 0; t < triCount; t++) {
            int base = t * 9;
            int i0 = faces.get(base);
            int i1 = faces.get(base + 1);
            int i2 = faces.get(base + 2);

            float x0 = verts.get(i0 * 3), y0 = verts.get(i0 * 3 + 1), z0 = verts.get(i0 * 3 + 2);
            float x1 = verts.get(i1 * 3), y1 = verts.get(i1 * 3 + 1), z1 = verts.get(i1 * 3 + 2);
            float x2 = verts.get(i2 * 3), y2 = verts.get(i2 * 3 + 1), z2 = verts.get(i2 * 3 + 2);

            vx[t * 3] = x0; vy[t * 3] = y0; vz[t * 3] = z0;
            vx[t * 3 + 1] = x1; vy[t * 3 + 1] = y1; vz[t * 3 + 1] = z1;
            vx[t * 3 + 2] = x2; vy[t * 3 + 2] = y2; vz[t * 3 + 2] = z2;

            float ax = x1 - x0, ay = y1 - y0, az = z1 - z0;
            float bx = x2 - x0, by = y2 - y0, bz = z2 - z0;
            float fnx = ay * bz - az * by;
            float fny = az * bx - ax * bz;
            float fnz = ax * by - ay * bx;
            float len = (float) Math.sqrt(fnx * fnx + fny * fny + fnz * fnz);
            if (len > 1e-6f) {
                fnx /= len; fny /= len; fnz /= len;
            } else {
                fnx = 0f; fny = 1f; fnz = 0f;
            }
            nx[t] = fnx;
            ny[t] = fny;
            nz[t] = fnz;

            r[t] = faces.get(base + 6) / 1000.0f;
            g[t] = faces.get(base + 7) / 1000.0f;
            b[t] = faces.get(base + 8) / 1000.0f;
        }

        return new MoonObjMesh(vx, vy, vz, nx, ny, nz, r, g, b, triCount);
    }
}
