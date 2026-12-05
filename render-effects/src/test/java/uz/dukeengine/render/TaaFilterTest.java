package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.post.FilterPostProcessor;
import org.junit.jupiter.api.Test;

class TaaFilterTest {

    @Test
    void aCutIsWhatTheOtherHistoriesOfTheChainAreToldOf() {
        var chain = new FilterPostProcessor(null);
        var gtao = new GtaoFilter(0.75f);
        var taa = new TaaFilter();
        chain.addFilter(gtao);
        chain.addFilter(taa);
        // The first frame has no history.
        assertTrue(TaaFilter.cutting(chain));
        taa.cut();
        assertTrue(TaaFilter.cutting(chain));
        taa.setEnabled(false);
        assertFalse(TaaFilter.cutting(chain), "a TAA turned off cuts nothing");
    }

    @Test
    void aChainWithoutTaaHasNoCut() {
        var chain = new FilterPostProcessor(null);
        chain.addFilter(new GtaoFilter(0.75f));
        assertFalse(TaaFilter.cutting(chain));
        assertFalse(TaaFilter.cutting(null));
    }
}
