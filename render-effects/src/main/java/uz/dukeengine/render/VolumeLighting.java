package uz.dukeengine.render;

import com.jme3.asset.AssetManager;
import com.jme3.light.AmbientLight;
import com.jme3.light.IrradianceVolumes;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.math.Vector4f;
import com.jme3.post.SceneProcessor;
import com.jme3.profile.AppProfiler;
import com.jme3.renderer.Camera;
import com.jme3.renderer.Caps;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.Renderer;
import com.jme3.renderer.TextureUnitException;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.GeometryList;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Node;
import com.jme3.shader.Shader;
import com.jme3.shader.VarType;
import com.jme3.texture.FrameBuffer;
import com.jme3.texture.Texture2D;
import com.jme3.ui.Picture;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bounce light that does not depend on where the camera looks: volumes of irradiance probes over the world, a few of their
 * probes captured each frame ({@link VolumeSchedule}, {@link VolumeCapture}), which {@code PBRLighting} reads per pixel for
 * its diffuse indirect light instead of the light probes' (their specular stays). The game gives the fixed volumes (a room,
 * a building) and may turn on a clipmap round the eye out of doors: two cascades, {@value #NEAR_SPACING} and
 * {@value #FAR_SPACING} metres apart.
 *
 * <p>Added to the view it lights; captures in {@link #preFrame}, before the view draws, with the render state put back.
 *
 * <p>shortcut: four volumes at most are read, the finest of those nearest the eye; the rest are lit by the probes. Raise
 * {@link #MOST_READ} (and the shader's slots) when a game shows more at once. shortcut: only materials drawn by the
 * SinglePassAndImageBased logic ({@code PBRLighting} and copies of its technique) read the volumes; {@code Lighting.j3md}
 * (first-person hands) and {@code Unshaded} keep their own light: give them the define when the hands look apart.
 */
public final class VolumeLighting implements SceneProcessor, IrradianceVolumes {

    static final int MOST_READ = 4;
    static final float NEAR_SPACING = 4f;
    static final float FAR_SPACING = 16f;
    static final int[] CASCADE_COUNTS = {32, 8, 32};
    /**
     * How long the shown light takes to go most of the way (1 - 1/e) to a new capture, in seconds: a probe's step spread
     * over some thirty frames, under what a held eye sees flicker.
     */
    static final float SETTLE_SECONDS = 0.5f;
    /**
     * The most the sun may turn in a frame, in cosine, and its colour or the sky's change, as a share of the brighter, for the
     * volumes' light to be followed by the round: past it the light was set at once (an hour jumped to, a sleep), every probe
     * is queued again and the light round the eye captured anew first. A day's run turns the sun some 0.002 degrees a frame.
     */
    static final float SUN_JUMP = FastMath.cos(0.5f * FastMath.DEG_TO_RAD);
    static final float COLOUR_JUMP = 0.05f;
    /**
     * How many frames after a jump the captures may take {@link VolumeSchedule#BURST} while the light round the eye has not
     * settled: measured, a flat's 900-odd probes within reach took 116 at a burst of 32.
     */
    static final int BURST_FRAMES = 150;
    /**
     * {@link #SETTLE_SECONDS} while the captures burst: what is shown keeps closer to what they settle at, the light having
     * just jumped anyway. Measured on a jump home: within 0.5 luma of the settled picture 69 frames on, 89 at half a second.
     */
    static final float BURST_SETTLE_SECONDS = 0.2f;
    /** The refresh's cost is logged once in this many frames. */
    private static final int LOG_EVERY = 600;
    private static final String[] ATLASES = {"g_VolumeAtlas0", "g_VolumeAtlas1", "g_VolumeAtlas2", "g_VolumeAtlas3"};
    private static final Logger LOG = Logger.getLogger(VolumeLighting.class.getName());

    private final AssetManager assets;
    private final Node scene;
    private final List<IrradianceVolume> fixed = new ArrayList<>();
    private final List<IrradianceVolume> cascades = new ArrayList<>();
    private final Map<IrradianceVolume, VolumeCapture> captures = new IdentityHashMap<>();
    private final List<IrradianceVolume> read = new ArrayList<>();
    private final Vector4f[] grids = new Vector4f[MOST_READ];
    private final Vector3f[] counts = new Vector3f[MOST_READ];
    private final Vector3f[] firsts = new Vector3f[MOST_READ];
    private final Vector3f[] fadeLows = new Vector3f[MOST_READ];
    private final Vector3f[] fadeHighs = new Vector3f[MOST_READ];
    private final List<IrradianceVolume> released = new ArrayList<>();
    private Material blend;
    private final Picture blendQuad = new Picture("volume blend");
    private final Picture staleQuad = new Picture("volume stale");
    private List<Vector3f[]> sunless = List.of();
    private boolean outdoors;
    private boolean showLightOnly;
    /** The camera's near and far for g_VolumeNearFar, far 0 when the scene buffers' depth is not to be trusted this frame. */
    private final Vector2f nearFar = new Vector2f();
    private RenderManager renderManager;
    private ViewPort viewPort;
    private Camera camera;
    private int frame;
    /** The light the probes were last captured under, as {@link #lightJumped} compares it; null before the first frame. */
    private Vector3f sunWay;
    private final ColorRGBA sunColour = new ColorRGBA();
    private final ColorRGBA skyColour = new ColorRGBA();
    private int refreshed;
    private float refreshMillis;
    /** Frames left of the burst of captures after a jump of the view: see {@link #jumped}. */
    private int burst;

    /** Lights what {@code scene} holds, capturing it as {@code PBRLighting} and its lights draw it. */
    public VolumeLighting(AssetManager assets, Node scene) {
        this.assets = assets;
        this.scene = scene;
        Arrays.setAll(grids, i -> new Vector4f());
        Arrays.setAll(counts, i -> new Vector3f());
        Arrays.setAll(firsts, i -> new Vector3f());
        Arrays.setAll(fadeLows, i -> new Vector3f());
        Arrays.setAll(fadeHighs, i -> new Vector3f());
    }

    /** Whether this GPU can capture and read the volumes: what it cannot is lit by the light probes alone. */
    public static boolean supported(EnumSet<Caps> caps) {
        return VolumeCapture.supported(caps);
    }

    /** Lights the world within {@code volume} from it, from the next frame. */
    public void add(IrradianceVolume volume) {
        fixed.add(volume);
    }

    /** Stops lighting from {@code volume} and gives back its GPU memory. */
    public void remove(IrradianceVolume volume) {
        if (fixed.remove(volume)) {
            released.add(volume);
        }
    }

    /** Turns the clipmap round the eye on or off: what the fixed volumes leave out of doors. */
    public void outdoors(boolean on) {
        outdoors = on;
        if (!on) {
            released.addAll(cascades);
            cascades.clear();
        }
    }

    /** The rooms the sun never reaches: see {@link VolumeCapture#sunless}. In place of those before. */
    public void sunless(List<Vector3f[]> boxes) {
        sunless = List.copyOf(boxes);
        captures.values().forEach(capture -> capture.sunless(sunless));
    }

    /** The picture then shows only the volumes' diffuse light, as a white surface would have it: to see what they hold. */
    public VolumeLighting showLightOnly() {
        showLightOnly = true;
        return this;
    }

    /**
     * The view was set down elsewhere at once (a teleport, a door to another place): the light round the new eye is captured
     * at {@link VolumeSchedule#BURST} a frame till it has settled, {@link #BURST_FRAMES} at most, so that it does not go on
     * moving for seconds after the player arrives.
     */
    public void jumped() {
        burst = BURST_FRAMES;
    }

    /** How long the last frame took to plan and give the commands of its captures, on the CPU. */
    public float refreshMillis() {
        return refreshMillis;
    }

    /** How many probes the last frame captured. */
    public int refreshed() {
        return refreshed;
    }

    @Override
    public void initialize(RenderManager rm, ViewPort vp) {
        renderManager = rm;
        viewPort = vp;
        blend = new Material(assets, "Common/MatDefs/Duke/VolumeBlend.j3md");
        blend.getAdditionalRenderState().setDepthTest(false);
        blend.getAdditionalRenderState().setDepthWrite(false);
        blendQuad.setWidth(1f);
        blendQuad.setHeight(1f);
        blendQuad.setMaterial(blend);
        blendQuad.updateGeometricState();
        var stale = new Material(assets, "Common/MatDefs/Duke/VolumeStale.j3md");
        stale.getAdditionalRenderState().setDepthTest(false);
        stale.getAdditionalRenderState().setDepthWrite(false);
        stale.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Modulate);
        staleQuad.setWidth(1f);
        staleQuad.setHeight(1f);
        staleQuad.setMaterial(stale);
        staleQuad.updateGeometricState();
    }

    @Override
    public void reshape(ViewPort vp, int w, int h) {
    }

    @Override
    public boolean isInitialized() {
        return viewPort != null;
    }

    @Override
    public void preFrame(float tpf) {
        camera = null;
        releaseDropped();
        var eye = viewPort.getCamera().getLocation();
        if (outdoors && cascades.isEmpty()) {
            cascades.add(IrradianceVolume.cascade(eye, NEAR_SPACING, CASCADE_COUNTS, IrradianceVolume.FINE_FACE));
            cascades.add(IrradianceVolume.cascade(eye, FAR_SPACING, CASCADE_COUNTS, IrradianceVolume.COARSE_FACE));
        }
        var volumes = new ArrayList<IrradianceVolume>(fixed);
        volumes.addAll(cascades);
        if (volumes.isEmpty()) {
            return;
        }
        long start = System.nanoTime();
        if (lightJumped()) {
            volumes.forEach(volume -> volume.schedule().relight());
            stale(volumes);
        }
        for (var cascade : cascades) {
            var fresh = cascade.follow(eye);
            if (!fresh.isEmpty()) {
                for (var atlas : cascade.atlases()) {
                    captureOf(cascade).clear(cascade.grid(), atlas, fresh);
                }
            }
        }
        var schedules = volumes.stream().map(IrradianceVolume::schedule).toList();
        int budget = budget(schedules, eye);
        boolean bursting = budget > VolumeSchedule.BUDGET;
        var plan = VolumeSchedule.plan(schedules, eye, budget, frame, bursting);
        refreshed = 0;
        for (int v = 0; v < volumes.size(); v++) {
            var probes = plan.get(v);
            if (!probes.isEmpty()) {
                var volume = volumes.get(v);
                captureOf(volume).capture(volume.grid(), volume.atlas(), probes);
                refreshed += probes.size();
            }
        }
        show(volumes, 1f - FastMath.exp(-tpf / (bursting ? BURST_SETTLE_SECONDS : SETTLE_SECONDS)));
        refreshMillis = (System.nanoTime() - start) / 1e6f;
        if (++frame % LOG_EVERY == 0 && LOG.isLoggable(Level.FINE)) {
            LOG.fine(String.format("%d probes refreshed in %.3f ms (CPU), %d volumes, %d probes waiting", refreshed,
                    refreshMillis, volumes.size(), volumes.stream().mapToInt(v -> v.schedule().waiting()).sum()));
        }
        chooseRead(volumes, eye);
        camera = viewPort.getCamera();
        renderManager.setIrradianceVolumes(this);
    }

    /**
     * This frame's capture budget: {@link VolumeSchedule#BURST} in the {@link #BURST_FRAMES} after {@link #jumped} while the
     * light round {@code eye} has not {@link VolumeSchedule#settled}; a volume the game adds as the player arrives (a
     * building's inside streamed in) is settled in it too.
     */
    int budget(List<VolumeSchedule> schedules, Vector3f eye) {
        if (burst == 0) {
            return VolumeSchedule.BUDGET;
        }
        burst--;
        return VolumeSchedule.settled(schedules, eye) ? VolumeSchedule.BUDGET : VolumeSchedule.BURST;
    }

    /**
     * Whether the sun ({@link VolumeCapture#sunOf}) or the root's ambient light changed by more since the last frame than a
     * day's run moves them in one: what the probes hold is another hour's.
     */
    private boolean lightJumped() {
        var sun = VolumeCapture.sunOf(scene);
        var way = sun == null ? new Vector3f() : sun.getDirection().normalize();
        var colour = sun == null ? ColorRGBA.Black : sun.getColor();
        var sky = new ColorRGBA(0f, 0f, 0f, 1f);
        for (var light : scene.getLocalLightList()) {
            if (light instanceof AmbientLight ambient && ambient.isEnabled()) {
                sky.addLocal(ambient.getColor());
            }
        }
        boolean jumped = sunWay != null && (way.dot(sunWay) < SUN_JUMP || apart(colour, sunColour) || apart(sky, skyColour));
        sunWay = way;
        sunColour.set(colour);
        skyColour.set(sky);
        return jumped;
    }

    /** Whether a channel of {@code a} and {@code b} differs by more than {@link #COLOUR_JUMP} of the brighter's brightest. */
    static boolean apart(ColorRGBA a, ColorRGBA b) {
        float brightest = Math.max(0.01f, Math.max(Math.max(Math.max(a.r, a.g), a.b), Math.max(Math.max(b.r, b.g), b.b)));
        return Math.max(Math.abs(a.r - b.r), Math.max(Math.abs(a.g - b.g), Math.abs(a.b - b.b))) > COLOUR_JUMP * brightest;
    }

    /**
     * Marks every probe of {@code volumes} captured under another light in the captures' atlas: the next captures take no
     * bounce from it, as from a probe not captured yet, so that the light they settle at is the same whatever hour the
     * volume held before. What the picture shows keeps it till each is captured again.
     */
    private void stale(List<IrradianceVolume> volumes) {
        var renderer = renderManager.getRenderer();
        var previousBuffer = renderer.getCurrentFrameBuffer();
        var previousCamera = renderManager.getCurrentCamera();
        for (var volume : volumes) {
            var atlas = volume.atlas();
            renderer.setFrameBuffer(atlas);
            renderer.setViewPort(0, 0, atlas.getWidth(), atlas.getHeight());
            renderer.setClipRect(0, 0, atlas.getWidth(), atlas.getHeight());
            renderManager.renderGeometry(staleQuad);
        }
        renderer.setFrameBuffer(previousBuffer);
        if (previousCamera != null) {
            renderManager.setCamera(previousCamera, false);
        } else {
            renderer.clearClipRect();
        }
    }

    /** Moves each volume's shown light {@code rate} of the way to what its captures hold. */
    private void show(List<IrradianceVolume> volumes, float rate) {
        var renderer = renderManager.getRenderer();
        var previousBuffer = renderer.getCurrentFrameBuffer();
        var previousCamera = renderManager.getCurrentCamera();
        blend.setFloat("Rate", rate);
        for (var volume : volumes) {
            blend.setTexture("Target", volume.atlas().getColorTarget().getTexture());
            blend.setTexture("Shown", volume.shown().getColorTarget().getTexture());
            var next = volume.next();
            renderer.setFrameBuffer(next);
            renderer.setViewPort(0, 0, next.getWidth(), next.getHeight());
            renderer.setClipRect(0, 0, next.getWidth(), next.getHeight());
            renderManager.renderGeometry(blendQuad);
            volume.turn();
        }
        renderer.setFrameBuffer(previousBuffer);
        if (previousCamera != null) {
            renderManager.setCamera(previousCamera, false);
        } else {
            renderer.clearClipRect();
        }
    }

    /** The volumes the pixels read, finest first: the {@link #MOST_READ} nearest the eye. */
    private void chooseRead(List<IrradianceVolume> volumes, Vector3f eye) {
        read.clear();
        volumes.stream().sorted(Comparator.comparingDouble((IrradianceVolume v) -> distance(v.grid(), eye))
                        .thenComparingDouble(v -> v.grid().spacing()))
                .limit(MOST_READ).sorted(Comparator.comparingDouble(v -> v.grid().spacing())).forEach(read::add);
        for (int v = 0; v < read.size(); v++) {
            var grid = read.get(v).grid();
            grids[v].set(grid.origin().x, grid.origin().y, grid.origin().z, grid.spacing());
            counts[v].set(grid.counts()[0], grid.counts()[1], grid.counts()[2]);
            firsts[v].set(grid.first()[0], grid.first()[1], grid.first()[2]);
            fadeBox(grid, cascades.contains(read.get(v)) ? eye : null, fadeLows[v], fadeHighs[v]);
        }
    }

    /**
     * The box, in {@code grid}'s cells, its volume lights fully (the shader's {@code volumeFade}, which falls to nothing a
     * cell past it): one cell in from the lattice's edge for a fixed volume; for a cascade round {@code eye}, centred on the
     * eye and as far out as the cascade's first cell can lag it, so that it moves with the eye, not a cell at a time.
     */
    static void fadeBox(VolumeGrid grid, Vector3f eye, Vector3f low, Vector3f high) {
        var counts = grid.counts();
        if (eye == null) {
            low.set(1f, 1f, 1f);
            high.set(counts[0] - 2f, counts[1] - 2f, counts[2] - 2f);
            return;
        }
        var at = eye.subtract(grid.origin()).divideLocal(grid.spacing());
        // The eye stands within [n/2, n/2 + 1) cells of the origin: n/2 - 3 either side keeps the box and its fading cell
        // where every point has its eight probes.
        low.set(at.x - (counts[0] / 2 - 3), at.y - (counts[1] / 2 - 3), at.z - (counts[2] / 2 - 3));
        high.set(at.x + (counts[0] / 2 - 3), at.y + (counts[1] / 2 - 3), at.z + (counts[2] / 2 - 3));
    }

    /** How far {@code eye} is from the box the lattice spans: 0 within it. */
    static float distance(VolumeGrid grid, Vector3f eye) {
        var low = grid.origin();
        var high = grid.probe(grid.counts()[0] - 1, grid.counts()[1] - 1, grid.counts()[2] - 1);
        float dx = Math.max(0f, Math.max(low.x - eye.x, eye.x - high.x));
        float dy = Math.max(0f, Math.max(low.y - eye.y, eye.y - high.y));
        float dz = Math.max(0f, Math.max(low.z - eye.z, eye.z - high.z));
        return dx * dx + dy * dy + dz * dz;
    }

    private VolumeCapture captureOf(IrradianceVolume volume) {
        // One a volume: the sun's map is over the volume's box and would be drawn again at every change of volume.
        return captures.computeIfAbsent(volume, v -> {
            var capture = new VolumeCapture(assets, renderManager, scene, v.faceSize());
            capture.sunless(sunless);
            return capture;
        });
    }

    private void releaseDropped() {
        for (var volume : released) {
            var capture = captures.remove(volume);
            if (capture != null) {
                capture.release();
            }
            volume.release();
        }
        released.clear();
    }

    @Override
    public void postQueue(RenderQueue rq) {
        var eye = viewPort.getCamera();
        boolean trusted = !eye.isParallelProjection() && !solidTranslucent(rq.getList(RenderQueue.Bucket.Translucent)) && depth() != null;
        nearFar.set(eye.getFrustumNear(), trusted ? eye.getFrustumFar() : 0f);
    }

    /**
     * Whether the Translucent bucket holds water: a solid the scene buffers draw into their depth (SceneBuffers.prepare) but
     * the picture draws over itself later, so that what is under it is seen, not covered.
     */
    private static boolean solidTranslucent(GeometryList list) {
        for (int i = 0; i < list.size(); i++) {
            var state = list.get(i).getMaterial().getAdditionalRenderState();
            if (state.getBlendMode() == RenderState.BlendMode.Off && state.isDepthWrite()) {
                return true;
            }
        }
        return false;
    }

    /** The view's scene depth, where some filter has asked for the scene buffers. */
    private Texture2D depth() {
        for (var processor : viewPort.getProcessors()) {
            if (processor instanceof SceneBuffers buffers) {
                return buffers.depth();
            }
        }
        return null;
    }

    @Override
    public void postFrame(FrameBuffer out) {
    }

    @Override
    public void cleanup() {
        if (renderManager != null && renderManager.getIrradianceVolumes() == this) {
            renderManager.setIrradianceVolumes(null);
        }
        released.addAll(fixed);
        released.addAll(cascades);
        fixed.clear();
        cascades.clear();
        releaseDropped();
        read.clear();
        camera = null;
        viewPort = null;
    }

    @Override
    public void setProfiler(AppProfiler profiler) {
    }

    @Override
    public boolean drawsFor(Camera camera) {
        return camera != null && camera == this.camera && !read.isEmpty();
    }

    @Override
    public int bind(Renderer renderer, Shader shader, int unit) {
        var depth = nearFar.y > 0f ? depth() : null;
        try {
            for (int v = 0; v < read.size(); v++) {
                renderer.setTexture(unit + v, read.get(v).shown().getColorTarget().getTexture());
            }
            if (depth != null) {
                renderer.setTexture(unit + read.size(), depth);
            }
        } catch (TextureUnitException e) {
            throw new IllegalStateException("no texture units left for the irradiance volumes from " + unit, e);
        }
        for (int v = 0; v < MOST_READ; v++) {
            // A slot not read points at the first atlas: two samplers of different kinds on one unit would not draw.
            shader.getUniform(ATLASES[v]).setValue(VarType.Int, unit + (v < read.size() ? v : 0));
        }
        shader.getUniform("g_VolumeCount").setValue(VarType.Int, read.size());
        shader.getUniform("g_VolumeGrid").setValue(VarType.Vector4Array, grids);
        shader.getUniform("g_VolumeCounts").setValue(VarType.Vector3Array, counts);
        shader.getUniform("g_VolumeFirst").setValue(VarType.Vector3Array, firsts);
        shader.getUniform("g_VolumeFadeLow").setValue(VarType.Vector3Array, fadeLows);
        shader.getUniform("g_VolumeFadeHigh").setValue(VarType.Vector3Array, fadeHighs);
        shader.getUniform("g_VolumeShow").setValue(VarType.Boolean, showLightOnly);
        shader.getUniform("g_VolumeNearFar").setValue(VarType.Vector2, depth != null ? nearFar : Vector2f.ZERO);
        // Unbound, it points at the first atlas, a sampler of the same kind.
        shader.getUniform("g_VolumeDepth").setValue(VarType.Int, unit + (depth != null ? read.size() : 0));
        return unit + read.size() + (depth != null ? 1 : 0);
    }
}
