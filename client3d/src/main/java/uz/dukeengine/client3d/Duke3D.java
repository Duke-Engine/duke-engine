package uz.dukeengine.client3d;

import com.jme3.system.AppSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import uz.dukeengine.game.Colour;
import uz.dukeengine.game.DukeGame;

/**
 * Launches a {@link DukeGame} with the 3D client — the Unity-style "press
 * play" for a full 3D RTS:
 *
 * <pre>{@code
 * var game = DukeGame.create("My RTS").loadUnits(uz.dukeengine.rts.RtsFlavour.STARTER_UNITS)...;
 * var visuals = Visuals.create().unit("Tank", u -> u.model("Models/tank.gltf"));
 * Duke3D.launch(game, visuals);   // opens the 3D window, blocks until closed
 * }</pre>
 *
 * <p>The simulation runs deterministically on its own thread; the jME window is
 * pure presentation. Closing the window stops both.
 *
 * <p>Pass a {@link Shell} to say what the game puts in front of itself — its own
 * menu entries, or none at all. Without one it gets the client's standard menu,
 * which is what every game got before it could choose.
 *
 * <p><b>The client as a game talks to it.</b> {@link #of} makes one to keep: what it is launched with is said on it
 * before {@link #launch}, and what the game asks of the client while it runs — a sound, a volume — is asked of it
 * afterwards, from whichever thread the game's code is on. Nothing asked of it reaches the simulation.
 */
public final class Duke3D {

    private final DukeGame game;
    private final Visuals visuals;
    private Shell shell = Shell.standard();
    private Hotkeys hotkeys = Hotkeys.none();
    /** The game's own window size, 0 where it names none: see {@link #window}. */
    private int width;
    private int height;
    /** The size held over the player's own: see {@link #windowExactly}. */
    private boolean exact;
    private Painter painter;
    private CanvasInput input;
    private java.util.function.IntConsumer loading;
    private java.util.function.Supplier<DukeGame> backdrop;
    private java.util.function.IntConsumer backdropLoading;
    private boolean preloadOnlyWhatStands;
    private java.util.function.Consumer<uz.dukeengine.core.network.ChatLine> chat;

    /** The running client, once launched; what is asked of it before then waits here, in order. */
    private DukeRtsApp app;
    private final List<Consumer<DukeRtsApp>> waiting = new ArrayList<>();

    private Duke3D(DukeGame game, Visuals visuals) {
        this.game = game;
        this.visuals = visuals;
    }

    /** The client for this game, drawn as {@code visuals} says, to be launched and then talked to. */
    public static Duke3D of(DukeGame game, Visuals visuals) {
        GameSettings.nameIfUnnamed(game.getTitle());
        return new Duke3D(game, visuals);
    }

    public Duke3D shell(Shell shell) {
        this.shell = shell == null ? Shell.standard() : shell;
        return this;
    }

    /**
     * With keys of the game's own — see {@link Hotkeys}. The client keeps its
     * standard controls; these are what a particular game adds on top.
     */
    public Duke3D hotkeys(Hotkeys hotkeys) {
        this.hotkeys = hotkeys == null ? Hotkeys.none() : hotkeys;
        return this;
    }

    /**
     * The window's size for somebody who has never chosen one; what the player last chose wins. A game that names
     * none opens a new player's window at the monitor's own mode, filling the screen.
     */
    public Duke3D window(int width, int height) {
        this.width = width;
        this.height = height;
        this.exact = false;
        return this;
    }

    /**
     * A window this size, whatever the player last chose, and not filling the screen: a developer's size from the command
     * line, for frames timed and taken at a size that does not depend on the machine. Nothing is saved.
     */
    public Duke3D windowExactly(int width, int height) {
        window(width, height);
        this.exact = width > 0 && height > 0;
        return this;
    }

    /**
     * The game's own drawing, painted every frame over the world and the client's HUD — see {@link Canvas}. With
     * {@link Shell#drawnByTheGame} it is every screen there is.
     */
    public Duke3D canvas(Painter painter) {
        this.painter = painter;
        return this;
    }

    /** The game's first look at the raw input; what it takes goes no further — see {@link CanvasInput}. */
    public Duke3D input(CanvasInput input) {
        this.input = input;
        return this;
    }

    /**
     * Told how far a match has got loading, 0 to 100, each new figure once and rising, on the window's thread — the
     * canvas painted after every one — for a load screen of the game's own. Building the match is the first 40
     * (templates, the world, players, what the game placed, the match it assembled, the pathfinder); reading and
     * showing the card its art is the rest; 100 is ready. In a network game every machine's figure is shared: see
     * {@link DukeGame#onPeerLoadProgress}.
     */
    public Duke3D onLoading(java.util.function.IntConsumer percent) {
        this.loading = percent;
        return this;
    }

