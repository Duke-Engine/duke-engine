package uz.dukeengine.client3d.desktop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import java.util.prefs.Preferences;
import uz.dukeengine.client3d.platform.SettingsStore;

/**
 * The settings as a file a player can see, copy between machines and delete when something has gone wrong with it. It
 * lives beside the user rather than beside the game, because a game that writes into its own folder cannot be
 * installed where it belongs — in a folder of its own there, {@code ~/.duke-engine/<the game's name>/}, so two games
 * on this engine do not share one file and each other's keys.
 */
public final class FileSettingsStore implements SettingsStore {

    private static final Logger LOG = Logger.getLogger(FileSettingsStore.class.getName());

    /** What older versions kept in {@code java.util.prefs} (on Windows, the registry). */
    private static final String[] OLDER_KEYS = {"volume", "fullscreen", "volEffects", "volVoice", "volMusic",
            "volAmbience", "musicTrack", "shake"};

    /** What a main class's name may hold, and so a folder's. */
    private static final String NAME = "[\\w.$-]+";

    private final Path file;

    /** The player's own file for the game running, known by how it was started: see {@link #FileSettingsStore(String)}. */
    public FileSettingsStore() {
        this((String) null);
    }

    /**
     * The player's own file for {@code game} — its name made a folder's, or for null the main class it was started
     * by — taking over what an older version left: the file every game shared, or before it the registry.
     */
    public FileSettingsStore(String game) {
        this(Path.of(System.getProperty("user.home")), folderOf(game));
        inheritFrom(Preferences.userRoot().node("duke-engine/game"), OLDER_KEYS);
    }

    /** The file of {@code game} under {@code home}, as {@link #FileSettingsStore(String)} names it. */
    static FileSettingsStore of(Path home, String game) {
        return new FileSettingsStore(home, folderOf(game));
    }

    /** A game's name as a folder's: lower case, a run of anything else a dash; null where it leaves nothing. */
    static String folderOf(String game) {
        var name = game == null ? "" : game.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-")
                .replaceAll("^[-.]+|[-.]+$", "");
        return name.isEmpty() ? runningGame() : name;
    }

    /** The file in folder {@code game} under {@code home}, begun from the shared one; the shared one itself for none. */
    FileSettingsStore(Path home, String game) {
        this(game == null ? sharedIn(home) : home.resolve(".duke-engine").resolve(game).resolve("settings.properties"));
        if (game != null && !Files.exists(file) && Files.exists(sharedIn(home))) {
            try {
                write(Files.readAllBytes(sharedIn(home)));
            } catch (IOException e) {
                LOG.warning(() -> "could not keep the settings every game shared (" + e.getMessage() + ")");
            }
        }
    }

    private static Path sharedIn(Path home) {
        return home.resolve(".duke-engine").resolve("settings.properties");
    }

    /**
     * The game running, by its main class, for one that gives no name — or null where the JVM does not say. shortcut:
     * read from {@code sun.java.command}, which an IDE's or a tool's launcher may name instead; a game names itself.
     */
    static String runningGame() {
        var command = System.getProperty("sun.java.command", "").strip();
        var main = command.split("\\s+")[0];
        int jar = command.indexOf(".jar");
        if (main.endsWith(".jar") || jar > 0 && !main.matches(NAME)) { // java -jar, its path maybe with spaces in it
            try (var file = new JarFile(command.substring(0, jar + 4))) {
                var manifest = file.getManifest();
                main = manifest == null ? null : manifest.getMainAttributes().getValue("Main-Class");
            } catch (IOException e) {
                return null;
            }
        }
        if (main == null) {
            return null;
        }
        main = main.substring(main.indexOf('/') + 1); // java -m module/class
        return main.matches(NAME) ? main : null;
    }

    public FileSettingsStore(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    @Override
    public byte[] read() throws IOException {
        if (!Files.exists(file)) {
            return null;
        }
        return Files.readAllBytes(file);
    }

    @Override
    public void write(byte[] settings) throws IOException {
        Files.createDirectories(file.getParent());
        // Whole or not at all: a write cut short — the game killed, the disk full — left a half file, read as defaults.
        var draft = Files.createTempFile(file.getParent(), "settings", ".tmp");
        try {
            Files.write(draft, settings);
            try {
                Files.move(draft, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(draft, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(draft);
        }
    }

    /**
     * Take over whatever an older version left in the registry.
     *
     * <p>Only once, and only when there is no file: a player who has already been playing should not lose the volume
     * he set, and should not have it come back after he changes it.
     */
    void inheritFrom(Preferences older, String... keys) {
        if (Files.exists(file) || older == null) {
            return;
        }
        var found = new Properties();
        for (var key : keys) {
            var value = older.get(key, null);
            if (value != null) {
                found.setProperty(key, value);
            }
        }
        if (found.isEmpty()) {
            return;
        }
        try {
            var out = new ByteArrayOutputStream();
            found.store(out, "Duke Engine — what the player set");
            write(out.toByteArray());
        } catch (IOException e) {
            // could not write it down: the player starts from the defaults, as with no registry to inherit
            LOG.warning(() -> "could not keep the settings an older version left (" + e.getMessage() + ")");
        }
    }
}
