package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;

class VolumeFadeTest {

    @Test
    void fixedVolumeFadesOverItsOutermostCell() {
        var grid = VolumeGrid.fixed(new Vector3f(), 1f, 6, 5, 4);
        var low = new Vector3f();
        var high = new Vector3f();
        VolumeLighting.fadeBox(grid, null, low, high);
        assertEquals(new Vector3f(1f, 1f, 1f), low);
        assertEquals(new Vector3f(4f, 3f, 2f), high);
    }

    @Test
    void cascadeBoxMovesWithTheEyeAndKeepsItsFadeInsideTheLattice() {
        int[] n = VolumeLighting.CASCADE_COUNTS;
        for (float x = 100f; x < 112f; x += 0.37f) {
            var eye = new Vector3f(x, 1.65f, -3.2f);
            var grid = VolumeGrid.around(eye, 4f, n[0], n[1], n[2]);
            var low = new Vector3f();
            var high = new Vector3f();
            VolumeLighting.fadeBox(grid, eye, low, high);
            var at = eye.subtract(grid.origin()).divideLocal(4f);
            assertEquals(at.x - low.x, high.x - at.x, 1e-4f, "centred on the eye");
            // A point a cell past the box (where its light is gone) still has all eight probes in the lattice.
            for (var bound : new float[][] {{low.x, high.x, n[0]}, {low.y, high.y, n[1]}, {low.z, high.z, n[2]}}) {
                assertTrue(bound[0] - 1f >= 0f && bound[1] + 1f <= bound[2] - 1f, "fade inside the lattice at x " + x);
            }
        }
    }

    @Test
    void aSunsColourSetAtOnceIsAJumpAndADaysRunIsNot() {
        var noon = new ColorRGBA(0.5f, 0.48f, 0.44f, 1f);
        assertFalse(VolumeLighting.apart(noon, new ColorRGBA(0.501f, 0.479f, 0.439f, 1f)), "a frame of the day's run");
        assertTrue(VolumeLighting.apart(noon, new ColorRGBA(0.68f, 0.44f, 0.28f, 1f)), "noon to evening at once");
        assertFalse(VolumeLighting.apart(ColorRGBA.Black, new ColorRGBA(0.0004f, 0f, 0f, 1f)), "a night's nothing to nothing");
    }
}
