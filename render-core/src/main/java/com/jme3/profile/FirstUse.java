package com.jme3.profile;

import java.util.ArrayList;
import java.util.List;

/**
 * duke-engine: what was made for the first time during a frame and how long each took (a collision tree built, a shader
 * compiled and linked, a texture or a buffer sent to the card, a draw the driver stalled on): what a frame that hitches
 * when something first comes into sight was spent on, by name. Off unless {@link #on}; whoever logs slow frames
 * {@link #take takes} the notes once a frame.
 */
public final class FirstUse {

    /** Set by the frame profiler ({@code -Dduke.gpu}); nothing is timed or kept without it. */
    public static volatile boolean on;
    /** How many of a frame's notes are named, costliest first. */
    private static final int NAMED = 6;

    private record Note(String kind, String what, long nanos) {
    }

    private static final List<Note> NOTES = new ArrayList<>();

    private FirstUse() {
    }

    /** The clock before the work, or 0 while off: the work is noted only with a start that is not 0. */
    public static long start() {
        return on ? System.nanoTime() : 0L;
    }

    /** {@code what} of {@code kind} (tree, shader, texture, buffer, draw) took from {@code start} until now. */
    public static synchronized void done(long start, String kind, String what) {
        NOTES.add(new Note(kind, what, System.nanoTime() - start));
    }

    /**
     * The notes since the last take, and none kept: {@code first use 131.20 ms: 3 tree, 1 shader | tree house/Wall 6100
     * tris 98.00 | ...}, or an empty string with none.
     */
    public static synchronized String take() {
        if (NOTES.isEmpty()) {
            return "";
        }
        long all = 0;
        var kinds = new java.util.TreeMap<String, Integer>();
        for (var n : NOTES) {
            all += n.nanos;
            kinds.merge(n.kind, 1, Integer::sum);
        }
        var counts = new StringBuilder();
        kinds.forEach((kind, count) -> counts.append(counts.isEmpty() ? "" : ", ").append(count).append(' ').append(kind));
        var out = new StringBuilder(String.format("first use %.2f ms: %s", all / 1e6, counts));
        NOTES.sort((a, b) -> Long.compare(b.nanos, a.nanos));
        for (int i = 0; i < Math.min(NAMED, NOTES.size()); i++) {
            var n = NOTES.get(i);
            out.append(String.format(" | %s %s %.2f", n.kind, n.what, n.nanos / 1e6));
        }
        NOTES.clear();
        return out.toString();
    }
}
