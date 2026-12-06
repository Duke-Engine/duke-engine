package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Which probes of which volumes a frame captures within its budget. */
class VolumeScheduleTest {

    private static List<int[]> plan(VolumeSchedule volume, Vector3f eye, int budget, int turn) {
        return VolumeSchedule.plan(List.of(volume), eye, budget, turn).getFirst();
    }

    private static Set<String> keys(List<int[]> probes) {
        var out = new HashSet<String>();
        probes.forEach(p -> out.add(p[0] + "," + p[1] + "," + p[2]));
        return out;
    }

    /** Takes every queued probe off, the way frames would, and returns them; those near {@code eye} are settled too. */
    private static List<int[]> drain(VolumeSchedule volume, Vector3f eye) {
        var out = new ArrayList<int[]>();
        while (volume.waiting() > 0) {
            var before = volume.waiting();
            // Budget for all of them at the dearer cost: the queued come first in the list, the round after them.
            var taken = plan(volume, eye, 2 * before, 0);
            out.addAll(taken.subList(0, before));
        }
        // A frame takes a probe once at most: one frame for each capture left of the sweeps.
        for (int sweep = 1; sweep < VolumeSchedule.SWEEPS; sweep++) {
            plan(volume, eye, 2 * volume.grid().probes(), 0);
        }
        return out;
    }

    @Test
    void newProbesComeFirstNearestTheEyeFirst() {
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 6, 1, 1), 1);
        var first = plan(volume, new Vector3f(4.2f, 0f, 0f), 3, 0);
        assertEquals(List.of("4,0,0", "5,0,0", "3,0,0"), first.stream().map(p -> p[0] + "," + p[1] + "," + p[2]).toList());
        assertEquals(3, volume.waiting());
        // The next frame takes the three left before any round.
        assertEquals(Set.of("0,0,0", "1,0,0", "2,0,0"), keys(plan(volume, new Vector3f(4.2f, 0f, 0f), 3, 1)));
        assertEquals(0, volume.waiting());
    }

    @Test
    void theRoundCoversEveryProbeInTurn() {
        var grid = VolumeGrid.fixed(new Vector3f(), 1f, 3, 2, 5);
        var volume = new VolumeSchedule(grid, 1);
        drain(volume, Vector3f.ZERO);
        var seen = new ArrayList<int[]>();
        // A settled volume's round takes ROUND of the budget a frame, however much is left.
        for (int frame = 0; frame < grid.probes() / VolumeSchedule.ROUND; frame++) {
            seen.addAll(plan(volume, Vector3f.ZERO, 3, frame));
        }
        assertEquals(grid.probes(), seen.size());
        assertEquals(grid.probes(), keys(seen).size());
    }

    @Test
    void aFineProbeCostsTwiceACoarseOneAndTheRoundTurnsAmongVolumes() {
        var fine = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 4, 4, 4), VolumeSchedule.FINE_COST);
        var coarse = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 4f, 4, 4, 4), 1);
        drain(fine, Vector3f.ZERO);
        drain(coarse, Vector3f.ZERO);
        var even = VolumeSchedule.plan(List.of(fine, coarse), Vector3f.ZERO, VolumeSchedule.BUDGET, 0);
        assertEquals(VolumeSchedule.ROUND / VolumeSchedule.FINE_COST, even.get(0).size());
        assertTrue(even.get(1).isEmpty());
        var odd = VolumeSchedule.plan(List.of(fine, coarse), Vector3f.ZERO, VolumeSchedule.BUDGET, 1);
        assertTrue(odd.get(0).isEmpty());
        assertEquals(VolumeSchedule.ROUND, odd.get(1).size());
    }

    @Test
    void theLightRoundTheEyeIsCapturedSweepsTimesAndAFarProbesOnce() {
        var grid = VolumeGrid.fixed(new Vector3f(), 1f, 30, 1, 1);
        var volume = new VolumeSchedule(grid, 1);
        // At the far end from where the round starts, whose captures count too.
        var eye = new Vector3f(29f, 0f, 0f);
        assertEquals(30, plan(volume, eye, 30, 0).size(), "the first frame captures every probe once");
        var near = new HashSet<String>();
        for (int i = 29; 29 - i <= VolumeSchedule.SETTLE_REACH; i--) {
            near.add(i + ",0,0");
        }
        for (int sweep = 1; sweep < VolumeSchedule.SWEEPS; sweep++) {
            var taken = plan(volume, eye, 30, sweep);
            // The queue first, the round's share after it.
            assertEquals(near.size() + VolumeSchedule.ROUND, taken.size());
            assertEquals(near, keys(taken.subList(0, near.size())), "sweep " + sweep);
        }
        assertEquals(VolumeSchedule.ROUND, plan(volume, eye, 30, 0).size(), "settled: the round alone");
    }

    @Test
    void aNearProbesNextBounceComesBeforeAFarProbesFirstCapture() {
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 30, 1, 1), 1);
        var order = new ArrayList<String>();
        for (int frame = 0; frame < 12; frame++) {
            order.addAll(keys(plan(volume, new Vector3f(), 1, frame)));
        }
        // 0 to 6 once, then 0 again (due at 0 + a reach) before 7 (due at 7).
        assertEquals("0,0,0", order.get(0));
        assertTrue(order.indexOf("7,0,0") > order.lastIndexOf("0,0,0"), order.toString());
    }

    @Test
    void aJumpOfTheLightQueuesEveryProbeAgain() {
        var grid = VolumeGrid.fixed(new Vector3f(), 1f, 4, 3, 2);
        var volume = new VolumeSchedule(grid, 1);
        drain(volume, Vector3f.ZERO);
        assertEquals(0, volume.waiting());
        volume.relight();
        assertEquals(grid.probes(), volume.waiting());
        assertEquals(grid.probes(), keys(drain(volume, new Vector3f(50f, 0f, 0f))).size());
    }

    @Test
    void aDirtyBoxQueuesExactlyItsProbes() {
        var grid = VolumeGrid.fixed(new Vector3f(-2f, 0f, -2f), 1f, 5, 3, 5);
        var volume = new VolumeSchedule(grid, 1);
        drain(volume, Vector3f.ZERO);
        volume.dirty(new Vector3f(-0.5f, 0f, 0f), new Vector3f(1f, 1.5f, 0.5f));
        // x -0.5..1 holds probes at 0 and 1, y 0..1.5 at 0 and 1, z 0..0.5 at 0: i 2,3; j 0,1; k 2.
        assertEquals(Set.of("2,0,2", "3,0,2", "2,1,2", "3,1,2"), keys(drain(volume, new Vector3f(9f, 9f, 9f))));
    }

    @Test
    void aScrollQueuesExactlyTheFreshRow() {
        var before = VolumeGrid.around(new Vector3f(10f, 2f, -30f), 4f, 8, 2, 8);
        var volume = new VolumeSchedule(before, 1);
        drain(volume, Vector3f.ZERO);
        var after = VolumeGrid.around(new Vector3f(10f, 2f, -26f), 4f, 8, 2, 8);
        var fresh = volume.moveTo(after);
        assertEquals(8 * 2, fresh.size());
        assertTrue(fresh.stream().allMatch(p -> p[2] == 7));
        assertEquals(keys(fresh), keys(drain(volume, Vector3f.ZERO)));
        assertArrayEquals(after.first(), volume.grid().first());
    }
}
