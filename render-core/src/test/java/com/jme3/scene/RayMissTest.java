package com.jme3.scene;

import com.jme3.collision.CollisionResults;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.shape.Box;
import org.junit.Assert;
import org.junit.Test;

/** A ray that passes a geometry by, or ends short of it, leaves its mesh without a collision tree, and one that reaches it still hits. */
public class RayMissTest {

    private static final class Counted extends Box {
        int trees;

        Counted() {
            super(0.5f, 0.5f, 0.5f);
        }

        @Override
        public void createCollisionData() {
            trees++;
            super.createCollisionData();
        }
    }

    @Test
    public void aRayPastTheBoundBuildsNoTreeAndOneAtItHits() {
        var mesh = new Counted();
        var box = new Geometry("box", mesh);
        box.setLocalTranslation(10f, 0f, 0f);
        box.updateGeometricState();

        var hits = new CollisionResults();
        box.collideWith(new Ray(Vector3f.ZERO, Vector3f.UNIT_Z), hits);
        Assert.assertEquals(0, hits.size());
        Assert.assertEquals(0, mesh.trees);

        box.collideWith(new Ray(Vector3f.ZERO, Vector3f.UNIT_X), hits);
        Assert.assertTrue(hits.size() > 0);
        Assert.assertEquals(1, mesh.trees);
    }

    @Test
    public void aRayThatEndsShortOfTheBoundBuildsNoTreeAndOneLongEnoughHits() {
        var mesh = new Counted();
        var box = new Geometry("box", mesh);
        box.setLocalTranslation(10f, 0f, 0f);
        box.updateGeometricState();

        var hits = new CollisionResults();
        var shortRay = new Ray(Vector3f.ZERO, Vector3f.UNIT_X);
        shortRay.setLimit(3f);
        box.collideWith(shortRay, hits);
        Assert.assertEquals(0, hits.size());
        Assert.assertEquals(0, mesh.trees);

        var longRay = new Ray(Vector3f.ZERO, Vector3f.UNIT_X);
        longRay.setLimit(9.6f);
        box.collideWith(longRay, hits);
        Assert.assertTrue(hits.size() > 0);
        Assert.assertEquals(1, mesh.trees);
    }
}
