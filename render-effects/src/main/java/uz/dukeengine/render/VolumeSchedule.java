package uz.dukeengine.render;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Which probes of a volume are captured when: those never captured, scrolled in or marked dirty first, nearest the eye
 * first, then those near the eye again till their light has settled, then all of them in turn, so that every probe follows
 * the sun and the lamps. {@link #plan} shares a frame's budget among the volumes of a view.
 *
 * <p>A capture lights the surfaces a probe sees from the probes round them as they stand (the bounce): one capture after
 * another, the light between walls grows to what it settles at, from wherever the probes started. So a probe near the eye is
 * captured {@link #SWEEPS} times after it is queued, all of those near it once before any of them again, and the picture
 * there is the same whatever the volume held before: what a player saw on the way does not show in the room.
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
    /**
     * How many captures a queued probe near the eye takes: each brings one more bounce from the probes round it. Measured
     * in a sunlit flat reached two ways (a fresh volume, and one filled hours earlier from elsewhere): one capture left them
     * 11.6 apart in mean luma, four 1.2.
     */
    static final int SWEEPS = 4;
    /** How near the eye, in metres, a probe takes its {@link #SWEEPS}: the room round the player and the rooms beside it. */
    static final float SETTLE_REACH = 6f;

    /** A probe waiting in a volume's queue, and how soon it comes: its distance from the eye, put back a reach for each capture it has had. */
    record Queued(VolumeSchedule volume, int[] probe, float distance) {
    }

    private VolumeGrid grid;
    private final int cost;
    /** How many times each probe has been captured since it was queued, {@link #SWEEPS} at most. */
    private final byte[] taken;
    private int waiting;
    private int cursor;

    /** Every probe of {@code grid} queued; each costs {@code cost} of the {@link #BUDGET}. */
    VolumeSchedule(VolumeGrid grid, int cost) {
        this.grid = grid;
        this.cost = cost;
        taken = new byte[grid.probes()];
        waiting = taken.length;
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
            queue(slot(probe[0], probe[1], probe[2]));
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
                        queue(slot(i, j, k));
                    }
                }
            }
        }
    }

    /** Queues every probe: the light they were captured under is gone (the sun's hour set at once). */
    void relight() {
        Arrays.fill(taken, (byte) 0);
        waiting = taken.length;
    }

    /** How many probes wait in the queue for their first capture. */
    int waiting() {
        return waiting;
    }

    /**
     * The probes to capture this frame, a list for each of {@code volumes} in their order: queued probes first, nearest
     * {@code eye} whichever volume they are in, those near it again till settled; then what is left of {@code budget},
     * {@link #ROUND} at most, on a round of all probes, the volume that starts it turning with {@code turn} so that each gets
     * the remainder in turn.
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
                volume.captured(volume.slot(probe[0], probe[1], probe[2]));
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

    /**
     * Up to {@code most} queued probes soonest due, soonest first, left in the queue: any never captured since queued, and
     * those within {@link #SETTLE_REACH} of {@code eye} short of their {@link #SWEEPS}, each put back a reach for each capture.
     */
    private List<Queued> nearest(Vector3f eye, int most) {
        var found = new ArrayList<Queued>(most + 1);
        if (most <= 0) {
            return found;
        }
        int[] counts = grid.counts();
        if (waiting > 0) {
            offer(found, most, eye, 0, 0, 0, counts[0] - 1, counts[1] - 1, counts[2] - 1, true);
        }
        // The settling captures: only the cells within reach of the eye are looked at.
        var origin = grid.origin();
        float spacing = grid.spacing();
        int[] low = new int[3];
        int[] high = new int[3];
        float[] e = {eye.x - origin.x, eye.y - origin.y, eye.z - origin.z};
        for (int a = 0; a < 3; a++) {
            low[a] = Math.max(0, (int) FastMath.floor((e[a] - SETTLE_REACH) / spacing));
            high[a] = Math.min(counts[a] - 1, (int) FastMath.ceil((e[a] + SETTLE_REACH) / spacing));
            if (low[a] > high[a]) {
                return found;
            }
        }
        offer(found, most, eye, low[0], low[1], low[2], high[0], high[1], high[2], false);
        return found;
    }

    /** Puts into {@code found}, kept sorted and {@code most} long, the probes of the box due: never captured, or settling. */
    private void offer(List<Queued> found, int most, Vector3f eye, int i0, int j0, int k0, int i1, int j1, int k1, boolean first) {
        var origin = grid.origin();
        float spacing = grid.spacing();
        for (int k = k0; k <= k1; k++) {
            for (int j = j0; j <= j1; j++) {
                for (int i = i0; i <= i1; i++) {
                    int had = taken[slot(i, j, k)];
                    if (first ? had != 0 : had == 0 || had >= SWEEPS) {
                        continue;
                    }
                    float dx = origin.x + i * spacing - eye.x;
                    float dy = origin.y + j * spacing - eye.y;
                    float dz = origin.z + k * spacing - eye.z;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (!first && distance > SETTLE_REACH) {
                        continue;
                    }
                    float due = distance + had * SETTLE_REACH;
                    if (found.size() == most && due >= found.getLast().distance()) {
                        continue;
                    }
                    int at = found.size();
                    while (at > 0 && found.get(at - 1).distance() > due) {
                        at--;
                    }
                    found.add(at, new Queued(this, new int[] {i, j, k}, due));
                    if (found.size() > most) {
                        found.removeLast();
                    }
                }
            }
        }
    }

    /** The next {@code most} probes of the round, from where it stopped. */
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
            captured(slot(i, j, k));
            out.add(new int[] {i, j, k});
        }
        return out;
    }

    private void queue(int slot) {
        if (taken[slot] != 0) {
            taken[slot] = 0;
            waiting++;
        }
    }

    private void captured(int slot) {
        if (taken[slot] == 0) {
            waiting--;
        }
        taken[slot] = (byte) Math.min(taken[slot] + 1, SWEEPS);
    }

    /** Probe (i, j, k)'s atlas slot as {@link VolumeGrid#texel} has it, counted texel block by block. */
    private int slot(int i, int j, int k) {
        int[] counts = grid.counts();
        int[] first = grid.first();
        return Math.floorMod(first[0] + i, counts[0])
                + counts[0] * (Math.floorMod(first[1] + j, counts[1]) + counts[1] * Math.floorMod(first[2] + k, counts[2]));
    }
}
