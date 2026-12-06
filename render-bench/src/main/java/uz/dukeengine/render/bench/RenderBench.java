package uz.dukeengine.render.bench;

import com.jme3.anim.AnimComposer;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.ScreenshotAppState;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.bounding.BoundingBox;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.light.LightProbe;
import com.jme3.light.PointLight;
import com.jme3.light.SpotLight;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.post.FilterPostProcessor;
import com.jme3.post.filters.BloomFilter;
import com.jme3.renderer.Camera;
import com.jme3.post.SceneProcessor;
import com.jme3.profile.AppProfiler;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.instancing.InstancedNode;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Quad;
import com.jme3.scene.shape.Sphere;
import com.jme3.system.AppSettings;
import com.jme3.system.JmeContext;
import com.jme3.texture.FrameBuffer;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.jme3.util.mikktspace.MikktspaceTangentGenerator;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import uz.dukeengine.render.AntiAliasing;
import uz.dukeengine.render.Atmosphere;
import uz.dukeengine.render.AcesToneMap;
import uz.dukeengine.render.AtmosphereSky;
import uz.dukeengine.render.AutoInstancing;
import uz.dukeengine.render.AutoLod;
import uz.dukeengine.render.OcclusionCulling;
import uz.dukeengine.render.Quality;
import uz.dukeengine.render.ClusteredLights;
import uz.dukeengine.render.IrradianceVolume;
import uz.dukeengine.render.VolumeLighting;
import uz.dukeengine.render.GtaoFilter;
import uz.dukeengine.render.HeightFogFilter;
import uz.dukeengine.render.Lens;
import uz.dukeengine.render.RoomProbes;
import uz.dukeengine.render.LocalShadowFilter;
import uz.dukeengine.render.MipBloomFilter;
import uz.dukeengine.render.PictureChain;
import uz.dukeengine.render.PictureSettings;
import uz.dukeengine.render.SceneBuffers;
import uz.dukeengine.render.SsrFilter;
import uz.dukeengine.render.SkyProbe;
import uz.dukeengine.render.SsgiFilter;
import uz.dukeengine.render.SunShadowFilter;
import uz.dukeengine.render.VolumeCapture;
import uz.dukeengine.render.VolumeGrid;
import uz.dukeengine.render.ShL1;
import uz.dukeengine.render.Water;

/**
 * Draws one fixed scene, measures its frames, saves a picture and quits, so a change to the renderer can be seen and
 * priced. Args: scene (workshop, materials, materials-plus, bleed, interior, outdoor, night, buffers, water, furnace, white-room (a closed white room and one lamp),
 * axes (a white cube in the dark, lit from below, behind and the left by the sun)), what to leave out or add ("full", or joined by
 * commas: room-probe (the interior's room, or a box over the balls of materials, as a box probe baked from its middle: parallax reflections of its walls, its own diffuse light; the workshop has one unless no-probe), enclosed (that room baked without the sky's probe), relight (the room baked again five times in the warmup, each bake's milliseconds on a PROBE line; {@code -Dbench.panel=<n>} sets the workshop's panels' brightness) show-ssgi (the bounce of screen space global illumination alone, through the rest of the chain), no-ssgi, the scene bleed (a red wall and a white strip of floor before it) and show-probe-left (what the picture holds with the probes' specular taken out: 0 where SSR's probes are PBRLighting's), no-ao, no-bloom, no-aa, fxaa, taa (the edges' smoothing; else the default of FULL), no-pcss, no-contact, no-shadows, no-local-shadows, local-&lt;n&gt; (how many local lights have a shadow), lamp (one lamp over any scene); no-clusters (the spot and point lights a pass each, the fork's way, not from clusters in one), lights-&lt;n&gt; (n small coloured lamps going round: over the field in the night instead of its torches, through the room in the interior beside its lamps) and show-clusters (how many lights each cluster has, over the picture); feet, which looks at the outdoor units' feet from close by; buffers, which draws the scene buffers for nothing to read, to price them; show-normals,
 * show-depth, show-roughness, show-velocity, which show one instead of the picture; show-ao, which shows the ambient
 * occlusion alone, and ao-radius-&lt;m&gt;, which sets its reach in world units; show-bloom, which shows the bloom alone; auto-exposure, which lets the eye adapt, and walk, which (with it) goes from a
 * dark view to a bright one and back, logging what the eye holds (EYE lines) and shooting at the cuts; fog (height fog and the
 * sun's shafts), fog-&lt;density&gt; (its density at height 0, per metre) and no-shafts; no-ssr, show-ssr (how much of the reflection the screen gives, alone) and wet (the floor of materials and outdoor made glossy); move-camera, move-units, fast (them at up to 25 times the speed, to and fro);
 * quality-low, quality-medium, quality-high, quality-epic (that step of Quality as the base the other words change);
 * dof and focus-&lt;m&gt; (a lens in focus, on the thing each scene is about or that far away), motion-blur (the shutter half open: with move-camera or move-units), lut-&lt;name&gt; (a grade
 * from Common/Luts), vignette, and cinematic, which is all four; head and parallax (materials-plus from close to the bust, or low over the brick floor) no-layers (its balls and bricks without the coat, sheen, scatter and height map, to price them) and fill (with coat, cloth, skin, bricks, pom or all: 16 layers of one material over every pixel, for the cost of a layer per pixel; run it with the chain left out);
 * {@code hour-<h>}, which turns the atmosphere on with the sun where a made-up summer day has it at that hour, 6 and 18
 * being just over the horizon; sky-view, which looks toward the sun from near the ground, and shaft-view, which does so from behind the scene, so that what stands in it breaks the light; move-sun, which lets the sun
 * walk 0.15 degrees a frame and so prices the sky made anew); volume (in bleed, white-room or axes: an irradiance volume over the
 * scene captured whole a few times, each a bounce more, its probes read back on VOLUME lines with what a probe costs, and the bench ends);
 * gi-volume (workshop, interior, bleed: a fixed irradiance volume over the room or the strip, outdoor: the clipmap round the eye; SSGI off, the
 * volumes refreshed a few probes a frame as a game has them, over a warmup long enough to capture each probe about twice; the refresh's
 * cost a frame on a VOLUME line) and show-gi (the same, the picture the volumes' diffuse light alone through the rest of the chain); in the scene water, a lake with a sloping bottom, boxes about 0.6, 3.4 and 5 metres down, a pier, a pillar and a buoy, the words low (the camera at the water's level, looking across), glint (the same with the sun low over the far shore), over (the camera over the lake, which fills most of the picture, for pricing), pair (the waves still, and a second shot a frame after the first, to tell what flickers), shore, prop (close on a pillar and its reflection) and no-water (the lake with no water over it, to price it), output folder. {@code -Dbench.models=<folder>} dresses the scenes
 * in real models ({@code <folder>/<name>/out/<name>.glb}); without it they are made of boxes. With an atmosphere the
 * CSV line has two more columns: the last sky's painting (off the frame) and probe baking (on it), in milliseconds.
 * {@code -Dbench.hidden=true} draws with no window shown (an off-screen surface), so that it runs, and writes its picture, while the screen is locked.
 */
public final class RenderBench extends SimpleApplication {

    private static final int WARMUP = 120;
    /** The warmup with gi-volume: the volumes' probes captured about twice at the frame's budget before the measured frames. */
    private static final int GI_WARMUP = 1200;
    private static final int MEASURED = 240;
    /** The density of the fog at height 0 that the word {@code fog} asks for: a light morning haze, 5% of the light through 750 metres. */
    private static final float FOG = 0.004f;
    /** The share of a frame the shutter is open for the word {@code motion-blur}: the film's 180 degrees. */
    private static final float SHUTTER = 0.5f;
    /** The strength of the vignette of the word {@code vignette}. */
    private static final float VIGNETTE = 0.4f;
    /** The scenes {@link #giVolumes} lays volumes over. */
    private static final List<String> VOLUME_SCENES = List.of("workshop", "interior", "bleed", "outdoor");
    /** The white room's albedo. */
    private static final float WHITE_ROOM = 0.8f;

    private final String scene;
    private final String label;
    private PictureSettings picture;
    private final Path out;
    private final String models = System.getProperty("bench.models");
    private final Map<String, Spatial> loaded = new HashMap<>();
    private final List<Float> frames = new ArrayList<>();
    private final Vector3f sunDirection = new Vector3f();
    private final List<String> asked;
    private final DirectionalLight sunLight = new DirectionalLight();
    private final DirectionalLight shadowLight = new DirectionalLight();
    private ColorRGBA sunAbove;
    private ColorRGBA fill;
    private ColorRGBA ambientNow;
    private HeightFogFilter fog;
    private LocalShadowFilter localFilter;
    private ClusteredLights clusters;
    private final List<PointLight> swarm = new ArrayList<>();
    private final List<Vector3f> swarmAt = new ArrayList<>();
    private double sortMillis;
    private float circle;
    private SunShadowFilter shadowsFilter;
    private AtmosphereSky atmosphere;
    private float hour;
    private final List<Spatial> movers = new ArrayList<>();
    private Texture2D noise;
    private ScreenshotAppState shots;
    private int frame;
    private AcesToneMap tone;
    private Geometry dark;
    private float clock;
    private float lastLogged;
    private int walkStep;
    private Water.Waves waves;
    private int[] timers;
    private long submitted;
    private final List<Double> submits = new ArrayList<>();
    private final List<Double> gpus = new ArrayList<>();
    private final List<Integer> calls = new ArrayList<>();
    private final List<Integer> drawnTriangles = new ArrayList<>();
    private OcclusionCulling occlusion;
    private RoomProbes rooms;
    private final int warmup;
    private VolumeLighting volumes;
    private int[] refreshTimers;
    private int frameTimer = -1;
    private final List<Double> refreshGpus = new ArrayList<>();
    private final List<Double> refreshCpus = new ArrayList<>();
    private final List<Integer> refreshed = new ArrayList<>();
    private final List<Double> relights = new ArrayList<>();

    private RenderBench(String scene, String label, Path out) {
        this.scene = scene;
        this.label = label;
        this.picture = settings(scene, label);
        this.asked = words(label);
        this.out = out;
        this.warmup = picture.irradianceVolume() ? GI_WARMUP : WARMUP;
    }

    public static void main(String[] args) throws IOException {
        var out = Path.of(args[2]);
        Files.createDirectories(out);
        var settings = new AppSettings(true);
        settings.setResolution(1920, 1080);
        settings.setVSync(false);
        settings.setFrameRate(-1);
        settings.setSamples(0);
        settings.setGammaCorrection(true);
        settings.setTitle("render-bench");
        var app = new RenderBench(args[0], args[1], out);
        app.setSettings(settings);
        app.setShowSettings(false);
        app.setPauseOnLostFocus(false);
        // -Dbench.hidden=true: no window, as the game's -Dduke.hidden.
        app.start(Boolean.getBoolean("bench.hidden") ? JmeContext.Type.OffscreenSurface : JmeContext.Type.Display);
    }

    /** Whether the words ask for irradiance volumes: gi-volume, or show-gi which shows their light. */
    static boolean giVolume(List<String> words) {
        return words.contains("gi-volume") || words.contains("show-gi");
    }

    /**
     * Whether the picture has irradiance volumes: the words gi-volume and show-gi ask, and so does a quality step that has them
     * (High, Epic) in a scene that has a place for them (see {@link #giVolumes}). The other words stay as they were priced,
     * without them: {@link PictureSettings#FULL} has them on, and a game gives the volumes, which the bench does by scene.
     */
    private static boolean volumes(String scene, List<String> words, PictureSettings base) {
        boolean quality = words.stream().anyMatch(word -> word.startsWith("quality-"));
        return giVolume(words) || quality && base.irradianceVolume() && VOLUME_SCENES.contains(scene);
    }

    /** The words of a label, {@code cinematic} (a lens in focus, a shutter, the warm grade and a vignette) spelled out. */
    static List<String> words(String label) {
        var words = new ArrayList<>(List.of(label.split(",")));
        if (words.remove("cinematic")) {
            words.addAll(List.of("dof", "motion-blur", "lut-warm-teal", "vignette"));
        }
        return words;
    }

    static PictureSettings settings(String scene, String label) {
        var left = words(label);
        // quality-<low|medium|high|epic>: that step of Quality instead of FULL, what the other words change.
        var full = left.stream().filter(word -> word.startsWith("quality-")).map(word -> Quality.valueOf(word.substring(8).toUpperCase(Locale.ROOT)).settings())
                .findFirst().orElse(PictureSettings.FULL);
        float fogDensity = left.stream().filter(word -> word.startsWith("fog-")).map(word -> Float.valueOf(word.substring(4)))
                .findFirst().orElse(left.contains("fog") ? FOG : full.fogDensity());
        return new PictureSettings(full.ambientOcclusion() && !left.contains("no-ao"),
                full.bloom() && !left.contains("no-bloom"), antiAliasing(left, full.antiAliasing()), full.exposure(),
                hourOf(left) != null, full.softShadows() && !left.contains("no-pcss"),
                full.contactShadows() && !left.contains("no-contact"), localBudget(left, full.localShadows()),
                left.stream().filter(word -> word.startsWith("ao-radius-")).map(word -> Float.valueOf(word.substring(10)))
                        .findFirst().orElse(full.occlusionRadius()),
                left.contains("auto-exposure") || left.contains("walk"), fogDensity, full.fogFalloff(),
                full.shafts() && !left.contains("no-shafts"), full.reflections() && !left.contains("no-ssr"),
                lens(scene, left), left.stream().filter(word -> word.startsWith("lut-")).map(word -> "Common/Luts/" + word.substring(4) + ".png")
                        .findFirst().orElse(null), left.contains("vignette") ? VIGNETTE : 0f, full.clusteredLights() && !left.contains("no-clusters"),
                full.screenSpaceGi() && !left.contains("no-ssgi"), volumes(scene, left, full), scene.equals("water") && !left.contains("no-water"),
                full.autoInstancing() && !left.contains("no-instancing"), full.autoLod() && !left.contains("no-lod"), full.occlusionCulling() && !left.contains("no-occlusion"),
                full.occlusionResolution());
    }

    /**
     * The words {@code dof} (an 85 mm f/1.2 lens in the interior, a 600 mm f/1.0 in the scenes that are tens of metres across), {@code focus-<m>} (its
     * distance; without it the focus is put on the thing each scene is about, see {@link #focusOn}) and {@code motion-blur}.
     */
    static Lens lens(String scene, List<String> words) {
        var lens = Lens.OFF;
        var focus = words.stream().filter(word -> word.startsWith("focus-")).map(word -> Float.valueOf(word.substring(6))).findFirst();
        if (words.contains("dof") || focus.isPresent()) {
            lens = new Lens(focus.orElse(5f), scene.equals("interior") ? 1.2f : 1.0f, scene.equals("interior") ? 85f : 600f, 0f);
        }
        return words.contains("motion-blur") ? lens.withShutter(SHUTTER) : lens;
    }

