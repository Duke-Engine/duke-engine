package uz.dukeengine.client3d;

import com.jme3.math.Vector3f;
import uz.dukeengine.render.IrradianceVolume;
import uz.dukeengine.render.VolumeLighting;

/**
 * A volume of irradiance probes over a part of the game's scene: see {@link Duke3D#giVolume}. From any thread; what it asks is
 * done on the render thread, in the order asked. Without {@link Visuals#physicallyBased}, the volumes in the picture
 * ({@link uz.dukeengine.render.PictureSettings#irradianceVolume}) or a GPU that can draw them, it does nothing.
 */
public final class GiVolume {

    private final Duke3D client;
    final Vector3f min;
    final Vector3f max;
    final float spacing;
    /** The lighting that holds the volume, and the volume, once the app has placed it: on the render thread only. Null without volumes. */
    VolumeLighting lighting;
    IrradianceVolume volume;

    GiVolume(Duke3D client, Vector3f min, Vector3f max, float spacing) {
        if (!(spacing > 0f && max.x >= min.x && max.y >= min.y && max.z >= min.z)) {
            throw new IllegalArgumentException("a volume needs a spacing above 0 and a box that is not turned inside out: "
                    + min + ", " + max + ", " + spacing);
        }
        this.client = client;
        this.min = min.clone();
        this.max = max.clone();
        this.spacing = spacing;
    }

    /** Something within the box {@code min} to {@code max} changed (a machine moved): the probes there are captured again first. */
    public void dirty(Vector3f min, Vector3f max) {
        var low = min.clone();
        var high = max.clone();
        client.later(app -> {
            if (volume != null) {
                volume.dirty(low, high);
            }
        });
    }

    /** No longer lights the scene; its GPU memory is given back. */
    public void remove() {
        client.later(app -> {
            if (volume != null) {
                lighting.remove(volume);
                volume = null;
            }
        });
    }
}
