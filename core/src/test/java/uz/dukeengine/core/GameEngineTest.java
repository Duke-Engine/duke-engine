package uz.dukeengine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class GameEngineTest {

    /** An engine that stops itself once the logic reaches a target frame. */
    private static final class TestEngine extends GameEngine {
        private final int stopAtFrame;
        private final long[] updates = new long[1000];
        private int updated;

        TestEngine(int stopAtFrame) {
            this.stopAtFrame = stopAtFrame;
        }

        @Override
        protected GameLogic createGameLogic() {
            return new GameLogic() {
                @Override
                protected void simulate() {
                }
            };
        }

        @Override
        protected GameClient createGameClient() {
            return new GameClient() {
                @Override
                protected void render() {
                }
            };
        }

        @Override
        public void update() {
            super.update();
            if (updated < updates.length) {
                updates[updated++] = System.nanoTime();
            }
            if (getLogic().getFrame() >= stopAtFrame) {
                setQuitting(true);
            }
        }
    }

    @Test
    void loopStepsLogicToTargetAndRendersAtLeastAsOften() {
        var engine = new TestEngine(GameConstants.LOGICFRAMES_PER_SECOND);
        engine.setMaxFps(0); // uncapped: run as fast as possible
        engine.init();
        engine.execute();

        // Logic never overshoots its target — the accumulator drains exactly.
        assertEquals(GameConstants.LOGICFRAMES_PER_SECOND, engine.getLogic().getFrame());
        // Uncapped, the client renders at least once per logic frame.
        assertTrue(engine.getClient().getFrame() >= engine.getLogic().getFrame());
    }

    @Test
    void pausedEngineDoesNotAdvanceLogic() {
        var engine = new TestEngine(5);
        engine.setMaxFps(0);
        engine.init();
        engine.getLogic().setGamePaused(true);

        // Run the loop on a separate thread; it can never reach the stop frame
        // while paused, so cancel it after a short spin of client frames.
        var runner = new Thread(engine::execute);
        runner.start();
        long deadline = System.nanoTime() + 100_000_000L; // 100ms
        while (System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        engine.setQuitting(true);
        try {
            runner.join(2000);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }

        assertEquals(0, engine.getLogic().getFrame());
        assertTrue(engine.getClient().getFrame() > 0);
    }

    @Test
    void aRateOfNothingStepsOnlyWhenAsked() {
        var engine = new TestEngine(1000);
        engine.init();
        engine.setLogicRate(0f);
        engine.update();
        assertEquals(0, engine.getLogic().getFrame());

        engine.stepOnce();
        engine.update();
        engine.update();
        assertEquals(1, engine.getLogic().getFrame(), "one step, once");
    }

    @Test
    void aFasterRateRunsTheSameFramesSooner() {
        var engine = new TestEngine(GameConstants.LOGICFRAMES_PER_SECOND);
        engine.setMaxFps(0);
        engine.init();
        engine.setLogicRate(8f);
        long start = System.nanoTime();
        engine.execute();

        assertEquals(GameConstants.LOGICFRAMES_PER_SECOND, engine.getLogic().getFrame());
        assertTrue(System.nanoTime() - start < 700_000_000L, "a second of the world in an eighth of one");
        engine.setLogicRate(100f);
        assertEquals(8f, engine.getLogicRate());
    }

    /**
     * Best of three runs, so a busy machine's one bad second does not fail it; a loop that spins or runs off its pace
     * fails all three.
     */
    @Test
    void aCappedLoopWaitsWithoutBurningACoreAndKeepsItsPace() throws InterruptedException {
        double target = 1e9 / GameConstants.DEFAULT_MAX_FPS;
        String tries = "";
        for (int attempt = 0; attempt < 3; attempt++) {
            double[] run = cappedRun();
            double busy = run[0];
            double mean = run[1];
            // Where the loop spins on purpose (GameEngine.PARKS), only its pace is asked for.
            if ((busy < 0.25 || !GameEngine.PARKS) && Math.abs(mean - target) < target / 10) {
                return;
            }
            tries += String.format(" [cpu %.1f%%, period %.3f ms]", busy * 100, mean / 1e6);
        }
        fail("the wait must park, not spin, and keep 45 frames a second:" + tries);
    }

    /** One second of a capped loop: its share of a core, and its mean period in nanoseconds. */
    private static double[] cappedRun() throws InterruptedException {
        var engine = new TestEngine(Integer.MAX_VALUE);
        engine.init();
        var cpu = ManagementFactory.getThreadMXBean();
        long[] cpuNanos = new long[2];
        var runner = new Thread(() -> {
            cpuNanos[0] = cpu.getCurrentThreadCpuTime();
            engine.execute();
            cpuNanos[1] = cpu.getCurrentThreadCpuTime();
        });
        long began = System.nanoTime();
        runner.start();
        Thread.sleep(1000);
        engine.setQuitting(true);
        runner.join(2000);
        long wall = System.nanoTime() - began;

        double busy = (cpuNanos[1] - cpuNanos[0]) / (double) wall;
        var periods = new ArrayList<Long>();
        for (int i = 2; i < engine.updated; i++) { // the first frame starts from the loop's own mark
            periods.add(engine.updates[i] - engine.updates[i - 1]);
        }
        double mean = periods.stream().mapToLong(Long::longValue).average().orElseThrow();
        double jitter = Math.sqrt(periods.stream().mapToDouble(p -> (p - mean) * (p - mean)).average().orElseThrow());
        long worst = periods.stream().mapToLong(Long::longValue).max().orElseThrow();
        System.out.printf("capped loop: cpu %.1f%%, period mean %.3f ms, jitter (sd) %.3f ms, worst %.3f ms%n",
                busy * 100, mean / 1e6, jitter / 1e6, worst / 1e6);
        return new double[] {busy, mean};
    }

    /** Asked to quit from another thread — a window closing — the loop must see it: the JIT may not keep it in a register. */
    @Test
    void quittingIsSeenAcrossThreads() throws NoSuchFieldException {
        assertTrue(java.lang.reflect.Modifier.isVolatile(GameEngine.class.getDeclaredField("quitting").getModifiers()));
    }
}