    /** The word {@code no-aa}, {@code fxaa} or {@code taa}, or the default. */
    static AntiAliasing antiAliasing(List<String> words, AntiAliasing fallback) {
        if (words.contains("no-aa")) {
            return AntiAliasing.NONE;
        }
        return words.contains("fxaa") ? AntiAliasing.FXAA : words.contains("taa") ? AntiAliasing.TAA : fallback;
    }

    /** How many local lights may have a shadow: {@code no-local-shadows} none, {@code local-<n>} that many, else the default. */
    static int localBudget(List<String> words, int fallback) {
        if (words.contains("no-local-shadows")) {
            return 0;
        }
        return words.stream().filter(word -> word.startsWith("local-")).map(word -> Integer.valueOf(word.substring(6)))
                .findFirst().orElse(fallback);
    }

    /** The hour a {@code hour-<h>} word asks for, or null. */
    static Float hourOf(List<String> words) {
        return words.stream().filter(word -> word.startsWith("hour-")).map(word -> Float.valueOf(word.substring(5)))
                .findFirst().orElse(null);
    }

    /** Toward the sun at {@code hour} of a made-up summer day: 71 degrees up at noon, 8 over the horizon at 6 and 18. */
    static Vector3f sunAt(float hour) {
        float turn = (hour - 6f) / 12f * FastMath.PI;
        return new Vector3f(FastMath.cos(turn), FastMath.sin(turn) * 0.9f + 0.15f, 0.35f).normalizeLocal();
    }

