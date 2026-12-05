package uz.dukeengine.client3d.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSettingsStoreTest {

    @TempDir
    Path folder;

    private FileSettingsStore store() {
        return new FileSettingsStore(folder.resolve("settings.properties"));
    }

    private static int volume(FileSettingsStore store) throws IOException {
        var bytes = store.read();
        if (bytes == null) {
            return 100;
        }
        var p = new Properties();
        p.load(new ByteArrayInputStream(bytes));
        return Integer.parseInt(p.getProperty("volume", "100"));
    }

    @Test
    void nothingWrittenReadsAsNull() throws IOException {
        assertNull(store().read());
    }

    @Test
    void whatIsWrittenIsReadBack() throws IOException {
        store().write("volume=30\n".getBytes());
        assertEquals(30, volume(store()));
    }

    /**
     * A player who has been playing keeps what he set: the settings used to live in {@code java.util.prefs}, and
     * moving them to a file should not cost him his volume, nor put it back after he has since changed it, which is
     * why this happens once and only into an empty house.
     */
    @Test
    void whatAnOlderVersionKeptIsInherited() throws IOException {
        var older = java.util.prefs.Preferences.userRoot().node("duke-engine-test/" + System.nanoTime());
        older.putInt("volume", 25);

        store().inheritFrom(older, "volume", "fullscreen");

        assertEquals(25, volume(store()));

        older.putInt("volume", 90);
        store().inheritFrom(older, "volume");
        assertEquals(25, volume(store()), "the file is the truth once it exists");
    }

    /** Each game its own file, begun from the one every game shared, once: nobody loses what he set. */
    @Test
    void eachGameHasItsOwnFileBegunFromTheSharedOne() throws IOException {
        var shared = new FileSettingsStore(folder, null);
        shared.write("volume=40\n".getBytes());
        assertEquals(folder.resolve(".duke-engine/settings.properties"), shared.file());

        var romchi = new FileSettingsStore(folder, "uz.dukeengine.romchi.Main");
        assertEquals(folder.resolve(".duke-engine/uz.dukeengine.romchi.Main/settings.properties"), romchi.file());
        assertEquals(40, volume(romchi), "begun from the shared file");
        romchi.write("volume=10\n".getBytes());

        var dungeon = new FileSettingsStore(folder, "uz.dukeengine.dungeon.Main");
        assertEquals(40, volume(dungeon), "not the other game's");
        shared.write("volume=70\n".getBytes());
        assertEquals(10, volume(new FileSettingsStore(folder, "uz.dukeengine.romchi.Main")), "only once");
    }

    /** A write replaces the file whole, through a file beside it, and leaves nothing else behind. */
    @Test
    void aWriteReplacesTheFileWhole() throws IOException {
        var store = store();
        store.write("volume=30\n".getBytes());
        org.junit.jupiter.api.Assumptions.assumeTrue(
                java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("unix"));
        var before = java.nio.file.Files.getAttribute(store.file(), "unix:ino");
        store.write("volume=20\n".getBytes());

        assertEquals(20, volume(store));
        org.junit.jupiter.api.Assertions.assertNotEquals(before,
                java.nio.file.Files.getAttribute(store.file(), "unix:ino"), "written in place, not replaced");
        try (var left = java.nio.file.Files.list(folder)) {
            assertEquals(1, left.count(), "a draft left behind");
        }
    }

    /**
     * The folder is the game's own name, the one it gives itself, made a folder's: the same however the game is
     * started. Only a game that gives none is known by how it was started.
     */
    @Test
    void aGameIsKeptUnderTheNameItGivesItself() {
        assertEquals(folder.resolve(".duke-engine/duke-romchi/settings.properties"),
                FileSettingsStore.of(folder, "duke-romchi").file());
        assertEquals(folder.resolve(".duke-engine/duke-skirmish/settings.properties"),
                FileSettingsStore.of(folder, "Duke Skirmish").file());
        assertEquals(folder.resolve(".duke-engine/o-zbek-o-yini/settings.properties"),
                FileSettingsStore.of(folder, "../O'zbek o'yini").file(), "nothing out of its folder");
        var unnamed = FileSettingsStore.of(folder, null).file();
        assertEquals(folder.resolve(".duke-engine"), unnamed.getParent().getParent(), "by how it was started");
    }

    /** No test writes beside the player who runs it. */
    @Test
    void testsKeepTheirSettingsOutOfTheRealHome() {
        org.junit.jupiter.api.Assertions.assertTrue(System.getProperty("user.home").contains("build"),
                System.getProperty("user.home"));
    }
}
