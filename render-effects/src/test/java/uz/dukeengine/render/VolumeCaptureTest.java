package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.light.PointLight;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.scene.Node;
import com.jme3.shader.VarType;
import java.util.List;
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

    @Test
    void theSunIsTheBrightestDirectionalLightWhereverItStands() {
        var root = new Node("root");
        var yard = new Node("yard");
        root.attachChild(yard);
        var black = new DirectionalLight(new Vector3f(0f, -1f, 0f), ColorRGBA.Black);
        var back = new DirectionalLight(new Vector3f(1f, -1f, 0f), new ColorRGBA(0.2f, 0.2f, 0.3f, 1f));
        var sun = new DirectionalLight(new Vector3f(-1f, -1f, 0f), new ColorRGBA(1f, 0.9f, 0.7f, 1f));
        var off = new DirectionalLight(new Vector3f(0f, -1f, 1f), new ColorRGBA(5f, 5f, 5f, 1f));
        off.setEnabled(false);
        root.addLight(black);
        root.addLight(off);
        root.addLight(new AmbientLight(new ColorRGBA(9f, 9f, 9f, 1f)));
        root.addLight(new PointLight(Vector3f.ZERO, new ColorRGBA(9f, 9f, 9f, 1f), 5f));
        yard.addLight(back);
        yard.addLight(sun);
        assertSame(sun, VolumeCapture.sunOf(root));

        sun.setEnabled(false);
        assertSame(back, VolumeCapture.sunOf(root));
        back.setEnabled(false);
        assertNull(VolumeCapture.sunOf(root), "a light that gives none is no sun");
    }

    @Test
    void theSunlessRoomsAreToldTheShadeAsManyAsItHoldsAndReplacedNotAdded() {
        var capture = new VolumeCapture(new DesktopAssetManager(true), new RenderManager(null), new Node(), 8);
        Vector3f[] from = capture.shade.getParamValue("SunlessFrom");
        assertEquals(SunShadowFilter.SPARED, from.length, "told before any room, or the shader has no uniform to read");
        assertEquals(VarType.Vector3Array, capture.shade.getParam("SunlessFrom").getVarType());

        var room = new Vector3f[] {new Vector3f(-7f, 0f, -5f), new Vector3f(7f, 3f, 5f)};
        capture.sunless(List.<Vector3f[]>of(room));
        from = capture.shade.getParamValue("SunlessFrom");
        Vector3f[] to = capture.shade.getParamValue("SunlessTo");
        assertEquals(room[0], from[0]);
        assertEquals(room[1], to[0]);
        assertTrue(to[1].x <= from[1].x, "the rest hold nothing");

        capture.sunless(List.of());
        from = capture.shade.getParamValue("SunlessFrom");
        to = capture.shade.getParamValue("SunlessTo");
        assertTrue(to[0].x <= from[0].x, "no room left");
    }
}
