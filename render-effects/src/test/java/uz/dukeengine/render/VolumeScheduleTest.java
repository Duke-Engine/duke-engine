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
            var taken = plan(volume, eye, 2 * before + VolumeSchedule.ROUND, 0);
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

    @Test
    void theRoundKeepsItsShareWhileProbesWaitFarOff() {
        var here = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 4, 2, 4), 1);
        drain(here, Vector3f.ZERO);
        // A town of probes not yet captured a hundred metres off.
        var town = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(100f, 0f, 0f), 1f, 20, 4, 20), 1);
        int refreshed = 0;
        for (int frame = 0; frame < 4; frame++) {
            var plan = VolumeSchedule.plan(List.of(here, town), Vector3f.ZERO, VolumeSchedule.BUDGET, frame);
            refreshed += plan.get(0).size();
            assertEquals(VolumeSchedule.BUDGET, plan.get(0).size() + plan.get(1).size(), "frame " + frame);
        }
        // Both are read: the round turns between them, the town's being on its probes captured so far.
        assertEquals(2 * VolumeSchedule.ROUND, refreshed);
    }

    @Test
    void theRoundTurnsAmongTheVolumesThePictureReadsOnly() {
        var volumes = new ArrayList<VolumeSchedule>();
        for (int v = 0; v <= VolumeLighting.MOST_READ; v++) {
            var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(10f * v, 0f, 0f), 1f, 2, 2, 2), 1);
            drain(volume, Vector3f.ZERO);
            volumes.add(volume);
        }
        var refreshed = new int[volumes.size()];
        for (int frame = 0; frame < 4 * VolumeLighting.MOST_READ; frame++) {
            var plan = VolumeSchedule.plan(volumes, Vector3f.ZERO, VolumeSchedule.BUDGET, frame);
            for (int v = 0; v < volumes.size(); v++) {
                refreshed[v] += plan.get(v).size();
            }
        }
        for (int v = 0; v < VolumeLighting.MOST_READ; v++) {
            assertEquals(4 * VolumeSchedule.ROUND, refreshed[v], "volume " + v);
        }
        assertEquals(0, refreshed[VolumeLighting.MOST_READ], "the farthest is not read");
    }

    @Test
    void theRoundPassesOverProbesWaitingForTheirFirstCapture() {
        // 1 to 9 queued volume; each frame of a budget of 4 gives the queue three, nearest the eye first, and the round one,
        // the frame's last, which is never a probe still waiting.
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 10, 1, 1), 1);
        drain(volume, Vector3f.ZERO);
        volume.dirty(new Vector3f(1f, 0f, 0f), new Vector3f(9f, 0f, 0f));
        var had = new HashSet<>(Set.of("0,0,0"));
        for (int frame = 0; frame < 3; frame++) {
            var taken = plan(volume, Vector3f.ZERO, 4, frame);
            assertEquals(4, taken.size());
            had.addAll(keys(taken.subList(0, 3)));
            var round = taken.getLast();
            assertTrue(had.contains(round[0] + ",0,0"), "frame " + frame + ": the round took " + round[0] + ", still waiting");
        }
    }

    @Test
    void settledOnceEveryProbeInReachHasItsSweeps() {
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 30, 1, 1), 1);
        var eye = new Vector3f();
        int frames = 0;
        while (!VolumeSchedule.settled(List.of(volume), eye) && frames < 100) {
            plan(volume, eye, 4, frames++);
        }
        assertTrue(frames < 30, "frames " + frames);
        assertTrue(volume.waiting() > 0, "the far probes are not waited for");
        assertTrue(!VolumeSchedule.settled(List.of(volume), new Vector3f(20f, 0f, 0f)), "those round 20 have one capture");
        assertTrue(VolumeSchedule.settled(List.of(volume), new Vector3f(-50f, 0f, 0f)), "nothing within reach");
        volume.dirty(new Vector3f(3f, 0f, 0f), new Vector3f(3f, 0f, 0f));
        assertTrue(!VolumeSchedule.settled(List.of(volume), eye));
    }

    @Test
    void aJumpOfTheViewSpendsTheBurstWhileTheLightRoundTheEyeIsUnsettled() {
        var lighting = new VolumeLighting(null, new com.jme3.scene.Node());
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 8, 3, 8), 1);
        var volumes = new ArrayList<>(List.of(volume));
        var eye = new Vector3f(3f, 1f, 3f);
        drain(volume, eye);
        assertEquals(VolumeSchedule.BUDGET, lighting.budget(volumes, eye), "no jump, no burst");
        lighting.jumped();
        assertEquals(VolumeSchedule.BUDGET, lighting.budget(volumes, eye), "landed where all is settled");
        // A volume the game adds a few frames after the jump (a building's inside streamed in) is settled in the burst.
        var added = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(0f, 0f, 8f), 1f, 8, 3, 8), 1);
        volumes.add(added);
        int bursts = 0;
        int frames = 1;
        for (; frames < VolumeLighting.BURST_FRAMES; frames++) {
            int budget = lighting.budget(volumes, eye);
            if (budget == VolumeSchedule.BURST) {
                bursts++;
            }
            VolumeSchedule.plan(volumes, eye, budget, frames, budget == VolumeSchedule.BURST);
        }
        assertTrue(bursts > 1 && bursts < VolumeLighting.BURST_FRAMES - 1, "bursts " + bursts);
        assertTrue(VolumeSchedule.settled(volumes, eye));
        // Never settled (an eye always on fresh probes): the burst still ends.
        var fresh = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 8, 3, 8), 1);
        lighting.jumped();
        int longest = 0;
        for (int frame = 0; frame < 2 * VolumeLighting.BURST_FRAMES; frame++) {
            if (lighting.budget(List.of(fresh), eye) == VolumeSchedule.BURST) {
                longest++;
            }
        }
        assertEquals(VolumeLighting.BURST_FRAMES, longest);
    }

    @Test
    void aBurstQueuesOnlyTheProbesInReach() {
        var volume = new VolumeSchedule(VolumeGrid.fixed(new Vector3f(), 1f, 30, 1, 1), 1);
        var taken = keys(VolumeSchedule.plan(List.of(volume), new Vector3f(), 30, 0, true).getFirst());
        // 0 to 6 within reach; past it nothing, though the budget had room for all thirty.
        assertEquals(7, taken.size());
        assertTrue(taken.contains("6,0,0") && !taken.contains("7,0,0"), taken.toString());
    }
}
