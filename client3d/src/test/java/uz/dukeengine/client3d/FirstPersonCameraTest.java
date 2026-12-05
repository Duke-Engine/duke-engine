package uz.dukeengine.client3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The player's own eyes: a walk kept within the walls, a look kept short of straight up, a reach. */
class FirstPersonCameraTest {

    private static final FirstPerson ROOM = FirstPerson.within(-4f, -3f, 4f, 3f);

    @Test
    void aSecondForwardFacingAlongMinusZWalksThreeMetres() {
        var to = FirstPersonCamera.step(new Vector3f(0f, 1.65f, 0f), 0f, true, false, false, false, 3f, 1f, ROOM);

        assertEquals(0f, to.x, 1e-5f);
        assertEquals(-3f, to.z, 1e-5f);
    }

    @Test
    void theWallStopsIt() {
        var to = FirstPersonCamera.step(new Vector3f(3.9f, 1.65f, 0f), 0f, false, false, false, true, 3f, 1f, ROOM);

        assertEquals(4f, to.x, 1e-5f);
    }

    @Test
    void moveToPutsTheEyeAndItsLookWhereTheGameSaysAndStillClampsThePitch() {
        var camera = new FirstPersonCamera(ROOM);

        camera.moveTo(new Vector3f(-2.4f, 1.15f, 1.9f), FastMath.PI, 2f);

        assertEquals(new Vector3f(-2.4f, 1.15f, 1.9f), camera.eye());
        assertEquals(FastMath.PI, camera.yaw(), 1e-6f);
        assertEquals(89f * FastMath.DEG_TO_RAD, camera.pitch(), 1e-6f);
    }

    @Test
    void itLooksNoHigherThanEightyNineDegrees() {
        assertEquals(89f * FastMath.DEG_TO_RAD, FirstPersonCamera.clampPitch(2f), 1e-6f);
    }

    @Test
    void aBoxWithinReachIsPointedAtAndOneBeyondItIsNot() {
        var camera = new FirstPersonCamera(ROOM);
        var near = new Geometry("near", new Box(0.25f, 0.25f, 0.25f));
        near.setLocalTranslation(0f, 1.65f, -2f);
        var far = new Geometry("far", new Box(0.25f, 0.25f, 0.25f));
        far.setLocalTranslation(0f, 1.65f, -3f);
        var nearScene = new Node();
        nearScene.attachChild(near);
        var farScene = new Node();
        farScene.attachChild(far);
        nearScene.updateGeometricState();
        farScene.updateGeometricState();

        assertSame(near, camera.pointed(nearScene).orElseThrow());
        assertTrue(camera.pointed(farScene).isEmpty());
    }

    @Test
    void frozenItNeitherWalksNorLooks() {
        var camera = new FirstPersonCamera(ROOM);
        camera.setFrozen(true);

        camera.move(true, false, false, true, 40f, 30f, 1f);

        assertEquals(new Vector3f(0f, 1.65f, 0f), camera.eye());
        assertEquals(0f, camera.yaw());
        assertEquals(0f, camera.pitch());
    }

    /** A bench 1 m deep across x 1..2, from z -1 to 1. */
    private static final FirstPerson BENCHED = ROOM.blocking(List.of(new FirstPerson.Footprint(1f, -1f, 2f, 1f)));

    @Test
    void walkingStraightAtAFootprintStopsARadiusShortOfIt() {
        // Facing +x (yaw -90°) from x 0: a 3 m walk would cross the whole bench.
        var to = FirstPersonCamera.step(new Vector3f(0f, 1.65f, 0f), -FastMath.HALF_PI, true, false, false, false, 3f,
                1f, BENCHED);

        assertEquals(0.7f, to.x, 1e-5f);
        assertEquals(0f, to.z, 1e-5f);
    }

    @Test
    void aSlantingWalkSlidesAlongTheFootprint() {
        var to = FirstPersonCamera.step(new Vector3f(0.7f, 1.65f, 0f), -FastMath.QUARTER_PI, true, false, false,
                false, 1f, 1f, BENCHED);

        assertEquals(0.7f, to.x, 1e-5f);
        assertEquals(-FastMath.sqrt(0.5f), to.z, 1e-5f);
    }

    @Test
    void aGapNarrowerThanTwoRadiiIsNotWalkedThrough() {
        // Two benches 0.4 m apart along x; the gap runs along z.
        var gap = ROOM.blocking(List.of(new FirstPerson.Footprint(-1f, -1f, -0.2f, 1f),
                new FirstPerson.Footprint(0.2f, -1f, 1f, 1f)));

        var to = FirstPersonCamera.step(new Vector3f(0f, 1.65f, 2f), 0f, true, false, false, false, 3f, 1f, gap);

        assertEquals(1.3f, to.z, 1e-5f);
    }

    @Test
    void startingInsideAFootprintWalksOut() {
        var to = FirstPersonCamera.step(new Vector3f(1.5f, 1.65f, 0f), -FastMath.HALF_PI, true, false, false, false,
                1f, 1f, BENCHED);

        assertEquals(2.5f, to.x, 1e-5f);
    }

