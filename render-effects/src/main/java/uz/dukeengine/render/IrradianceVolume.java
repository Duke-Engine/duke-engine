package uz.dukeengine.render;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.texture.FrameBuffer;
import java.util.List;

/**
 * One volume of irradiance probes a {@link VolumeLighting} keeps: its lattice, its atlas (what the captures write), the
 * atlas the picture reads (moved toward the first a step a frame), the size of its probes' cube faces and which of them to
 * capture next. Either fixed over a box (a room, a building) or a cascade of a clipmap,
 * re-centred on the eye in whole cells.
 */
public final class IrradianceVolume {

    /** The texels a side of a fine volume's capture faces, and of a coarse cascade's. */
    static final int FINE_FACE = 16;
    static final int COARSE_FACE = 8;

    private final int faceSize;
    private final boolean follows;
    private final FrameBuffer atlas;
    /** The shown atlas, last frame's and this frame's in turn. */
    private final FrameBuffer[] shown = new FrameBuffer[2];
    private int now;
    private final VolumeSchedule schedule;

    private IrradianceVolume(VolumeGrid grid, int faceSize, boolean follows) {
        this.faceSize = faceSize;
        this.follows = follows;
        atlas = VolumeCapture.atlasFor(grid);
        shown[0] = VolumeCapture.atlasFor(grid);
        shown[1] = VolumeCapture.atlasFor(grid);
        schedule = new VolumeSchedule(grid, faceSize == FINE_FACE ? VolumeSchedule.FINE_COST : 1);
    }

    /**
     * A volume over the box {@code min} to {@code max}, its probes {@code spacing} apart: the lattice reaches a spacing past
     * the box on every side, so that its walls have probes on both sides (without them a room's light does not settle).
     */
    public static IrradianceVolume fixed(Vector3f min, Vector3f max, float spacing) {
        var origin = min.subtract(spacing, spacing, spacing);
        int nx = cells(max.x - min.x, spacing) + 3;
        int ny = cells(max.y - min.y, spacing) + 3;
        int nz = cells(max.z - min.z, spacing) + 3;
        // Coarse faces: a room's thousands of probes fill twice as fast, each a third the cost, and 384 texels still hold L1.
        return new IrradianceVolume(VolumeGrid.fixed(origin, spacing, nx, ny, nz), COARSE_FACE, false);
    }

    /** A clipmap's cascade of {@code counts} probes {@code spacing} apart round {@code eye}, following it. */
    static IrradianceVolume cascade(Vector3f eye, float spacing, int[] counts, int faceSize) {
        return new IrradianceVolume(VolumeGrid.around(eye, spacing, counts[0], counts[1], counts[2]), faceSize, true);
    }

    private static int cells(float length, float spacing) {
        return Math.max(0, (int) FastMath.ceil(length / spacing - 1e-4f));
    }

    public VolumeGrid grid() {
        return schedule.grid();
    }

    public FrameBuffer atlas() {
        return atlas;
    }

    /** The atlas the picture reads: {@link #atlas} as it has been shown, so that a capture never steps the light. */
    FrameBuffer shown() {
        return shown[now];
    }

    /** The shown atlas the next blend writes; made {@link #shown} by {@link #turn}. */
    FrameBuffer next() {
        return shown[1 - now];
    }

    void turn() {
        now = 1 - now;
    }

    /** All three atlases: what a probe the clipmap moved onto is cleared in. */
    List<FrameBuffer> atlases() {
        return List.of(atlas, shown[0], shown[1]);
    }

    int faceSize() {
        return faceSize;
    }

    VolumeSchedule schedule() {
        return schedule;
    }

    /**
     * A cascade re-centred on {@code eye}: the probes it holds anew, to be cleared and captured; none if it has not moved
     * a cell, and none for a fixed volume.
     */
    List<int[]> follow(Vector3f eye) {
        if (!follows) {
            return List.of();
        }
        var grid = grid();
        var next = VolumeGrid.around(eye, grid.spacing(), grid.counts()[0], grid.counts()[1], grid.counts()[2]);
        return java.util.Arrays.equals(next.first(), grid.first()) ? List.of() : schedule.moveTo(next);
    }

    /** Something within the box {@code min} to {@code max} changed: its probes are captured again first. */
    public void dirty(Vector3f min, Vector3f max) {
        schedule.dirty(min, max);
    }

    /** Gives back the atlases' GPU memory; the volume is not drawn again. */
    void release() {
        for (var buffer : atlases()) {
            buffer.getColorTarget().getTexture().getImage().dispose();
            buffer.dispose();
        }
    }
}
