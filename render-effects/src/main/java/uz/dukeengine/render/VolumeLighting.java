package uz.dukeengine.render;

import com.jme3.asset.AssetManager;
import com.jme3.light.IrradianceVolumes;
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
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Node;
import com.jme3.shader.Shader;
import com.jme3.shader.VarType;
import com.jme3.texture.FrameBuffer;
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
    private final List<IrradianceVolume> released = new ArrayList<>();
    private List<Vector3f[]> sunless = List.of();
    private boolean outdoors;
    private boolean showLightOnly;
    private RenderManager renderManager;
    private ViewPort viewPort;
    private Camera camera;
    private int frame;
    private int refreshed;
    private float refreshMillis;

    /** Lights what {@code scene} holds, capturing it as {@code PBRLighting} and its lights draw it. */
    public VolumeLighting(AssetManager assets, Node scene) {
        this.assets = assets;
        this.scene = scene;
        Arrays.setAll(grids, i -> new Vector4f());
        Arrays.setAll(counts, i -> new Vector3f());
        Arrays.setAll(firsts, i -> new Vector3f());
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
        for (var cascade : cascades) {
            var fresh = cascade.follow(eye);
            if (!fresh.isEmpty()) {
                captureOf(cascade).clear(cascade.grid(), cascade.atlas(), fresh);
            }
        }
        var plan = VolumeSchedule.plan(volumes.stream().map(IrradianceVolume::schedule).toList(), eye, VolumeSchedule.BUDGET, frame);
        refreshed = 0;
        for (int v = 0; v < volumes.size(); v++) {
            var probes = plan.get(v);
            if (!probes.isEmpty()) {
                var volume = volumes.get(v);
                captureOf(volume).capture(volume.grid(), volume.atlas(), probes);
                refreshed += probes.size();
            }
        }
        refreshMillis = (System.nanoTime() - start) / 1e6f;
        if (++frame % LOG_EVERY == 0 && LOG.isLoggable(Level.FINE)) {
            LOG.fine(String.format("%d probes refreshed in %.3f ms (CPU), %d volumes, %d probes waiting", refreshed,
                    refreshMillis, volumes.size(), volumes.stream().mapToInt(v -> v.schedule().waiting()).sum()));
        }
        chooseRead(volumes, eye);
        camera = viewPort.getCamera();
        renderManager.setIrradianceVolumes(this);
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
        }
    }

    /** How far {@code eye} is from the box the lattice spans: 0 within it. */
    private static float distance(VolumeGrid grid, Vector3f eye) {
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
        try {
            for (int v = 0; v < read.size(); v++) {
                renderer.setTexture(unit + v, read.get(v).atlas().getColorTarget().getTexture());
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
        shader.getUniform("g_VolumeShow").setValue(VarType.Boolean, showLightOnly);
        return unit + read.size();
    }
}
