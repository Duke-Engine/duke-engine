package uz.dukeengine.render;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;

/**
 * First-order spherical harmonics of the light round a point, as {@code IrradianceVolume.glsllib} does it on the GPU: a
 * small cubemap of what a probe sees projected to four coefficients a colour, and the irradiance on a surface of any
 * normal read back from them. The shader is the one that draws; this is the one the test pins down.
 *
 * <p>Coefficients are kept {@code [c0, cx, cy, cz]}, each RGB, so twelve floats a probe: the constant term and the three
 * linear ones along the world axes.
 */
public final class ShL1 {

    /** The constant basis function, 1 / (2 sqrt(pi)). */
    static final float Y0 = 0.282095f;
    /** The linear basis functions' factor, sqrt(3) / (2 sqrt(pi)), times x, y or z of the direction. */
    static final float Y1 = 0.488603f;
    /** The cosine lobe's band weights: what turns radiance coefficients into irradiance (pi, 2 pi / 3). */
    static final float A0 = FastMath.PI;
    static final float A1 = 2f * FastMath.PI / 3f;

    private ShL1() {
    }

    /**
     * The direction through texel {@code (u, v)} (0 to {@code size - 1}, v down) of cube face {@code face}, in GL's order
     * and orientation (+X, -X, +Y, -Y, +Z, -Z), not normalised.
     */
    static Vector3f direction(int face, float u, float v, int size) {
        float s = 2f * (u + 0.5f) / size - 1f;
        float t = 2f * (v + 0.5f) / size - 1f;
        return switch (face) {
            case 0 -> new Vector3f(1f, -t, -s);
            case 1 -> new Vector3f(-1f, -t, s);
            case 2 -> new Vector3f(s, 1f, t);
            case 3 -> new Vector3f(s, -1f, -t);
            case 4 -> new Vector3f(s, -t, 1f);
            case 5 -> new Vector3f(-s, -t, -1f);
            default -> throw new IllegalArgumentException("cube face " + face);
        };
    }

    /** The solid angle texel {@code (u, v)} of a face this size covers: the six faces' texels sum to 4 pi exactly. */
    static float solidAngle(int u, int v, int size) {
        float x0 = 2f * u / size - 1f;
        float y0 = 2f * v / size - 1f;
        float x1 = 2f * (u + 1) / size - 1f;
        float y1 = 2f * (v + 1) / size - 1f;
        return area(x0, y0) - area(x0, y1) - area(x1, y0) + area(x1, y1);
    }

    private static float area(float x, float y) {
        return (float) Math.atan2(x * y, Math.sqrt(x * x + y * y + 1.0));
    }

    /**
     * The coefficients of a cubemap's radiance: {@code faces[f]} is face f's texels, RGB, row by row from the top,
     * {@code size} a side.
     */
    static float[] project(float[][] faces, int size) {
        var sh = new float[12];
        for (int f = 0; f < 6; f++) {
            for (int v = 0; v < size; v++) {
                for (int u = 0; u < size; u++) {
                    var d = direction(f, u, v, size).normalizeLocal();
                    float w = solidAngle(u, v, size);
                    float[] basis = {Y0, Y1 * d.x, Y1 * d.y, Y1 * d.z};
                    int at = (v * size + u) * 3;
                    for (int c = 0; c < 4; c++) {
                        for (int rgb = 0; rgb < 3; rgb++) {
                            sh[c * 3 + rgb] += faces[f][at + rgb] * basis[c] * w;
                        }
                    }
                }
            }
        }
        return sh;
    }

    /** The irradiance (RGB) on a surface facing {@code normal} (unit), never below zero, where L1 rings past a bright side. */
    public static float[] irradiance(float[] sh, Vector3f normal) {
        var out = new float[3];
        for (int rgb = 0; rgb < 3; rgb++) {
            float e = A0 * Y0 * sh[rgb]
                    + A1 * Y1 * (sh[3 + rgb] * normal.x + sh[6 + rgb] * normal.y + sh[9 + rgb] * normal.z);
            out[rgb] = Math.max(0f, e);
        }
        return out;
    }
}
