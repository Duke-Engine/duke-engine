package uz.dukeengine.render;

/**
 * Four steps of picture against cost, for a game's settings menu: each a {@link PictureSettings} a game may still change
 * one thing of. What saves time without changing the look (instancing, levels of detail, occlusion culling, clustered
 * lights) is on at every step. What each costs on the bench is in the render plan's notes (step 4.4).
 */
public enum Quality {

    /** For weak and old GPUs and phones: no screen-space effects, FXAA, one narrow filter for the sun's shadows. */
    LOW,
    /** Ambient occlusion and contact shadows, two local lights with shadows, still FXAA. */
    MEDIUM,
    /** Temporal anti-aliasing, soft sun shadows, reflections and the shafts, four local shadows, the irradiance volumes. */
    HIGH,
    /** Everything: eight local shadows. The volumes are the bounce of light on High and Epic; screen-space GI is on neither. */
    EPIC;

    /** The settings of this step. */
    public PictureSettings settings() {
        var full = PictureSettings.FULL;
        return switch (this) {
            case LOW -> new PictureSettings(false, true, AntiAliasing.FXAA, full.exposure(), full.atmosphere(), false, false, 0,
                    full.occlusionRadius(), full.autoExposure(), full.fogDensity(), full.fogFalloff(), false, false, full.lens(), full.lut(),
                    full.vignette(), true, false, false, full.water(), true, true, true, full.occlusionResolution());
            case MEDIUM -> new PictureSettings(true, true, AntiAliasing.FXAA, full.exposure(), full.atmosphere(), false, true, 2,
                    full.occlusionRadius(), full.autoExposure(), full.fogDensity(), full.fogFalloff(), false, false, full.lens(), full.lut(),
                    full.vignette(), true, false, false, full.water(), true, true, true, full.occlusionResolution());
            case HIGH -> full.withScreenSpaceGi(false);
            case EPIC -> full.withScreenSpaceGi(false).withLocalShadows(8);
        };
    }
}
