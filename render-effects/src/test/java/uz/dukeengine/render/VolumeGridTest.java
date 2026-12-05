package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector3f;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Where an irradiance volume's probes stand and keep their light, and which of them light a point (the shader's arithmetic, in Java). */
class VolumeGridTest {

    private static final VolumeGrid ROOM = VolumeGrid.fixed(new Vector3f(-2f, 0f, -3f), 1f, 5, 3, 7);
    private static final VolumeGrid.Valid ALL = (i, j, k) -> true;

    private static float sum(List<VolumeGrid.Corner> corners) {
        return (float) corners.stream().mapToDouble(VolumeGrid.Corner::weight).sum();
    }

    @Test
    void theProbesAboutAPointShareItsLightWhole() {
        var corners = ROOM.corners(new Vector3f(-0.4f, 0.7f, 0.2f), Vector3f.UNIT_Y, ALL);
        assertEquals(8, corners.size());
        assertEquals(1f, sum(corners), 1e-5f);
    }

    @Test
    void probesBehindTheSurfaceGiveOnlyTheirWrap() {
        // A floor point midway between two layers of probes: those under it face away from it.
        var corners = ROOM.corners(new Vector3f(0.5f, 0.25f, 0.5f), Vector3f.UNIT_Y, ALL);
        float below = (float) corners.stream().filter(c -> c.j() == 0).mapToDouble(VolumeGrid.Corner::weight).sum();
        float above = (float) corners.stream().filter(c -> c.j() == 1).mapToDouble(VolumeGrid.Corner::weight).sum();
        // The bias lifts the point to y 0.5: each layer is as near, so only facing tells them apart.
        assertTrue(above > 5f * below, above + " above against " + below + " below");
        assertTrue(below > 0f, "the wrap keeps a little of them");
    }

    @Test
    void aProbeInsideAWallGivesNothing() {
        VolumeGrid.Valid wall = (i, j, k) -> i != 2;
        var corners = ROOM.corners(new Vector3f(-0.5f, 0.5f, 0.5f), Vector3f.UNIT_X.negate(), wall);
        assertTrue(corners.stream().noneMatch(c -> c.i() == 2));
        assertEquals(1f, sum(corners), 1e-5f);
    }

    @Test
    void outsideTheVolumeOrWithNoValidProbeTheCallerLightsIt() {
        assertTrue(ROOM.corners(new Vector3f(10f, 1f, 0f), Vector3f.UNIT_Y, ALL).isEmpty());
        assertTrue(ROOM.corners(new Vector3f(0.5f, 0.5f, 0.5f), Vector3f.UNIT_Y, (i, j, k) -> false).isEmpty());
    }

    @Test
    void everyProbeHasItsOwnPlaceInTheAtlas() {
        var seen = new HashSet<Integer>();
        for (int k = 0; k < 7; k++) {
            for (int j = 0; j < 3; j++) {
                for (int i = 0; i < 5; i++) {
                    for (int c = 0; c < 4; c++) {
                        var t = ROOM.texel(i, j, k, c);
                        assertTrue(t[0] >= 0 && t[0] < ROOM.atlasWidth() && t[1] >= 0 && t[1] < ROOM.atlasHeight());
                        assertTrue(seen.add(t[1] * ROOM.atlasWidth() + t[0]), "twice: " + t[0] + "," + t[1]);
                    }
                }
            }
        }
    }

    @Test
    void aClipmapMovedOneCellCapturesOnlyTheNewRowAndKeepsTheRest() {
        var before = VolumeGrid.around(new Vector3f(10f, 2f, -30f), 4f, 32, 8, 32);
        var after = VolumeGrid.around(new Vector3f(14f, 2f, -30f), 4f, 32, 8, 32);
        assertEquals(before.origin().add(4f, 0f, 0f), after.origin());
        var fresh = before.fresh(after);
        assertEquals(8 * 32, fresh.size());
        assertTrue(fresh.stream().allMatch(p -> p[0] == 31));
        // The probe standing at the same place keeps its slot: one along in before, its first in after.
        assertEquals(before.probe(1, 3, 5), after.probe(0, 3, 5));
        assertArrayEquals(before.texel(1, 3, 5, 2), after.texel(0, 3, 5, 2));
        // The new row takes the slots the old first row gave up.
        assertArrayEquals(before.texel(0, 3, 5, 0), after.texel(31, 3, 5, 0));
    }

    @Test
    void aClipmapThatDidNotMoveCapturesNothing() {
        var here = VolumeGrid.around(new Vector3f(1f, 1f, 1f), 16f, 32, 8, 32);
        assertTrue(here.fresh(VolumeGrid.around(new Vector3f(2f, 1.5f, 3f), 16f, 32, 8, 32)).isEmpty());
    }
}
