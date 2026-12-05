package uz.dukeengine.render;

import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Which probes of a volume are captured when: those never captured, scrolled in or marked dirty first, then all of them in
 * turn, so that every probe follows the sun and the lamps. {@link #plan} shares a frame's budget among the volumes of a
 * view.
 *
 * <p>A probe is queued by its atlas slot, which a clipmap's move keeps for every probe it still holds.
 */
final class VolumeSchedule {

    /**
     * What a frame may spend on captures, in probes of 8 texels a face (one of 16 costs {@link #FINE_COST}): measured 0.02
     * to 0.08 ms of GPU a probe at 8 and 0.07 to 0.22 ms at 16, against the 0.6 ms SSGI cost that the volumes replace.
     */
    static final int BUDGET = 8;
    static final int FINE_COST = 2;
    /**
     * The most of the budget a frame the round of probes already captured takes: a still world's light changes slowly
     * (the sun's hour) and is blended in over half a second, so a settled view costs a quarter of a filling one.
     */
    static final int ROUND = 2;

    /** A probe waiting in a volume's queue, and how far it stands from the eye. */
    record Queued(VolumeSchedule volume, int[] probe, float distance) {
    }

    private VolumeGrid grid;
    private final int cost;
    private final boolean[] queued;
    private int waiting;
    private int cursor;

    /** Every probe of {@code grid} queued; each costs {@code cost} of the {@link #BUDGET}. */
    VolumeSchedule(VolumeGrid grid, int cost) {
        this.grid = grid;
        this.cost = cost;
        queued = new boolean[grid.probes()];
        Arrays.fill(queued, true);
        waiting = queued.length;
    }

    VolumeGrid grid() {
        return grid;
    }

    /**
     * The volume now stands at {@code next} (the same counts and spacing, moved in whole cells): the probes it holds anew are
     * queued and returned, for their slots to be cleared before they are captured.
     */
    List<int[]> moveTo(VolumeGrid next) {
        var fresh = grid.fresh(next);
        grid = next;
        for (var probe : fresh) {
            queue(slot(probe[0], probe[1], probe[2]), true);
        }
        return fresh;
    }

    /** Queues every probe standing within the box {@code min} to {@code max}, its faces included. */
    void dirty(Vector3f min, Vector3f max) {
        int[] counts = grid.counts();
        for (int k = 0; k < counts[2]; k++) {
            for (int j = 0; j < counts[1]; j++) {
                for (int i = 0; i < counts[0]; i++) {
                    var at = grid.probe(i, j, k);
                    if (at.x >= min.x && at.y >= min.y && at.z >= min.z && at.x <= max.x && at.y <= max.y && at.z <= max.z) {
                        queue(slot(i, j, k), true);
                    }
                }
            }
        }
    }

    /** How many probes wait in the queue. */
    int waiting() {
        return waiting;
    }

    /**
     * The probes to capture this frame, a list for each of {@code volumes} in their order: queued probes first, nearest
     * {@code eye} whichever volume they are in; then what is left of {@code budget}, {@link #ROUND} at most, on a round of all probes, the volume that
     * starts it turning with {@code turn} so that each gets the remainder in turn.
     */
    static List<List<int[]>> plan(List<VolumeSchedule> volumes, Vector3f eye, int budget, int turn) {
        var picked = new ArrayList<List<int[]>>();
        var nearest = new ArrayList<Queued>();
        for (var volume : volumes) {
            picked.add(new ArrayList<>());
            nearest.addAll(volume.nearest(eye, budget / volume.cost));
        }
        nearest.sort(Comparator.comparingDouble(Queued::distance));
        int left = budget;
        for (var queued : nearest) {
            var volume = queued.volume();
            if (volume.cost <= left) {
                left -= volume.cost;
                int[] probe = queued.probe();
                volume.queue(volume.slot(probe[0], probe[1], probe[2]), false);
                picked.get(volumes.indexOf(volume)).add(probe);
            }
        }
        left = Math.min(left, ROUND);
        for (int n = 0; n < volumes.size(); n++) {
            int at = Math.floorMod(turn + n, volumes.size());
            var volume = volumes.get(at);
            var round = volume.round(left / volume.cost);
            left -= round.size() * volume.cost;
            picked.get(at).addAll(round);
        }
        return picked;
    }

    /** Up to {@code most} queued probes nearest {@code eye}, nearest first, left in the queue. */
    private List<Queued> nearest(Vector3f eye, int most) {
        var found = new ArrayList<Queued>(most + 1);
        if (most <= 0 || waiting == 0) {
            return found;
        }
        int[] counts = grid.counts();
        var origin = grid.origin();
        float spacing = grid.spacing();
        for (int k = 0; k < counts[2]; k++) {
            for (int j = 0; j < counts[1]; j++) {
                for (int i = 0; i < counts[0]; i++) {
                    if (!queued[slot(i, j, k)]) {
                        continue;
                    }
                    float dx = origin.x + i * spacing - eye.x;
                    float dy = origin.y + j * spacing - eye.y;
                    float dz = origin.z + k * spacing - eye.z;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (found.size() == most && distance >= found.getLast().distance()) {
                        continue;
                    }
                    int at = found.size();
                    while (at > 0 && found.get(at - 1).distance() > distance) {
                        at--;
                    }
                    found.add(at, new Queued(this, new int[] {i, j, k}, distance));
                    if (found.size() > most) {
                        found.removeLast();
                    }
                }
            }
        }
        return found;
    }

    /** The next {@code most} probes of the round, from where it stopped; a probe captured so leaves the queue. */
    private List<int[]> round(int most) {
        var out = new ArrayList<int[]>();
        int n = grid.probes();
        int[] counts = grid.counts();
        for (int taken = 0; taken < Math.min(most, n); taken++) {
            int index = cursor;
            cursor = (cursor + 1) % n;
            int i = index % counts[0];
            int j = index / counts[0] % counts[1];
            int k = index / (counts[0] * counts[1]);
            queue(slot(i, j, k), false);
            out.add(new int[] {i, j, k});
        }
        return out;
    }

    private void queue(int slot, boolean waits) {
        if (queued[slot] != waits) {
            queued[slot] = waits;
            waiting += waits ? 1 : -1;
        }
    }

    /** Probe (i, j, k)'s atlas slot as {@link VolumeGrid#texel} has it, counted texel block by block. */
    private int slot(int i, int j, int k) {
        int[] counts = grid.counts();
        int[] first = grid.first();
        return Math.floorMod(first[0] + i, counts[0])
                + counts[0] * (Math.floorMod(first[1] + j, counts[1]) + counts[1] * Math.floorMod(first[2] + k, counts[2]));
    }
}