    /**
     * A match run behind the game's front end — the reference's shell map. {@code recipe} makes it, not yet started:
     * a map, its players and things, the game's per-frame code for its scripts and its camera flight, and a
     * {@link DukeGame#randomSeed} so it plays the same way every time. The client makes a fresh one each time the
     * front end is shown, watches it — nobody's input, nobody's fog, no HUD, the game's canvas over it — and tears it
     * down when a match starts.
     */
    public Duke3D backdrop(java.util.function.Supplier<DukeGame> recipe) {
        this.backdrop = recipe;
        return this;
    }

    /**
     * Told how far the backdrop being made has got, 0 to 100, each new figure once and rising, on the window's thread
     * — the canvas painted after every one — as {@link #onLoading} tells a match's: building it the first 40, reading
     * its art the rest. 100 once a frame of it has run, so a load screen of the game's own can fill its bar and fade
     * its menu in over a world that is there; 100 too when there is none to be had (the recipe made no match, or it
     * could not be built — both logged), so the load screen never waits for ever. Each fresh backdrop counts from 0.
     */
    public Duke3D onBackdropLoading(java.util.function.IntConsumer percent) {
        this.backdropLoading = percent;
        return this;
    }

    /**
     * Read ahead only the art of what stands in a match (or a backdrop) as it starts, not of everything it could ever
     * make: the rest is read the first time it is seen, a stall then. For a heap too small to hold a whole side's art —
     * a phone's — where the stalls are the price of starting at all.
     */
    public Duke3D preloadOnlyWhatStands() {
        this.preloadOnlyWhatStands = true;
        return this;
    }

    /**
     * Told, on the window's thread, every line said to this machine's player in a match — its own included — with who
     * said it and to whom: what a game's screen shows at its top left. Said with {@link DukeGame#say}.
     */
    public Duke3D onChat(java.util.function.Consumer<uz.dukeengine.core.network.ChatLine> ear) {
        this.chat = ear;
        return this;
    }

    public static void launch(DukeGame game, Visuals visuals) {
        of(game, visuals).launch();
    }

    public static void launch(DukeGame game, Visuals visuals, Shell shell) {
        of(game, visuals).shell(shell).launch();
    }

    public static void launch(DukeGame game, Visuals visuals, int width, int height) {
        of(game, visuals).window(width, height).launch();
    }

    public static void launch(DukeGame game, Visuals visuals, Shell shell, Hotkeys hotkeys) {
        of(game, visuals).shell(shell).hotkeys(hotkeys).launch();
    }

    public static void launch(DukeGame game, Visuals visuals, Shell shell, int width, int height) {
        of(game, visuals).shell(shell).window(width, height).launch();
    }

    public static void launch(DukeGame game, Visuals visuals, Shell shell, Hotkeys hotkeys,
            int width, int height) {
        of(game, visuals).shell(shell).hotkeys(hotkeys).window(width, height).launch();
    }

    /**
     * {@link #launch()}, with what the client is told on the command line: {@code --shot=<file>} starts the match with no
     * menu, writes one picture of it to {@code file} (a PNG, in a folder that is there) once it has stood {@link DukeRtsApp#SHOT_AFTER} seconds, and
     * closes the window. What the client does not know is left for the game.
     */
    public void launch(String... args) {
        for (var arg : args) {
            if (arg.startsWith(SHOT)) {
                var file = arg.substring(SHOT.length());
                shell(Shell.none());
                later(client -> client.shot(file));
            }
        }
        launch();
    }

    /** The command line's word for one picture and out; see {@link #launch(String...)}. */
    public static final String SHOT = "--shot=";

