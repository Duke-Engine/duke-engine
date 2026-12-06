package uz.dukeengine.render;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.MatParamOverride;
import com.jme3.material.RenderState;
import com.jme3.math.Matrix4f;
import com.jme3.post.SceneProcessor;
import com.jme3.profile.AppProfiler;
import com.jme3.renderer.Caps;
import com.jme3.renderer.Limits;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.Renderer;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.shader.VarType;
import com.jme3.texture.FrameBuffer;
import com.jme3.texture.FrameBuffer.FrameBufferTarget;
import com.jme3.texture.Image.Format;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.ui.Picture;
import java.util.EnumSet;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Depth, view-space normals, roughness, the light a surface sends back head on, its diffuse colour, and screen-space motion of all that stands solid in the scene, drawn once a frame
 * so that a screen-space effect reads them instead of drawing the scene again. A view nothing asks of has no such pass:
 * a filter asks in its {@code initFilter}, again at each resize as the post processor calls it then.
 *
 * <p>Solid is the Opaque bucket, and the Translucent one (water), without blending and with depth written. PBRLighting draws its own surface here, normal
 * map, roughness and alpha discard. Any other material draws through {@code SceneBuffers.j3md}: its shape, bones and
 * instances, its roughness 1 and geometric normals. shortcut: an alpha discarding Unshaded or Lighting material is solid
 * here, give those the technique too when a game draws cut-outs with them.
 *
 * <p>shortcut: the pass runs for as long as the view does even if the filter that asked is switched off, count the askers
 * when a game switches effects while it runs.
 */
public final class SceneBuffers implements SceneProcessor {

    private static final Logger LOG = Logger.getLogger(SceneBuffers.class.getName());
    private static final String TECHNIQUE = "SceneBuffers";
    private static final EnumSet<Caps> NEEDED = EnumSet.of(Caps.FrameBufferMRT, Caps.FloatColorBuffer, Caps.FloatTexture);

    private final RenderManager renderManager;
    private final Renderer renderer;
    private final ViewPort view;
    private final Material plain;
    private final Material far;
    private final Picture farQuad = new Picture("scene buffers far");
    private final Material laying;
    private final Picture layingQuad = new Picture("scene buffers depth");
    private final PoseMemory poses = new PoseMemory();
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f unjittered = new Matrix4f();
    private final Matrix4f lastUnjittered = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix4f reprojection = new Matrix4f();
    private final Matrix4f[] world = new Matrix4f[1];
    private final int vertexUniformVectors;
    private float jitterX;
    private float jitterY;
    private boolean cameraSeen;
    private boolean warnedOfBones;
    private FrameBuffer buffer;
    private Texture2D depth;
    private Texture2D normalRoughness;
    private Texture2D velocity;
    private Texture2D reflectance;
    private Texture2D albedo;

    private SceneBuffers(AssetManager assets, RenderManager renderManager, ViewPort view) {
        this.renderManager = renderManager;
        this.renderer = renderManager.getRenderer();
        this.view = view;
        this.vertexUniformVectors = renderer.getLimits().getOrDefault(Limits.VertexUniformVectors, 0);
        plain = new Material(assets, "Common/MatDefs/Duke/SceneBuffers.j3md");
        far = new Material(assets, "Common/MatDefs/Duke/SceneBuffers.j3md");
        far.selectTechnique("Far", renderManager);
        far.getAdditionalRenderState().setDepthWrite(false);
        farQuad.setWidth(1f);
        farQuad.setHeight(1f);
        farQuad.setMaterial(far);
        laying = new Material(assets, "Common/MatDefs/Duke/SceneBuffers.j3md");
        laying.selectTechnique("Depth", renderManager);
        layingQuad.setWidth(1f);
        layingQuad.setHeight(1f);
        layingQuad.setMaterial(laying);
    }

    /**
     * The buffers of {@code view} at this size, made if nothing asked for them before. Empty, with a warning, on a GPU
     * without what they take: the filter that asked carries on without them.
     */
    public static Optional<SceneBuffers> on(AssetManager assets, RenderManager renderManager, ViewPort view, int width,
            int height) {
        if (!renderManager.getRenderer().getCaps().containsAll(NEEDED)) {
            LOG.warning("this GPU cannot draw the scene buffers: no effect that reads them");
            return Optional.empty();
        }
        for (var processor : view.getProcessors()) {
            if (processor instanceof SceneBuffers found) {
                found.size(width, height);
                return Optional.of(found);
            }
        }
        var made = new SceneBuffers(assets, renderManager, view);
        made.size(width, height);
        view.addProcessor(made);
        return Optional.of(made);
    }

    /** The scene's depth, as the post processor's own depth texture holds it; 1 where nothing solid stands. */
    public Texture2D depth() {
        return depth;
    }

    /** RGBA16F: xyz a unit normal in view space, 0 where nothing solid stands; a the roughness. */
    public Texture2D normalRoughness() {
        return normalRoughness;
    }

