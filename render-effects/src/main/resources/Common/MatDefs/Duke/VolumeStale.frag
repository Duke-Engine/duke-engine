#import "Common/ShaderLib/GLSLCompat.glsllib"

// Drawn over the whole atlas, multiplying it: a probe's third texel's alpha (its light's hour, 1 when captured under the
// light there is now) goes to 0, every other value stays.
void main() {
    gl_FragColor = int(gl_FragCoord.x) % 4 == 2 ? vec4(1.0, 1.0, 1.0, 0.0) : vec4(1.0);
}