    @Test
    void footprintsSetLaterBlockTheWalkAndClearedFreeIt() {
        var camera = new FirstPersonCamera(ROOM);
        camera.moveTo(new Vector3f(0f, 1.65f, 0f), -FastMath.HALF_PI, 0f);
        camera.setBlocked(BENCHED.blocked());
        camera.move(true, false, false, false, 0f, 0f, 1f);
        assertEquals(0.7f, camera.eye().x, 1e-5f);

        camera.setBlocked(List.of());
        camera.move(true, false, false, false, 0f, 0f, 1f);
        assertEquals(2.1f, camera.eye().x, 1e-5f);
    }

    @Test
    void itWalksAPersonsPaceAndRunsWhileTheGameSaysSo() {
        var camera = new FirstPersonCamera(ROOM);
        // Half seconds: long enough to reach either pace, short enough to stay off the wall 3 m ahead.
        camera.move(true, false, false, false, 0f, 0f, 0.5f);
        assertEquals(1.4f, camera.velocity().length(), 1e-4f, "a walk");
        camera.setRunning(true);
        camera.move(true, false, false, false, 0f, 0f, 0.5f);
        assertEquals(3f, camera.velocity().length(), 1e-4f, "a run");
    }

    @Test
    void noFootprintsWalkAsBefore() {
        assertEquals(List.of(), ROOM.blocked());
        var to = FirstPersonCamera.step(new Vector3f(0f, 1.65f, 0f), -FastMath.HALF_PI, true, false, false, false, 3f,
                1f, ROOM);

        assertEquals(3f, to.x, 1e-5f);
    }

    @Test
    void aWalkGathersSpeedOverAQuarterSecondAndStopsQuicker() {
        var camera = new FirstPersonCamera(ROOM);
        camera.setRunning(true);
        float tpf = 1f / 60f;
        camera.move(true, false, false, false, 0f, 0f, tpf);
        assertEquals(FirstPersonCamera.ACCEL * tpf, camera.velocity().length(), 1e-4f, "one frame in, barely moving");
        int frames = 1;
        while (camera.velocity().length() < 3f - 1e-4f) {
            camera.move(true, false, false, false, 0f, 0f, tpf);
            frames++;
        }
        assertEquals(0.25f, frames * tpf, 1.5f * tpf, "full pace in a quarter second");
        int stopping = 0;
        while (camera.velocity().length() > 0f) {
            camera.move(false, false, false, false, 0f, 0f, tpf);
            stopping++;
        }
        assertEquals(3f / FirstPersonCamera.BRAKE, stopping * tpf, 1.5f * tpf, "stopped in a sixth of a second");
    }

    @Test
    void paceTurnsTheSpeedTowardsTheWishByAtMostTheLimit() {
        var back = FirstPersonCamera.pace(new Vector3f(3f, 0f, 0f), new Vector3f(-3f, 0f, 0f), 0.1f);
        assertEquals(3f - FirstPersonCamera.ACCEL * 0.1f, back.x, 1e-5f);
        assertEquals(new Vector3f(0f, 0f, 2f), FirstPersonCamera.pace(new Vector3f(0f, 0f, 1.9f), new Vector3f(0f, 0f, 2f), 0.1f));
    }

    @Test
    void aWallOrASeatTakesTheSpeedAway() {
        var camera = new FirstPersonCamera(BENCHED);
        camera.moveTo(new Vector3f(0f, 1.65f, 0f), -FastMath.HALF_PI, 0f);
        for (int i = 0; i < 60; i++) {
            camera.move(true, false, false, false, 0f, 0f, 1f / 60f);
        }
        assertEquals(0f, camera.velocity().x, 1e-4f, "stood against the bench");
        camera.moveTo(new Vector3f(-2f, 1.65f, 0f), 0f, 0f);
        assertEquals(0f, camera.velocity().length());
    }

    @Test
    void aNudgeEachFrameStillLetsTheWalkGatherToFullPace() {
        var camera = new FirstPersonCamera(ROOM);
        camera.setRunning(true);
        for (int i = 0; i < 30; i++) {
            camera.move(true, false, false, false, 0f, 0f, 1f / 60f);
            camera.nudge(camera.eye().add(0.001f, 0f, 0f));
        }
        assertEquals(3f, camera.velocity().length(), 1e-4f);
    }

    /** A menu opened, or the window left, mid-walk: the walk stops there, and does not carry on once he is back. */
    @Test
    void notPlayingStopsTheWalk() {
        var camera = new FirstPersonCamera(ROOM);
        var playing = new boolean[] {true};
        var font = new com.jme3.font.BitmapFont();
        font.setCharSet(new com.jme3.font.BitmapCharacterSet());
        font.setPages(new com.jme3.material.Material[0]);
        var gui = new Node("gui");
        camera.attach((ControlScheme.Context) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {ControlScheme.Context.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "playing" -> playing[0];
                    case "keyHeld" -> (char) args[0] == 'W';
                    case "mouseMoved" -> new float[2];
                    case "font" -> font;
                    case "gui" -> gui;
                    default -> null;
                }));
        for (int i = 0; i < 30; i++) {
            camera.frame(1f / 60f);
        }
        assertTrue(camera.velocity().length() > 1f, "walking");

        playing[0] = false;
        camera.frame(1f / 60f);
        assertEquals(0f, camera.velocity().length(), "still walking behind the menu");
    }
}
