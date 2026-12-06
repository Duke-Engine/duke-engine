package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** GtaoHold.frag and Gtao.frag, read as text: what keeps the occlusion the same at every size of the picture. */
class GtaoHoldTest {

    @Test
    void aNanInTheHistoryIsNotKeptByAMixOfAWholeShare() throws IOException {
        // mix(x, y, 1) is x * 0 + y: a NaN of x stays, so a fresh target's NaN was never cleared.
        float nan = Float.NaN;
        assertTrue(Float.isNaN(nan * (1 - 1f) + 0.5f * 1f));
        var hold = shader("GtaoHold.frag");
        assertTrue(hold.contains("all(greaterThanEqual(history, vec4(0.0)))"), "every channel of the history checked");
        assertTrue(hold.contains(": raw.rgbb;"), "an untrusted pixel takes this frame's values outright");
    }

    @Test
    void theSearchIsCappedByAShareOfThePictureNotByPixels() throws IOException {
        var trace = shader("Gtao.frag");
        assertFalse(trace.contains("MOST_PIXELS"));
        assertTrue(trace.contains("MOST_SHARE * float(textureSize(m_Depth, 0).y)"));
    }

    private static String shader(String name) throws IOException {
        try (InputStream in = GtaoFilter.class.getResourceAsStream("/Common/MatDefs/Duke/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
