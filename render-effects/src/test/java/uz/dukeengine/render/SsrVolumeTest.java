package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertNull;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.material.Material;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.system.NullRenderer;
import org.junit.jupiter.api.Test;

class SsrVolumeTest {

    private static final DesktopAssetManager ASSETS = new DesktopAssetManager(true);

    /** With no volumes bound the reflections' VOLUME define is off, and one left on from a frame with volumes is cleared. */
    @Test
    void noVolumeLeavesTheReflectionsAsTheyWere() {
        var material = new Material(ASSETS, "Common/MatDefs/Duke/Ssr.j3md");
        var manager = new RenderManager(new NullRenderer());
        var camera = new Camera(8, 8);

        VolumeLighting.bindTo(material, manager, camera);
        assertNull(material.getParam("Volume"));

        material.setBoolean("Volume", true);
        VolumeLighting.bindTo(material, manager, camera);
        assertNull(material.getParam("Volume"));
    }
}
