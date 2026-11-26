package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.light.DirectionalLight;
import com.jme3.math.Vector3f;
import java.util.List;
import org.junit.jupiter.api.Test;

class SunShadowFilterTest {

    private static final DesktopAssetManager ASSETS = new DesktopAssetManager(true);

    @Test
    void theRoomsSparedAreToldTheShaderAsManyAsItHoldsWhateverTheirNumber() {
        var filter = new SunShadowFilter(ASSETS, new DirectionalLight(new Vector3f(0f, -1f, 0f)), PictureSettings.FULL, true, geometry -> true);
        var material = filter.getShadowMaterial();
        assertNull(material.getParam("Spared"), "none said, none looked for");

        var room = new Vector3f[] {new Vector3f(-7f, 0f, -5f), new Vector3f(7f, 3f, 5f)};
        filter.spare(List.<Vector3f[]>of(room));
        assertEquals(SunShadowFilter.SPARED, material.<Integer>getParamValue("Spared").intValue());
        Vector3f[] from = material.getParamValue("SparedFrom");
        Vector3f[] to = material.getParamValue("SparedTo");
        assertEquals(SunShadowFilter.SPARED, from.length);
        assertEquals(room[0], from[0]);
        assertEquals(room[1], to[0]);
        // The rest hold no point: a box whose least corner is past its greatest.
        for (int i = 1; i < SunShadowFilter.SPARED; i++) {
            assertFalse(from[i].x < to[i].x, "box " + i + " holds nothing");
        }

        // One room more keeps the same shader: the count told it has not changed.
        filter.spare(List.of(room, room));
        assertEquals(SunShadowFilter.SPARED, material.<Integer>getParamValue("Spared").intValue());
        assertTrue(to[1].x <= from[1].x);
        filter.spare(List.of());
        assertNull(material.getParam("Spared"));
    }
}
