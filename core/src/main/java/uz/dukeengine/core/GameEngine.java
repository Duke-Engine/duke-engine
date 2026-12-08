package uz.dukeengine.core;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The engine itself, ported from SAGE's {@code GameEngine}.
 *
 * <p>It is a subsystem that owns the other subsystems. Concrete builds (a
 * game, a tool, a test harness) subclass it and supply a {@link GameLogic} and
 * {@link GameClient} via the factory methods; the device-specific subclass is
 * what {@code CreateGameEngine()} returns in the original engine.
 *
 * <p>{@link #execute()} is the main loop. Each iteration runs one frame and
 * then throttles to {@link #getMaxFps()}. Within a frame the client always
 * updates, but the logic only steps when the simulation is allowed to advance —
 * i.e. it is not paused and the next frame's data is ready
 * ({@link #isLogicFrameReady()}, always true in single-player). This split is
 * what lets a slow machine keep the UI responsive while the deterministic
 * simulation stays in lock-step with its peers.
 */
public abstract class GameEngine extends SubsystemInterface {

    private static final Logger LOG = Logger.getLogger(GameEngine.class.getName());

    /** One logic frame's worth of wall time, in nanoseconds (33.33ms at 30Hz). */
    private static final long STEP_NANOS = 1_000_000_000L / GameConstants.LOGICFRAMES_PER_SECOND;

    /** Cap on banked time, so a long stall can't trigger a catch-up "spiral of death". */
    private static final long MAX_ACCUMULATED_NANOS = 250_000_000L;

    /**
     * The end of a frame's wait that is spun rather than parked. shortcut: Windows' default timer wakes a parked thread
     * up to ~15 ms late; if the pace measures uneven there, raise this or ask the timer for 1 ms.
     */
    private static final long SPIN_NANOS = 1_000_000L;

    /** Whether the wait parks at all: where a park wakes far too late, the whole wait is spun, as it was before. */
    static final boolean PARKS = uz.dukeengine.core.data.Jdk.parks();

    private final SubsystemList subsystems = new SubsystemList();

    private int maxFps = GameConstants.DEFAULT_MAX_FPS;
    private volatile boolean quitting; // set from another thread (a window closing) while the loop reads it
    private boolean active = true;

    private long accumulatedNanos;
    private long lastFrameMark;
    /** How many logic seconds pass in a wall second — see {@link #setLogicRate}; and a step asked while paused. */
    private volatile float logicRate = 1f;
    private volatile boolean stepAsked;
    private final FrameStats logicStats = FrameStats.of("logic");

    /**
     * Run the simulation {@code multiplier} times as fast as the wall clock — 0.25 to 8, 0 a pause — each step still a
     * thirtieth of a second of the world, so its checksums and the order of its orders are what they were. In a match
     * of several machines it is the game's to agree on, as an order; the engine applies what it is told.
     */
    public final void setLogicRate(float multiplier) {
        this.logicRate = multiplier <= 0f ? 0f : Math.clamp(multiplier, 0.25f, 8f);
    }

    public final float getLogicRate() {
        return logicRate;
    }

    /** One frame of the world now, while it is paused or held at a rate of 0: stepping through to find a change. */
    public final void stepOnce() {
        stepAsked = true;
    }

    private final java.util.Queue<Runnable> betweenFrames = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * Thread-safe: run {@code task} on the engine's thread between two logic frames — once this turn's frames are
     * stepped and before the next turn's, paused or not — where no {@link GameLogic#update} is part way through: the
     * moment a snapshot is taken in, as SAGE saves from its menus between frames. A task posted by a task runs on the
     * turn after.
     */
    public final void betweenFrames(Runnable task) {
        betweenFrames.add(task);
    }

    /** The tasks waiting for a gap between frames, run: the loop's own at the end of every turn. */
    public final void runBetweenFrames() {
        for (int waiting = betweenFrames.size(); waiting > 0; waiting--) {
            var task = betweenFrames.poll();
            if (task == null) {
                return;
            }
            task.run();
        }
    }

    private GameLogic logic;
    private GameClient client;

    protected final SubsystemList subsystems() {
        return subsystems;
    }

    public final GameLogic getLogic() {
        return logic;
    }

    public final GameClient getClient() {
        return client;
    }

    @Override
    public void init() {
        logic = createGameLogic();
        client = createGameClient();

        // The client renders the logic, so it is registered (and later
        // shut down in reverse) after the logic it depends on.
        subsystems.initSubsystem(logic, "TheGameLogic");
        subsystems.initSubsystem(client, "TheGameClient");

        subsystems.postProcessLoadAll();
        subsystems.resetAll();
    }

    @Override
    public void reset() {
        subsystems.resetAll();
    }

    /**
     * Compute one engine frame. The logic is stepped at a fixed 30Hz, draining
     * the time banked since the last frame (zero, one, or several steps); the
     * client then renders exactly once. This is the decoupling SAGE's own
     * {@code update()} flagged as a {@code @todo} but never implemented: the
     * client is free to run fast while the simulation stays on its fixed clock,
     * so game time tracks wall time regardless of render rate.
     */
    @Override
    public void update() {
        if (stepAsked) {
            stepAsked = false;
            if ((logic.isGamePaused() || logicRate == 0f) && isLogicFrameReady()) {
                logic.update();
            }
        }
        while (accumulatedNanos >= STEP_NANOS) {
            if (logic.isGamePaused()) {
                accumulatedNanos -= STEP_NANOS; // sim frozen, but let real time pass
                continue;
            }
            if (!isLogicFrameReady()) {
                break; // can't advance without peer data — keep the time, stall
            }
            long began = System.nanoTime();
            logic.update();
            if (logicStats != null) {
                logicStats.add(System.nanoTime() - began);
            }
            accumulatedNanos -= STEP_NANOS;
        }
        runBetweenFrames();
        client.update();
    }

    /**
     * Whether the next logic frame may be simulated. Single-player is always
     * ready; the network subsystem overrides this to gate on peer frame data.
     */
    protected boolean isLogicFrameReady() {
        return true;
    }

    /** The main loop. Returns only once {@link #setQuitting(boolean)} is set. */
    public void execute() {
        long prevTime = System.nanoTime();
        accumulatedNanos = 0;
        lastFrameMark = prevTime;
        while (!quitting) {
            long now = System.nanoTime();
            float rate = logicRate;
            accumulatedNanos = Math.min(accumulatedNanos + (long) ((now - prevTime) * (double) rate),
                    (long) (MAX_ACCUMULATED_NANOS * Math.max(1f, rate)));
            prevTime = now;
            try {
                update();
            } catch (RuntimeException | Error e) {
                LOG.log(Level.SEVERE, "Uncaught exception in GameEngine.update", e);
                throw e;
            }
            throttleRender();
        }
        subsystems.shutdownAll();
    }

    /**
     * Wait so the loop runs no faster than {@link #getMaxFps()}: parked for all but the last {@link #SPIN_NANOS}, which
     * are spun, since a parked thread may wake late by about that much and the pace would drift with it.
     */
    private void throttleRender() {
        if (maxFps <= 0) {
            lastFrameMark = System.nanoTime();
            return;
        }
        long frameNanos = 1_000_000_000L / maxFps;
        long now = System.nanoTime();
        for (long left; (left = frameNanos - (now - lastFrameMark)) > 0; now = System.nanoTime()) {
            if (left > SPIN_NANOS && PARKS) {
                uz.dukeengine.core.data.Jdk.park(left - SPIN_NANOS);
            } else {
                uz.dukeengine.core.data.Jdk.spinWait();
            }
        }
        lastFrameMark = now;
    }

    public final int getMaxFps() {
        return maxFps;
    }

    public final void setMaxFps(int maxFps) {
        this.maxFps = maxFps;
    }

    public final boolean isQuitting() {
        return quitting;
    }

    public final void setQuitting(boolean quitting) {
        this.quitting = quitting;
    }

    public final boolean isActive() {
        return active;
    }

    public final void setActive(boolean active) {
        this.active = active;
    }

    protected abstract GameLogic createGameLogic();

    protected abstract GameClient createGameClient();
}
