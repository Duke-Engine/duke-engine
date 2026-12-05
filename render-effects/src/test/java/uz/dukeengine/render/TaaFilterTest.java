package uz.dukeengine.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.post.FilterPostProcessor;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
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
    void aJumpOfTheViewCutsTheChainOnceAndAFrameWithoutOneKeepsItsHistory() {
        var view = new ViewPort("view", new Camera(16, 16));
        var chain = new FilterPostProcessor(null);
        var taa = new TaaFilter();
        chain.addFilter(new GtaoFilter(0.75f));
        chain.addFilter(new SsgiFilter());
        chain.addFilter(taa);
        view.addProcessor(chain);
        assertTrue(taa.fresh(), "the first frame has no history");
        assertFalse(TaaFilter.cutting(chain), "a frame after it keeps its history");
        PictureChain.cut(view);
        assertTrue(TaaFilter.cutting(chain), "the jump: GTAO and SSGI are told of it too");
        assertTrue(taa.fresh());
        assertFalse(TaaFilter.cutting(chain), "the frame after the jump keeps its history again");
    }

    @Test
    void aChainWithoutTaaHasNoCut() {
        var chain = new FilterPostProcessor(null);
        chain.addFilter(new GtaoFilter(0.75f));
        assertFalse(TaaFilter.cutting(chain));
        assertFalse(TaaFilter.cutting(null));
    }
}