    /** Open the window and run the game in it; blocks until the window is closed. */
    public void launch() {
        var client = configured();
        // -Dduke.hidden=true: the game runs with no window shown, for a picture taken where none can be (a locked screen).
        client.start(Boolean.getBoolean("duke.hidden") ? com.jme3.system.JmeContext.Type.OffscreenSurface
                : com.jme3.system.JmeContext.Type.Display);
        try {
            client.awaitStop(); // the client has stopped its simulation by then (DukeRtsApp.destroy)
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * The client, configured and not started, for a host that starts it itself: an Android activity hands it to jME's
     * harness, which starts it with settings of its own. Asked once; {@link #launch} is this and the wait.
     */
    public com.jme3.app.LegacyApplication application() {
        return configured();
    }

    private DukeRtsApp configured() {
        // What the player last chose, from the file beside him — read, and a new player's window written into it,
        // before the client reads the same file. The caller's numbers are only the answer for somebody who has never
        // chosen.
        var chosen = new GameSettings();
        DisplayModes.firstWindow(chosen, width, height, DisplayModes.desktop());
        // the simulation starts when the player presses Play — or at once, if the
        // game asked for no menu at all
        var client = new DukeRtsApp(game, visuals, shell, hotkeys, painter, input, loading, backdrop,
                backdropLoading, chat);
        client.preloadOnlyWhatStands = preloadOnlyWhatStands;
        synchronized (waiting) {
            app = client;
            for (var task : waiting) {
                client.enqueue(() -> task.accept(client));
            }
            waiting.clear();
        }
        var settings = new AppSettings(true);
        settings.setTitle(game.getTitle());
        settings.setResolution(exact ? width : chosen.number("width", width > 0 ? width : 1280),
                exact ? height : chosen.number("height", height > 0 ? height : 720));
        settings.setFullscreen(!exact && chosen.flag("fullscreen", false));
        settings.setSamples(chosen.number("samples", 0));
        // -Dduke.vsync=false: frames as fast as they draw, for a developer timing them.
        settings.setVSync(!"false".equals(System.getProperty("duke.vsync")));
        client.setSettings(settings);
        client.setShowSettings(false);
        client.setDisplayStatView(false);
        // Frames per second is a developer's number. It sat over the line of
        // controls at the bottom of the screen, and neither could be read.
        client.setDisplayFps(false);
        client.setPauseOnLostFocus(false);
        return client;
    }

    // ---- what the game asks of the client while it runs, from any thread ----

    /**
     * Play a sound cue of the game's {@link SoundBank} now, flat — on its own channel, at no place — with the cue's
     * own rules kept: which of its files, its loudness, its gap, cutting off the last of itself. What a front end
     * plays when a button is pressed. A name the bank does not have plays nothing and is logged once.
     */
    public void sound(String cue) {
        later(client -> client.playFlat(cue));
    }

    /**
     * The same, and {@code ended} told on the window's thread once what it played has played out — or at once where it
     * played nothing: a name the game never wrote, a cue with no file, one held back by its gap or turned off. What a
     * game that speaks one line at a time waits on before the next, as the reference's EVA waits on
     * {@code isCurrentlyPlaying}. A cue that cuts off the last of itself ends that one as the next begins.
     */
    public void sound(String cue, Runnable ended) {
        java.util.Objects.requireNonNull(ended, "ended");
        later(client -> client.playFlat(cue, ended));
    }

    /**
     * How loud a cue plays from now on against its own loudness, until changed: 1 is its own, 0 silences it, 6
     * six times as loud (as loud as the sound device goes).
     */
    public void cueVolume(String cue, float multiplier) {
        later(client -> client.cueVolume(cue, multiplier));
    }

    /**
     * The game's volume for a channel, 0 to 1 — music, sound, speech, the interface — multiplied with the
     * player's own setting for it rather than replacing it, as the reference keeps a script volume beside the
     * player's.
     */
    public void volume(SoundBank.Channel channel, float zeroToOne) {
        later(client -> client.gameVolume(channel, zeroToOne));
    }

    /**
     * Play this match: whatever is running stops, this one is built, its art read — the game's canvas drawn all the
     * while — and it starts. A match is a {@link DukeGame} played once: the game makes a fresh one for each, with
     * the players, sides, colours, teams, money and map its setup chose, and for a network game the session its
     * lobby made ({@link DukeGame#multiplayer}).
     */
    public void startMatch(DukeGame match) {
        later(client -> client.startMatch(match));
    }

    /**
     * End the match and go back to the front end: the simulation stops and is let go of, a network session with it,
     * and the game's own front end — or the client's menu — is what is shown.
     */
    public void frontEnd() {
        later(DukeRtsApp::backToFrontEnd);
    }

    /**
     * Play a track of the game's {@link SoundBank} by its cue's name, over and over, the one playing fading out over
     * two seconds — the reference's {@code MUSIC_SET_TRACK}. Null fades the music out to nothing.
     */
    public void music(String track) {
        music(track, 2f, 0f);
    }

    /** The same, the old track fading out and the new one in over as many seconds as the game says. */
    public void music(String track, float fadeOutSeconds, float fadeInSeconds) {
        later(client -> client.music(track, fadeOutSeconds, fadeInSeconds));
    }

    /**
     * Whether the game chooses all the music itself: the client then plays no track of its own at a match's start and
     * stops none at its menu, and its settings show the music's volume but no track to pick. False, as ever, unless
     * said.
     */
    public Duke3D musicByGame(boolean byGame) {
        later(client -> client.musicByGame(byGame));
        return this;
    }

    /**
     * Loop {@code cue} flat on its channel — a place's ambience — faded in over {@code fadeIn} seconds; one loop a cue,
     * a second start of one already going doing nothing. From any thread.
     */
    public void loop(String cue, float fadeIn) {
        later(client -> client.loop(cue, fadeIn));
    }

    /**
     * Loop {@code cue} at the world point ({@code x}, {@code y}) under the game's own {@code key} — a campfire's
     * crackle — heard as a placed cue is, by distance from the listener; the same key again moves it. From any thread.
     */
    public void loopAt(String key, String cue, float x, float y) {
        later(client -> client.loopAt(key, cue, x, y));
    }

    /** The loop {@link #loopAt} keeps under {@code key}, faded out over {@code fadeOut} seconds. */
    public void stopLoopAt(String key, float fadeOut) {
        later(client -> client.stopLoopAt(key, fadeOut));
    }

    /** The loop {@link #loop} started on {@code cue}, faded out over {@code fadeOut} seconds and stopped. */
    public void stopLoop(String cue, float fadeOut) {
        later(client -> client.stopLoop(cue, fadeOut));
    }

    /**
     * Play these tracks of the game's {@link SoundBank}, by their cues' names, each once through in turn and round
     * again from the first — the reference's list of music ({@code AudioManager::nextTrackName}) — the one playing
     * fading out over two seconds. The same list asked for again changes nothing; {@link #music} replaces it, and an
     * empty list is silence.
     */
    public void playlist(java.util.List<String> tracks) {
        playlist(tracks, 2f, 0f);
    }

    /** The same, the old track fading out and the list's first in over as many seconds as the game says. */
    public void playlist(java.util.List<String> tracks, float fadeOutSeconds, float fadeInSeconds) {
        var list = java.util.List.copyOf(tracks);
        later(client -> client.playlist(list, fadeOutSeconds, fadeInSeconds));
    }

    /**
     * Play a movie over whatever is on the screen and under the game's canvas — see {@link Movie}. {@code ended} is
     * told once, on the window's thread, when its last picture's time is up, whether it then goes or holds that
     * picture. One playing is stopped first.
     */
    public void playMovie(Movie movie, Runnable ended) {
        later(client -> client.playMovie(movie, ended));
    }

    /**
     * Draw the world in this part of the window, in shares of it from its top left — the top 80% where the game's bar
     * takes the foot of the screen: {@code worldView(0, 0, 1, 0.8f)}. The camera renders into it with its shape, its
     * vertical angle kept; picking, the drag box, placing and scrolling at the edge are measured in it; outside it the
     * world takes no pointer and draws nothing but black, under the game's canvas. From the next frame, the camera not
     * moved; {@code worldView(0, 0, 1, 1)} is the whole window again.
     */
    public void worldView(float left, float top, float width, float height) {
        var region = new WorldRegion(left, top, width, height);
        later(client -> client.worldView(region));
    }

    /**
     * Arm a button of the game's own canvas as the client's bar arms its own: for a place, the ghost of what it puts
     * down follows the cursor, green or red by the game's {@code aimFits}, turned by a drag; for a thing, the next
     * click on one. The click where it fits presses it — {@code DukeGame.pressCommand(id, place, facing, target)} —
     * and a right click or Escape gives it up; so does arming another. {@code ended} is told which, on the window's
     * thread, so the game can let its button up.
     */
    public void aim(uz.dukeengine.core.view.CommandButton button, java.util.function.Consumer<AimOutcome> ended) {
        aim(button, 0f, null, ended);
    }

    /**
     * The same, with a circle of {@code radius} world units round the cursor on the ground — a special power's reach
     * — and the pointer {@code pointer} while it is armed, a situation the game gave a picture with {@code
     * Visuals.pointer(situation, …)}; 0 and null for neither.
     */
    public void aim(uz.dukeengine.core.view.CommandButton button, float radius, String pointer,
            java.util.function.Consumer<AimOutcome> ended) {
        aim(button, radius, pointer, null, ended);
    }

    /**
     * The same, with the power's own picture laid on the ground under the cursor in place of the circle — {@code
     * 2 × radius} across, following the ground, its opacity throbbing as {@code decal} says — seen by this player
     * only; null for the circle.
     */
    public void aim(uz.dukeengine.core.view.CommandButton button, float radius, String pointer, AimDecal decal,
            java.util.function.Consumer<AimOutcome> ended) {
        later(client -> client.armFromGame(button, radius, pointer, decal, ended));
    }

    /**
     * Give up the button armed with {@link #aim}, as Escape gives it up: nothing sent, its ghost, circle and pointer taken
     * down, and whoever armed it told {@link AimOutcome#GIVEN_UP}. From any thread; with nothing armed, nothing happens.
     */
    public void giveUpAim() {
        later(DukeRtsApp::giveUpAimFromGame);
    }

    /**
     * Use the button armed with {@link #aim} at {@code place}, as a click there would press it — {@code
     * DukeGame.pressCommand(id, place, its facing, -1)} — as the reference's radar presses the armed command at its point
     * on the map: its ghost, circle and pointer taken down, and whoever armed it told {@link AimOutcome#USED}. From any
     * thread; with nothing armed, nothing happens.
     */
    public void useAim(uz.dukeengine.core.math.Coord3D place) {
        later(client -> client.useAimFromGame(place));
    }

    /**
     * Answer a move the game gave at {@code place} as the player's own click there is answered — the order mark, and
     * where the game named one ({@code OrderMark.model}) the move hint for the selection — as the reference answers
     * every move on its message stream, a radar's press among them ({@code HintSpy}). A lone structure selected gets no
     * hint, as for a click. From any thread.
     */
    public void answerMove(uz.dukeengine.core.math.Coord3D place) {
        later(client -> client.answerMove(place));
    }

    /**
     * Name the pointer shown while the pointer is over the game's own canvas — a situation the game gave a picture
     * with {@code Visuals.pointer(situation, …)}, as the reference's radar chooses its own over its picture — or hand it
     * back to the client's own choice with null. Over the world, the client's own pointer is shown either way. From any
     * thread.
     */
    public void canvasPointer(String situation) {
        later(client -> client.canvasPointer(situation));
    }

    /**
     * Which button selects and which commands: {@link Mouse#RIGHT_COMMANDS}, the default, or the reference's
     * {@link Mouse#LEFT_COMMANDS} — a left click selects the player's own things and commands what is selected
     * everywhere else, a right click lets the selection go. From any thread, before launch or while it runs: an
     * options screen's switch.
     */
    public void mouse(Mouse arrangement) {
        later(client -> client.mouse(arrangement));
    }

    /**
     * The match running behind the front end made the played match, as it stands — no load, no world built again, its
     * frames going on: the client's menu put away (a game drawing its own front end fades its own), play taking the
     * input, and the game told on the simulation's thread ({@link #onBackdropAdopted}), to seat its player
     * ({@code DukeGame.takeSeat}) and start its story. Local games only; nothing where no backdrop runs.
     */
    public void adoptBackdrop() {
        later(DukeRtsApp::adoptBackdrop);
    }

    /** What the game does as its backdrop becomes the played match — see {@link #adoptBackdrop}. */
    public Duke3D onBackdropAdopted(java.util.function.Consumer<DukeGame> adopted) {
        later(client -> client.onBackdropAdopted(adopted));
        return this;
    }

    /**
     * The engine's own interface put away while {@code hidden} says so, read every frame (E104): the panel and all in it,
     * the minimap, the bars, the hints and the order marks — the game's own painter still drawn, its letterbox and its
     * dialogue box. None, as ever. From any thread.
     */
    public void interfaceHidden(java.util.function.BooleanSupplier hidden) {
        later(client -> client.interfaceHidden(hidden));
    }

    /**
     * What grows on a painted map's ground for the look alone — see {@link GroundCover} — grown round the camera from
     * now, a chunk at a time, instanced; {@link GroundCover#NONE} for nothing. A new world keeps it until told again.
     * From any thread.
     */
    public void groundCover(GroundCover cover) {
        later(client -> client.groundCover(cover));
    }

    /**
     * Controls of a kind the client has not got itself — walking by held keys, a camera kept on the hero, the left
     * button striking, skills aimed with no pointer — as a {@link ControlScheme} gives them (the {@code client3d-action}
     * module's {@code ActionControls}); {@link ControlScheme#CLASSIC} for the client's own. From any thread.
     */
    public Duke3D controls(ControlScheme scheme) {
        later(client -> client.controls(scheme));
        return this;
    }

    /**
     * Draw every thing between the simulation's thirty steps a second, a step behind it, instead of standing it where the
     * last step put it until the next: for a camera that follows a hero smoothly, beside which a hero moving in steps
     * shudders. Off, as ever. From any thread.
     */
    public Duke3D smoothMotion(boolean on) {
        later(client -> client.smoothMotion(on));
        return this;
    }

    /**
     * The player's own eyes, standing in the world, in place of the RTS camera — see {@link FirstPersonCamera}. They
     * are the controls too ({@link #controls}): the game keeps the same object to ask what is pointed at and to freeze
     * it.
     */
    public Duke3D firstPerson(FirstPersonCamera eyes) {
        later(client -> client.firstPerson(eyes));
        return this;
    }

    /** A scene of the game's own in the world, put up once the window is open — see {@link SceneLayer}. */
    public Duke3D scene(SceneLayer layer) {
        later(client -> client.scene(layer));
        return this;
    }

    /**
     * A room of the scene lit by a probe of its own, baked from its middle at the next frame: inside its walls a surface
     * reflects the room and takes its diffuse light from it; outside, and a short way past its faces, the sky's probe lights
     * as before. {@code centre} and {@code halfExtents} (its inner faces, along the world axes) are in the world's
     * coordinates, as a {@link SceneLayer}'s are. {@code enclosed}: the room is baked without the sky's light (nor other
     * rooms'), lit only by its own lamps and what glows in it; else as a covered place open to the sky. A new world bakes
     * every room again; a lamp switched on or off does not, see {@link #relightRoomProbes}. From any thread. With
     * {@link Visuals#physicallyBased} off it does nothing.
     */
    public RoomProbe roomProbe(com.jme3.math.Vector3f centre, com.jme3.math.Vector3f halfExtents, boolean enclosed) {
        var probe = new RoomProbe(this, centre, halfExtents, enclosed);
        later(client -> client.roomProbe(probe));
        return probe;
    }

    /**
     * A volume of irradiance probes {@code spacing} metres apart over the box {@code min} to {@code max} (the world's
     * coordinates, as a {@link SceneLayer}'s are), lit by what the scene holds as it is drawn: the diffuse bounce of light
     * there does not depend on where the camera looks. A few probes are captured each frame, so a new volume fills in over
     * a moment. The game says where volumes are; {@link GiVolume#dirty} when something in one moves. From any thread. Without
     * {@link Visuals#physicallyBased}, or {@link uz.dukeengine.render.PictureSettings#irradianceVolume} (it is on from
     * {@link uz.dukeengine.render.Quality#HIGH}), or a GPU that can draw them, it does nothing.
     */
    public GiVolume giVolume(com.jme3.math.Vector3f min, com.jme3.math.Vector3f max, float spacing) {
        var volume = new GiVolume(this, min, max, spacing);
        later(client -> client.giVolume(volume));
        return volume;
    }

    /**
     * Turns on or off the volumes that follow the eye out of doors: two cascades, 4 and 16 metres between probes, which
     * light what no {@link #giVolume} does. From any thread; nothing where {@link #giVolume} would do nothing.
     */
    public void outdoorGi(boolean on) {
        later(client -> client.outdoorGi(on));
    }

    /**
     * The game put the eye somewhere else at once (a teleport, a door to another place, a cut scene's cut): the frame that
     * shows it keeps none of the picture's history of the old view (TAA, ambient occlusion, screen-space bounce), so nothing
     * of the old view smears into it; the irradiance volumes, the world's and not the view's, keep theirs, and capture the
     * light round the new eye faster for a moment, so that it has settled when the player looks. Called as the eye is moved,
     * from the game's frame (the camera is placed at the next frame, as this is); nothing for an eye walked.
     */
    public void viewJumped() {
        later(DukeRtsApp::viewJumped);
    }

    /** Every {@link #roomProbe} baked again at the next frame: after the game switches its lamps on or off. From any thread. */
    public void relightRoomProbes() {
        later(DukeRtsApp::relightRoomProbes);
    }

    /**
     * Not the client's "THE GAME STOPPED" over the window when the game's world has failed ({@code DukeGame.failure()}):
     * for a game that draws its own screens and says so its own way, in its own words. From any thread.
     */
    public Duke3D noStoppedBanner() {
        later(DukeRtsApp::noStoppedBanner);
        return this;
    }

    /** No ground drawn for the world, for a game whose {@link #scene} lays its own floor. */
    public Duke3D noGround() {
        later(DukeRtsApp::noGround);
        return this;
    }

    /**
     * The player's own scroll speed, as a share of the pan speed the game framed ({@link CameraFrame}) — an options
     * screen's slider: 1 as framed, 0.5 half as fast. The pan keys and the window's edges take it. From any thread,
     * before launch or while it runs.
     */
    public void scrollSpeed(float share) {
        later(client -> client.scrollSpeed(share));
    }

    /**
     * The gamma the whole picture is drawn through, world and interface — the reference's ({@code
     * DX8Wrapper::Set_Gamma}): each channel's value shown as itself to the power one over the gamma, 2 showing 0.25
     * as 0.5, between 0.6 and 6; 1 for none, the picture exactly as it always was. Kept until set again, and drawn
     * through from the first frame. From any thread, before launch or while it runs.
     */
    public void gamma(float gamma) {
        later(client -> client.gamma(gamma));
    }

    /**
     * Every shadow the sun casts drawn, or none — a player's option, the reference's {@code UseShadowVolumes}; on
     * until said otherwise. What casts one its look says ({@code Visuals.UnitVisual.castsShadow}). From any thread,
     * before launch or while it runs.
     */
    public void shadows(boolean on) {
        later(client -> client.shadows(on));
    }

    /**
     * The sun's shadows cast by a game's own scene ({@link #scene}) as by the world's things: whatever in it is set to
     * cast, out to {@code reach} units from the camera (the camera's whole reach for 0). From any thread;
     * {@link #shadows} still turns every shadow off.
     */
    public void sunShadows(float reach) {
        later(client -> client.sunShadows(reach));
    }

    /**
     * The rooms of the scene the sun never reaches, lit by their own lamps alone: each box its least and its greatest
     * corner in the world's coordinates. The sun's shadows leave what is inside one as drawn: under its own roof it
     * would be all shadow, with no sun in the picture to take away; the irradiance volumes' bounce
     * takes no directional light from inside one either. In place of those said before; none for an empty
     * list. As many as {@link uz.dukeengine.render.SunShadowFilter#SPARED}. From any thread.
     */
    public void sunless(java.util.List<com.jme3.math.Vector3f[]> boxes) {
        var kept = java.util.List.copyOf(boxes);
        later(client -> client.sunless(kept));
    }

    /**
     * The detail preset's switches ({@link DetailPreset}) — shadow decals, the night's emissive materials, the water's
     * soft edge, scaffolds, tree sway, heat and the trees themselves — applied to what is drawn at once and to what is drawn next, so a preset
     * changed in the middle of a match takes away the shadows and the sway already there. {@link DetailPreset#ALL}
     * until set; null for that. From any thread, before launch or while it runs.
     */
    public void preset(DetailPreset preset) {
        later(client -> client.preset(preset));
    }

    /**
     * A weather of flakes falling round the player's camera — snow, rain — as {@link WeatherLook} says; null for none,
     * as there is unless set. Drawn by each machine for itself, nothing of it in the simulation. From any thread,
     * before launch or while it runs.
     */
    public void weather(WeatherLook look) {
        later(client -> client.weather(look));
    }

    /**
     * The window made {@code width} by {@code height}, filling the screen or not, while it runs — a game's own options
     * screen applying a resolution, as the reference's {@code TheDisplay->setDisplayMode}: from the next frame the
     * window has it, the world's part of it, the canvas and the client's own drawing laid out at it, and it is kept as
     * the player's choice. A size the monitor does not show — filling the screen, one not among its modes; in a window,
     * one larger than it stands — leaves the window as it was. {@code told}, on the window's thread, whether it was
     * taken. From any thread.
     */
    public void display(int width, int height, boolean fullscreen, java.util.function.Consumer<Boolean> told) {
        later(client -> client.display(width, height, fullscreen, told));
    }

    /**
     * What a shadow multiplies what it falls on by, once however many overlap — a map's colour, the last number of
     * its lighting in the reference ({@code setShadowColor}); null for the reference's own, A0A0A0. From any thread,
     * before launch or while it runs.
     */
    public void shadowColour(Colour colour) {
        later(client -> client.shadowColour(colour));
    }

    /**
     * The world's sun changed while it is drawn — its direction, its colour and the ambient — eased to {@code light}
     * over {@code seconds}: the lights, the shadows and the painted ground alike. Drawing only; from any thread, as
     * often as the game's hour moves.
     */
    public void sunlight(Sunlight light, float seconds) {
        later(client -> client.sunlight(light, seconds));
    }

    /** The colour the wide world's edge fades into and the void behind it, eased over {@code seconds}; -1 for the fog's own. */
    public void hazeColour(int rgb, float seconds) {
        later(client -> client.hazeColour(rgb, seconds));
    }

    /** Every light layer's power and radius times {@code times} — the night's fires reaching further; 1 as written. */
    public void lightScale(float times) {
        later(client -> client.lightScale(times));
    }

    /**
     * Every thing whose look is in {@code group} ({@code Visuals.UnitVisual.lightGroup}) lit {@code times} as brightly
     * by the scene's suns and ambient, each channel held to 1 — the reference's {@code InfantryLight*Scale}, which the
     * game moves with the hour; 1 as the scene is lit. Drawing only; from any thread, before launch or while it runs.
     */
    public void lightGroup(String group, float times) {
        later(client -> client.lightGroup(group, times));
    }

    /** A colour over the world alone, under the panel, the bars and the numbers; alpha 0 for none. */
    public void worldTint(int argb) {
        later(client -> client.worldTint(argb));
    }

    /**
     * The pictures laid over all the ground ({@code Visuals.groundShade}) shown or put away — the reference's clouds,
     * off at night and by the player's options. From any thread, before launch or while it runs.
     */
    public void groundShades(boolean shown) {
        later(client -> client.groundShades(shown));
    }

    /**
     * The game's own marks on the minimap — {@link MinimapMark} — asked each frame on the window's thread: a floor's
     * key, a quest's target. Null for none, as ever.
     */
    public Duke3D minimapMarks(java.util.function.Supplier<java.util.List<MinimapMark>> marks) {
        later(client -> client.minimapMarks(marks));
        return this;
    }

    /**
     * The whole world as the player knows it — a picture at most {@code mostTexels} a side, a texel for as many cells a
     * side as that takes, in the minimap's colours — for the game to draw where it likes ({@link Canvas#drawPicture}):
     * a map screen, a scroll. Handed to {@code handed} on the window's thread, and a new one each time a new world is
     * laid; kept as the player's knowledge changes, and said {@link Picture#changed} each time it does. Its first
     * painting reads every cell of the world. From any thread, before launch or while it runs.
     */
    public void worldPicture(int mostTexels, Consumer<Picture> handed) {
        worldPicture(mostTexels, _ -> true, handed);
    }

    /**
     * The same, only for the maps {@code forMap} says, asked of each map's record as it is laid: the open world's
     * picture and none for the floors of a descent. On a map it says no to nothing is handed, and the picture of the
     * world before is kept no longer.
     */
    public void worldPicture(int mostTexels, java.util.function.Predicate<Object> forMap, Consumer<Picture> handed) {
        later(client -> client.worldPicture(mostTexels, forMap, handed));
    }

    /** Stop the movie playing, and its sound, at once — for a key the game says skips it. */
    public void stopMovie() {
        later(DukeRtsApp::stopMovie);
    }

    /**
     * Whether a loaded match waits at 100 for the game to let it start — for a load screen that fades to black before
     * the match appears. Held, no frame of the match is stepped or drawn until {@link #releaseMatchStart}.
     */
    public void holdMatchStart(boolean hold) {
        later(client -> client.holdMatchStart(hold));
    }

    /**
     * Whether the backdrop waits to be made: while held its recipe is not asked and nothing of it is read — so the
     * game's movies play alone, as the reference plays its logo and trailer before it loads its shell map — and let go,
     * it is made as it always was, told through {@link #onBackdropLoading}. Asked before launch, it is held from the
     * first frame. A backdrop already begun goes on; the hold keeps the next from being begun.
     */
    public void holdBackdrop(boolean hold) {
        later(client -> client.holdBackdrop(hold));
    }

    /**
     * Put the backdrop away now, while the front end stays up — stopped, its last frame waited for, and its world no
     * longer drawn — as a real match's start would, so a load screen shows over nothing (the reference's LAN load,
     * which runs no shell map behind it). Held after, as by {@link #holdBackdrop}{@code (true)}: {@code
     * holdBackdrop(false)} makes a fresh one, should the match not start after all. Nothing where none runs.
     */
    public void dropBackdrop() {
        later(DukeRtsApp::dropBackdrop);
    }

    /** Let the match being loaded start once it is loaded — at once if it is there already. */
    public void releaseMatchStart() {
        later(DukeRtsApp::releaseMatchStart);
    }

    /**
     * Run {@code hook} once before the client lets its match go — on Abandon, on Quit and on the window closing — on
     * the client's thread with the simulation paused, so a game may save on the way out. Nothing runs where there is
     * no match.
     */
    public Duke3D onLeaving(Runnable hook) {
        later(app -> app.onLeaving(hook));
        return this;
    }

    /**
     * Read every picture the world draws — the ground's, the models', the strips and marks laid on it — at
     * {@code level} of anisotropic filtering: 1, 2, 4, 8 or 16, the highest the card takes at most, 8 unless said. The
     * camera looks at the ground at a slant, which is where plain mipmapping blurs; 1 gives back plain mipmapping.
     * From any thread, while it runs.
     */
    public Duke3D anisotropy(int level) {
        later(client -> client.anisotropy(level));
        return this;
    }

    /**
     * The pointer hidden, or shown again, wherever no match is in play — the front end and the load screen — for a first
     * menu that waits for a key: the ground under it is still read ({@link DukeGame#getPointedGround}) while the
     * front end's world runs behind it. In play the pointer is always the client's own. Shown unless said, from any
     * thread, before launch or while it runs.
     */
    public void hideCursorOffPlay(boolean hidden) {
        later(client -> client.hideCursorOffPlay(hidden));
    }

    /**
     * Told the name of the file — {@code screenshot3.png}, in the folder the game runs from — each time the screenshot
     * key has had a picture written, on the window's thread, for a line like the reference's "Screenshot saved". Not
     * told where the write failed. Null for none, as there is unless set.
     */
    public Duke3D onScreenshot(Consumer<String> saved) {
        later(client -> client.onScreenshot(saved));
        return this;
    }

    /**
     * Where the screenshot key's pictures go, and under what name: in {@code folder}, made if it is not there, as
     * {@code pattern} — a {@link String#format} with one number, as {@code sshot%03d.bmp} — at the first number from 1
     * no file there has yet: the reference's {@code sshotNNN.bmp} in its user data folder. Its extension is the format
     * written ({@code png}, {@code bmp}, {@code jpg}); {@link #onScreenshot} is told the file's name. Until set, {@code
     * screenshotN.png} in the folder the game runs from. A pattern without its number is refused at once.
     */
    public Duke3D screenshots(String folder, String pattern) {
        java.util.Objects.requireNonNull(folder, "folder");
        uz.dukeengine.client3d.platform.ClientPlatform.checkedScreenshotName(pattern);
        later(client -> client.screenshots(folder, pattern));
        return this;
    }

    /** The window's sample count — 0, 2, 4 or 8 — kept with the player's settings and taken by the next window made. */
    public Duke3D samples(int samples) {
        later(client -> client.samplesNextLaunch(samples));
        return this;
    }

    /**
     * Whether the window fills the screen now, as of its last frame — so an Exit that is asked in a window can quit at
     * once. False before the window is open. From any thread.
     */
    public boolean isFullscreen() {
        DukeRtsApp running;
        synchronized (waiting) {
            running = app;
        }
        return running != null && running.isFullscreen();
    }

    /** Do this on the client's own thread: at its next frame, or once it is launched. */
    void later(Consumer<DukeRtsApp> task) {
        DukeRtsApp running;
        synchronized (waiting) {
            running = app;
            if (running == null) {
                waiting.add(task);
                return;
            }
        }
        running.enqueue(() -> task.accept(running));
    }
}