    /** RG16F: where the point is now on the screen less where it was last frame, in texture coordinates. */
    public Texture2D velocity() {
        return velocity;
    }

    /**
     * RGBA8: rgb the light the surface sends back head on (about 4% of it on paint, the metal's own colour on a metal),
     * a 1 where it reflects the probe as PBRLighting does and 0 where it does not (every other material, the sky).
     */
    public Texture2D reflectance() {
        return reflectance;
    }

    /**
     * RGBA8: rgb the colour the surface scatters light in all directions with (PBRLighting's diffuse colour: the base
     * colour, and none of it on a metal), a 1 where it is PBRLighting's, 0.5 where it is {@link Water} (which scatters none of it this way, and which the occlusion
     * leaves be) and 0 where it is not. shortcut: vertex colour does
     * not tint it, as it does not tint {@link #reflectance}.
     */
    public Texture2D albedo() {
        return albedo;
    }

    /**
     * The camera's projection is shifted by this much (normalised device coordinates) this frame, as {@link TaaFilter} does;
     * motion is told as if it were not, so a camera standing still tells none. 0 when nothing shifts it.
     */
    void jittered(float x, float y) {
        jitterX = x;
        jitterY = y;
    }

    private void size(int width, int height) {
        if (buffer != null && buffer.getWidth() == width && buffer.getHeight() == height) {
            return;
        }
        disposeBuffers();
        depth = target(width, height, Format.Depth);
        normalRoughness = target(width, height, Format.RGBA16F);
        velocity = target(width, height, Format.RG16F);
        reflectance = target(width, height, Format.RGBA8);
        albedo = target(width, height, Format.RGBA8);
        buffer = new FrameBuffer(width, height, 1);
        buffer.setName("SceneBuffers");
        buffer.setMultiTarget(true);
        buffer.setDepthTarget(FrameBufferTarget.newTarget(depth));
        buffer.addColorTarget(FrameBufferTarget.newTarget(normalRoughness));
        buffer.addColorTarget(FrameBufferTarget.newTarget(velocity));
        buffer.addColorTarget(FrameBufferTarget.newTarget(reflectance));
        buffer.addColorTarget(FrameBufferTarget.newTarget(albedo));
    }

