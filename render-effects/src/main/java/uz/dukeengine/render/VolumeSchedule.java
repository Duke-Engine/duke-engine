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
    /**
     * What a frame may spend for a short while after the view jumped, till the light round the new eye has {@link #settled},
     * on the probes within {@link #SETTLE_REACH} alone. Measured in the workshop at 3200x1800 by day: frames of 14.1 ms
     * (14.6 at most) for 42 frames, against 13.3 to 13.7; at 64 a frame, 18 to 21 ms.
     */
    static final int BURST = 32;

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
     * {@link #ROUND} at most, on a round of the probes already captured of the volumes the picture reads (the
     * {@link VolumeLighting#MOST_READ} nearest), the volume that starts it turning with {@code turn} so that each gets the
     * remainder in turn. The round's share is kept from the queue while it has probes to refresh: a town's thousands of
     * probes waiting far off for their first capture do not keep the light the player sees from following the sun.
     */
    static List<List<int[]>> plan(List<VolumeSchedule> volumes, Vector3f eye, int budget, int turn) {
        return plan(volumes, eye, budget, turn, false);
    }

    /** {@link #plan}, with {@code near} only the probes within {@link #SETTLE_REACH} of {@code eye} queued: a jump's burst. */
    static List<List<int[]>> plan(List<VolumeSchedule> volumes, Vector3f eye, int budget, int turn, boolean near) {
        var picked = new ArrayList<List<int[]>>();
        var read = new ArrayList<>(volumes);
        read.sort(Comparator.comparingDouble((VolumeSchedule v) -> VolumeLighting.distance(v.grid, eye))
                .thenComparingDouble(v -> v.grid.spacing()));
        read.subList(Math.min(read.size(), VolumeLighting.MOST_READ), read.size()).clear();
        // A quarter of the budget, ROUND of the standing one.
        int share = read.stream().anyMatch(v -> v.waiting < v.taken.length) ? Math.min(ROUND, budget / 4) : 0;
        var nearest = new ArrayList<Queued>();
        for (var volume : volumes) {
            picked.add(new ArrayList<>());
            nearest.addAll(volume.nearest(eye, (budget - share) / volume.cost, near));
        }
        nearest.sort(Comparator.comparingDouble(Queued::distance));
        int left = budget - share;
        for (var queued : nearest) {
            var volume = queued.volume();
            if (volume.cost <= left) {
                left -= volume.cost;
                int[] probe = queued.probe();
                volume.captured(volume.slot(probe[0], probe[1], probe[2]));
                picked.get(volumes.indexOf(volume)).add(probe);
            }
        }
        left = Math.min(left + share, ROUND);
        for (int n = 0; n < read.size(); n++) {
            var volume = read.get(Math.floorMod(turn + n, read.size()));
            var round = volume.round(left / volume.cost);
            left -= round.size() * volume.cost;
            picked.get(volumes.indexOf(volume)).addAll(round);
        }
        return picked;
    }

    /** Whether every probe within {@link #SETTLE_REACH} of {@code eye} has had its {@link #SWEEPS} since it was queued. */
    static boolean settled(List<VolumeSchedule> volumes, Vector3f eye) {
        for (var volume : volumes) {
            var box = volume.reach(eye);
            if (box == null) {
                continue;
            }
            for (int k = box[0][2]; k <= box[1][2]; k++) {
                for (int j = box[0][1]; j <= box[1][1]; j++) {
                    for (int i = box[0][0]; i <= box[1][0]; i++) {
                        if (volume.taken[volume.slot(i, j, k)] < SWEEPS
                                && volume.grid.probe(i, j, k).distance(eye) <= SETTLE_REACH) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** The cells within {@link #SETTLE_REACH} of {@code eye} along each axis, lowest and highest; null with none. */
    private int[][] reach(Vector3f eye) {
        int[] counts = grid.counts();
        var origin = grid.origin();
        float spacing = grid.spacing();
        int[] low = new int[3];
        int[] high = new int[3];
        float[] e = {eye.x - origin.x, eye.y - origin.y, eye.z - origin.z};
        for (int a = 0; a < 3; a++) {
            low[a] = Math.max(0, (int) FastMath.floor((e[a] - SETTLE_REACH) / spacing));
            high[a] = Math.min(counts[a] - 1, (int) FastMath.ceil((e[a] + SETTLE_REACH) / spacing));
            if (low[a] > high[a]) {
                return null;
            }
        }
        return new int[][] {low, high};
    }

    /**
     * Up to {@code most} queued probes soonest due, soonest first, left in the queue: any never captured since queued, and
     * those within {@link #SETTLE_REACH} of {@code eye} short of their {@link #SWEEPS}, each put back a reach for each capture.
     */
    private List<Queued> nearest(Vector3f eye, int most, boolean near) {
        var found = new ArrayList<Queued>(most + 1);
        if (most <= 0) {
            return found;
        }
        int[] counts = grid.counts();
        var box = reach(eye);
        if (waiting > 0 && !near) {
            offer(found, most, eye, 0, 0, 0, counts[0] - 1, counts[1] - 1, counts[2] - 1, true, Float.MAX_VALUE);
        }
        // The settling captures (with near, the first ones too): only the cells within reach of the eye are looked at.
        if (box != null) {
            if (waiting > 0 && near) {
                offer(found, most, eye, box[0][0], box[0][1], box[0][2], box[1][0], box[1][1], box[1][2], true, SETTLE_REACH);
            }
            offer(found, most, eye, box[0][0], box[0][1], box[0][2], box[1][0], box[1][1], box[1][2], false, SETTLE_REACH);
        }
        return found;
    }

    /** Puts into {@code found}, kept sorted and {@code most} long, the probes of the box due: never captured, or settling. */
    private void offer(List<Queued> found, int most, Vector3f eye, int i0, int j0, int k0, int i1, int j1, int k1, boolean first,
            float within) {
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
                    if (distance > within) {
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

    /** The next {@code most} probes of the round, from where it stopped, past those waiting for their first capture. */
    private List<int[]> round(int most) {
        var out = new ArrayList<int[]>();
        int n = grid.probes();
        int[] counts = grid.counts();
        for (int looked = 0; looked < n && out.size() < most; looked++) {
            int index = cursor;
            cursor = (cursor + 1) % n;
            int i = index % counts[0];
            int j = index / counts[0] % counts[1];
            int k = index / (counts[0] * counts[1]);
            int slot = slot(i, j, k);
            if (taken[slot] == 0) {
                continue;
            }
            captured(slot);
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
