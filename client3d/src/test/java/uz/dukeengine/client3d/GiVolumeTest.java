package uz.dukeengine.client3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;
import uz.dukeengine.game.DukeGame;

/** A volume asked of the client: refused where it is asked if it is no box, and nothing at all without the volumes to light it. */
class GiVolumeTest {

    @Test
    void aSpacingOfNothingOrABoxTurnedInsideOutIsRefusedWhereItIsAsked() {
        var client = Duke3D.of(DukeGame.create("gi-volume-test"), Visuals.create());
        assertThrows(IllegalArgumentException.class, () -> client.giVolume(Vector3f.ZERO, new Vector3f(4f, 3f, 4f), 0f));
        assertThrows(IllegalArgumentException.class, () -> client.giVolume(new Vector3f(1f, 0f, 0f), Vector3f.ZERO, 1f));
    }

    @Test
    void withoutThePhysicallyBasedLookAVolumeIsNothing() {
        var client = Duke3D.of(DukeGame.create("gi-volume-test"), Visuals.create());
        var app = new DukeRtsApp(DukeGame.create("gi-volume-test"), Visuals.create(), Shell.standard(), null, null, null,
                null, null, null, null);
        var volume = client.giVolume(Vector3f.ZERO, new Vector3f(4f, 3f, 4f), 1f);
        app.giVolume(volume);
        assertNull(volume.volume, "no volume placed");
        app.outdoorGi(true);
        volume.dirty(Vector3f.ZERO, Vector3f.UNIT_XYZ);
        volume.remove();
    }

    @Test
    void theBoxIsKeptAsItWasAsked() {
        var client = Duke3D.of(DukeGame.create("gi-volume-test"), Visuals.create());
        var min = new Vector3f(1f, 0f, 2f);
        var volume = client.giVolume(min, new Vector3f(5f, 3f, 6f), 1f);
        min.set(9f, 9f, 9f);
        assertEquals(new Vector3f(1f, 0f, 2f), volume.min);
    }
}
