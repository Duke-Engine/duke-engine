package uz.dukeengine.core.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A save read back: a count that does not fit what follows is refused by name, not taken at its word. */
class SaveInTest {

    @Test
    void aCountPastTheValuesLeftOrBelowNoneIsRefused() {
        assertEquals(List.of("a", "b"), new SaveIn("2 'a 'b", null, "Test").readStrings());
        for (var text : List.of("2147483647 'a", "-1", "3 1 2")) {
            assertThrows(UnsavedModuleException.class, () -> new SaveIn(text, null, "Test").readIds(), text);
            assertThrows(UnsavedModuleException.class, () -> new SaveIn(text, null, "Test").readStrings(), text);
            assertThrows(UnsavedModuleException.class, () -> new SaveIn(text, null, "Test").readPlaces(), text);
        }
    }
}