    @Override
    public void simpleInitApp() {
        setDisplayStatView(false);
        setDisplayFps(false);
        flyCam.setEnabled(false);
        if (models != null) {
            assetManager.registerLocator(models, FileLocator.class);
        }
        if (scene.equals("furnace")) {
            furnace();
            return;
        }
        var world = new Node("world");
        var sun = ColorRGBA.White;
        var ambient = new ColorRGBA(0.5f, 0.55f, 0.65f, 1f);
        switch (scene) {
            case "materials" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2f);
                materials(world);
            }
            case "materials-plus" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2f);
                if (asked.contains("fill")) {
                    fill(world);
                } else {
                    materialsPlus(world);
                }
            }
            case "interior" -> {
                sunDirection.set(-0.3f, -0.33f, -0.9f);
                sun = new ColorRGBA(1f, 0.93f, 0.82f, 1f).mult(1.5f);
                interior(world);
                lightsAsked().ifPresent(n -> swarm(n, new Vector3f(0f, 0.1f, 0f), new Vector3f(13f, 3f, 9.6f), 1.5f));
            }
            case "bleed" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2f);
                bleed(world);
            }
            case "outdoor" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2.4f);
                outdoor(world);
            }
            case "water" -> {
                // With glint the sun stands low over the far shore, so that the camera looks into its path on the water.
                sunDirection.set(asked.contains("glint") ? new Vector3f(-0.15f, -0.3f, 0.94f) : new Vector3f(-0.45f, -0.75f, -0.48f));
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2.4f);
                lake(world);
            }
            case "buffers" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2.4f);
                bufferCases(world);
            }
            case "forest" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2.4f);
                forest(world);
            }
            case "town" -> {
                sunDirection.set(-0.45f, -0.75f, -0.48f);
                sun = new ColorRGBA(1f, 0.95f, 0.88f, 1f).mult(2.4f);
                forest(world);
                town(world);
            }
            case "workshop" -> {
                // Indoors: no sun, the dim ambient DUKE-ROMCHI keeps (its Sunlight's 0.25 of 0xFFF4E6), the room lit by its lamps.
                sunDirection.set(0f, -1f, 0f);
                sun = ColorRGBA.Black;
                ambient = new ColorRGBA(0.25f, 0.239f, 0.226f, 1f);
                workshop(world);
            }
            case "white-room" -> {
                // Closed: no sun and no sky reach in, one lamp lights it.
                sunDirection.set(0f, -1f, 0f);
                sun = ColorRGBA.Black;
                ambient = ColorRGBA.Black;
                whiteRoom(world);
            }
            case "axes" -> {
                // The sun's light goes toward +x, +y and +z: the cube's -X, -Y and -Z faces are lit, the sky is black.
                sunDirection.set(1f, 1f, 1f);
                ambient = ColorRGBA.Black;
                axes(world);
            }
            case "night" -> {
                sunDirection.set(0.3f, -0.8f, 0.4f);
                sun = new ColorRGBA(0.45f, 0.55f, 0.8f, 1f).mult(0.12f);
                ambient = new ColorRGBA(0.03f, 0.04f, 0.08f, 1f);
                outdoor(world);
                var many = lightsAsked();
                if (many.isPresent()) {
                    swarm(many.get(), new Vector3f(0f, 1.1f, 3f), new Vector3f(44f, 1f, 42f), 4f);
                } else {
                    torches();
                }
            }
            default -> throw new IllegalArgumentException("no scene called " + scene);
        }
        var atHour = hourOf(asked);
        if (atHour != null) {
            sun = ColorRGBA.White.mult(sun.r); // above the air the sun is white
            hour = atHour;
            sunDirection.set(sunAt(hour).negateLocal());
        }
        sunDirection.normalizeLocal();
        // What lights a surface but the local lights: the ambient, and the sun at about half its strength.
        fill = ambient.add(sun.mult(0.5f));
        if (asked.contains("lamp")) {
            // One lamp over any scene, for the casters of that scene to throw a shadow from (the buffers scene has instanced ones).
            rootNode.addLight(new PointLight(new Vector3f(-3f, 6f, 7f), new ColorRGBA(1f, 0.7f, 0.4f, 1f).mult(14f), 22f));
        }
        world.setShadowMode(ShadowMode.CastAndReceive);
        if (legacy()) {
            legacy(world);
            rootNode.addLight(new AmbientLight(ambient));
        }
        rootNode.attachChild(world);
        sunAbove = sun;
        var toSun = sunDirection.negate();
        if (atHour != null) {
            atmosphere = new AtmosphereSky(assetManager, renderManager, rootNode);
            atmosphere.follow(toSun, sun);
            rootNode.attachChild(atmosphere.sky());
            sunLight.setDirection(sunDirection);
            sunLight.setColor(atTheGround(toSun));
            rootNode.addLight(sunLight);
        } else {
            rootNode.addLight(new DirectionalLight(sunDirection, sun));
            if (!scene.equals("axes")) {
                // The gradient sky has the sun's glow in it, which would light the cube from the dark.
                rootNode.addLight(SkyProbe.bake(assetManager, renderManager, toSun, sun, ambient));
            }
            var sky = SkyProbe.sky(assetManager, toSun, sun, ambient);
            sky.setShadowMode(ShadowMode.Off);
            rootNode.attachChild(sky);
        }
        ambientNow = ambient;
        // The workshop has its room probe unless no-probe (then only the sky probe, what a game's PhysicalLook gives it today); legacy has none.
        boolean workshopProbe = scene.equals("workshop") && !asked.contains("no-probe") && !legacy();
        if (workshopProbe || asked.contains("room-probe") && (scene.equals("interior") || scene.equals("materials"))) {
            // The room's inside: its floor top, its ceiling underside and its walls' inner faces are the box's faces. Over the balls, a box
            // that some of them stand in, some out of and some on the edge of.
            // enclosed: baked without the sky's probe, lit only by the room's own lamps and panels.
            rooms = new RoomProbes(assetManager, renderManager, rootNode);
            boolean enclosed = asked.contains("enclosed");
            if (workshopProbe) {
                rooms.place(new Vector3f(0f, 2f, 0f), new Vector3f(5f, 2f, 3.5f), enclosed);
            } else if (scene.equals("interior")) {
                rooms.place(new Vector3f(0f, 0.2f, 0f), new Vector3f(7f, 1.8f, 5f), enclosed);
            } else {
                rooms.place(new Vector3f(0f, 0f, 0f), new Vector3f(6f, 4f, 3f), enclosed);
            }
            double ms = rooms.update();
            System.out.printf(Locale.ROOT, "PROBE room baked in %.1f ms; %s%n", ms, roomProbeLight());
        }
        if (asked.contains("sky-view") || asked.contains("shaft-view")) {
            lookAtTheSun(toSun, asked.contains("shaft-view") ? world : null);
        }
        filters();
        renderer.getStatistics().setEnabled(true);
        try {
            timers = renderer.generateProfilingTasks(4);
        } catch (RuntimeException e) {
            timers = null;
        }
        shots = new ScreenshotAppState(out.toString().replace('\\', '/') + "/", scene + "_" + label.replace(',', '+'));
        shots.setIsNumbered(false);
        stateManager.attach(shots);
    }

    /** The sun's colour once the air has had its share, which is what the light on the ground has. */
    private ColorRGBA atTheGround(Vector3f toSun) {
        var through = Atmosphere.transmittance(toSun);
        return new ColorRGBA(sunAbove.r * through.r, sunAbove.g * through.g, sunAbove.b * through.b, 1f);
    }

    /**
     * The camera on the ground and turned toward the sun: as high as it stands, up to 25 degrees. From the edge of the
     * scene, or, with {@code throughTheScene}, from behind its middle and with a row of columns for the light to pass through.
     */
    private void lookAtTheSun(Vector3f toSun, Node throughTheScene) {
        var flat = new Vector3f(toSun.x, 0f, toSun.z);
        flat = flat.lengthSquared() < 1e-6f ? new Vector3f(0f, 0f, -1f) : flat.normalizeLocal();
        float pitch = FastMath.clamp(FastMath.asin(toSun.y), 4f * FastMath.DEG_TO_RAD, 25f * FastMath.DEG_TO_RAD);
        cam.setFrustumPerspective(60f, (float) cam.getWidth() / cam.getHeight(), 0.3f, 400f);
        cam.setLocation(throughTheScene != null ? new Vector3f(0f, 2.5f, 3f).subtractLocal(flat.mult(42f)) : new Vector3f(0f, 2.5f, 30f));
        if (throughTheScene != null) {
            colonnade(throughTheScene, flat);
        }
        cam.lookAt(cam.getLocation().add(flat.mult(100f)).add(0f, 100f * FastMath.tan(pitch), 0f), Vector3f.UNIT_Y);
    }

    /**
     * What a white matte surface takes from a baked probe, against the same sky integrated by hand. It says FAIL when
     * they part by more than 10%: three bands of harmonics are a blur, but no further off than that. With an
     * {@code hour-<h>} word the sky is the atmosphere under that hour's sun, which has a far steeper horizon.
     */
    private void furnace() {
        var atHour = hourOf(asked);
        var toSun = atHour != null ? sunAt(atHour) : new Vector3f(0.4f, 0.8f, 0.45f).normalizeLocal();
        var ambient = new ColorRGBA(0.5f, 0.55f, 0.65f, 1f);
        SkyProbe.Sky sky = atHour != null ? new Atmosphere(toSun, ColorRGBA.White.mult(2.4f))
                : SkyProbe.gradient(toSun, ColorRGBA.Black, ambient);
        var probe = SkyProbe.bake(assetManager, renderManager, SkyProbe.paint(sky, 64));
        var sh = probe.getShCoeffs();
        var normals = new Vector3f[] {Vector3f.UNIT_Y, Vector3f.UNIT_Y.negate(), Vector3f.UNIT_X, Vector3f.UNIT_Z.negate()};
        for (var n : normals) {
            float baked = sh[0].x + sh[1].x * n.y + sh[2].x * n.z + sh[3].x * n.x + sh[4].x * n.y * n.x
                    + sh[5].x * n.y * n.z + sh[6].x * (3f * n.z * n.z - 1f) + sh[7].x * n.z * n.x
                    + sh[8].x * (n.x * n.x - n.y * n.y);
            float true_ = irradiance(n, sky);
            boolean fine = Math.abs(baked - true_) <= 0.1f * true_;
            System.out.printf(Locale.ROOT, "RESULT furnace n=%s baked %.3f true %.3f %s%n", n, baked, true_, fine ? "ok" : "FAIL");
        }
        furnaceSpheres(SkyProbe.bake(assetManager, renderManager, SkyProbe.paint(d -> ColorRGBA.White, 64)));
    }

    private final List<Runnable> furnaceReads = new ArrayList<>();

    /**
     * White spheres under a sky of 1 and no other light, drawn into half float targets: what each layer of PBRLighting may
     * take from the base and put back. The plain sphere is the bound, not 1: its diffuse and its specular are not
     * traded against each other, so it reads a little over 1 at the rim already; a layer must not read over it.
     */
    private void furnaceSpheres(LightProbe sky) {
        record Case(String name, Consumer<Material> layer) {}
        var cases = List.of(new Case("plain", m -> {}),
                new Case("coat-0.05", m -> { m.setFloat("ClearCoat", 1f); m.setFloat("ClearCoatRoughness", 0.05f); }),
                // A flat map of its own: the same picture as coat-0.05, which says the map's path (tangents, sampling) works.
                new Case("coat-flat-normal-map", m -> { m.setFloat("ClearCoat", 1f); m.setFloat("ClearCoatRoughness", 0.05f);
                    m.setTexture("ClearCoatNormalMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> new int[] {128, 128, 255})); }),
                new Case("coat-0.5-rough-base", m -> { m.setFloat("Roughness", 0.8f); m.setFloat("ClearCoat", 1f); m.setFloat("ClearCoatRoughness", 0.5f); }),
                new Case("sheen-0.3", m -> { m.setColor("SheenColor", ColorRGBA.White); m.setFloat("SheenRoughness", 0.3f); }),
                new Case("sheen-1.0", m -> { m.setColor("SheenColor", ColorRGBA.White); m.setFloat("SheenRoughness", 1f); }),
                new Case("sheen+coat", m -> { m.setColor("SheenColor", ColorRGBA.White); m.setFloat("ClearCoat", 1f); }),
                new Case("skin", m -> m.setColor("Subsurface", new ColorRGBA(0.7f, 0.25f, 0.1f, 1f))));
        var results = new HashMap<String, float[]>();
        for (var one : cases) {
            var material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
            material.setColor("BaseColor", ColorRGBA.White);
            material.setFloat("Metallic", 0f);
            material.setFloat("Roughness", 0.4f);
            one.layer().accept(material);
            var ball = new Geometry("ball", new Sphere(48, 48, 1f));
            ball.setMaterial(material);
            MikktspaceTangentGenerator.generate(ball);
            var root = new Node("furnace " + one.name());
            root.attachChild(ball);
            root.addLight(sky);
            root.updateGeometricState();
            var camera = new Camera(96, 96);
            camera.setFrustumPerspective(30f, 1f, 1f, 20f);
            camera.setLocation(new Vector3f(0f, 0f, 5f));
            camera.lookAt(Vector3f.ZERO, Vector3f.UNIT_Y);
            var target = new FrameBuffer(96, 96, 1);
            target.setDepthTarget(FrameBuffer.FrameBufferTarget.newTarget(Image.Format.Depth));
            target.addColorTarget(FrameBuffer.FrameBufferTarget.newTarget(Image.Format.RGBA16F));
            var view = renderManager.createPreView("furnace " + one.name(), camera);
            view.setClearFlags(true, true, true);
            view.setBackgroundColor(ColorRGBA.BlackNoAlpha);
            view.setOutputFrameBuffer(target);
            view.attachScene(root);
            furnaceReads.add(() -> {
                var bytes = BufferUtils.createByteBuffer(96 * 96 * 16);
                renderer.readFrameBufferWithFormat(target, bytes, Image.Format.RGBA32F);
                var floats = bytes.asFloatBuffer();
                float max = 0f;
                double sum = 0.0;
                int n = 0;
                for (int i = 0; i < 96 * 96; i++) {
                    if (floats.get(i * 4 + 3) > 0.5f) {
                        float v = Math.max(floats.get(i * 4), Math.max(floats.get(i * 4 + 1), floats.get(i * 4 + 2)));
                        max = Math.max(max, v);
                        sum += v;
                        n++;
                    }
                }
                results.put(one.name(), new float[] {max, (float) (sum / n)});
                float bound = results.get("plain")[0];
                boolean fine = one.name().equals("plain") || max <= bound + 0.01f;
                System.out.printf(Locale.ROOT, "RESULT furnace sphere %s max %.3f mean %.3f %s%n", one.name(), max, sum / n, fine ? "ok" : "FAIL");
            });
        }
    }

    /** The sky's red, cosine weighted over the half sphere round {@code n}, divided by pi. */
    private static float irradiance(Vector3f n, SkyProbe.Sky sky) {
        float sum = 0f;
        float weight = 0f;
        var random = new Random(1);
        var d = new Vector3f();
        for (int i = 0; i < 400000; i++) {
            d.set(random.nextFloat() * 2f - 1f, random.nextFloat() * 2f - 1f, random.nextFloat() * 2f - 1f);
            float length = d.length();
            if (length > 1f || length < 1e-3f) {
                continue;
            }
            d.divideLocal(length);
            float cos = d.dot(n);
            if (cos > 0f) {
                sum += sky.at(d).r * cos;
                weight += cos;
            }
        }
        return sum / weight;
    }

    // ---- scenes ----

    /** Rows of balls, smooth at the left and rough at the right: gold, iron, red paint, white paint. */
    private void materials(Node world) {
        wall(world, surface(new ColorRGBA(0.25f, 0.25f, 0.25f, 1f), floorRoughness(0.8f), 0f), 0f, -1.1f, 0f, 16f, 0.1f, 16f, 8f);
        var rows = new ColorRGBA[] {new ColorRGBA(1f, 0.77f, 0.34f, 1f), new ColorRGBA(0.56f, 0.57f, 0.58f, 1f),
            new ColorRGBA(0.7f, 0.05f, 0.05f, 1f), new ColorRGBA(0.85f, 0.85f, 0.85f, 1f)};
        var mesh = new Sphere(48, 48, 1f);
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < 7; column++) {
                var ball = new Geometry("ball", mesh);
                var material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
                material.setColor("BaseColor", rows[row]);
                material.setFloat("Metallic", row < 2 ? 1f : 0f);
                material.setFloat("Roughness", 0.04f + column * 0.16f);
                ball.setMaterial(material);
                ball.setLocalTranslation((column - 3f) * 2.4f, 0f, (row - 1.5f) * 2.4f);
                world.attachChild(ball);
            }
        }
        cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 1f, 400f);
        cam.setLocation(new Vector3f(0f, 13f, 19f));
        cam.lookAt(new Vector3f(0f, -0.5f, 0f), Vector3f.UNIT_Y);
    }

    /**
     * A red wall in the sun, a white strip of floor and three white balls before it, grey floor round them: what is red on the
     * strip, and on the balls' sides toward the wall, is the wall's light, and the shade sides are lit by the strip.
     */
    private void bleed(Node world) {
        wall(world, surface(new ColorRGBA(0.25f, 0.25f, 0.25f, 1f), floorRoughness(0.8f), 0f), 0f, -1.1f, 0f, 16f, 0.1f, 16f, 8f);
        wall(world, surface(new ColorRGBA(0.75f, 0.05f, 0.04f, 1f), 0.9f, 0f), 0f, 3f, -6f, 16f, 4.1f, 0.2f, 4f);
        wall(world, surface(new ColorRGBA(0.85f, 0.85f, 0.85f, 1f), 0.9f, 0f), 0f, -1f, -2.5f, 8f, 0.02f, 3.3f, 4f);
        var mesh = new Sphere(48, 48, 1f);
        for (int i = 0; i < 3; i++) {
            world.attachChild(ballAt(mesh, ball(new ColorRGBA(0.85f, 0.85f, 0.85f, 1f), 0f, 0.7f), (i - 1) * 3f, -2.6f));
        }
        cam.setFrustumPerspective(40f, (float) cam.getWidth() / cam.getHeight(), 0.5f, 400f);
        cam.setLocation(new Vector3f(0f, 5f, 11f));
        cam.lookAt(new Vector3f(0f, 0f, -3f), Vector3f.UNIT_Y);
    }

    /**
     * A closed room 8 by 8 metres and 3.5 high, all of it white paint (0.8, no texture), one lamp under the ceiling: what a
     * bounce adds there is the room's own light again, less a fifth each time.
     */
    private void whiteRoom(Node world) {
        var white = ball(new ColorRGBA(WHITE_ROOM, WHITE_ROOM, WHITE_ROOM, 1f), 0f, 1f);
        wall(world, white, 0f, -1.85f, 0f, 4.2f, 0.1f, 4.2f, 1f);
        wall(world, white, 0f, 1.85f, 0f, 4.2f, 0.1f, 4.2f, 1f);
        wall(world, white, -4.1f, 0f, 0f, 0.1f, 1.95f, 4.2f, 1f);
        wall(world, white, 4.1f, 0f, 0f, 0.1f, 1.95f, 4.2f, 1f);
        wall(world, white, 0f, 0f, -4.1f, 4.2f, 1.95f, 0.1f, 1f);
        wall(world, white, 0f, 0f, 4.1f, 4.2f, 1.95f, 0.1f, 1f);
        rootNode.addLight(new PointLight(new Vector3f(0f, 1f, 0f), ColorRGBA.White.mult(4f), 12f));
        cam.setFrustumPerspective(70f, (float) cam.getWidth() / cam.getHeight(), 0.1f, 50f);
        cam.setLocation(new Vector3f(0f, 0f, 3.5f));
        cam.lookAt(new Vector3f(0f, 0f, 0f), Vector3f.UNIT_Y);
    }

    /** A white cube a metre across at the origin and nothing else. */
    private void axes(Node world) {
        wall(world, ball(new ColorRGBA(0.8f, 0.8f, 0.8f, 1f), 0f, 1f), 0f, 0f, 0f, 0.5f, 0.5f, 0.5f, 1f);
        cam.setFrustumPerspective(40f, (float) cam.getWidth() / cam.getHeight(), 0.1f, 50f);
        cam.setLocation(new Vector3f(-4f, -3f, -5f));
        cam.lookAt(Vector3f.ZERO, Vector3f.UNIT_Y);
    }

    /**
     * The layers of PBRLighting on rows of balls, from the back: skin (and, with models, a bust) without and with scatter and
     * transmission, velvet at growing sheen roughness, red car paint under a coat of growing roughness, and two patches of brick floor, flat
     * on the left and with parallax on the right. The first ball of each row is the same without the layer. A weak light from behind lights
     * the rims. The words {@code head} and {@code parallax} move the camera close to the bust or low over the bricks.
     */
    private void materialsPlus(Node world) {
        wall(world, surface(new ColorRGBA(0.25f, 0.25f, 0.25f, 1f), floorRoughness(0.8f), 0f), 0f, -1.1f, 0f, 16f, 0.1f, 16f, 8f);
        var mesh = new Sphere(48, 48, 1f);
        float[] backRow = {-3.6f, -1.2f, 1.2f};
        boolean layers = !asked.contains("no-layers");
        for (int column = 0; column < 7; column++) {
            float x = (column - 3f) * 2.4f;
            // skin
            if (column < 5) {
                var skin = ball(new ColorRGBA(0.5f, 0.3f, 0.23f, 1f), 0f, 0.5f);
                var scatter = new ColorRGBA[] {null, new ColorRGBA(0.4f, 0.12f, 0.05f, 1f), new ColorRGBA(0.7f, 0.25f, 0.1f, 1f),
                    new ColorRGBA(1f, 0.4f, 0.2f, 1f), new ColorRGBA(0.7f, 0.25f, 0.1f, 1f)}[column];
                if (scatter != null && layers) {
                    skin.setColor("Subsurface", scatter);
                    skin.setFloat("SubsurfaceTransmission", column == 4 ? 1f : 0f);
                }
                world.attachChild(ballAt(mesh, skin, x, backRow[0]));
            }
            // velvet
            var cloth = ball(new ColorRGBA(0.18f, 0.015f, 0.05f, 1f), 0f, 0.9f);
            if (column > 0 && layers) {
                cloth.setColor("SheenColor", new ColorRGBA(0.7f, 0.33f, 0.42f, 1f));
                cloth.setFloat("SheenRoughness", new float[] {0f, 0.2f, 0.3f, 0.4f, 0.55f, 0.75f, 1f}[column]);
            }
            world.attachChild(ballAt(mesh, cloth, x, backRow[1]));
            // car paint: a red metallic flake base under a clear coat
            var paint = ball(new ColorRGBA(0.55f, 0.02f, 0.03f, 1f), 0.5f, 0.45f);
            if (column > 0 && layers) {
                paint.setFloat("ClearCoat", 1f);
                paint.setFloat("ClearCoatRoughness", new float[] {0f, 0.05f, 0.1f, 0.2f, 0.3f, 0.45f, 0.6f}[column]);
            }
            world.attachChild(ballAt(mesh, paint, x, backRow[2]));
        }
        bricks(world, layers);
        if (models != null) {
            var bust = place(world, "old_woman", 12f, 9.6f, -10.4f, backRow[0], -15f);
            bust.depthFirstTraversal(s -> {
                if (layers && s instanceof Geometry g && g.getMaterial() != null && "Skin".equals(g.getMaterial().getName())) {
                    g.getMaterial().setColor("Subsurface", new ColorRGBA(0.7f, 0.25f, 0.1f, 1f));
                    g.getMaterial().setFloat("SubsurfaceTransmission", 0.6f);
                }
            });
        }
        rootNode.addLight(new DirectionalLight(new Vector3f(0.4f, -0.35f, 0.85f).normalizeLocal(), new ColorRGBA(0.9f, 0.95f, 1f, 1f).mult(1.2f)));
        cam.setFrustumPerspective(38f, (float) cam.getWidth() / cam.getHeight(), 0.3f, 400f);
        cam.setLocation(new Vector3f(1.2f, 10f, 15.5f));
        cam.lookAt(new Vector3f(1.2f, -0.5f, 0.8f), Vector3f.UNIT_Y);
        if (asked.contains("head")) {
            cam.setFrustumPerspective(25f, (float) cam.getWidth() / cam.getHeight(), 0.3f, 400f);
            cam.setLocation(new Vector3f(9f, 1.2f, 3f));
            cam.lookAt(new Vector3f(9.6f, 0.7f, backRow[0]), Vector3f.UNIT_Y);
        }
        if (asked.contains("parallax")) {
            cam.setLocation(new Vector3f(0f, 3.4f, 13f));
            cam.lookAt(new Vector3f(0f, -1f, 4f), Vector3f.UNIT_Y);
        }
    }

    /** 16 quads one over the other, each covering the whole picture with the material the words ask for: what a pixel of it costs is the rest of the frame's time over 16 pixels' worth. */
    private void fill(Node world) {
        var material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
        material.setColor("BaseColor", new ColorRGBA(0.5f, 0.3f, 0.23f, 1f));
        material.setFloat("Metallic", 0f);
        material.setFloat("Roughness", 0.5f);
        boolean all = asked.contains("all");
        if (all || asked.contains("coat")) {
            material.setFloat("ClearCoat", 1f);
            material.setFloat("ClearCoatRoughness", 0.1f);
        }
        if (all || asked.contains("cloth")) {
            material.setColor("SheenColor", new ColorRGBA(0.7f, 0.33f, 0.42f, 1f));
            material.setFloat("SheenRoughness", 0.5f);
        }
        if (all || asked.contains("skin")) {
            material.setColor("Subsurface", new ColorRGBA(0.7f, 0.25f, 0.1f, 1f));
            material.setFloat("SubsurfaceTransmission", 0.5f);
        }
        if (all || asked.contains("bricks") || asked.contains("pom")) {
            material.setTexture("BaseColorMap", noise());
            material.setTexture("NormalMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
                float dx = (brickHeight(x + 1, y) - brickHeight(x - 1, y)) * 3f;
                float dy = (brickHeight(x, y + 1) - brickHeight(x, y - 1)) * 3f;
                float length = FastMath.sqrt(dx * dx + dy * dy + 1f);
                return new int[] {Math.round((-dx / length * 0.5f + 0.5f) * 255f), Math.round((dy / length * 0.5f + 0.5f) * 255f),
                    Math.round((1f / length * 0.5f + 0.5f) * 255f), 255};
            }));
            material.setFloat("NormalType", 1f);
        }
        if (all || asked.contains("pom")) {
            material.setTexture("ParallaxMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
                int v = Math.round(brickHeight(x, y) * 255f);
                return new int[] {v, v, v, 255};
            }));
            material.setBoolean("SteepParallax", true);
            material.setFloat("ParallaxHeight", 0.1f);
        }
        var quad = new Quad(60f, 60f);
        quad.scaleTextureCoordinates(new Vector2f(24f, 24f));
        for (int i = 0; i < 16; i++) {
            var layer = new Geometry("fill " + i, quad);
            layer.setMaterial(material);
            MikktspaceTangentGenerator.generate(layer);
            layer.rotate(-FastMath.DEG_TO_RAD * 60f, 0f, 0f);
            layer.setLocalTranslation(-30f, -32f, -5f);
            world.attachChild(layer);
        }
        cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 1f, 400f);
        cam.setLocation(new Vector3f(0f, 8f, 10f));
        cam.lookAt(new Vector3f(0f, -1f, 0f), Vector3f.UNIT_Y);
    }

    private Material ball(ColorRGBA colour, float metallic, float roughness) {
        var material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
        material.setColor("BaseColor", colour);
        material.setFloat("Metallic", metallic);
        material.setFloat("Roughness", roughness);
        return material;
    }

    private static Geometry ballAt(Sphere mesh, Material material, float x, float z) {
        var ball = new Geometry("ball", mesh);
        ball.setMaterial(material);
        ball.setLocalTranslation(x, 0f, z);
        return ball;
    }

    /** Brick floor patches in front of the rows: the left plain (colour and normal map), the right with the height map marched. */
    private void bricks(Node world, boolean parallax) {
        var colour = picture(Image.Format.RGB8, ColorSpace.sRGB, (x, y) -> {
            float h = brickHeight(x, y);
            float tone = 0.75f + 0.25f * hash(x / 4, y / 4);
            return h < 0.2f ? new int[] {110, 108, 100} : new int[] {Math.round(150 * tone), Math.round(70 * tone), Math.round(52 * tone)};
        });
        var normals = picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            float dx = (brickHeight(x + 1, y) - brickHeight(x - 1, y)) * 3f;
            float dy = (brickHeight(x, y + 1) - brickHeight(x, y - 1)) * 3f;
            float length = FastMath.sqrt(dx * dx + dy * dy + 1f);
            // Image rows run down the quad's v axis, so the slope in y is flipped (OpenGL style map).
            return new int[] {Math.round((-dx / length * 0.5f + 0.5f) * 255f), Math.round((dy / length * 0.5f + 0.5f) * 255f),
                Math.round((1f / length * 0.5f + 0.5f) * 255f), 255};
        });
        var heights = picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            int v = Math.round(brickHeight(x, y) * 255f);
            return new int[] {v, v, v, 255};
        });
        for (int side = 0; side < 2; side++) {
            var quad = new Quad(8f, 3.2f);
            quad.scaleTextureCoordinates(new Vector2f(4f, 1.6f));
            var patch = new Geometry(side == 0 ? "flat bricks" : "parallax bricks", quad);
            var material = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
            material.setTexture("BaseColorMap", colour);
            material.setTexture("NormalMap", normals);
            material.setFloat("NormalType", 1f);
            material.setFloat("Metallic", 0f);
            material.setFloat("Roughness", 0.8f);
            if (side == 1 && parallax) {
                material.setTexture("ParallaxMap", heights);
                material.setBoolean("SteepParallax", true);
                material.setFloat("ParallaxHeight", 0.1f);
            }
            patch.setMaterial(material);
            MikktspaceTangentGenerator.generate(patch);
            patch.rotate(-FastMath.HALF_PI, 0f, 0f);
            patch.setLocalTranslation(side == 0 ? -8.2f : 0.2f, -0.97f, 5.7f);
            world.attachChild(patch);
        }
    }

    /** A running bond of bricks 64 by 32 in a 256 square, with 3 pixels of mortar, rounded at the edges; 0 to 1. */
    private static float brickHeight(int x, int y) {
        x = Math.floorMod(x, 256);
        y = Math.floorMod(y, 256);
        int row = y / 32;
        int shifted = Math.floorMod(x + (row % 2 == 1 ? 32 : 0), 256);
        int across = shifted % 64;
        int down = y % 32;
        int edge = Math.min(Math.min(across, 63 - across), Math.min(down, 31 - down));
        if (edge < 3) {
            return 0.05f;
        }
        float round = Math.min(1f, (edge - 3) / 4f);
        return 0.35f + 0.5f * round + 0.12f * hash(shifted / 64 + row * 7, row);
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
    }

    /** A workshop lit through one big window with one lamp: what a first-person game looks at from arm's length. */
    private void interior(Node world) {
        var room = new Node("room");
        room.setLocalTranslation(0f, -1.6f, 0f);
        world.attachChild(room);
        float w = 7f, d = 5f, h = 3.6f, t = 0.3f;
        var concrete = surface(new ColorRGBA(0.42f, 0.41f, 0.39f, 1f), 0.9f, 0f);
        var plaster = surface(new ColorRGBA(0.62f, 0.6f, 0.56f, 1f), 0.85f, 0f);
        wall(room, concrete, 0f, -t, 0f, w, t, d, 2f);
        wall(room, plaster, 0f, h + t, 0f, w, t, d, 2f);
        wall(room, plaster, -w - t, h / 2f, 0f, t, h / 2f + t, d, 2f);
        wall(room, plaster, 0f, h / 2f, -d - t, w + 2f * t, h / 2f + t, t, 2f);
        wall(room, plaster, 0f, 0.45f, d + t, w + 2f * t, 0.45f, t, 2f);
        wall(room, plaster, 0f, h - 0.3f, d + t, w + 2f * t, 0.3f, t, 2f);
        wall(room, plaster, -w + 1.2f, h / 2f, d + t, 1.2f + 2f * t, h / 2f, t, 2f);
        wall(room, plaster, w - 1.2f, h / 2f, d + t, 1.2f + 2f * t, h / 2f, t, 2f);
        wall(room, plaster, w + t, h / 2f, 0f, t, h / 2f + t, d, 2f);
        var table = place(room, "metal_table", 2f, -0.2f, 0f, -1.6f, 8f);
        room.updateGeometricState();
        var box = (BoundingBox) table.getWorldBound();
        float top = box.getCenter().y + box.getYExtent() + 1.6f;
        place(room, "desktop_computer", 0.6f, -0.65f, top, -1.75f, 12f);
        place(room, "drill", 0.3f, 0.3f, top, -1.35f, 70f);
        place(room, "material_shelf", 2.6f, -4.5f, 0f, -3.8f, 0f);
        place(room, "cardboard_box", 0.5f, 1.9f, 0f, -2.2f, 15f);
        place(room, "cardboard_box", 0.5f, 2.15f, 0f, -1.55f, -25f);
        place(room, "rubber_roll", 1f, -2.6f, 0f, -1.2f, 0f);
        place(room, "rebar_bundle", 3f, 3.4f, 0.1f, -3.4f, 90f);
        rootNode.addLight(new PointLight(new Vector3f(-1f, 1.6f, -1f), new ColorRGBA(1f, 0.82f, 0.6f, 1f).mult(10f), 9f));
        // A second lamp, a spot lamp over the table, and one outside the back wall that the wall must keep out.
        rootNode.addLight(new PointLight(new Vector3f(4f, 1.5f, -2.5f), new ColorRGBA(0.7f, 0.85f, 1f, 1f).mult(6f), 7f));
        var spot = new SpotLight(new Vector3f(-0.2f, 1.9f, -0.4f), new Vector3f(0f, -1f, -0.35f).normalizeLocal(),
                new ColorRGBA(1f, 0.9f, 0.7f, 1f).mult(12f));
        spot.setSpotRange(6f);
        spot.setSpotInnerAngle(22f * FastMath.DEG_TO_RAD);
        spot.setSpotOuterAngle(36f * FastMath.DEG_TO_RAD);
        rootNode.addLight(spot);
        rootNode.addLight(new PointLight(new Vector3f(-2f, 1f, -7.5f), new ColorRGBA(1f, 0.3f, 0.2f, 1f).mult(40f), 10f));
        cam.setFrustumPerspective(70f, (float) cam.getWidth() / cam.getHeight(), 0.05f, 200f);
        cam.setLocation(new Vector3f(0.35f, 0.02f, 0.75f));
        cam.lookAt(new Vector3f(-0.2f, -0.55f, -1.6f), Vector3f.UNIT_Y);
    }

    /** The word {@code legacy}: the picture DUKE-ROMCHI draws today, plain lit surfaces and no chain of the engine's. */
    private boolean legacy() {
        return asked.contains("legacy");
    }

    /**
     * A closed workshop 10 by 7 metres and 4 high, lit by four ceiling panels (a point light under each) and a spot over the
     * workstation: a concrete floor in 2 metre slabs, painted walls, a white ceiling. Across the middle a row of the industrial
     * materials, a 0.6 metre box and a ball each, from the left: black paint, beige paint, chrome, aluminium, rubber, white PVC,
     * galvanized steel, glass (alpha only). At the back the ROMCHI machines (with {@code -Dbench.models}). The views:
     * {@code wide} (the default), {@code row} (the materials from 3.5 metres) and {@code close} (chrome and aluminium close up).
     * Lamps are radiance in PBR and Phong's own units under {@code legacy}, DUKE-ROMCHI's 1.1.
     */
    private void workshop(Node world) {
        float w = 5f, d = 3.5f, h = 4f, t = 0.2f;
        var paint = surface(new ColorRGBA(0.55f, 0.6f, 0.56f, 1f), 0.6f, 0f);
        var ceiling = surface(new ColorRGBA(0.85f, 0.85f, 0.83f, 1f), 0.9f, 0f);
        world.attachChild(concreteFloor(2 * w, 2 * d));
        wall(world, ceiling, 0f, h + t, 0f, w + t, t, d + t, 1f);
        wall(world, paint, -w - t, h / 2f, 0f, t, h / 2f, d, 2f);
        wall(world, paint, w + t, h / 2f, 0f, t, h / 2f, d, 2f);
        wall(world, paint, 0f, h / 2f, -d - t, w + 2f * t, h / 2f, t, 2f);
        wall(world, paint, 0f, h / 2f, d + t, w + 2f * t, h / 2f, t, 2f);

        boolean legacy = legacy();
        var panel = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
        panel.setColor("BaseColor", ColorRGBA.White);
        // -Dbench.panel scales the colour only: PBRLighting raises the emissive's alpha to EmissivePower (3), so ColorRGBA.mult,
        // which scales the alpha too, made it grow as the 4th power. 5.0625 is the old default 1.5 to that power: the same picture.
        float bright = Float.parseFloat(System.getProperty("bench.panel", "5.0625"));
        panel.setColor("Emissive", new ColorRGBA(bright, 0.96f * bright, 0.85f * bright, 1f));
        panel.setFloat("EmissiveIntensity", 1f);
        var lamp = new ColorRGBA(1f, 0.93f, 0.8f, 1f).mult(legacy ? 1.1f : 2f);
        for (float x : new float[] {-2.5f, 2.5f}) {
            for (float z : new float[] {-1.75f, 1.75f}) {
                var box = wall(world, panel, x, h - 0.02f, z, 0.3f, 0.02f, 0.3f, 1f);
                box.setName("lamp panel");
                box.setShadowMode(ShadowMode.Off);
                // A hand's breadth under the panel, as DUKE-ROMCHI hangs its lamps.
                rootNode.addLight(new PointLight(new Vector3f(x, h - 0.19f, z), lamp, 6f));
            }
        }

        // The row of materials, at z -0.3: a box and a ball beside it, a metre apart.
        var galvanized = ball(new ColorRGBA(0.7f, 0.72f, 0.73f, 1f), 1f, 1f);
        // Spangles: patches of crystal a little smoother or rougher than the rest (0.3 on the whole).
        galvanized.setTexture("RoughnessMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            int v = Math.round((0.22f + 0.16f * hash(x / 12 + (y / 9) % 3, y / 12)) * 255f);
            return new int[] {v, v, v};
        }));
        var glass = ball(new ColorRGBA(0.85f, 0.93f, 0.95f, 0.25f), 0f, 0.05f);
        glass.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        var row = new Material[] {ball(new ColorRGBA(0.03f, 0.03f, 0.03f, 1f), 0f, 0.55f), ball(new ColorRGBA(0.62f, 0.55f, 0.42f, 1f), 0f, 0.38f),
            ball(new ColorRGBA(0.62f, 0.62f, 0.64f, 1f), 1f, 0.08f), ball(new ColorRGBA(0.91f, 0.92f, 0.92f, 1f), 0.85f, 0.42f),
            ball(new ColorRGBA(0.05f, 0.05f, 0.05f, 1f), 0f, 0.85f), ball(new ColorRGBA(0.85f, 0.85f, 0.82f, 1f), 0f, 0.35f),
            galvanized, glass};
        var names = new String[] {"black paint", "beige paint", "chrome", "aluminium", "rubber", "white pvc", "galvanized", "glass"};
        var sphere = new Sphere(32, 32, 0.15f);
        for (int i = 0; i < row.length; i++) {
            float x = -3.7f + i * 1f;
            var box = wall(world, row[i], x, 0.3f, -0.3f, 0.3f, 0.3f, 0.3f, 1f);
            box.setName(names[i]);
            var ball = new Geometry(names[i] + " ball", sphere);
            ball.setMaterial(row[i]);
            ball.setLocalTranslation(x + 0.47f, 0.15f, -0.3f);
            world.attachChild(ball);
            if (row[i] == glass) {
                box.setQueueBucket(RenderQueue.Bucket.Transparent);
                ball.setQueueBucket(RenderQueue.Bucket.Transparent);
                box.setShadowMode(ShadowMode.Receive);
                ball.setShadowMode(ShadowMode.Receive);
            }
        }

        // The machines along the back wall, at their own size; the clamp on the table, the workstation under the spot.
        place(world, "weld_machine", 0f, -3.6f, 0f, -2.6f, 0f);
        var table = place(world, "metal_table", 0f, -0.6f, 0f, -2.4f, 0f);
        place(world, "metal_saw", 0f, 2.8f, 0f, -2.5f, 0f);
        world.updateGeometricState();
        var top = (BoundingBox) table.getWorldBound();
        place(world, "assembly_clamp", 0f, -0.6f, top.getCenter().y + top.getYExtent(), -2.4f, 0f);
        world.updateGeometricState();
        for (var name : new String[] {"weld_machine", "metal_table", "metal_saw", "assembly_clamp"}) {
            var bound = (BoundingBox) world.getChild(name).getWorldBound();
            System.out.printf(Locale.ROOT, "MODEL %s %.2f x %.2f x %.2f m%n", name, bound.getXExtent() * 2f, bound.getYExtent() * 2f, bound.getZExtent() * 2f);
        }
        var spot = new SpotLight(new Vector3f(-0.6f, 3.2f, -1.6f), new Vector3f(0f, -1f, -0.3f).normalizeLocal(),
                new ColorRGBA(1f, 0.92f, 0.78f, 1f).mult(legacy ? 1.5f : 5f));
        spot.setSpotRange(5f);
        spot.setSpotInnerAngle(20f * FastMath.DEG_TO_RAD);
        spot.setSpotOuterAngle(32f * FastMath.DEG_TO_RAD);
        rootNode.addLight(spot);

        if (asked.contains("row")) {
            cam.setFrustumPerspective(70f, (float) cam.getWidth() / cam.getHeight(), 0.05f, 100f);
            cam.setLocation(new Vector3f(0f, 1.5f, 3.2f));
            cam.lookAt(new Vector3f(0f, 0.3f, -0.3f), Vector3f.UNIT_Y);
        } else if (asked.contains("close")) {
            cam.setFrustumPerspective(45f, (float) cam.getWidth() / cam.getHeight(), 0.05f, 100f);
            cam.setLocation(new Vector3f(-1.0f, 1.0f, 1.0f));
            cam.lookAt(new Vector3f(-0.95f, 0.3f, -0.3f), Vector3f.UNIT_Y);
        } else {
            cam.setFrustumPerspective(70f, (float) cam.getWidth() / cam.getHeight(), 0.05f, 100f);
            cam.setLocation(new Vector3f(4.3f, 2.7f, 3.1f));
            cam.lookAt(new Vector3f(-0.8f, 0.5f, -1.2f), Vector3f.UNIT_Y);
        }
    }

    /** Concrete, {@code width} by {@code depth} round the origin: mottled, in 2 metre slabs with joints, its roughness 0.75 to 0.95. */
    private Geometry concreteFloor(float width, float depth) {
        var quad = new Quad(width, depth);
        quad.scaleTextureCoordinates(new Vector2f(width / 2f, depth / 2f));
        var floor = new Geometry("concrete floor", quad);
        var m = surface(new ColorRGBA(0.45f, 0.44f, 0.42f, 1f), 1f, 0f);
        m.setTexture("RoughnessMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            int v = Math.round((0.75f + 0.2f * smoothHash(x, y, 32)) * 255f);
            return new int[] {v, v, v};
        }));
        m.setTexture("NormalMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            float dx = (concreteHeight(x + 1, y) - concreteHeight(x - 1, y)) * 2f;
            float dy = (concreteHeight(x, y + 1) - concreteHeight(x, y - 1)) * 2f;
            float length = FastMath.sqrt(dx * dx + dy * dy + 1f);
            return new int[] {Math.round((-dx / length * 0.5f + 0.5f) * 255f), Math.round((dy / length * 0.5f + 0.5f) * 255f),
                Math.round((1f / length * 0.5f + 0.5f) * 255f)};
        }));
        m.setFloat("NormalType", 1f);
        floor.setMaterial(m);
        MikktspaceTangentGenerator.generate(floor);
        floor.rotate(-FastMath.HALF_PI, 0f, 0f);
        floor.setLocalTranslation(-width / 2f, 0f, depth / 2f);
        return floor;
    }

    /** A slab of the floor, 256 texels a side: fine grit, and a joint 2 texels wide at its edges; 0 to 1. */
    private static float concreteHeight(int x, int y) {
        x = Math.floorMod(x, 256);
        y = Math.floorMod(y, 256);
        if (Math.min(Math.min(x, 255 - x), Math.min(y, 255 - y)) < 2) {
            return 0f;
        }
        return 0.6f + 0.25f * smoothHash(x, y, 4) + 0.15f * smoothHash(x, y, 16);
    }

    /** Value noise over cells {@code cell} texels wide, tiling in 256; 0 to 1. */
    private static float smoothHash(int x, int y, int cell) {
        int n = 256 / cell;
        float fx = Math.floorMod(x, 256) / (float) cell;
        float fy = Math.floorMod(y, 256) / (float) cell;
        int ix = (int) fx;
        int iy = (int) fy;
        float top = FastMath.interpolateLinear(fx - ix, hash(ix, iy), hash((ix + 1) % n, iy));
        float low = FastMath.interpolateLinear(fx - ix, hash(ix, (iy + 1) % n), hash((ix + 1) % n, (iy + 1) % n));
        return FastMath.interpolateLinear(fy - iy, top, low);
    }

    /**
     * Every PBR surface under {@code world} as DUKE-ROMCHI's {@code Models.lit} makes it (a copy, not a dependency): Phong with
     * the base colour as diffuse and ambient, the colour map kept, the rest (metal, roughness, normals) gone. A lamp panel is unshaded with a glow, as its {@code Lamps} draws one.
     */
    private void legacy(Node world) {
        world.depthFirstTraversal(s -> {
            if (!(s instanceof Geometry g) || g.getMaterial() == null || !g.getMaterial().getMaterialDef().getAssetName().endsWith("PBRLighting.j3md")) {
                return;
            }
            var pbr = g.getMaterial();
            var colour = pbr.getParamValue("BaseColor") instanceof ColorRGBA c ? c.clone() : ColorRGBA.White.clone();
            if ("lamp panel".equals(g.getName())) {
                var glow = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
                glow.setColor("Color", new ColorRGBA(1f, 0.96f, 0.85f, 1f));
                glow.setColor("GlowColor", new ColorRGBA(1f, 0.96f, 0.85f, 1f).mult(0.4f));
                g.setMaterial(glow);
                return;
            }
            var lit = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
            lit.setBoolean("UseMaterialColors", true);
            lit.setColor("Diffuse", colour);
            lit.setColor("Ambient", colour);
            if (pbr.getParamValue("BaseColorMap") instanceof Texture map) {
                lit.setTexture("DiffuseMap", map);
            }
            if (colour.a < 1f) {
                lit.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
            }
            lit.getAdditionalRenderState().setFaceCullMode(pbr.getAdditionalRenderState().getFaceCullMode());
            g.setMaterial(lit);
        });
    }

    /** A field from high up: animated people and a few buildings. */
    private void outdoor(Node world) {
        wall(world, surface(new ColorRGBA(0.26f, 0.31f, 0.17f, 1f), floorRoughness(0.95f), 0f), 0f, -0.5f, 0f, 80f, 0.5f, 80f, 40f);
        var kinds = new String[] {"archer", "brute", "commander"};
        int n = 12;
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) {
                var unit = place(world, kinds[(x + z) % 3], 1.8f, (x - n / 2f) * 1.9f, 0f, (z - n / 2f) * 1.9f + 3f, 180f);
                animate(unit);
                movers.add(unit);
            }
        }
        place(world, "house_01", 8f, -22f, 0f, -12f, 30f);
        place(world, "house_01", 8f, 22f, 0f, -14f, -40f);
        place(world, "house_01", 8f, -24f, 0f, 12f, 120f);
        place(world, "house_01", 8f, 24f, 0f, 14f, 200f);
        cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 1f, 400f);
        cam.setLocation(new Vector3f(0f, 30f, 44f));
        cam.lookAt(new Vector3f(0f, 0f, 2f), Vector3f.UNIT_Y);
        if (asked.contains("feet")) {
            cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 0.1f, 400f);
            cam.setLocation(new Vector3f(1.6f, 1.3f, 17f));
            cam.lookAt(new Vector3f(-0.2f, 0.45f, 12.6f), Vector3f.UNIT_Y);
        }
    }

    /** The word {@code forest-<n>}: how many props the forest has. */
    private int forestSize() {
        return asked.stream().filter(word -> word.startsWith("forest-")).map(word -> Integer.valueOf(word.substring(7))).findFirst().orElse(5000);
    }

    /**
     * A field of props, {@code forest-<n>} of them (5000 without the word): bins, computers and tables of the models (about 900 triangles each), on a grid of about
     * 2.3 metres turned and set off by chance, each its own clone of its model (so its own copy of the material), every twentieth going
     * to and fro with {@code move-units}.
     */
    private void forest(Node world) {
        int n = forestSize();
        wall(world, surface(new ColorRGBA(0.26f, 0.31f, 0.17f, 1f), floorRoughness(0.95f), 0f), 0f, -0.5f, 0f, 90f, 0.5f, 90f, 40f);
        var kinds = new String[] {"trash_can", "desktop_computer", "metal_table"};
        var random = new Random(41);
        int side = (int) Math.ceil(Math.sqrt(n));
        for (int i = 0; i < n; i++) {
            float x = (i % side - side / 2f) * 2.3f + (random.nextFloat() - 0.5f) * 0.8f;
            float z = (i / side - side / 2f) * 2.3f + (random.nextFloat() - 0.5f) * 0.8f;
            var prop = place(world, kinds[random.nextInt(kinds.length)], 1.2f + random.nextFloat() * 0.4f, x, 0f, z, random.nextFloat() * 360f);
            if (i % 20 == 0) {
                movers.add(prop);
            }
        }
        float reach = side * 1.15f;
        cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 1f, 600f);
        cam.setLocation(new Vector3f(0f, reach * 1.1f, reach * 1.6f));
        cam.lookAt(new Vector3f(0f, 0f, reach * 0.1f), Vector3f.UNIT_Y);
    }

    /**
     * The forest as a town seen from its street: rows of house-high walls across it, every ninth metre, each 20 metres long
     * with a 5 metre gap, and the camera at a man's eye height at the near edge, looking along the street. What the first
     * walls hide is most of the forest: what {@link OcclusionCulling} is for.
     */
    private void town(Node world) {
        int side = (int) Math.ceil(Math.sqrt(forestSize()));
        float half = side * 1.15f;
        var plaster = surface(new ColorRGBA(0.62f, 0.58f, 0.52f, 1f), 0.85f, 0f);
        int row = 0;
        for (float z = -half + 4f; z < half; z += 9.2f, row++) {
            for (float x = -half + (row % 2) * 12f; x < half; x += 25f) {
                wall(world, plaster, x + 10f, 3f, z, 10f, 3f, 0.3f, 4f);
            }
        }
        cam.setFrustumPerspective(60f, (float) cam.getWidth() / cam.getHeight(), 0.2f, 600f);
        cam.setLocation(new Vector3f(2f, 1.7f, half + 2f));
        cam.lookAt(new Vector3f(2f, 1.7f, 0f), Vector3f.UNIT_Y);
    }

    /** Tall columns across the way to the sun, 30 metres from the camera: the light between them falls through the air as shafts. */
    private void colonnade(Node to, Vector3f flat) {
        var stone = surface(new ColorRGBA(0.5f, 0.47f, 0.42f, 1f), 0.9f, 0f);
        var across = new Vector3f(-flat.z, 0f, flat.x);
        for (int i = -5; i <= 5; i++) {
            var at = new Vector3f(0f, 0f, 3f).subtractLocal(flat.mult(12f)).addLocal(across.mult(i * 2.6f));
            wall(to, stone, at.x, 9f, at.z, 0.45f, 9f, 0.45f, 3f);
        }
    }

    private static void animate(Spatial unit) {
        unit.depthFirstTraversal(s -> {
            var anim = s.getControl(AnimComposer.class);
            if (anim != null && !anim.getAnimClipsNames().isEmpty()) {
                anim.setCurrentAction(anim.getAnimClipsNames().iterator().next());
            }
        });
    }

    /** The ground of the lake at x, z: a basin about 52 by 36 metres across, deepest at the far end, a beach round it. */
    private static float lakeGround(float x, float z) {
        float r = FastMath.sqrt((x / 26f) * (x / 26f) + ((z - 2f) / 18f) * ((z - 2f) / 18f));
        if (r >= 1f) {
            return (r - 1f) * 3f;
        }
        float deepest = 7f * FastMath.clamp(0.3f + 0.7f * (0.5f - (z - 2f) / 36f), 0.15f, 1f);
        float t = FastMath.clamp((1f - r) / 0.6f, 0f, 1f);
        // A slope from the shore, easing into the bottom.
        return -deepest * (0.5f * t + 0.5f * t * t * (3f - 2f * t));
    }

    /**
     * A lake: sand shaped as a basin that slopes from a shore at the camera's end to six metres at the far end, the water over it at
     * height 0, and in and about it a pier, a pillar, a buoy, rocks, a row of boxes on the bottom 0.6, 3.4 and 5 metres down, a house and
     * people on the far shore. The words {@code low}, {@code shore} and {@code prop} move the camera; {@code no-water} leaves the
     * water out.
     */
    private void lake(Node world) {
        int n = 320;
        float size = 160f;
        var positions = BufferUtils.createFloatBuffer((n + 1) * (n + 1) * 3);
        var normals = BufferUtils.createFloatBuffer((n + 1) * (n + 1) * 3);
        var uvs = BufferUtils.createFloatBuffer((n + 1) * (n + 1) * 2);
        for (int j = 0; j <= n; j++) {
            for (int i = 0; i <= n; i++) {
                float x = (i / (float) n - 0.5f) * size;
                float z = (j / (float) n - 0.5f) * size;
                positions.put(x).put(lakeGround(x, z)).put(z);
                float dx = lakeGround(x + 0.2f, z) - lakeGround(x - 0.2f, z);
                float dz = lakeGround(x, z + 0.2f) - lakeGround(x, z - 0.2f);
                var normal = new Vector3f(-dx / 0.4f, 1f, -dz / 0.4f).normalizeLocal();
                normals.put(normal.x).put(normal.y).put(normal.z);
                uvs.put(x / 6f).put(z / 6f);
            }
        }
        var indices = BufferUtils.createIntBuffer(n * n * 6);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int a = j * (n + 1) + i;
                indices.put(a).put(a + n + 1).put(a + n + 2).put(a).put(a + n + 2).put(a + 1);
            }
        }
        var mesh = new com.jme3.scene.Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, positions);
        mesh.setBuffer(VertexBuffer.Type.Normal, 3, normals);
        mesh.setBuffer(VertexBuffer.Type.TexCoord, 2, uvs);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, indices);
        mesh.updateBound();
        var ground = new Geometry("lake ground", mesh);
        ground.setMaterial(surface(new ColorRGBA(0.62f, 0.52f, 0.36f, 1f), 0.9f, 0f));
        world.attachChild(ground);

        // The boxes on the bottom, at 1, 3 and 5 metres down, in colours that tell how much of each the water keeps.
        var colours = new ColorRGBA[] {new ColorRGBA(0.8f, 0.1f, 0.08f, 1f), new ColorRGBA(0.9f, 0.9f, 0.9f, 1f), new ColorRGBA(0.9f, 0.75f, 0.1f, 1f)};
        float[] boxZ = {16f, 9f, -2f};
        float[] depths = {1f, 3f, 5f};
        for (int i = 0; i < 3; i++) {
            float z = boxZ[i];
            float x = 8f - i * 1.5f;
            float down = lakeGround(x, z);
            wall(world, surface(colours[i], 0.7f, 0f), x, down + 0.5f, z, 0.5f, 0.5f, 0.5f, 1f);
            System.out.printf(Locale.ROOT, "LAKE box %d at %.1f m down (asked %.0f)%n", i, -down, depths[i]);
        }
        // A pier on posts, running out from the near shore.
        for (int i = 0; i < 5; i++) {
            float z = 20f - i * 3.5f;
            for (int side = -1; side <= 1; side += 2) {
                float x = -8f + side * 0.8f;
                float bottom = lakeGround(x, z);
                wall(world, surface(new ColorRGBA(0.35f, 0.24f, 0.14f, 1f), 0.8f, 0f), x, (bottom + 0.6f) / 2f, z, 0.12f, (0.6f - bottom) / 2f, 0.12f, 1f);
            }
        }
        wall(world, surface(new ColorRGBA(0.45f, 0.32f, 0.2f, 1f), 0.8f, 0f), -8f, 0.65f, 12f, 1.1f, 0.06f, 9f, 3f);
        // A pillar on the shore to the left, for its reflection; a red buoy and rocks that the water cuts across.
        wall(world, surface(new ColorRGBA(0.75f, 0.7f, 0.62f, 1f), 0.6f, 0f), -22f, 3f, 2f, 0.5f, 3f, 0.5f, 3f);
        var buoy = new Geometry("buoy", new Sphere(32, 32, 0.45f));
        buoy.setMaterial(ball(new ColorRGBA(0.85f, 0.08f, 0.05f, 1f), 0f, 0.4f));
        buoy.setLocalTranslation(5f, 0.1f, 4f);
        world.attachChild(buoy);
        var rock = surface(new ColorRGBA(0.4f, 0.4f, 0.42f, 1f), 0.85f, 0f);
        for (var at : new float[][] {{13f, 14f, 1.2f}, {15f, 11f, 0.8f}, {-14f, 17f, 1f}, {-1f, -14f, 1.4f}}) {
            var stone = new Geometry("rock", new Sphere(24, 24, at[2]));
            stone.setMaterial(rock);
            stone.setLocalTranslation(at[0], lakeGround(at[0], at[1]) + at[2] * 0.45f, at[1]);
            world.attachChild(stone);
        }
        place(world, "house_01", 9f, 8f, 0.5f, -23f, 20f);
        for (int i = 0; i < 4; i++) {
            animate(place(world, new String[] {"archer", "brute", "commander", "archer"}[i], 1.8f, 12f + i * 1.8f, lakeGround(12f + i * 1.8f, 24f) + 0.05f, 24f, 180f));
        }

        if (!asked.contains("no-water")) {
            var water = Water.surface(assetManager, 72f, 54f);
            water.setLocalTranslation(0f, 0f, 2f);
            var waves = water.getControl(Water.Waves.class);
            // By the frame, not the clock, like everything the bench moves.
            waves.setEnabled(false);
            this.waves = waves;
            rootNode.attachChild(water);
        }
        cam.setFrustumPerspective(40f, (float) cam.getWidth() / cam.getHeight(), 0.3f, 400f);
        cam.setLocation(new Vector3f(2f, 9f, 40f));
        cam.lookAt(new Vector3f(0f, -1f, -6f), Vector3f.UNIT_Y);
        if (asked.contains("low") || asked.contains("glint")) {
            cam.setFrustumPerspective(55f, (float) cam.getWidth() / cam.getHeight(), 0.2f, 400f);
            cam.setLocation(new Vector3f(3f, 1.1f, 25f));
            cam.lookAt(new Vector3f(-2f, 1.4f, -20f), Vector3f.UNIT_Y);
        }
        if (asked.contains("over")) {
            // Water over most of the picture, for pricing it.
            cam.setFrustumPerspective(70f, (float) cam.getWidth() / cam.getHeight(), 0.3f, 400f);
            cam.setLocation(new Vector3f(0f, 7f, 14f));
            cam.lookAt(new Vector3f(0f, -2f, -4f), Vector3f.UNIT_Y);
        }
        if (asked.contains("shore")) {
            cam.setFrustumPerspective(50f, (float) cam.getWidth() / cam.getHeight(), 0.1f, 400f);
            cam.setLocation(new Vector3f(5f, 1.6f, 25f));
            cam.lookAt(new Vector3f(10f, -0.8f, 14f), Vector3f.UNIT_Y);
        }
        if (asked.contains("prop")) {
            cam.setFrustumPerspective(45f, (float) cam.getWidth() / cam.getHeight(), 0.2f, 400f);
            cam.setLocation(new Vector3f(-12f, 1.4f, 17f));
            cam.lookAt(new Vector3f(-21f, 0.2f, 3f), Vector3f.UNIT_Y);
        }
    }

    /** One of each thing the scene buffers must tell apart, on a field. */
    private void bufferCases(Node world) {
        wall(world, surface(new ColorRGBA(0.26f, 0.31f, 0.17f, 1f), 0.95f, 0f), 0f, -0.5f, 0f, 30f, 0.5f, 30f, 10f);

        var cutOut = new Geometry("cut out", new Quad(4f, 4f));
        var holes = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
        holes.setTexture("BaseColorMap", picture(Image.Format.RGBA8, ColorSpace.sRGB, (x, y) -> new int[] {200, 120, 60,
            (x / 32 + y / 32) % 2 == 0 ? 255 : 0}));
        holes.setFloat("AlphaDiscardThreshold", 0.5f);
        holes.setFloat("Metallic", 0f);
        holes.setFloat("Roughness", 0.3f);
        holes.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        cutOut.setMaterial(holes);
        cutOut.setLocalTranslation(-9f, 0f, 0f);
        world.attachChild(cutOut);

        var instanced = new InstancedNode("instanced");
        var shared = surface(new ColorRGBA(0.5f, 0.5f, 0.6f, 1f), 0.5f, 0f);
        shared.setBoolean("UseInstancing", true);
        for (int i = 0; i < 9; i++) {
            var cube = new Geometry("cube", new Box(0.5f, 0.5f, 0.5f));
            cube.setMaterial(shared);
            cube.setLocalTranslation(-4f + (i % 3) * 1.6f, 0.5f + i / 3 * 1.2f, -2f);
            cube.rotate(0f, i * 0.3f, 0f);
            instanced.attachChild(cube);
        }
        instanced.instance();
        world.attachChild(instanced);

        var ridges = surface(new ColorRGBA(0.6f, 0.6f, 0.6f, 1f), 0.25f, 0f);
        ridges.setTexture("NormalMap", picture(Image.Format.RGB8, ColorSpace.Linear, (x, y) -> {
            float slope = FastMath.cos(x * FastMath.TWO_PI / 32f) * 0.8f;
            float length = FastMath.sqrt(1f + slope * slope);
            return new int[] {Math.round((-slope / length * 0.5f + 0.5f) * 255f), 128, Math.round((1f / length * 0.5f + 0.5f) * 255f), 255};
        }));
        var plate = new Geometry("ridged plate", new Box(2f, 1.5f, 0.1f));
        plate.setMaterial(ridges);
        MikktspaceTangentGenerator.generate(plate);
        plate.setLocalTranslation(1.5f, 1.5f, 0f);
        world.attachChild(plate);

        var lit = new Geometry("not physical", new Sphere(32, 32, 1f));
        lit.setMaterial(new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md"));
        lit.setLocalTranslation(6f, 1f, 0f);
        world.attachChild(lit);

        var glass = new Geometry("see through", new Box(1f, 1f, 1f));
        var clear = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        clear.setColor("Color", new ColorRGBA(0.2f, 0.5f, 1f, 0.4f));
        clear.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        glass.setMaterial(clear);
        glass.setQueueBucket(RenderQueue.Bucket.Transparent);
        glass.setLocalTranslation(9.5f, 1f, 0f);
        world.attachChild(glass);

        var mover = new Geometry("mover", new Sphere(32, 32, 1f));
        mover.setMaterial(surface(new ColorRGBA(0.8f, 0.2f, 0.2f, 1f), 0.7f, 0f));
        mover.setLocalTranslation(-5f, 1f, 4f);
        world.attachChild(mover);
        movers.add(mover);

        for (int i = 0; i < 4; i++) {
            animate(place(world, new String[] {"archer", "brute", "commander", "archer"}[i], 2f, -1f + i * 2f, 0f, 4f, 180f));
        }
        cam.setFrustumPerspective(35f, (float) cam.getWidth() / cam.getHeight(), 1f, 400f);
        cam.setLocation(new Vector3f(0f, 8f, 22f));
        cam.lookAt(new Vector3f(0f, 1.2f, 0f), Vector3f.UNIT_Y);
    }

    private interface Texel {
        int[] at(int x, int y);
    }

    private static Texture2D picture(Image.Format format, ColorSpace space, Texel texel) {
        int size = 256;
        int channels = format == Image.Format.RGB8 ? 3 : 4;
        ByteBuffer bytes = BufferUtils.createByteBuffer(size * size * channels);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                var value = texel.at(x, y);
                for (int c = 0; c < channels; c++) {
                    bytes.put((byte) value[c]);
                }
            }
        }
        bytes.flip();
        var texture = new Texture2D(new Image(format, size, size, bytes, space));
        texture.setWrap(Texture.WrapMode.Repeat);
        return texture;
    }

    /** The number of a {@code lights-<n>} word. */
    private java.util.Optional<Integer> lightsAsked() {
        return asked.stream().filter(word -> word.startsWith("lights-")).map(word -> Integer.valueOf(word.substring(7))).findFirst();
    }

    /**
     * {@code n} small coloured lamps of this reach, spread through a box, each going round its own circle: the price of
     * many lights. Dimmer as there are more, so that the picture stays one to look at.
     */
    private void swarm(int n, Vector3f centre, Vector3f size, float reach) {
        var random = new Random(12);
        float strength = 4f * FastMath.sqrt(16f / Math.max(n, 16));
        circle = reach * 0.375f;
        for (int i = 0; i < n; i++) {
            var at = centre.add((random.nextFloat() - 0.5f) * size.x, (random.nextFloat() - 0.5f) * size.y, (random.nextFloat() - 0.5f) * size.z);
            // A hue each, spread by the golden ratio, a fifth white.
            float hue = (i * 0.618034f) % 1f * 6f;
            var colour = new ColorRGBA(0.2f + 0.8f * FastMath.clamp(Math.abs(hue - 3f) - 1f, 0f, 1f),
                    0.2f + 0.8f * FastMath.clamp(2f - Math.abs(hue - 2f), 0f, 1f),
                    0.2f + 0.8f * FastMath.clamp(2f - Math.abs(hue - 4f), 0f, 1f), 1f).mult(strength);
            var lamp = new PointLight(at.clone(), colour, reach);
            rootNode.addLight(lamp);
            swarm.add(lamp);
            swarmAt.add(at);
        }
    }

    private void torches() {
        // A torch's colour is radiance at the flame, in the sun's units (2.4 at noon here): about 5 reads at a few metres
        // under the fixed exposure. The first versions had 40, which is white to the ACES curve (see the 3.3 report).
        float torch = Float.parseFloat(System.getProperty("bench.torch", "5"));
        var warm = new ColorRGBA(1f, 0.6f, 0.3f, 1f).mult(torch);
        rootNode.addLight(new PointLight(new Vector3f(-8f, 3f, 6f), warm, 18f));
        rootNode.addLight(new PointLight(new Vector3f(8f, 3f, 6f), warm, 18f));
        rootNode.addLight(new PointLight(new Vector3f(0f, 3f, -6f), warm, 18f));
        // More than the budget has shadows for: three by the houses, and a floodlight from a tower, a spot.
        rootNode.addLight(new PointLight(new Vector3f(-17f, 3f, -9f), warm, 14f));
        rootNode.addLight(new PointLight(new Vector3f(18f, 3f, -11f), warm, 14f));
        rootNode.addLight(new PointLight(new Vector3f(-17f, 3f, 14f), warm, 14f));
        var flood = new SpotLight(new Vector3f(0f, 10f, 20f), new Vector3f(0f, -10f, -18f).normalizeLocal(),
                new ColorRGBA(0.7f, 0.8f, 1f, 1f).mult(torch * 12f));
        flood.setSpotRange(30f);
        flood.setSpotInnerAngle(14f * FastMath.DEG_TO_RAD);
        flood.setSpotOuterAngle(24f * FastMath.DEG_TO_RAD);
        rootNode.addLight(flood);
    }

    private Geometry wall(Node to, Material m, float x, float y, float z, float hx, float hy, float hz, float tile) {
        var box = new Box(hx, hy, hz);
        box.scaleTextureCoordinates(new Vector2f(tile, tile));
        var g = new Geometry("wall", box);
        g.setMaterial(m);
        g.setLocalTranslation(x, y, z);
        to.attachChild(g);
        return g;
    }

    /** A model of the given longest size standing on {@code y}, or a grey box of that size when no models were given. */
    private Spatial place(Node to, String name, float size, float x, float y, float z, float turn) {
        var model = loaded.computeIfAbsent(name, this::load).clone();
        var holder = new Node(name);
        holder.attachChild(model);
        var box = (BoundingBox) model.getWorldBound();
        float longest = Math.max(box.getYExtent(), Math.max(box.getXExtent(), box.getZExtent())) * 2f;
        float scale = size > 0f ? size / longest : 1f; // 0: the model's own metres
        model.setLocalScale(model.getLocalScale().mult(scale));
        model.move(-box.getCenter().x * scale, -(box.getCenter().y - box.getYExtent()) * scale, -box.getCenter().z * scale);
        holder.setLocalTranslation(x, y, z);
        holder.rotate(0f, turn * FastMath.DEG_TO_RAD, 0f);
        to.attachChild(holder);
        return holder;
    }

    private Spatial load(String name) {
        if (models == null) {
            var stand = new Geometry(name, new Box(0.5f, 0.5f, 0.5f));
            stand.setMaterial(surface(new ColorRGBA(0.5f, 0.5f, 0.5f, 1f), 0.6f, 0f));
            stand.updateGeometricState();
            return stand;
        }
        var model = assetManager.loadModel(name + "/out/" + name + ".glb");
        model.depthFirstTraversal(s -> {
            // Mikktspace needs UVs; a piece without them has no normal map to serve anyway.
            if (s instanceof Geometry g && g.getMesh().getBuffer(VertexBuffer.Type.TexCoord) != null
                    && g.getMesh().getBuffer(VertexBuffer.Type.Tangent) == null) {
                MikktspaceTangentGenerator.generate(g);
            }
        });
        model.updateGeometricState();
        return model;
    }

    /** What the floor is rough by: after rain (the word {@code wet}), a glossy one. */
    private float floorRoughness(float dry) {
        return asked.contains("wet") ? 0.08f : dry;
    }

    /** A plain surface mottled by one shared noise picture. */
    private Material surface(ColorRGBA colour, float roughness, float metallic) {
        var m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
        m.setColor("BaseColor", colour);
        m.setTexture("BaseColorMap", noise());
        m.setFloat("Roughness", roughness);
        m.setFloat("Metallic", metallic);
        return m;
    }

    private Texture2D noise() {
        if (noise != null) {
            return noise;
        }
        int size = 256;
        var level = new float[size * size];
        var random = new Random(7);
        for (int octave = 4; octave <= 128; octave *= 2) {
            var grid = new float[octave * octave];
            for (int i = 0; i < grid.length; i++) {
                grid[i] = random.nextFloat();
            }
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float fx = x * octave / (float) size;
                    float fy = y * octave / (float) size;
                    int ix = (int) fx;
                    int iy = (int) fy;
                    float top = FastMath.interpolateLinear(fx - ix, grid[iy * octave + ix], grid[iy * octave + (ix + 1) % octave]);
                    float low = FastMath.interpolateLinear(fx - ix, grid[(iy + 1) % octave * octave + ix],
                            grid[(iy + 1) % octave * octave + (ix + 1) % octave]);
                    level[y * size + x] += FastMath.interpolateLinear(fy - iy, top, low) * (8f / octave);
                }
            }
        }
        ByteBuffer bytes = BufferUtils.createByteBuffer(size * size * 3);
        for (float l : level) {
            byte v = (byte) Math.round(FastMath.clamp(0.82f + (l - 2f) * 0.12f, 0f, 1f) * 255f);
            bytes.put(v).put(v).put(v);
        }
        bytes.flip();
        noise = new Texture2D(new Image(Image.Format.RGB8, size, size, bytes, ColorSpace.sRGB));
        noise.setWrap(Texture.WrapMode.Repeat);
        noise.setMinFilter(Texture.MinFilter.Trilinear);
        return noise;
    }

    /** Where the focus goes without a {@code focus-<m>} word: the drill in the interior, the middle of the third row of balls, the middle of the crowd. */
    private float focusOn() {
        var at = switch (scene) {
            case "interior" -> rootNode.getChild("drill").getWorldTranslation();
            case "materials" -> new Vector3f(0f, 0f, 1.2f);
            default -> new Vector3f(0f, 1f, 3f);
        };
        return at.subtract(cam.getLocation()).dot(cam.getDirection());
    }

    private void filters() {
        if (legacy()) {
            // DUKE-ROMCHI's chain: none of the engine's, only the old bloom of glowing objects (its lamp panels).
            var post = new FilterPostProcessor(assetManager);
            post.addFilter(new BloomFilter(BloomFilter.GlowMode.Objects));
            viewPort.addProcessor(post);
            return;
        }
        if (picture.autoInstancing() && AutoInstancing.supported(renderer.getCaps())) {
            AutoInstancing.on(renderManager);
        }
        if (picture.autoLod()) {
            viewPort.addProcessor(new AutoLod());
        }
        if (picture.occlusionCulling() && OcclusionCulling.supported(renderer.getCaps())) {
            occlusion = new OcclusionCulling(assetManager);
            viewPort.addProcessor(occlusion);
        }
        if (picture.clusteredLights() && ClusteredLights.supported(renderer.getCaps())) {
            clusters = new ClusteredLights();
            viewPort.addProcessor(clusters);
        }
        if (picture.irradianceVolume() && VolumeLighting.supported(renderer.getCaps())) {
            giVolumes();
        } else {
            // As the client does: a GPU without the volumes keeps the screen-space bounce.
            picture = picture.withIrradianceVolume(false);
        }
        if (picture.lens().depthOfField() && asked.stream().noneMatch(word -> word.startsWith("focus-"))) {
            picture = picture.withLens(picture.lens().withFocus(focusOn()));
        }
        var post = new FilterPostProcessor(assetManager);
        post.setFrameBufferFormat(Image.Format.RGB16F);
        if (asked.contains("show-clusters")) {
            post.addFilter(new ClusterView(clusters));
            viewPort.addProcessor(post);
            return;
        }
        if (asked.contains("show-ao")) {
            PictureChain.filters(picture).stream().filter(GtaoFilter.class::isInstance)
                    .forEach(filter -> post.addFilter(((GtaoFilter) filter).showOcclusionOnly()));
            viewPort.addProcessor(post);
            return;
        }
        if (asked.contains("show-ssr")) {
            PictureChain.filters(picture).stream().filter(SsrFilter.class::isInstance)
                    .forEach(filter -> post.addFilter(((SsrFilter) filter).showReflectionOnly()));
            viewPort.addProcessor(post);
            return;
        }
        if (asked.contains("show-probe-left")) {
            PictureChain.filters(picture).stream().filter(SsrFilter.class::isInstance)
                    .forEach(filter -> post.addFilter(((SsrFilter) filter).showProbeLeft()));
            viewPort.addProcessor(post);
            return;
        }
        if (asked.contains("show-bloom")) {
            PictureChain.filters(picture).stream().filter(MipBloomFilter.class::isInstance)
                    .forEach(filter -> post.addFilter(((MipBloomFilter) filter).showBloomOnly()));
            viewPort.addProcessor(post);
            return;
        }
        var shown = asked.stream().filter(word -> word.startsWith("show-") && !word.equals("show-ssgi") && !word.equals("show-gi")).findFirst();
        if (shown.isPresent()) {
            post.addFilter(new BufferView(BufferView.Shown.valueOf(shown.get().substring(5).toUpperCase(Locale.ROOT))));
            viewPort.addProcessor(post);
            return;
        }
        // Under the workshop's roof the sun is out: its shadow would only darken the whole picture.
        if (!asked.contains("no-shadows") && !scene.equals("workshop")) {
            shadowLight.setDirection(sunDirection);
            var shadows = new SunShadowFilter(assetManager, shadowLight, picture, true, geometry -> true);
            shadowsFilter = shadows;
            shadows.getShadowMaterial().setColor("ShadowColor", new ColorRGBA(0.2f, 0.2f, 0.2f, 1f));
            post.addFilter(shadows);
        }
        if (picture.localShadows() > 0 && LocalShadowFilter.supported(renderer.getCaps())) {
            var local = new LocalShadowFilter(assetManager, picture.localShadows());
            localFilter = local;
            local.fill(fill);
            post.addFilter(local);
        }
        PictureChain.filters(picture).forEach(filter -> {
            post.addFilter(filter instanceof SsgiFilter bounce && asked.contains("show-ssgi") ? bounce.showBounceOnly() : filter);
            if (filter instanceof AcesToneMap map) {
                tone = map;
            }
            if (filter instanceof HeightFogFilter found) {
                fog = found;
                if (shadowsFilter != null) {
                    found.cascadesFrom(shadowsFilter);
                }
                found.sun(sunDirection.negate(), sunAbove, ambientNow);
            }
        });
        viewPort.addProcessor(post);
        if (asked.contains("buffers")) {
            SceneBuffers.on(assetManager, renderManager, viewPort, cam.getWidth(), cam.getHeight());
        }
    }

    // ---- measuring ----

    @Override
    public void simpleUpdate(float tpf) {
        frame++;
        // The statistics view, off, turns them off each frame before this.
        renderer.getStatistics().setEnabled(true);
        if (scene.equals("furnace")) {
            if (frame == 4) {
                furnaceReads.forEach(Runnable::run);
                stop();
            }
            return;
        }
        if (asked.contains("walk")) {
            walk(tpf);
            return;
        }
        if (asked.contains("volume")) {
            // A few frames drawn first, so that what the scene draws with is made.
            if (frame == 3) {
                volume();
                stop();
            }
            return;
        }
        // relight: the rooms baked again five times in the warmup, as a game does when its lamps switch, outside the measured frames.
        if (asked.contains("relight") && rooms != null && frame % 15 == 0 && frame >= 30 && frame <= 90) {
            rooms.relight();
            relights.add(rooms.update());
            if (frame == 90) {
                System.out.printf(Locale.ROOT, "PROBE relight %s ms (mean %.1f); %s%n", relights.stream()
                        .map(ms -> String.format(Locale.ROOT, "%.1f", ms)).toList(),
                        relights.stream().mapToDouble(Double::doubleValue).average().orElse(0), roomProbeLight());
            }
        }
        // By the frame, not the clock: the same frame of a run is the same picture, on any machine.
        // With fast, the same motion at up to 25 times the speed, to and fro so that nothing leaves the scene.
        float speed = asked.contains("fast") ? 25f * FastMath.sin(frame * 0.05f) : 1f;
        if (waves != null) {
            waves.seconds(asked.contains("pair") ? (warmup + MEASURED + 1) / 60f : frame / 60f);
            // With pair the waves stand still (and a second shot comes a frame after the first): what is left to differ is the chain's noise, TAA's settling.
        }
        // With a longer warmup the camera starts later, to stand where it does in a run without it at the measured frames.
        if (asked.contains("move-camera") && frame > warmup - WARMUP) {
            cam.setLocation(cam.getLocation().add(cam.getLeft().mult(0.02f * speed)));
            cam.setRotation(new Quaternion().fromAngleAxis(0.0004f * speed, Vector3f.UNIT_Y).mult(cam.getRotation()));
        }
if (asked.contains("move-sun") && atmosphere != null) {
    hour += 0.01f;
    var toSun = sunAt(hour);
    sunDirection.set(toSun.negate());
    sunLight.setDirection(sunDirection);
    sunLight.setColor(atTheGround(toSun));
    shadowLight.setDirection(sunDirection);
    atmosphere.follow(toSun, sunAbove);
    if (fog != null) {
        fog.sun(toSun, sunAbove, ambientNow);
    }
}
if (asked.contains("move-units")) {
            movers.forEach(mover -> mover.move(0.02f * speed, 0f, 0f));
        }
        for (int i = 0; i < swarm.size(); i++) {
            float turn = frame * 0.03f + i;
            swarm.get(i).setPosition(swarmAt.get(i).add(circle * FastMath.cos(turn), 0f, circle * FastMath.sin(turn)));
        }
        if (frame > warmup && frame <= warmup + MEASURED) {
            frames.add(tpf);
            var stats = new int[13];
            renderer.getStatistics().getData(stats);
            calls.add(stats[3]);
            drawnTriangles.add(stats[1]);
            submits.add(submitted / 1e6);
            if (clusters != null) {
                sortMillis += clusters.sortMillis();
            }
            if (volumes != null) {
                refreshCpus.add((double) volumes.refreshMillis());
                refreshed.add(volumes.refreshed());
            }
        }
        if (frame == warmup + MEASURED + 1) {
            shots.takeScreenshot();
        }
        if (asked.contains("pair") && frame == warmup + MEASURED + 2) {
            shots.setFileName(scene + "_" + label.replace(',', '+') + "_next");
            shots.takeScreenshot();
        }
        if (frame == warmup + MEASURED + 5) {
            report();
            stop();
        }
        if (timers != null) {
            // The GPU's time for the frame about to be drawn, read three frames on (a query is not ready sooner, and with the
            // volumes' captures or another program on the GPU not two frames on).
            if (frame > 3 + warmup && frame <= 3 + warmup + MEASURED) {
                int old = timers[(frame - 3) % timers.length];
                if (renderer.isTaskResultAvailable(old)) {
                    gpus.add(renderer.getProfilingTime(old) / 1e6);
                }
                if (refreshTimers != null) {
                    int refresh = refreshTimers[(frame - 3) % refreshTimers.length];
                    if (renderer.isTaskResultAvailable(refresh)) {
                        refreshGpus.add(renderer.getProfilingTime(refresh) / 1e6);
                    }
                }
            }
            frameTimer = timers[frame % timers.length];
            if (volumes == null) {
                renderer.startProfiling(frameTimer);
            }
        }
        submitted = -System.nanoTime();
    }

    /**
     * The words gi-volume and show-gi: the volumes over the scene, between two processors that time their refresh on the GPU
     * apart from the frame's (time queries do not nest), the frame's timer started after it.
     */
    private void giVolumes() {
        volumes = new VolumeLighting(assetManager, rootNode);
        if (asked.contains("show-gi")) {
            volumes.showLightOnly();
        }
        switch (scene) {
            case "workshop" -> volumes.add(IrradianceVolume.fixed(new Vector3f(-5f, 0f, -3.5f), new Vector3f(5f, 4f, 3.5f), 1f));
            case "interior" -> volumes.add(IrradianceVolume.fixed(new Vector3f(-7f, -1.6f, -5f), new Vector3f(7f, 2f, 5f), 1f));
            // The strip, the balls and the red wall's face toward them.
            case "bleed" -> volumes.add(IrradianceVolume.fixed(new Vector3f(-6f, -1f, -6f), new Vector3f(6f, 3f, 1f), 1f));
            case "outdoor" -> volumes.outdoors(true);
            default -> throw new IllegalArgumentException("no irradiance volume over the scene " + scene);
        }
        try {
            refreshTimers = renderer.generateProfilingTasks(4);
        } catch (RuntimeException e) {
            refreshTimers = null;
        }
        viewPort.addProcessor(new Bracket(() -> {
            if (refreshTimers != null) {
                renderer.startProfiling(refreshTimers[frame % refreshTimers.length]);
            }
        }));
        viewPort.addProcessor(volumes);
        viewPort.addProcessor(new Bracket(() -> {
            if (refreshTimers != null) {
                renderer.stopProfiling();
            }
            if (frameTimer >= 0) {
                renderer.startProfiling(frameTimer);
            }
        }));
    }

    /** A processor that only runs {@code atPreFrame} where it stands among the view's processors. */
    private record Bracket(Runnable atPreFrame) implements SceneProcessor {
        @Override
        public void initialize(com.jme3.renderer.RenderManager rm, ViewPort vp) {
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
            atPreFrame.run();
        }

        @Override
        public void postQueue(RenderQueue rq) {
        }

        @Override
        public void postFrame(FrameBuffer out) {
        }

        @Override
        public void cleanup() {
        }

        @Override
        public void setProfiler(AppProfiler profiler) {
        }
    }

    /**
     * What the room's bake holds: the SH L0 term (the diffuse light's average) and the mean of the prefiltered cube's mip 0
     * (what a mirror sees), both linear RGB. The probe is found on the root as the box one.
     */
    private String roomProbeLight() {
        for (var light : rootNode.getLocalLightList()) {
            if (light instanceof com.jme3.light.LightProbe probe && probe.getAreaType() == com.jme3.light.LightProbe.AreaType.OrientedBox) {
                var image = probe.getPrefilteredEnvMap().getImage();
                int pixels = image.getWidth() * image.getHeight();
                double[] sum = new double[3];
                for (int face = 0; face < image.getData().size(); face++) {
                    // RGB16F, mip 0 first in each face's data.
                    var data = image.getData(face).duplicate().order(java.nio.ByteOrder.nativeOrder());
                    data.rewind();
                    for (int i = 0; i < pixels * 3; i++) {
                        sum[i % 3] += FastMath.convertHalfToFloat(data.getShort());
                    }
                }
                double n = (double) pixels * image.getData().size();
                var l0 = probe.getShCoeffs()[0];
                return String.format(Locale.ROOT, "SH L0 %.3f %.3f %.3f, mip0 mean %.3f %.3f %.3f", l0.x, l0.y, l0.z,
                        sum[0] / n, sum[1] / n, sum[2] / n);
            }
        }
        return "no room probe";
    }

    /**
     * The word volume: a fixed volume over the scene, every probe captured {@code passes} times (each pass a bounce more, the
     * light read from the volume as the pass before left it), the atlas read back after each and the probes' irradiance
     * worked out by {@link ShL1#irradiance} as the shaders will. What each scene must show, said ok or FAIL:
     * bleed, the red wall in the irradiance facing it and on the white strip near it, not facing away; white-room, the
     * bounces shrinking by the walls' albedo and the light settling under the direct light over (1 - albedo); axes, each
     * probe beside a lit face of the cube lit along that axis, and the probe inside the cube invalid. Last, a pass at 16 and at
     * 8 texels a face, priced a probe.
     */
    private void volume() {
        // inside: the probes the mean is taken over (the white room's lattice reaches a layer behind its walls, as a volume over a room should).
        record Setup(VolumeGrid grid, int passes, java.util.function.Predicate<Vector3f> inside) {
        }
        var setup = switch (scene) {
            case "bleed" -> new Setup(VolumeGrid.fixed(new Vector3f(-3f, -0.75f, -5.6f), 1f, 7, 4, 7), 4, at -> true);
            case "white-room" -> new Setup(VolumeGrid.fixed(new Vector3f(-5.25f, -3f, -5.25f), 1.5f, 8, 5, 8), 30,
                    at -> Math.abs(at.x) < 4f && Math.abs(at.y) < 1.75f && Math.abs(at.z) < 4f);
            case "axes" -> new Setup(VolumeGrid.fixed(new Vector3f(-2f, -2f, -2f), 2f, 3, 3, 3), 2, at -> true);
            default -> throw new IllegalArgumentException("no volume over the scene " + scene);
        };
        var grid = setup.grid();
        var atlas = VolumeCapture.atlasFor(grid);
        var all = new ArrayList<int[]>();
        for (int k = 0; k < grid.counts()[2]; k++) {
            for (int j = 0; j < grid.counts()[1]; j++) {
                for (int i = 0; i < grid.counts()[0]; i++) {
                    all.add(new int[] {i, j, k});
                }
            }
        }
        var capture = new VolumeCapture(assetManager, renderManager, rootNode, 16);
        int timer = renderer.generateProfilingTasks(1)[0];
        var means = new ArrayList<Float>();
        float[] atlasData = null;
        for (int pass = 1; pass <= setup.passes(); pass++) {
            var cost = timed(capture, grid, atlas, all, timer);
            atlasData = readAtlas(grid, atlas);
            float mean = meanIrradiance(grid, atlasData, setup.inside());
            means.add(mean);
            System.out.printf(Locale.ROOT, "VOLUME pass %d mean %.4f valid %d/%d cpu %.2f ms gpu %.2f ms draws %d%n", pass, mean,
                    validProbes(grid, atlasData), grid.probes(), cost[0], cost[1], capture.draws());
        }
        switch (scene) {
            case "bleed" -> bleedVolume(grid, atlasData);
            case "white-room" -> furnaceVolume(means);
            default -> axesVolume(grid, atlasData);
        }
        for (int size : new int[] {16, 8}) {
            var priced = size == 16 ? capture : new VolumeCapture(assetManager, renderManager, rootNode, size);
            timed(priced, grid, atlas, all, timer); // the first pass at a size makes its shaders
            var cost = timed(priced, grid, atlas, all, timer);
            System.out.printf(Locale.ROOT, "VOLUME cost face %d: cpu %.3f ms gpu %.3f ms a probe, %.1f draws a probe (%d probes)%n",
                    size, cost[0] / grid.probes(), cost[1] / grid.probes(), priced.draws() / (float) grid.probes(), grid.probes());
        }
    }

    /** One capture of every probe: the milliseconds it took to give the commands, and the GPU's. */
    private double[] timed(VolumeCapture capture, VolumeGrid grid, FrameBuffer atlas, List<int[]> probes, int timer) {
        renderer.startProfiling(timer);
        long start = System.nanoTime();
        capture.capture(grid, atlas, probes);
        double cpu = (System.nanoTime() - start) / 1e6;
        renderer.stopProfiling();
        while (!renderer.isTaskResultAvailable(timer)) {
            Thread.onSpinWait();
        }
        return new double[] {cpu, renderer.getProfilingTime(timer) / 1e6};
    }

    private float[] readAtlas(VolumeGrid grid, FrameBuffer atlas) {
        var bytes = BufferUtils.createByteBuffer(grid.atlasWidth() * grid.atlasHeight() * 16);
        // glReadPixels reads the viewport: the atlas's whole, then the window's again.
        renderer.setViewPort(0, 0, grid.atlasWidth(), grid.atlasHeight());
        renderer.readFrameBufferWithFormat(atlas, bytes, Image.Format.RGBA32F);
        renderer.setViewPort(0, 0, cam.getWidth(), cam.getHeight());
        var floats = new float[grid.atlasWidth() * grid.atlasHeight() * 4];
        bytes.asFloatBuffer().get(floats);
        return floats;
    }

    /** Probe (i, j, k)'s coefficients as {@link ShL1} keeps them, and in a thirteenth float its validity. */
    private static float[] probeSh(VolumeGrid grid, float[] atlas, int i, int j, int k) {
        var sh = new float[13];
        for (int c = 0; c < 4; c++) {
            int[] texel = grid.texel(i, j, k, c);
            int at = (texel[1] * grid.atlasWidth() + texel[0]) * 4;
            System.arraycopy(atlas, at, sh, c * 3, 3);
            if (c == 0) {
                sh[12] = atlas[at + 3];
            }
        }
        return sh;
    }

    private static int validProbes(VolumeGrid grid, float[] atlas) {
        int valid = 0;
        for (int k = 0; k < grid.counts()[2]; k++) {
            for (int j = 0; j < grid.counts()[1]; j++) {
                for (int i = 0; i < grid.counts()[0]; i++) {
                    valid += probeSh(grid, atlas, i, j, k)[12] > 0.5f ? 1 : 0;
                }
            }
        }
        return valid;
    }

    private static final Vector3f[] AXES = {Vector3f.UNIT_X, Vector3f.UNIT_X.negate(), Vector3f.UNIT_Y,
            Vector3f.UNIT_Y.negate(), Vector3f.UNIT_Z, Vector3f.UNIT_Z.negate()};

    /** The irradiance of the valid probes {@code inside} holds, facing the six axes, red, green and blue averaged. */
    private static float meanIrradiance(VolumeGrid grid, float[] atlas, java.util.function.Predicate<Vector3f> inside) {
        double sum = 0;
        int n = 0;
        for (int k = 0; k < grid.counts()[2]; k++) {
            for (int j = 0; j < grid.counts()[1]; j++) {
                for (int i = 0; i < grid.counts()[0]; i++) {
                    var sh = probeSh(grid, atlas, i, j, k);
                    if (sh[12] < 0.5f || !inside.test(grid.probe(i, j, k))) {
                        continue;
                    }
                    for (var normal : AXES) {
                        var e = ShL1.irradiance(sh, normal);
                        sum += (e[0] + e[1] + e[2]) / 3f;
                        n++;
                    }
                }
            }
        }
        return n == 0 ? 0f : (float) (sum / n);
    }

    private static String rgb(float[] e) {
        return String.format(Locale.ROOT, "%.3f %.3f %.3f (r/g %.2f)", e[0], e[1], e[2], e[0] / Math.max(e[1], 1e-6f));
    }

    /** The probe 0.2 m before the red wall, facing it and away; the white strip under a probe near the wall and one far from it. */
    private static void bleedVolume(VolumeGrid grid, float[] atlas) {
        var wall = probeSh(grid, atlas, 3, 1, 0);
        var facing = ShL1.irradiance(wall, Vector3f.UNIT_Z.negate());
        var away = ShL1.irradiance(wall, Vector3f.UNIT_Z);
        System.out.printf(Locale.ROOT, "VOLUME bleed probe at %s valid %.0f facing the wall %s, away %s%n", grid.probe(3, 1, 0),
                wall[12], rgb(facing), rgb(away));
        var nearStrip = ShL1.irradiance(probeSh(grid, atlas, 3, 0, 1), Vector3f.UNIT_Y.negate());
        var farStrip = ShL1.irradiance(probeSh(grid, atlas, 3, 0, 6), Vector3f.UNIT_Y.negate());
        System.out.printf(Locale.ROOT, "VOLUME bleed strip below %s %s, below %s %s%n", grid.probe(3, 0, 1), rgb(nearStrip),
                grid.probe(3, 0, 6), rgb(farStrip));
        boolean fine = facing[0] > 1.5f * facing[1] && away[0] < 1.15f * away[1] && nearStrip[0] / nearStrip[1] > farStrip[0] / farStrip[1];
        System.out.println("VOLUME bleed " + (fine ? "ok" : "FAIL"));
    }

    /**
     * The white room: each pass adds a bounce, which in a closed room of albedo a is the last one times a; so the steps shrink
     * by at most about a, the light settles, and never passes the first pass over (1 - a). The first two passes are left
     * out of the ratio: a batch reads what the batches before it in its own pass wrote, so they hold more than one bounce.
     */
    private static void furnaceVolume(List<Float> means) {
        int last = means.size() - 1;
        float worst = 0f;
        for (int n = 3; n <= last; n++) {
            float step = means.get(n - 1) - means.get(n - 2);
            if (step > 1e-3f * means.get(last)) {
                worst = Math.max(worst, (means.get(n) - means.get(n - 1)) / step);
            }
        }
        float bound = means.get(0) / (1f - WHITE_ROOM);
        float settled = (means.get(last) - means.get(last - 1)) / means.get(last);
        boolean rising = true;
        for (int n = 1; n <= last; n++) {
            rising &= means.get(n) >= means.get(n - 1) - 1e-4f;
        }
        boolean fine = worst <= WHITE_ROOM + 0.05f && means.get(last) <= bound * 1.02f && Math.abs(settled) < 0.01f && rising;
        System.out.printf(Locale.ROOT, "VOLUME furnace first pass %.4f settled %.4f (x%.2f) bound %.4f, steps shrink by at most %.3f (albedo %.2f), last step %.3f%% %s%n",
                means.get(0), means.get(last), means.get(last) / means.get(0), bound, worst, WHITE_ROOM, settled * 100f, fine ? "ok" : "FAIL");
    }

    /** Each probe beside a lit face of the cube: its linear term along the face's axis, the others small; the one inside invalid. */
    private static void axesVolume(VolumeGrid grid, float[] atlas) {
        var looks = new int[][] {{0, 1, 1, 0}, {1, 0, 1, 1}, {1, 1, 0, 2}};
        boolean fine = true;
        for (var look : looks) {
            var sh = probeSh(grid, atlas, look[0], look[1], look[2]);
            float along = sh[3 + look[3] * 3];
            float most = 0f;
            for (int axis = 0; axis < 3; axis++) {
                if (axis != look[3]) {
                    most = Math.max(most, Math.abs(sh[3 + axis * 3]));
                }
            }
            boolean right = along > 0f && along > 3f * most && sh[12] > 0.5f;
            fine &= right;
            System.out.printf(Locale.ROOT, "VOLUME axes probe at %s c0 %.4f cx %.4f cy %.4f cz %.4f valid %.0f (lit face on +%s) %s%n",
                    grid.probe(look[0], look[1], look[2]), sh[0], sh[3], sh[6], sh[9], sh[12], "XYZ".charAt(look[3]), right ? "ok" : "FAIL");
        }
        var inside = probeSh(grid, atlas, 1, 1, 1);
        fine &= inside[12] < 0.5f;
        System.out.printf(Locale.ROOT, "VOLUME axes probe inside the cube valid %.0f; %s%n", inside[12], fine ? "ok" : "FAIL");
    }

    /** After the frame is drawn: how long the commands took to give. */
    @Override
    public void simpleRender(com.jme3.renderer.RenderManager rm) {
        if (timers != null && !scene.equals("furnace") && !asked.contains("volume")) {
            renderer.stopProfiling();
        }
        submitted += System.nanoTime();
    }

    /**
     * A dark box round the camera, off from 2 s to 5 s: the eye goes from dark to bright and back, the first by a cut and the
     * eye catching up after it. Shots at each cut and once the eye has settled; EYE lines say what it holds.
     */
    private void walk(float tpf) {
        clock += Math.min(tpf, 0.1f);
        if (dark == null) {
            dark = new Geometry("dark", new Box(0.6f, 0.6f, 0.6f));
            var black = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
            black.setColor("Color", new ColorRGBA(0.01f, 0.01f, 0.01f, 1f));
            black.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
            dark.setMaterial(black);
            dark.setShadowMode(ShadowMode.Off);
            dark.setLocalTranslation(cam.getLocation());
            rootNode.attachChild(dark);
        }
        boolean inTheDark = clock < 2f || clock >= 5f;
        if (inTheDark != (dark.getParent() != null)) {
            if (inTheDark) {
                rootNode.attachChild(dark);
            } else {
                dark.removeFromParent();
            }
        }
        float[] shotAt = {1.5f, 2.1f, 4.5f, 5.1f, 11f};
        String[] named = {"dark", "cut-to-bright", "bright-settled", "cut-to-dark", "dark-settled"};
        if (walkStep < shotAt.length && clock >= shotAt[walkStep]) {
            shots.setFileName(scene + "_walk_" + named[walkStep]);
            shots.takeScreenshot();
            walkStep++;
        }
        if (tone != null && clock - lastLogged >= 0.25f && frame > 3) {
            lastLogged = clock;
            var eye = tone.eyeNow(renderer);
            System.out.printf(Locale.ROOT, "EYE t=%.2f frame=%d held=%.2f stops (luminance %.3f) exposure x%.2f measured %.2f stops%n", clock,
                    frame, eye[0], Math.pow(2.0, eye[0]), eye[1], eye[2]);
        }
        if (clock > 11.3f) {
            stop();
        }
    }

    private static double mean(List<Integer> values) {
        return values.stream().mapToInt(Integer::intValue).average().orElse(Double.NaN);
    }

    private void report() {
        var sorted = new ArrayList<>(frames);
        sorted.sort(null);
        double total = 0;
        for (float f : frames) {
            total += f;
        }
        double p99 = sorted.get((int) (sorted.size() * 0.99)) * 1000.0;
        var line = String.format(Locale.ROOT, "%s;%s;%d;%.2f;%.2f%s%n", scene, label, rootNode.getTriangleCount(),
                total / frames.size() * 1000.0, p99, atmosphere == null ? ""
                        : String.format(Locale.ROOT, ";%.1f;%.1f", atmosphere.paintMillis(), atmosphere.probeMillis()));
        try {
            Files.writeString(out.resolve("results.csv"), line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        line = line.stripTrailing() + String.format(Locale.ROOT, ";best=%.2f;draws=%.0f;triangles=%.0f;submit=%.2f;gpu=%.2f%n", sorted.get(0) * 1000.0, mean(calls), mean(drawnTriangles),
                submits.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN),
                gpus.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN));
        System.out.print("RESULT " + line);
        if (occlusion != null) {
            System.out.printf(Locale.ROOT, "occlusion: %d geometries left out, %d boxes asked in the last frame%n", occlusion.culled(), occlusion.asked());
        }
        if (clusters != null) {
            System.out.printf(Locale.ROOT, "clusters: %d lights sorted, %.3f ms a frame to sort them%n", clusters.sorted(), sortMillis / frames.size());
        }
        if (volumes != null) {
            System.out.printf(Locale.ROOT, "VOLUME refresh a frame: cpu %.3f ms gpu %.3f ms, %.1f probes (the frame's gpu above leaves it out)%n",
                    refreshCpus.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN),
                    refreshGpus.stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN), mean(refreshed));
        }
        if (localFilter != null) {
            System.out.println("local shadows: maps drawn " + localFilter.mapsDrawn() + ", kept " + localFilter.mapsKept() + " (last frame)");
        }
    }
}
