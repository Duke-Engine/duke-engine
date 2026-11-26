package uz.dukeengine.game.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import uz.dukeengine.core.module.DamageType;
import uz.dukeengine.core.module.Death;
import uz.dukeengine.core.module.ModuleData;
import uz.dukeengine.core.thing.ObjectId;
import uz.dukeengine.game.Colour;
import uz.dukeengine.game.DukeGame;

class ScriptModuleTest {

    /** A script that counts its lifecycle calls and walks east forever. */
    public static final class Walker extends UnitScript {
        public record Data() implements uz.dukeengine.core.module.ModuleData {
        }

        static final AtomicInteger STARTS = new AtomicInteger();
        static final AtomicInteger UPDATES = new AtomicInteger();

        @Override
        public void onStart() {
            STARTS.incrementAndGet();
        }

        @Override
        public void onUpdate() {
            UPDATES.incrementAndGet();
            if (!isMoving()) {
                moveTo(position().x() + 50, position().y());
            }
        }
    }

    /** A script that always throws — must be disabled, not crash the sim. */
    public static final class Broken extends UnitScript {
        public record Data() implements uz.dukeengine.core.module.ModuleData {
        }

        @Override
        public void onUpdate() {
            throw new IllegalStateException("bug in user code");
        }
    }

    private static final String INI = """
            Object
              Name = Runner
              KindOf = [INFANTRY, SELECTABLE]
              Modules = [
                ActiveBody
                  MaxHealth = 50
                End,
                MoveUpdate
                  Speed = 30
                End,
                Walker
                End,
                Broken
                End
              ]
            End
            """;

    @Test
    void scriptRunsEachFrameAndBrokenScriptIsIsolated() {
        Walker.STARTS.set(0);
        Walker.UPDATES.set(0);

        var game = DukeGame.create("t")
                .loadUnits(INI)
                .customModules(mf -> {
                    ScriptModule.registerScript(mf, Walker.Data.class, Walker::new);
                    ScriptModule.registerScript(mf, Broken.Data.class, Broken::new);
                });
        var you = game.addPlayer("You", Colour.BLUE);
        game.spawn("Runner", you, 0, 0);
        game.runHeadless(30);

        assertEquals(1, Walker.STARTS.get(), "onStart fires exactly once");
        assertEquals(30, Walker.UPDATES.get(), "onUpdate fires every logic frame");

        // the Walker script ordered movement through the script API
        var unit = game.getLogic().getObjects().getFirst();
        assertTrue(unit.getPosition().x() > 10f, "script-issued move order should take effect");
        // and the Broken script did not stop the simulation
        assertEquals(30, game.getLogic().getFrame());
    }

    /** A script that reads its block's value through its constructor. */
    public static final class Brute extends UnitScript {
        public record Data(int rage) implements ModuleData {
        }

        static final List<Integer> RAGES = new ArrayList<>();

        Brute(Data data) {
            RAGES.add(data.rage());
        }

        @Override
        public void onUpdate() {
        }
    }

    /** A script that notes every event it is told, and throws from the hurt one when asked to. */
    public static final class Listener extends UnitScript {
        public record Data() implements ModuleData {
        }

        static final List<String> EVENTS = new ArrayList<>();
        static boolean throwOnHurt;

        @Override
        public void onUpdate() {
            EVENTS.add("update");
        }

        @Override
        public void onHurt(DamageType type, float amount, ObjectId attacker) {
            EVENTS.add("hurt " + amount);
            if (throwOnHurt) {
                throw new IllegalStateException("bug in user code");
            }
        }

        @Override
        public void onHealed(float amount) {
            EVENTS.add("healed " + amount);
        }

        @Override
        public void onDied(Death death) {
            EVENTS.add("died");
        }
    }

    private static final String LISTENER_INI = """
            Object
              Name = Dummy
              KindOf = [INFANTRY, SELECTABLE]
              Modules = [
                ActiveBody
                  MaxHealth = 50
                End,
                Listener
                End
              ]
            End
            """;

    private static DukeGame listening() {
        Listener.EVENTS.clear();
        Listener.throwOnHurt = false;
        var game = DukeGame.create("t").loadUnits(LISTENER_INI)
                .customModules(mf -> ScriptModule.registerScript(mf, Listener.Data.class, Listener::new));
        game.spawn("Dummy", game.addPlayer("You", Colour.BLUE), 0, 0);
        game.runHeadless(1); // the world exists, and the unit with it, once the game has run
        Listener.EVENTS.clear();
        return game;
    }

    @Test
    void aBlocksValueReachesItsScript() {
        Brute.RAGES.clear();
        var game = DukeGame.create("t")
                .loadUnits("""
                        Object
                          Name = Thug
                          Modules = [
                            Brute
                              Rage = 5
                            End
                          ]
                        End
                        """)
                .customModules(mf -> ScriptModule.registerScript(mf, Brute.Data.class, Brute::new));
        game.spawn("Thug", game.addPlayer("You", Colour.BLUE), 0, 0);
        game.runHeadless(1);
        assertEquals(List.of(5), Brute.RAGES);
    }

    @Test
    void aScriptIsToldOfBlowsHealsAndItsDeath() {
        var game = listening();
        var body = game.getLogic().getObjects().getFirst().getBody();
        body.damage(10f);
        body.heal(4f);
        body.damage(999f);
        game.runHeadless(2);
        var kinds = Listener.EVENTS.stream().filter(e -> !e.equals("update")).map(e -> e.split(" ")[0]).toList();
        assertEquals(List.of("hurt", "healed", "hurt", "died"), kinds);
    }

    @Test
    void aScriptThatThrowsInAHookIsDisabledAndTheSimulationRuns() {
        var game = listening();
        Listener.throwOnHurt = true;
        game.getLogic().getObjects().getFirst().getBody().damage(10f);
        game.getLogic().getObjects().getFirst().getBody().heal(4f);
        game.runHeadless(5);
        assertEquals(List.of("hurt 10.0"), Listener.EVENTS, "nothing is told after it broke, not even an update");
        assertEquals(6, game.getLogic().getFrame(), "the warm-up frame and the five run after it");
    }
}
