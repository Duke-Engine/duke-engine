package com.jme3.light;

import com.jme3.renderer.Camera;
import com.jme3.renderer.Renderer;
import com.jme3.shader.Shader;

/**
 * duke-engine: volumes of irradiance probes a view keeps over the world, which the physically based lighting reads per
 * pixel for its diffuse indirect light instead of the light probes' (uz.dukeengine.render.VolumeLighting). The fork's
 * lighting logic needs this much of them, the rest lives with the renderer's own code.
 */
public interface IrradianceVolumes {

    /** Whether the volumes are bound for this camera this frame, so what it draws may read them. */
    boolean drawsFor(Camera camera);

    /**
     * Binds what the shader reads the volumes from (see {@code Common/MatDefs/Duke/IrradianceVolume.glsllib}) to texture
     * units from {@code unit} on.
     *
     * @return the next free texture unit
     */
    int bind(Renderer renderer, Shader shader, int unit);
}
