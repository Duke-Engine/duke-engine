package com.jme3.profile;

import org.junit.Assert;
import org.junit.Test;

/** A frame's first uses are named costliest first, counted by kind, and gone once taken; nothing is timed while off. */
public class FirstUseTest {

    @Test
    public void notesAreNamedCountedAndTakenOnce() {
        FirstUse.on = false;
        Assert.assertEquals(0L, FirstUse.start());
        FirstUse.on = true;
        try {
            long start = FirstUse.start();
            Assert.assertNotEquals(0L, start);
            FirstUse.done(start - 5_000_000L, "tree", "house/Wall 6100 tris");
            FirstUse.done(start, "shader", "Lighting.frag");
            FirstUse.done(start, "tree", "door/Leaf 700 tris");
            var line = FirstUse.take();
            Assert.assertTrue(line, line.contains("1 shader, 2 tree"));
            Assert.assertTrue(line, line.indexOf("tree house/Wall 6100 tris") < line.indexOf("shader Lighting.frag"));
            Assert.assertEquals("", FirstUse.take());
        } finally {
            FirstUse.on = false;
        }
    }
}