    private static Texture2D target(int width, int height, Format format) {
        var texture = new Texture2D(width, height, format);
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Nearest);
        return texture;
    }

    /** The camera jumped: the next frame's motion is worked out as if it had stood where it is now, not as a move. */
    void cut() {
        cameraSeen = false;
    }

    @Override
    public void postQueue(RenderQueue queue) {
        var camera = view.getCamera();
        var viewProjection = camera.getViewProjectionMatrix();
        Jitter.shift(unjittered.set(viewProjection), -jitterX, -jitterY);
        if (!cameraSeen) {
            lastUnjittered.set(unjittered);
            cameraSeen = true;
        }
        // Last frame's matrix carries this frame's shift, so that the shift cancels in the difference of the two positions.
        Jitter.shift(previousViewProjection.set(lastUnjittered), jitterX, jitterY);
        renderer.setFrameBuffer(buffer);
        renderer.clearBuffers(true, true, false);
        renderManager.setForcedTechnique(TECHNIQUE);
        renderManager.setForcedMaterial(plain);
        var filter = renderManager.getRenderFilter();
        // What moved is drawn alone, with the motion of its own: an instance tells only the camera's.
        var instancing = renderManager.getGeometryBatcher() instanceof AutoInstancing found ? found : null;
        if (instancing != null) {
            instancing.apart(this::moved);
        }
        // First what is drawn here where the picture draws it, whose depth then goes into the picture's own; then the rest.
        renderManager.setRenderFilter(geometry -> placedAlike(geometry) && prepare(geometry));
        queue.renderQueue(RenderQueue.Bucket.Opaque, renderManager, camera, false);
        layDepth();
        renderManager.setRenderFilter(geometry -> !placedAlike(geometry) && prepare(geometry));
        queue.renderQueue(RenderQueue.Bucket.Opaque, renderManager, camera, false);
        if (instancing != null) {
            instancing.apart(null);
        }
        // What the solid Translucent bucket holds, water: WaterFilter draws it later, over the picture, and the effects see it as the solid it is.
        queue.renderQueue(RenderQueue.Bucket.Translucent, renderManager, camera, false);
        renderManager.setRenderFilter(filter);
        renderManager.setForcedMaterial(null);
        renderManager.setForcedTechnique(null);

        previousViewProjection.mult(inverse.set(viewProjection).invertLocal(), reprojection);
        far.setMatrix4("Reprojection", reprojection);
        farQuad.updateGeometricState();
        renderManager.renderGeometry(farQuad);

        lastUnjittered.set(unjittered);
        poses.endFrame();
        renderer.setFrameBuffer(view.getOutputFrameBuffer());
    }

    /**
     * Whether the picture's own pass puts each pixel of the geometry where this pass does: a material with a technique of
     * its own here (PBRLighting's, a game's that moves its vertices as its lit technique does) and the depth test on.
     * What {@link #plain} draws is not: it fills in what an alpha discard cuts out, and moves no vertex a shader would.
     */
    static boolean placedAlike(Geometry geometry) {
        var surface = geometry.getMaterial();
        return surface.getAdditionalRenderState().isDepthTest() && surface.getMaterialDef().getTechniqueDefs(TECHNIQUE) != null;
    }

    /**
     * The depth drawn so far laid into the view's own buffer, a hair behind (SceneBuffersDepth.frag), before the opaque
     * bucket is drawn lit there: with the depth test, each pixel is then shaded once, by what is in front, instead of by
     * everything that stands on it in the order drawn. The lit pass writes its own depth over it, so the depth the effects
     * read is as it was. Nothing where the view's buffer is not this size or is multisampled.
     */
    private void layDepth() {
        var out = view.getOutputFrameBuffer();
        if (out == null || out.getWidth() != buffer.getWidth() || out.getHeight() != buffer.getHeight() || out.getSamples() > 1
                || out.getDepthTarget() == null) {
            return;
        }
        renderManager.setForcedMaterial(null);
        renderManager.setForcedTechnique(null);
        renderManager.setRenderFilter(null);
        renderer.setFrameBuffer(out);
        laying.setTexture("Depth", depth);
        layingQuad.updateGeometricState();
        renderManager.renderGeometry(layingQuad);
        renderer.setFrameBuffer(buffer);
        renderManager.setForcedTechnique(TECHNIQUE);
        renderManager.setForcedMaterial(plain);
    }

    /** Whether the geometry is not where it was last frame. */
    private boolean moved(Geometry geometry) {
        world[0] = geometry.getWorldMatrix();
        return !poses.previous(geometry, world)[0].equals(world[0]);
    }

    /** Runs before each geometry's draw: is it solid, and what was it last frame. */
    private boolean prepare(Geometry geometry) {
        var surface = geometry.getMaterial();
        var state = surface.getAdditionalRenderState();
        if (state.getBlendMode() != RenderState.BlendMode.Off || !state.isDepthWrite()) {
            return false;
        }
        var drawnBy = surface;
        if (surface.getMaterialDef().getTechniqueDefs(TECHNIQUE) == null) {
            drawnBy = plain;
            plain.setBoolean("UseInstancing", Boolean.TRUE.equals(surface.getParamValue("UseInstancing")));
        }
        drawnBy.setMatrix4("PreviousViewProjection", previousViewProjection);
        world[0] = geometry.isIgnoreTransform() ? Matrix4f.IDENTITY : geometry.getWorldMatrix();
        drawnBy.setMatrix4("PreviousWorldMatrix", poses.previous(geometry, world)[0]);
        var bones = bonesOf(geometry);
        if (bones != null && previousBonesFit(bones.length, vertexUniformVectors)) {
            drawnBy.setParam("PreviousBoneMatrices", VarType.Matrix4Array, poses.previous(bones, bones));
        } else {
            drawnBy.clearParam("PreviousBoneMatrices");
            if (bones != null && !warnedOfBones) {
                warnedOfBones = true;
                LOG.warning(bones.length + " bones twice over do not fit this GPU's uniforms: such bodies tell their motion as one piece");
            }
        }
        return true;
    }

    /**
     * The bones {@code geometry} is skinned by, as the shader will see them: the last enabled override of each wins, and
     * none without a bone count, as a joint's attachments node nulls it for what is held there under the skin's matrices.
     */
    static Matrix4f[] bonesOf(Geometry geometry) {
        Matrix4f[] bones = null;
        Object count = null;
        for (MatParamOverride override : geometry.getWorldMatParamOverrides().getArray()) {
            if (!override.isEnabled()) {
                continue;
            }
            switch (override.getName()) {
                case "BoneMatrices" -> bones = (Matrix4f[]) override.getValue();
                case "NumberOfBones" -> count = override.getValue();
                default -> { }
            }
        }
        return count == null ? null : bones;
    }

    /** A skinned vertex shader holds two matrices of four vectors a bone, the count rounded up as SkinningControl does it. */
    static boolean previousBonesFit(int bones, int vertexUniformVectors) {
        return (bones / 10 + 1) * 10 * 8 + 32 <= vertexUniformVectors;
    }

    private void disposeBuffers() {
        if (buffer != null) {
            buffer.dispose();
            depth.getImage().dispose();
            normalRoughness.getImage().dispose();
            velocity.getImage().dispose();
            reflectance.getImage().dispose();
            albedo.getImage().dispose();
        }
    }

    @Override
    public void initialize(RenderManager rm, ViewPort vp) {
    }

    @Override
    public void reshape(ViewPort vp, int w, int h) {
    }

    @Override
    public boolean isInitialized() {
        return true;
    }

    @Override
    public void preFrame(float tpf) {
    }

    @Override
    public void postFrame(FrameBuffer out) {
    }

    @Override
    public void cleanup() {
        disposeBuffers();
    }

    @Override
    public void setProfiler(AppProfiler profiler) {
    }
}
