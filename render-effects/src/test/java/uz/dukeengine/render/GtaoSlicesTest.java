package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector3f;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Gtao.frag's slices, worked out here as the shader does for a bare wall: nothing stands over it, so all its sky is seen. */
class GtaoSlicesTest {

    @Test
    void aBareWallKeepsAllItsSkyWhereverItIsInThePicture() {
        var wall = new Vector3f(-1f, 0f, 0.3f).normalizeLocal();
        // The eye turns and the wall goes from the middle of the picture to past its right third.
        for (float x : new float[] {0f, 0.3f, 0.6f, 0.9f, 1.2f}) {
            var at = new Vector3f(x, 0.15f, -1f).multLocal(1.5f);
            assertEquals(1.0, bareVisibility(at, wall, true), 1e-3, "slices round the view ray, at x " + x);
        }
        // Even on the screen, they lost the wall 2% of its sky on the way: the stairs' wall darkening as the eye turned.
        assertTrue(bareVisibility(new Vector3f(0.9f, 0.15f, -1f).multLocal(1.5f), wall, false) < 0.99);
    }

    @Test
    void theShaderTurnsItsSlicesRoundTheViewRay() throws IOException {
        String shader;
        try (InputStream in = GtaoFilter.class.getResourceAsStream("/Common/MatDefs/Duke/Gtao.frag")) {
            shader = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(shader.contains("vec3 plane = cos(phi) * right + sin(phi) * up;"));
    }

    /** The visibility of a surface with nothing over it, as the shader sums its slices (many, evenly turned). */
    private static double bareVisibility(Vector3f at, Vector3f normal, boolean roundTheRay) {
        var toEye = at.negate().normalizeLocal();
        var right = Vector3f.UNIT_Y.cross(toEye).normalizeLocal();
        var up = toEye.cross(right);
        int slices = 2048;
        double sum = 0;
        for (int i = 0; i < slices; i++) {
            double phi = Math.PI * (i + 0.5) / slices;
            var plane = roundTheRay
                    ? right.mult((float) Math.cos(phi)).addLocal(up.mult((float) Math.sin(phi)))
                    : new Vector3f((float) Math.cos(phi), (float) Math.sin(phi), 0f);
            var across = plane.subtract(toEye.mult(plane.dot(toEye)));
            var axis = plane.cross(toEye).normalizeLocal();
            var inPlane = normal.subtract(axis.mult(normal.dot(axis)));
            double length = inPlane.length();
            double cosNormal = Math.clamp(inPlane.dot(toEye) / Math.max(length, 1e-5), -1, 1);
            double n = (across.dot(inPlane) < 0 ? -1 : 1) * Math.acos(cosNormal);
            double h0 = n - Math.PI / 2;
            double h1 = n + Math.PI / 2;
            double arc0 = (cosNormal + 2 * h0 * Math.sin(n) - Math.cos(2 * h0 - n)) * 0.25;
            double arc1 = (cosNormal + 2 * h1 * Math.sin(n) - Math.cos(2 * h1 - n)) * 0.25;
            sum += length * (arc0 + arc1);
        }
        return sum / slices;
    }
}
