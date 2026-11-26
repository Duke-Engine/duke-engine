package uz.dukeengine.game.script;

import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import uz.dukeengine.core.module.DamageListener;
import uz.dukeengine.core.module.DamageType;
import uz.dukeengine.core.module.Death;
import uz.dukeengine.core.module.DieModule;
import uz.dukeengine.core.module.ModuleData;
import uz.dukeengine.core.module.ModuleFactory;
import uz.dukeengine.core.module.ModuleGroup;
import uz.dukeengine.core.module.ModuleGroups;
import uz.dukeengine.core.module.UpdateModule;
import uz.dukeengine.core.thing.GameObject;
import uz.dukeengine.core.thing.ObjectId;

/**
 * The adapter that runs a {@link UnitScript} as an engine module — the bridge
 * between user code and the deterministic simulation.
 *
 * <p>Failure isolation is deliberate: a script that throws is logged and
 * disabled for that unit, but the simulation (and everyone else's scripts)
 * keeps running — a broken mod must never crash the game.
 */
@ModuleGroup(ModuleGroups.SCRIPT)
public final class ScriptModule extends UpdateModule implements uz.dukeengine.core.save.Saveable, DamageListener, DieModule {

    private static final Logger LOG = Logger.getLogger(ScriptModule.class.getName());

    private final UnitScript script;
    private boolean started;
    private boolean broken;

    public ScriptModule(GameObject owner, UnitScript script) {
        super(owner);
        this.script = script;
        script.unit = owner;
        script.world = owner.getWorld();
    }

    @Override
    public void update() {
        if (broken || getOwner().isEffectivelyDead()) {
            return;
        }
        if (script.world == null) {
            script.world = getOwner().getWorld(); // world is bound after construction
        }
        guarded(() -> {
            if (!started) {
                started = true;
                script.onStart();
            }
            script.onUpdate();
        });
    }

    @Override
    public void onDamage(DamageType type, float amount, Death blow, int frame) {
        guarded(() -> script.onHurt(type, amount, blow == null ? null : blow.killer()));
    }

    @Override
    public void onHealing(float amount) {
        guarded(() -> script.onHealed(amount));
    }

    @Override
    public void onDie(Death death) {
        guarded(() -> script.onDied(death));
    }

    /** Run a call into the script, or nothing once it is broken; one that throws disables it. */
    private void guarded(Runnable call) {
        if (broken) {
            return;
        }
        try {
            call.run();
        } catch (RuntimeException e) {
            broken = true;
            LOG.warning(() -> "script " + script.getClass().getSimpleName() + " on unit "
                    + getOwner().getTemplate().name() + " failed and was disabled: " + e);
        }
    }

    /**
     * Whether it has started and broken, then what its script holds: a script is {@link uz.dukeengine.core.save.Saveable}
     * itself, writing its own fields, or declared {@link uz.dukeengine.core.save.Stateless}; any other is refused by its
     * class's name, as a module would be.
     */
    @Override
    public void save(uz.dukeengine.core.save.SaveOut out) {
        out.writeBoolean(started).writeBoolean(broken);
        switch (script) {
            case uz.dukeengine.core.save.Saveable saveable -> saveable.save(out);
            default -> {
                if (!script.getClass().isAnnotationPresent(uz.dukeengine.core.save.Stateless.class)) {
                    var type = script.getClass().getName();
                    throw new uz.dukeengine.core.save.UnsavedModuleException(type, "script " + type + " on thing "
                            + getOwner().getId().value() + " (" + getOwner().getTemplate().name()
                            + ") is neither Saveable nor declared @Stateless: a save would lose what it holds");
                }
            }
        }
    }

    @Override
    public void load(uz.dukeengine.core.save.SaveIn in) {
        started = in.readBoolean();
        broken = in.readBoolean();
        if (script instanceof uz.dukeengine.core.save.Saveable saveable) {
            saveable.load(in);
        }
    }

    /**
     * Register a script so a unit's block can run it, the way every other module is registered: by the
     * {@code Data} record nested in the script's own class, whose enclosing class is the word the block
     * opens with.
     *
     * <pre>{@code
     * // in the script:
     * @ModuleGroup(ModuleGroups.SCRIPT)
     * public final class Guard extends UnitScript {
     *     public record Data() implements ModuleData { }
     *     …
     * }
     *
     * // when the game is built:
     * game.customModules(factory -> ScriptModule.registerScript(factory, Guard.Data.class, Guard::new));
     *
     * // in the unit's block:
     * Modules = [
     *   Guard
     *   End
     * ]
     * }</pre>
     *
     * <p>There is deliberately no name here. A script used to be reached through a string —
     * {@code ScriptModule}, {@code Name = BruteBrain} — and a string is a thing the editor cannot
     * complete, cannot open and cannot check: a typo was found when the game started, if then. The block
     * is the class now, so all three work and there is nothing to keep in step.
     *
     * <p>This form is for a script whose {@code Data} holds nothing; one that reads its block's values uses
     * {@link #registerScript(ModuleFactory, Class, Function)}.
     */
    public static <D extends ModuleData> void registerScript(ModuleFactory factory, Class<D> data,
            Supplier<? extends UnitScript> newScript) {
        factory.register(data, (owner, ignored) -> new ScriptModule(owner, newScript.get()));
    }

    /**
     * The same, for a script that reads its block's values: it is built with the {@code Data} the block was read
     * into, so a constructor takes it and keeps what it needs.
     *
     * <pre>{@code
     * public final class Brute extends UnitScript {
     *     public record Data(int rage) implements ModuleData { }
     *     private final int rage;
     *     public Brute(Data data) { rage = data.rage(); }
     *     …
     * }
     *
     * game.customModules(factory -> ScriptModule.registerScript(factory, Brute.Data.class, Brute::new));
     *
     * // in the unit's block:
     * Brute
     *   Rage = 5
     * End
     * }</pre>
     */
    public static <D extends ModuleData> void registerScript(ModuleFactory factory, Class<D> dataType,
            Function<? super D, ? extends UnitScript> newScript) {
        factory.register(dataType, (owner, data) -> new ScriptModule(owner, newScript.apply(data)));
    }
}
