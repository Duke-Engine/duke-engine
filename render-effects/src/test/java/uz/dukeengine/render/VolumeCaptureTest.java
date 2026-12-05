package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import org.junit.jupiter.api.Test;

/** What the capture's face cameras and sky stand on, checked without a GPU. */
class VolumeCaptureTest {

    private static final int SIZE = 16;

    @Test
    void eachPixelOfAFaceLooksWhereShL1SaysItsTexelDoes() {
        var at = new Vector3f(3f, -2f, 7f);
        var camera = new Camera(SIZE, SIZE);
        camera.setFrustumPerspective(90f, 1f, 0.1f, 10f);
        for (int f = 0; f < 6; f++) {
            VolumeCapture.aim(camera, f, at);
            // GL's row v counted from the bottom of the face's tile is ShL1's texel row v.
            for (int v = 0; v < SIZE; v++) {
                for (int u = 0; u < SIZE; u++) {
                    var seen = camera.getWorldCoordinates(new Vector2f(u + 0.5f, v + 0.5f), 0f).subtractLocal(at).normalizeLocal();
                    var meant = ShL1.direction(f, u, v, SIZE).normalizeLocal();
                    assertEquals(0f, seen.distance(meant), 1e-4f, "face " + f + " texel " + u + ", " + v);
                }
            }
        }
    }

    @Test
    void theSkyIsTheProbesIrradianceWithTheCosineLobeTakenOut() {
        var irradiance = new Vector3f[9];
        for (int i = 0; i < 9; i++) {
            irradiance[i] = new Vector3f(1f, 2f, 3f);
        }
        var radiance = VolumeCapture.skyRadiance(irradiance);
        assertEquals(new Vector3f(1f, 2f, 3f), radiance[0]);
        assertEquals(new Vector3f(1.5f, 3f, 4.5f), radiance[3]);
        assertEquals(new Vector3f(4f, 8f, 12f), radiance[8]);
    }
}
