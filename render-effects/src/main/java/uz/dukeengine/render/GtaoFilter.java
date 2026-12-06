package uz.dukeengine.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.Matrix4f;
import com.jme3.post.Filter;
import com.jme3.renderer.Caps;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.texture.Image.Format;
import com.jme3.texture.Texture;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Ground truth ambient occlusion (Jimenez et al. 2016) over a finished picture: how much of the sky a pixel sees, found
 * from the horizons its surroundings leave in a few directions, over the {@link SceneBuffers}' depth and normals instead
 * of a normal pass of its own. A search that reaches past the screen's edge stops at it, and near the edge, where what
 * stands past it is unknown, the visibility the surface had while more of its surroundings were in view is kept from the
 * last frames (found again by {@link SceneBuffers#velocity}), held while less and less of the search is left and fading to
 * the new one after: a crease does not brighten as the far wall that makes it turns out of the picture. A third pass
 * takes the grain of each 5x5 patch back together over what is one surface, and darkens the colour by that, lighter
 * where the surface is, as the light bounces about in a crease.
 *
 * <p>On a big screen ({@link OcclusionResolution}) the first two passes run at half the width and height, each of their pixels
 * the one at the top left of its 2x2 block, and the third gathers its 5x5 from them by the pixel's own depth.
 *
 * <p>Without scene buffers (a GPU that cannot draw them) the filter turns itself off.
 *
 * <p>shortcut: the picture is darkened whole, direct sun with the ambient, where the occlusion should take the ambient
 * only; upgrade when clustered forward (3.12) lights in one pass and can read this filter's visibility there. Orthographic
 * cameras are not covered: the view direction is taken from the position.
 */
public final class GtaoFilter extends Filter {

    private static final Logger LOG = Logger.getLogger(GtaoFilter.class.getName());

    private final float radius;
    private final OcclusionResolution resolution;
    /** The trace and its history at half the width and height ({@link OcclusionResolution#half}). */
    private boolean half;
    private final Matrix4f inverse = new Matrix4f();
    private boolean onlyOcclusion;
    private ViewPort view;
    private Material occlusion;
    private Pass trace;
    /** Two, each reading the other's: this frame's is what the next one finds. */
    private final Pass[] held = new Pass[2];
    private List<Pass> drawing = List.of();
    private int frame;

    /** @param radius how far in world units something can stand and still darken a crease */
    public GtaoFilter(float radius) {
        this(radius, OcclusionResolution.AUTO);
    }

    /** @param radius as above; @param resolution at how many pixels the creases are looked for */
    public GtaoFilter(float radius, OcclusionResolution resolution) {
        super("GTAO");
        this.radius = radius;
        this.resolution = resolution;
    }

    /** Shows the visibility alone, as grey: for the bench to look at. */
    public GtaoFilter showOcclusionOnly() {
        onlyOcclusion = true;
        return this;
    }

    @Override
    protected void initFilter(AssetManager manager, RenderManager renderManager, ViewPort vp, int w, int h) {
        view = vp;
        postRenderPasses = new ArrayList<>();
        drawing = List.of();
        trace = null;
        material = new Material(manager, "Common/MatDefs/Duke/GtaoApply.j3md");
        if (!renderManager.getRenderer().getCaps().contains(Caps.GLSL150)) {
            LOG.warning("this GPU cannot draw ambient occlusion (GLSL 1.50): the picture goes without it");
            setEnabled(false);
            return;
        }
        var buffers = SceneBuffers.on(manager, renderManager, vp, w, h);
        if (buffers.isEmpty()) {
            setEnabled(false);
            return;
        }
        occlusion = new Material(manager, "Common/MatDefs/Duke/Gtao.j3md");
        occlusion.setTexture("Depth", buffers.get().depth());
        occlusion.setTexture("Surface", buffers.get().normalRoughness());
        occlusion.setFloat("Radius", radius);
        half = resolution.half(w, h);
        // Rounded up: the last column and row of an odd size have a pixel of their own.
        int traceW = half ? (w + 1) / 2 : w;
        int traceH = half ? (h + 1) / 2 : h;
        if (half) {
            occlusion.setBoolean("Half", true);
            material.setBoolean("Half", true);
            material.setTexture("Depth", buffers.get().depth());
            material.setTexture("Surface", buffers.get().normalRoughness());
        }
        trace = new Pass("GTAO");
        trace.init(renderManager.getRenderer(), traceW, traceH, Format.RGBA16F, Format.Depth, 1, occlusion);
        trace.getRenderedTexture().setMinFilter(Texture.MinFilter.NearestNoMipMaps);
        trace.getRenderedTexture().setMagFilter(Texture.MagFilter.Nearest);
        postRenderPasses.add(trace);
        var hold = new Material[2];
        for (int i = 0; i < 2; i++) {
            hold[i] = new Material(manager, "Common/MatDefs/Duke/GtaoHold.j3md");
            hold[i].setTexture("Raw", trace.getRenderedTexture());
            hold[i].setTexture("Velocity", buffers.get().velocity());
            if (half) {
                hold[i].setBoolean("Half", true);
            }
            held[i] = new Pass("GTAO held " + i);
            held[i].init(renderManager.getRenderer(), traceW, traceH, Format.RGBA16F, Format.Depth, 1, hold[i]);
            // Read between its pixels, along the motion, by the next frame; the apply pass reads its own pixels.
            held[i].getRenderedTexture().setMinFilter(Texture.MinFilter.BilinearNoMipMaps);
            held[i].getRenderedTexture().setMagFilter(Texture.MagFilter.Bilinear);
            postRenderPasses.add(held[i]);
        }
        hold[0].setTexture("History", held[1].getRenderedTexture());
        hold[1].setTexture("History", held[0].getRenderedTexture());
        material.setTexture("Albedo", buffers.get().albedo());
        material.setBoolean("OnlyOcclusion", onlyOcclusion);
    }

    @Override
    protected void postQueue(RenderQueue queue) {
        if (trace == null) {
            return;
        }
        frame ^= 1;
        material.setTexture("Occlusion", held[frame].getRenderedTexture());
        drawing = List.of(trace, held[frame]);
        // A jump of the camera, or another picture: where depth happens to match, the old view's occlusion is not this one's.
        held[frame].getPassMaterial().setFloat("Fresh", TaaFilter.cutting(processor) ? 1f : 0f);
        var projection = view.getCamera().getProjectionMatrix();
        occlusion.setInt("Frame", TaaFilter.turn(processor));
        occlusion.setMatrix4("ProjectionInverse", projection.invert(inverse));
        if (half) {
            // The apply pass finds each pixel's own depth, to gather the half-size trace over its surface only.
            material.setMatrix4("ProjectionInverse", inverse);
        }
        // Pixels a world unit makes at a distance of 1: the focal length of the picture, in the trace's own pixels.
        occlusion.setFloat("Focal", projection.m11 * view.getCamera().getHeight() * (half ? 0.25f : 0.5f));
    }

    @Override
    protected List<Pass> getPostRenderPasses() {
        return drawing;
    }

    @Override
    protected Material getMaterial() {
        return material;
    }
}
