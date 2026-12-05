package uz.dukeengine.render;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the probes of an irradiance volume stand, where each keeps its light in the atlas, and which of them light a
 * point, as {@code IrradianceVolume.glsllib} reads them. The shader is the one that draws; this is the one the test pins
 * down.
 *
 * <p>The probes stand on a lattice {@code spacing} apart, {@code nx * ny * nz} of them, the first at {@code origin}. Each is
 * a whole cell of the world's lattice, {@code first} being the cell of the first; a probe keeps its light in the atlas
 * slot its world cell gives, modulo the counts, so a volume that follows the eye a cell (a clipmap) keeps every probe it
 * still holds where it was and only the new row is captured. A fixed volume's first cell is 0.
 *
 * <p>The atlas is a 2D texture {@code nx * ny * 4} texels wide and {@code nz} high: a probe's four coefficients side by
 * side; in the first one's alpha 1 for a valid probe, in the second's 1 for one inside a wall (both 0 until captured).
 *
 * @param origin  the first probe's place
 * @param spacing the distance between neighbouring probes
 * @param counts  how many probes along x, y and z
 * @param first   the world cell of the first probe (origin / spacing for a clipmap, 0 for a fixed volume)
 */
public record VolumeGrid(Vector3f origin, float spacing, int[] counts, int[] first) {

    /** A point is read this share of the spacing out along its normal, off the surface the probes about it may sit in (DDGI's normal bias). */
    static final float NORMAL_BIAS = 0.25f;
    /** What a probe behind the surface keeps of its weight, so that a pixel with only such probes still has light. */
    static final float WRAP = 0.1f;

    /** One probe lighting a point, and the share of the point's light it gives. */
    record Corner(int i, int j, int k, float weight) {
    }

    /** A volume that stays where it was made: over a room, a building. */
    public static VolumeGrid fixed(Vector3f origin, float spacing, int nx, int ny, int nz) {
        return new VolumeGrid(origin.clone(), spacing, new int[] {nx, ny, nz}, new int[3]);
    }

    /** A volume of whole world cells centred as near {@code eye} as the lattice lets it: a clipmap's cascade. */
    static VolumeGrid around(Vector3f eye, float spacing, int nx, int ny, int nz) {
        int[] first = {
                (int) FastMath.floor(eye.x / spacing) - nx / 2,
                (int) FastMath.floor(eye.y / spacing) - ny / 2,
                (int) FastMath.floor(eye.z / spacing) - nz / 2};
        // Half a cell up: a probe on a whole cell would stand in the ground (y 0) and see the road edge-on, its light a
        // strong, noisy slope that the road's normals shimmered in under TAA.
        return new VolumeGrid(new Vector3f(first[0] * spacing, (first[1] + 0.5f) * spacing, first[2] * spacing), spacing,
                new int[] {nx, ny, nz}, first);
    }

    public int probes() {
        return counts[0] * counts[1] * counts[2];
    }

    /** Where probe (i, j, k) of this volume stands. */
    public Vector3f probe(int i, int j, int k) {
        return new Vector3f(origin.x + i * spacing, origin.y + j * spacing, origin.z + k * spacing);
    }

    /** The atlas texel of coefficient {@code c} (0 to 3) of probe (i, j, k): {x, y}. */
    public int[] texel(int i, int j, int k, int c) {
        int sx = Math.floorMod(first[0] + i, counts[0]);
        int sy = Math.floorMod(first[1] + j, counts[1]);
        int sz = Math.floorMod(first[2] + k, counts[2]);
        return new int[] {(sx + counts[0] * sy) * 4 + c, sz};
    }

    public int atlasWidth() {
        return counts[0] * counts[1] * 4;
    }

    public int atlasHeight() {
        return counts[2];
    }

    /**
     * The probes that light a point of a surface facing {@code normal} (unit), and their shares, summing to 1: the eight
     * about the point (pushed out along the normal by {@link #NORMAL_BIAS}), each by how near it is, times how much it faces
     * the surface ({@code max(0, cos) + WRAP}); a probe {@code valid} says is inside a wall gives nothing. Empty where the
     * point is outside the volume or no probe about it is valid: the caller's coarser light then.
     */
    List<Corner> corners(Vector3f point, Vector3f normal, Valid valid) {
        var biased = point.add(normal.mult(NORMAL_BIAS * spacing));
        var at = biased.subtract(origin).divideLocal(spacing);
        int i0 = (int) FastMath.floor(at.x);
        int j0 = (int) FastMath.floor(at.y);
        int k0 = (int) FastMath.floor(at.z);
        if (i0 < 0 || j0 < 0 || k0 < 0 || i0 + 1 >= counts[0] || j0 + 1 >= counts[1] || k0 + 1 >= counts[2]) {
            return List.of();
        }
        float fx = at.x - i0;
        float fy = at.y - j0;
        float fz = at.z - k0;
        var corners = new ArrayList<Corner>(8);
        float sum = 0f;
        for (int c = 0; c < 8; c++) {
            int di = c & 1;
            int dj = c >> 1 & 1;
            int dk = c >> 2 & 1;
            if (!valid.at(i0 + di, j0 + dj, k0 + dk)) {
                continue;
            }
            float near = (di == 1 ? fx : 1f - fx) * (dj == 1 ? fy : 1f - fy) * (dk == 1 ? fz : 1f - fz);
            var toProbe = probe(i0 + di, j0 + dj, k0 + dk).subtractLocal(biased);
            float facing = toProbe.lengthSquared() < 1e-8f ? 1f : Math.max(0f, toProbe.normalizeLocal().dot(normal)) + WRAP;
            float w = near * facing;
            if (w > 0f) {
                corners.add(new Corner(i0 + di, j0 + dj, k0 + dk, w));
                sum += w;
            }
        }
        if (sum <= 0f) {
            return List.of();
        }
        float total = sum;
        return corners.stream().map(c -> new Corner(c.i(), c.j(), c.k(), c.weight() / total)).toList();
    }

    /**
     * The probes of {@code next} (by its own i, j, k) whose world cells this volume did not hold: what a clipmap moved from
     * this to {@code next} must capture; every other probe keeps its slot and its light.
     */
    List<int[]> fresh(VolumeGrid next) {
        var out = new ArrayList<int[]>();
        for (int k = 0; k < next.counts[2]; k++) {
            for (int j = 0; j < next.counts[1]; j++) {
                for (int i = 0; i < next.counts[0]; i++) {
                    if (!holds(next.first[0] + i, next.first[1] + j, next.first[2] + k)) {
                        out.add(new int[] {i, j, k});
                    }
                }
            }
        }
        return out;
    }

    private boolean holds(int cx, int cy, int cz) {
        return cx >= first[0] && cx < first[0] + counts[0] && cy >= first[1] && cy < first[1] + counts[1]
                && cz >= first[2] && cz < first[2] + counts[2];
    }

    /** Whether probe (i, j, k) saw open space when it was captured, not the inside of a wall. */
    @FunctionalInterface
    interface Valid {
        boolean at(int i, int j, int k);
    }
}
