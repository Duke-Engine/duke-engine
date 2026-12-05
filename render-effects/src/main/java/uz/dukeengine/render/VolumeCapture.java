package uz.dukeengine.render;

import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.bounding.BoundingSphere;
import com.jme3.bounding.BoundingVolume;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.light.Light;
import com.jme3.light.LightFilter;
import com.jme3.light.LightProbe;
import com.jme3.light.NullLightFilter;
import com.jme3.light.PointLight;
import com.jme3.light.SpotLight;
import com.jme3.material.Material;
import com.jme3.material.MaterialDef;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.Caps;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.Renderer;
import com.jme3.renderer.queue.GeometryList;
import com.jme3.renderer.queue.OpaqueComparator;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.shader.Shader;
import com.jme3.shader.VarType;
import com.jme3.shadow.ShadowUtil;
import com.jme3.texture.FrameBuffer;
import com.jme3.texture.FrameBuffer.FrameBufferTarget;
import com.jme3.texture.Image;
import com.jme3.texture.Image.Format;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.ui.Picture;
import com.jme3.util.BufferUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Captures the probes of an irradiance volume into its atlas, {@link #BATCH} at a time: each probe's six cube faces drawn
 * through the scene's own {@code SceneBuffers} technique (every material's diffuse colour and normal), lit in a full-screen
 * pass ({@code VolumeShade}) by the sun through a depth map of its own, the other lights, the sky, and the volume's last
 * irradiance at the point hit (so each refresh adds a bounce), then projected to L1 SH ({@code VolumeProject}) into the
 * probe's four atlas texels as {@link ShL1#project} does. A probe that sees a quarter of back faces or more is marked
 * invalid, as standing inside a wall.
 *
 * <p>Light is scoped as the picture scopes it only for the rooms the game declares sunless ({@link #sunless}): a light
 * on a child node is seen everywhere else, and the directional ones other than the sun add unshadowed, as the picture
 * draws them.
 *
 * <p>On the render thread, outside a view's drawing, as {@link LocalProbes#bake}; whatever it changes of the render
 * manager is put back.
 *
 * <p>A surface glows into the capture as it does in the picture, if its material's {@code SceneBuffers} technique writes its
 * emission (PBRLighting's Emissive and EmissiveMap, a game's own glow material).
 *
 * <p>shortcut: what PBRLighting does not draw is grey and glows not at all (Unshaded lamps and screens too), water
 * and other Translucent solids are not seen, and the back of a double-sided face counts as a back face; give the capture
 * those when a scene measures wrong by them. shortcut: lights other than the sun cast no shadow, and the 16 nearest that
 * reach a batch are taken; shadow them from their own maps when lamps light through walls.
 */
public final class VolumeCapture {

    /** How many probes are drawn and projected together: the buffers hold a row of six faces for each. */
    public static final int BATCH = 8;

    private static final Logger LOG = Logger.getLogger(VolumeCapture.class.getName());
    private static final String TECHNIQUE = "SceneBuffers";
    private static final String ENGINE_VERTEX = "Common/MatDefs/Duke/SceneBuffers.vert";
    private static final String ENGINE_FRAGMENT = "Common/MatDefs/Duke/SceneBuffers.frag";
    /** What the plain material takes of a material it draws, besides the colour that marks it a surface. */
    private static final List<String> SURFACE = List.of("BaseColorMap", "Metallic", "Emissive", "EmissiveMap", "EmissivePower",
            "EmissiveIntensity", "AlphaDiscardThreshold", "UseVertexColor");
    private static final int MOST_LIGHTS = 16;
    private static final int SUN_MAP = 1024;
    /** The sun's map is drawn again once the sun has turned this far, in cosine: half a degree. */
    private static final float SUN_STEP = FastMath.cos(0.5f * FastMath.DEG_TO_RAD);
    /** How much wider than the volume's reach the sun's map is drawn: a cascade moves a fifth of its reach before it is drawn again. */
    private static final float SUN_MARGIN = 1.2f;
    /**
     * How far a probe sees, at least and in spacings; past it is sky. shortcut: a room wider than this shows the sky
     * through its far wall, raise it or fill a miss from the volume when interiors measure it.
     */
    private static final float LEAST_FAR = 16f;
    private static final float FAR_SPACINGS = 4f;
    private static final float NEAR_SPACINGS = 0.02f;
    private static final LightFilter NO_LIGHTS = new NullLightFilter();

    private final RenderManager renderManager;
    private final Renderer renderer;
    private final Node scene;
    private final int faceSize;
    private final Material plain;
    private final Material preShadow;
    final Material shade;
    private final Material project;
    private final Picture shadeQuad = new Picture("volume shade");
    private final Picture projectQuad = new Picture("volume project");
    private final RenderState solid = new RenderState();
    private final Map<MaterialDef, Boolean> asItself = new IdentityHashMap<>();
    private final RenderState sunDrawing = new RenderState();
    private final Camera face;
    private final Camera sunCamera = new Camera(SUN_MAP, SUN_MAP);
    private final FrameBuffer surfaces;
    private final FrameBuffer radiance;
    private final FrameBuffer sunBuffer;
    private final List<Geometry> near = new ArrayList<>();
    private final GeometryList casters = new GeometryList(new OpaqueComparator());
    private final Vector3f[] at = new Vector3f[BATCH];
    private final Vector4f[] lightData = new Vector4f[MOST_LIGHTS * 3];
    private final Vector3f sunWay = new Vector3f();
    private final Vector3f sunCentre = new Vector3f();
    private float sunRadius;
    private boolean sunDirty = true;
    private int draws;

    /** Captures into faces {@code faceSize} texels a side: 16 for a fine volume, 8 for a coarse cascade. */
    public VolumeCapture(AssetManager assets, RenderManager renderManager, Node scene, int faceSize) {
        this.renderManager = renderManager;
        this.renderer = renderManager.getRenderer();
        this.scene = scene;
        this.faceSize = faceSize;
        face = new Camera(faceSize, faceSize);
        plain = new Material(assets, "Common/MatDefs/Duke/SceneBuffers.j3md");
        preShadow = new Material(assets, "Common/MatDefs/Shadow/PreShadow.j3md");
        shade = new Material(assets, "Common/MatDefs/Duke/VolumeShade.j3md");
        project = new Material(assets, "Common/MatDefs/Duke/VolumeProject.j3md");
        // Back faces drawn too: what tells a probe inside a wall.
        solid.setFaceCullMode(RenderState.FaceCullMode.Off);
        sunDrawing.setFaceCullMode(RenderState.FaceCullMode.Off);
        sunDrawing.setPolyOffset(2f, 2f);
        sunDrawing.setColorWrite(false);

        int width = 6 * faceSize;
        int height = BATCH * faceSize;
        var depth = target(width, height, Format.Depth);
        var normals = target(width, height, Format.RGBA16F);
        var marks = target(width, height, Format.RGBA8);
        var albedo = target(width, height, Format.RGBA8);
        var emissive = target(width, height, Format.RGBA16F);
        surfaces = new FrameBuffer(width, height, 1);
        surfaces.setName("VolumeCapture surfaces");
        surfaces.setMultiTarget(true);
        surfaces.setDepthTarget(FrameBufferTarget.newTarget(depth));
        surfaces.addColorTarget(FrameBufferTarget.newTarget(normals));
        surfaces.addColorTarget(FrameBufferTarget.newTarget(marks));
        // SceneBuffers' reflectance, which nothing here reads.
        surfaces.addColorTarget(FrameBufferTarget.newTarget(target(width, height, Format.RGBA8)));
        surfaces.addColorTarget(FrameBufferTarget.newTarget(albedo));
        // What a surface glows with, in HDR: the fifth output only this capture keeps.
        surfaces.addColorTarget(FrameBufferTarget.newTarget(emissive));
        var light = target(width, height, Format.RGBA16F);
        radiance = new FrameBuffer(width, height, 1);
        radiance.setName("VolumeCapture radiance");
        radiance.addColorTarget(FrameBufferTarget.newTarget(light));
        var sunMap = target(SUN_MAP, SUN_MAP, Format.Depth);
        sunBuffer = new FrameBuffer(SUN_MAP, SUN_MAP, 1);
        sunBuffer.setName("VolumeCapture sun");
        sunBuffer.setDepthTarget(FrameBufferTarget.newTarget(sunMap));
        sunCamera.setParallelProjection(true);

        shade.setInt("FaceSize", faceSize);
        shade.setTexture("Surface", normals);
        shade.setTexture("Marks", marks);
        shade.setTexture("Albedo", albedo);
        shade.setTexture("Emissive", emissive);
        shade.setTexture("Depth", depth);
        shade.setTexture("SunMap", sunMap);
        project.setInt("FaceSize", faceSize);
        project.setTexture("Radiance", light);
        for (var pass : List.of(shade, project)) {
            pass.getAdditionalRenderState().setDepthTest(false);
            pass.getAdditionalRenderState().setDepthWrite(false);
        }
        for (var quad : List.of(shadeQuad, projectQuad)) {
            quad.setWidth(1f);
            quad.setHeight(1f);
        }
        shadeQuad.setMaterial(shade);
        projectQuad.setMaterial(project);
        shadeQuad.updateGeometricState();
        projectQuad.updateGeometricState();
        Arrays.setAll(at, i -> new Vector3f());
        Arrays.setAll(lightData, i -> new Vector4f());
        sunless(List.of());
    }

    /** Whether this GPU can capture: desktop GL 3.2 with float targets drawn several at once. */
    public static boolean supported(EnumSet<Caps> caps) {
        return caps.contains(Caps.GLSL150) && caps.contains(Caps.FrameBufferMRT) && caps.contains(Caps.FloatColorBuffer)
                && caps.contains(Caps.FloatTexture);
    }

    /** An atlas for {@code grid}'s probes: RGBA16F, every texel 0, so every probe invalid until it is captured. */
    public static FrameBuffer atlasFor(VolumeGrid grid) {
        int width = grid.atlasWidth();
        int height = grid.atlasHeight();
        var texture = new Texture2D(new Image(Format.RGBA16F, width, height, BufferUtils.createByteBuffer(width * height * 8),
                ColorSpace.Linear));
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Nearest);
        var buffer = new FrameBuffer(width, height, 1);
        buffer.setName("IrradianceVolume");
        buffer.addColorTarget(FrameBufferTarget.newTarget(texture));
        return buffer;
    }

    /**
     * Marks {@code probes} of {@code grid} invalid in {@code atlas} (every texel 0) until they are captured: a probe a
     * clipmap has moved onto must not show the light its slot held for another place.
     */
    public void clear(VolumeGrid grid, FrameBuffer atlas, List<int[]> probes) {
        var previousBuffer = renderer.getCurrentFrameBuffer();
        renderer.setFrameBuffer(atlas);
        renderer.setBackgroundColor(ColorRGBA.BlackNoAlpha);
        if (probes.size() == grid.probes()) {
            tile(0, 0, grid.atlasWidth(), grid.atlasHeight());
            renderer.clearBuffers(true, false, false);
            probes = List.of();
        }
        for (var probe : probes) {
            int[] texel = grid.texel(probe[0], probe[1], probe[2], 0);
            tile(texel[0], texel[1], 4, 1);
            renderer.clearBuffers(true, false, false);
        }
        renderer.setFrameBuffer(previousBuffer);
        renderer.clearClipRect();
    }

    /** Gives back the GPU memory of the buffers and the sun's map; the capture is not used again. */
    public void release() {
        for (var buffer : List.of(surfaces, radiance, sunBuffer)) {
            if (buffer.getDepthTarget() != null) {
                buffer.getDepthTarget().getTexture().getImage().dispose();
            }
            for (int i = 0; i < buffer.getNumColorTargets(); i++) {
                buffer.getColorTarget(i).getTexture().getImage().dispose();
            }
            buffer.dispose();
        }
    }

    /**
     * The rooms the sun never reaches ({@link SunShadowFilter#spare}: each box its least and its greatest corner in the
     * world, no more than {@link SunShadowFilter#SPARED}): what the capture sees inside one gets none of the directional
     * lights, as the picture draws it, whatever lights it by lamps. In place of those before.
     */
    public void sunless(List<Vector3f[]> boxes) {
        var from = new Vector3f[SunShadowFilter.SPARED];
        var to = new Vector3f[SunShadowFilter.SPARED];
        SunShadowFilter.pack(boxes, from, to);
        shade.setParam("SunlessFrom", VarType.Vector3Array, from);
        shade.setParam("SunlessTo", VarType.Vector3Array, to);
    }

    /** The sun's map is drawn again at the next capture: something that stands in its light moved. */
    public void sunDirty() {
        sunDirty = true;
    }

    /** How many geometries the last {@link #capture} drew into its probes' faces. */
    public int draws() {
        return draws;
    }

    /**
     * Captures {@code probes} (each {i, j, k} of {@code grid}) into {@code atlas}, made by {@link #atlasFor} for this grid's
     * counts; the atlas's other texels are kept. A batch reads the atlas as the batches before it left it.
     */
    public void capture(VolumeGrid grid, FrameBuffer atlas, List<int[]> probes) {
        var previousBuffer = renderer.getCurrentFrameBuffer();
        var previousCamera = renderManager.getCurrentCamera();
        var technique = renderManager.getForcedTechnique();
        var material = renderManager.getForcedMaterial();
        var state = renderManager.getForcedRenderState();
        var filter = renderManager.getRenderFilter();
        var lightFilter = renderManager.getLightFilter();
        renderManager.setRenderFilter(null);
        renderManager.setLightFilter(NO_LIGHTS);
        // Not put back: a view sets its own background before it clears.
        renderer.setBackgroundColor(ColorRGBA.BlackNoAlpha);

        float far = Math.max(LEAST_FAR, FAR_SPACINGS * grid.spacing());
        face.setFrustumPerspective(90f, 1f, NEAR_SPACINGS * grid.spacing(), far);
        shade.setVector2("NearFar", new Vector2f(face.getFrustumNear(), far));
        shade.setTexture("Atlas", atlas.getColorTarget().getTexture());
        shade.setVector3("VolumeOrigin", grid.origin());
        shade.setFloat("VolumeSpacing", grid.spacing());
        shade.setVector3("VolumeCounts", new Vector3f(grid.counts()[0], grid.counts()[1], grid.counts()[2]));
        shade.setVector3("VolumeFirst", new Vector3f(grid.first()[0], grid.first()[1], grid.first()[2]));
        shade.setParam("Sky", VarType.Vector3Array, sky());
        var sun = sunOf(scene);
        var lamps = new ArrayList<Light>();
        for (var light : LocalShadowFilter.lightsUnder(scene, new ArrayList<>())) {
            if (light.isEnabled() && luminance(light) > 0f && (light instanceof PointLight || light instanceof SpotLight
                    || light instanceof DirectionalLight && light != sun)) {
                lamps.add(light);
            }
        }
        sun(sun, grid, far);

        draws = 0;
        for (int from = 0; from < probes.size(); from += BATCH) {
            batch(grid, atlas, probes.subList(from, Math.min(from + BATCH, probes.size())), far, lamps);
        }
        LOG.fine(() -> probes.size() + " probes captured, " + draws + " draws");

        renderManager.setForcedTechnique(technique);
        renderManager.setForcedMaterial(material);
        renderManager.setForcedRenderState(state);
        renderManager.setRenderFilter(filter);
        renderManager.setLightFilter(lightFilter);
        renderer.setFrameBuffer(previousBuffer);
        if (previousCamera != null) {
            // Outside a frame's drawing: the next view sets its camera, ortho or not, before it draws.
            renderManager.setCamera(previousCamera, false);
        } else {
            renderer.clearClipRect();
        }
    }

    private void batch(VolumeGrid grid, FrameBuffer atlas, List<int[]> probes, float far, List<Light> lamps) {
        renderer.setFrameBuffer(surfaces);
        renderManager.setForcedTechnique(TECHNIQUE);
        renderManager.setForcedMaterial(plain);
        renderManager.setForcedRenderState(solid);
        for (int b = 0; b < probes.size(); b++) {
            var probe = probes.get(b);
            at[b].set(grid.probe(probe[0], probe[1], probe[2]));
            near.clear();
            gather(scene, new BoundingSphere(far, at[b]));
            for (int f = 0; f < 6; f++) {
                aim(face, f, at[b]);
                renderManager.setCamera(face, false);
                // The camera is a face wide and the tile placed here: a viewport in fractions of the buffer would round.
                tile(f * faceSize, b * faceSize, faceSize, faceSize);
                renderer.clearBuffers(true, true, false);
                for (var geometry : near) {
                    face.setPlaneState(0);
                    if (face.contains(geometry.getWorldBound()) == Camera.FrustumIntersect.Outside) {
                        continue;
                    }
                    var material = geometry.getMaterial();
                    if (drawnAsItself(material.getMaterialDef())) {
                        renderManager.renderGeometry(geometry);
                    } else {
                        drawPlain(geometry, material);
                    }
                    draws++;
                }
            }
        }
        renderManager.setForcedTechnique(null);
        renderManager.setForcedMaterial(null);
        renderManager.setForcedRenderState(null);

        renderer.setFrameBuffer(radiance);
        shade.setParam("Probes", VarType.Vector3Array, at);
        shade.setInt("LightCount", packLights(lamps, probes.size(), far));
        shade.setParam("Lights", VarType.Vector4Array, lightData);
        tile(0, 0, 6 * faceSize, probes.size() * faceSize);
        renderManager.renderGeometry(shadeQuad);

        renderer.setFrameBuffer(atlas);
        for (int b = 0; b < probes.size(); b++) {
            var probe = probes.get(b);
            int[] texel = grid.texel(probe[0], probe[1], probe[2], 0);
            project.setInt("Slot", b);
            tile(texel[0], texel[1], 4, 1);
            renderManager.renderGeometry(projectQuad);
        }
    }

    /**
     * Whether a material is drawn into the capture by its own {@code SceneBuffers} technique: only where that technique
     * keeps the engine's vertex shader and has a fragment shader of the game's own (a lit window's glow). A game's own vertex
     * shader (wind that sways a plant by the clock) drawn here left the picture's trees flickering long after (the forest
     * held still, 0.26 to 0.66 a pixel a frame); the engine's own pair drawn here did so too (the street wall's 8-frame
     * cycle, 0.11 to 0.57 with the volume's light taken out), through state of the material or its shader this does not
     * see. Such a material is drawn plain, by its colour, map and glow, which the plain material's shader reads alike.
     */
    private boolean drawnAsItself(MaterialDef def) {
        return asItself.computeIfAbsent(def, d -> {
            var techniques = d.getTechniqueDefs(TECHNIQUE);
            return techniques != null && techniques.stream().allMatch(t ->
                    ENGINE_VERTEX.equals(t.getShaderProgramNames().get(Shader.ShaderType.Vertex))
                            && !ENGINE_FRAGMENT.equals(t.getShaderProgramNames().get(Shader.ShaderType.Fragment)));
        });
    }

    /** {@code geometry} drawn by the plain material, with its material's surface where it has one. */
    private void drawPlain(Geometry geometry, Material material) {
        plain.setBoolean("UseInstancing", Boolean.TRUE.equals(material.getParamValue("UseInstancing")));
        boolean surface = material.getParamValue("BaseColor") instanceof ColorRGBA;
        copy(material, "BaseColor", surface);
        for (var name : SURFACE) {
            copy(material, name, surface);
        }
        var technique = renderManager.getForcedTechnique();
        // No technique forced: the forced material, plain, draws it.
        renderManager.setForcedTechnique(null);
        renderManager.renderGeometry(geometry);
        renderManager.setForcedTechnique(technique);
    }

    /** {@code name} of {@code material} onto the plain material, or cleared there where the material has none or no surface. */
    private void copy(Material material, String name, boolean surface) {
        var param = surface ? material.getParam(name) : null;
        if (param != null && param.getValue() != null) {
            plain.setParam(name, param.getVarType(), param.getValue());
        } else if (plain.getParam(name) != null) {
            plain.clearParam(name);
        }
    }

    private void tile(int x, int y, int width, int height) {
        renderer.setViewPort(x, y, width, height);
        renderer.setClipRect(x, y, width, height);
    }

    /** The solid geometries under {@code spatial} that reach into {@code reach}, into {@link #near}. */
    private void gather(Spatial spatial, BoundingSphere reach) {
        if (spatial.getCullHint() == Spatial.CullHint.Always || spatial.getWorldBound() != null
                && !spatial.getWorldBound().intersects(reach)) {
            return;
        }
        switch (spatial) {
            case Geometry geometry -> {
                var drawn = geometry.getMaterial().getAdditionalRenderState();
                if (geometry.getQueueBucket() == RenderQueue.Bucket.Opaque && drawn.getBlendMode() == RenderState.BlendMode.Off
                        && drawn.isDepthWrite() && seen(geometry.getWorldBound(), reach.getCenter())) {
                    near.add(geometry);
                }
            }
            case Node node -> node.getChildren().forEach(child -> gather(child, reach));
            default -> { }
        }
    }

    /**
     * Whether {@code bound} is as wide as half a texel of a face seen from {@code at}: what is narrower (a tuft of grass a
     * few metres off, of which a forest has thousands, each a draw here where the picture instances them) cannot change
     * what a probe sees and is not drawn.
     */
    private boolean seen(BoundingVolume bound, Vector3f at) {
        if (bound == null) {
            return true;
        }
        float size = switch (bound) {
            case BoundingSphere sphere -> sphere.getRadius();
            case BoundingBox box -> FastMath.sqrt(box.getXExtent() * box.getXExtent() + box.getYExtent() * box.getYExtent()
                    + box.getZExtent() * box.getZExtent());
            default -> Float.MAX_VALUE;
        };
        // A face spans tan 45 either side over faceSize texels: half a texel is 1 / faceSize of the distance, about.
        return size * faceSize >= bound.getCenter().distance(at);
    }

    /** Points {@code camera} at cube face {@code face} from {@code at}, so that its pixel (u, v) looks along {@link ShL1#direction}. */
    static void aim(Camera camera, int face, Vector3f at) {
        // ShL1.direction is linear in its s and t, which are 0 at texel 0.5 of a face two texels wide and 1 at texel 1.5.
        var forward = ShL1.direction(face, 0.5f, 0.5f, 2);
        var right = ShL1.direction(face, 1.5f, 0.5f, 2).subtractLocal(forward);
        var up = ShL1.direction(face, 0.5f, 1.5f, 2).subtractLocal(forward);
        camera.setFrame(at, right.negateLocal(), up, forward);
    }

    /**
     * The brightest enabled directional light anywhere under {@code scene}, by the luminance of its colour: the sun, the one
     * light with a shadow here. The root's light may be a black one that only gives the picture's shadows their direction,
     * the sun itself on a child; null with none that gives light.
     */
    static DirectionalLight sunOf(Node scene) {
        DirectionalLight sun = null;
        float brightest = 0f;
        for (var light : LocalShadowFilter.lightsUnder(scene, new ArrayList<>())) {
            if (light instanceof DirectionalLight directional && directional.isEnabled() && luminance(light) > brightest) {
                sun = directional;
                brightest = luminance(light);
            }
        }
        return sun;
    }

    private static float luminance(Light light) {
        var colour = light.getColor();
        return 0.2126f * colour.r + 0.7152f * colour.g + 0.0722f * colour.b;
    }

    /** The sun's colour and way into the shade pass, its depth map over the volume drawn again if it has gone stale. */
    private void sun(DirectionalLight sun, VolumeGrid grid, float far) {
        if (sun == null) {
            shade.setVector3("SunColour", Vector3f.ZERO);
            shade.setVector3("SunDirection", Vector3f.UNIT_Y.negate());
            return;
        }
        var colour = sun.getColor();
        shade.setVector3("SunColour", new Vector3f(colour.r, colour.g, colour.b));
        var way = sun.getDirection().normalize();
        shade.setVector3("SunDirection", way);
        // The volume's box and as far as its probes see past it, from twice its size back toward the sun, for what shades it from outside.
        var counts = grid.counts();
        var low = grid.origin().subtract(far, far, far);
        var high = grid.probe(counts[0] - 1, counts[1] - 1, counts[2] - 1).addLocal(far, far, far);
        var centre = low.add(high).multLocal(0.5f);
        float needed = high.subtract(low).length() * 0.5f;
        // A map drawn a margin wider still holds a cascade moved a few cells: not drawn again at every cell it follows the eye.
        if (!sunDirty && centre.distance(sunCentre) + needed <= sunRadius && way.dot(sunWay) >= SUN_STEP) {
            return;
        }
        sunDirty = false;
        sunWay.set(way);
        float radius = needed * SUN_MARGIN;
        sunCentre.set(centre);
        sunRadius = radius;
        sunCamera.setFrustum(0f, 3f * radius, -radius, radius, radius, -radius);
        sunCamera.setLocation(centre.subtract(way.mult(2f * radius)));
        sunCamera.lookAtDirection(way, Math.abs(way.y) > 0.99f ? Vector3f.UNIT_Z : Vector3f.UNIT_Y);
        sunCamera.update();
        sunCamera.updateViewProjection();

        renderer.setFrameBuffer(sunBuffer);
        renderManager.setCamera(sunCamera, false);
        renderer.clearBuffers(false, true, false);
        renderManager.setForcedTechnique("PreShadow");
        renderManager.setForcedMaterial(preShadow);
        renderManager.setForcedRenderState(sunDrawing);
        casters.clear();
        ShadowUtil.getGeometriesInCamFrustum(scene, sunCamera, RenderQueue.ShadowMode.Cast, casters);
        for (int i = 0; i < casters.size(); i++) {
            renderManager.renderGeometry(casters.get(i));
        }
        casters.clear();
        renderManager.setForcedTechnique(null);
        renderManager.setForcedMaterial(null);
        renderManager.setForcedRenderState(null);

        float texel = 2f * radius / SUN_MAP;
        shade.setMatrix4("SunMatrix", sunCamera.getViewProjectionMatrix().clone());
        // Out along the normal by two texels, and a texel's worth of depth toward the sun (the map's depth runs linearly over 3 radii).
        shade.setVector2("SunBias", new Vector2f(2f * texel, texel / (3f * radius)));
    }

    /**
     * The sky's radiance for the shade pass: the scene's sky probe (the root's first spherical one) times the root's
     * ambient lights where it has any, as PBRLighting's USE_AMBIENT_LIGHT scales a probe (the hour's dimming), or else the
     * ambient lights alone; nine SH coefficients.
     */
    private Vector3f[] sky() {
        var ambient = new Vector3f();
        boolean anyAmbient = false;
        Vector3f[] probe = null;
        for (var light : scene.getLocalLightList()) {
            switch (light) {
                case LightProbe sky when sky.isEnabled() && sky.getAreaType() == LightProbe.AreaType.Spherical
                        && sky.getShCoeffs() != null -> probe = probe != null ? probe : skyRadiance(sky.getShCoeffs());
                case AmbientLight flat when flat.isEnabled() -> {
                    ambient.addLocal(flat.getColor().r, flat.getColor().g, flat.getColor().b);
                    anyAmbient = true;
                }
                default -> { }
            }
        }
        if (probe == null) {
            var even = new Vector3f[9];
            Arrays.setAll(even, i -> i == 0 ? ambient : new Vector3f());
            return even;
        }
        if (anyAmbient) {
            for (var coefficient : probe) {
                coefficient.multLocal(ambient);
            }
        }
        return probe;
    }

    /**
     * A probe's SH as PBRLighting evaluates it (the irradiance over pi a surface facing a way gets) turned into the radiance
     * along that way: each band divided by the cosine lobe's share of it (EnvMapUtils.shBandFactor: 1, 2/3, 1/4).
     */
    static Vector3f[] skyRadiance(Vector3f[] irradiance) {
        var radiance = new Vector3f[9];
        for (int i = 0; i < 9; i++) {
            radiance[i] = irradiance[i].mult(i == 0 ? 1f : i < 4 ? 1.5f : 4f);
        }
        return radiance;
    }

    /** The lamps that reach this batch into {@link #lightData}, nearest first, as PBRLighting packs them; how many. */
    private int packLights(List<Light> lamps, int count, float far) {
        record Reaching(Light light, float distance) {
        }
        var reaching = new ArrayList<Reaching>();
        for (var lamp : lamps) {
            float distance = 0f;
            float reach = Float.POSITIVE_INFINITY;
            if (lamp instanceof PointLight || lamp instanceof SpotLight) {
                var position = lamp instanceof PointLight point ? point.getPosition() : ((SpotLight) lamp).getPosition();
                distance = Float.POSITIVE_INFINITY;
                for (int b = 0; b < count; b++) {
                    distance = Math.min(distance, at[b].distance(position));
                }
                float radius = lamp instanceof PointLight point ? point.getRadius() : ((SpotLight) lamp).getSpotRange();
                reach = radius > 0f ? radius + far : reach;
            }
            if (distance < reach) {
                reaching.add(new Reaching(lamp, distance));
            }
        }
        reaching.sort(Comparator.comparingDouble(Reaching::distance));
        int n = Math.min(reaching.size(), MOST_LIGHTS);
        for (int i = 0; i < n; i++) {
            var light = reaching.get(i).light();
            var colour = light.getColor();
            lightData[i * 3].set(colour.r, colour.g, colour.b, light.getType().getId());
            switch (light) {
                case DirectionalLight directional -> {
                    var d = directional.getDirection();
                    lightData[i * 3 + 1].set(d.x, d.y, d.z, -1f);
                    lightData[i * 3 + 2].set(0f, 0f, 0f, 0f);
                }
                case PointLight point -> {
                    var p = point.getPosition();
                    lightData[i * 3 + 1].set(p.x, p.y, p.z, point.getInvRadius());
                    lightData[i * 3 + 2].set(0f, 0f, 0f, 0f);
                }
                case SpotLight spot -> {
                    var p = spot.getPosition();
                    var d = spot.getDirection();
                    lightData[i * 3 + 1].set(p.x, p.y, p.z, spot.getInvSpotRange());
                    lightData[i * 3 + 2].set(d.x, d.y, d.z, spot.getPackedAngleCos());
                }
                default -> throw new IllegalStateException("not a lamp: " + light);
            }
        }
        return n;
    }

    private static Texture2D target(int width, int height, Format format) {
        var texture = new Texture2D(width, height, format);
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);
        texture.setMagFilter(Texture.MagFilter.Nearest);
        return texture;
    }
}
