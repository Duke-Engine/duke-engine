package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** The probes' spherical harmonics (the shader's arithmetic, in Java): a cubemap's light in, a surface's irradiance out. */
class ShL1Test {

    private static final int SIZE = 16;
    private static final Vector3f[] NORMALS = {Vector3f.UNIT_X, Vector3f.UNIT_Y, Vector3f.UNIT_Z.negate(),
            new Vector3f(1f, 1f, 1f).normalizeLocal(), new Vector3f(-0.3f, -0.9f, 0.2f).normalizeLocal()};

    /** A cubemap whose texel in each direction is what {@code sky} says. */
    private static float[][] cube(Function<Vector3f, float[]> sky) {
        var faces = new float[6][SIZE * SIZE * 3];
        for (int f = 0; f < 6; f++) {
            for (int v = 0; v < SIZE; v++) {
                for (int u = 0; u < SIZE; u++) {
                    var rgb = sky.apply(ShL1.direction(f, u, v, SIZE).normalizeLocal());
                    System.arraycopy(rgb, 0, faces[f], (v * SIZE + u) * 3, 3);
                }
            }
        }
        return faces;
    }

    @Test
    void theTexelsOfACubeCoverTheWholeSphere() {
        float sum = 0f;
        for (int f = 0; f < 6; f++) {
            for (int v = 0; v < SIZE; v++) {
                for (int u = 0; u < SIZE; u++) {
                    sum += ShL1.solidAngle(u, v, SIZE);
                }
            }
        }
        assertEquals(4f * FastMath.PI, sum, 1e-3f);
    }

    @Test
    void anEvenSkyLightsEverySurfacePiTimesItsRadiance() {
        var sh = ShL1.project(cube(d -> new float[] {1f, 0.5f, 0.25f}), SIZE);
        for (var normal : NORMALS) {
            var e = ShL1.irradiance(sh, normal);
            assertEquals(FastMath.PI, e[0], 1e-3f, "red facing " + normal);
            assertEquals(FastMath.PI * 0.5f, e[1], 1e-3f, "green facing " + normal);
            assertEquals(FastMath.PI * 0.25f, e[2], 1e-3f, "blue facing " + normal);
        }
    }

    @Test
    void lightFromAboveLightsTheTopFullyTheSidesHalfAndTheUndersideNot() {
        var sh = ShL1.project(cube(d -> d.y > 0f ? new float[] {1f, 1f, 1f} : new float[3]), SIZE);
        assertEquals(FastMath.PI, ShL1.irradiance(sh, Vector3f.UNIT_Y)[0], 0.02f);
        assertEquals(FastMath.PI / 2f, ShL1.irradiance(sh, Vector3f.UNIT_X)[0], 0.02f);
        assertEquals(FastMath.PI / 2f, ShL1.irradiance(sh, Vector3f.UNIT_Z.negate())[0], 0.02f);
        assertEquals(0f, ShL1.irradiance(sh, Vector3f.UNIT_Y.negate())[0], 0.02f);
    }

    @Test
    void aRedWallToTheEastTintsWhatFacesItRed() {
        var sh = ShL1.project(cube(d -> d.x > 0.5f ? new float[] {1f, 0f, 0f} : new float[] {0.2f, 0.2f, 0.2f}), SIZE);
        var facing = ShL1.irradiance(sh, Vector3f.UNIT_X);
        var away = ShL1.irradiance(sh, Vector3f.UNIT_X.negate());
        assertEquals(true, facing[0] > facing[1] * 2f, "red over green facing the wall");
        assertEquals(true, away[0] <= away[1], "turned away, no red tint");
    }
}
