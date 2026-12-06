package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The occlusion is looked for at half size on a big screen only, and a game can say otherwise. */
class OcclusionResolutionTest {

    @Test
    void autoHalvesFrom2560x1440Up() {
        var auto = OcclusionResolution.AUTO;
        assertTrue(auto.half(3200, 1800));
        assertTrue(auto.half(3840, 2160));
        assertTrue(auto.half(2560, 1440));
        assertTrue(auto.half(3440, 1440));
        assertFalse(auto.half(2560, 1439));
        assertFalse(auto.half(1920, 1200));
        assertFalse(auto.half(1920, 1080));
        assertFalse(auto.half(1600, 900));
        assertFalse(auto.half(1280, 720));
        assertFalse(auto.half(1, 1));
    }

    @Test
    void fullAndHalfAreWhatTheySay() {
        assertFalse(OcclusionResolution.FULL.half(7680, 4320));
        assertTrue(OcclusionResolution.HALF.half(640, 360));
    }

    @Test
    void everyStepPicksItFromTheScreen() {
        for (var step : Quality.values()) {
            assertEquals(OcclusionResolution.AUTO, step.settings().occlusionResolution(), step.name());
        }
        assertEquals(OcclusionResolution.HALF, PictureSettings.FULL.withOcclusionResolution(OcclusionResolution.HALF).occlusionResolution());
        assertThrows(IllegalArgumentException.class, () -> PictureSettings.FULL.withOcclusionResolution(null));
    }
}
