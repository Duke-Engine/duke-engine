#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_Raw;
uniform sampler2D m_History;
uniform sampler2D m_Velocity;
uniform float m_Fresh;

varying vec2 texCoord;

// The share of this frame's visibility where its search had the whole radius on the screen, and where it had none of it.
// Near an edge the search misses what stands past it: a crease whose far wall turned out of view would brighten in a few
// frames. There the visibility the surface had while the wall was in the picture is kept, and only fades to this frame's,
// by the fourth power of the share of the search the screen holds: a pixel half its radius from the edge takes 8% a frame.
const float WHOLE = 1.0;
const float NONE = 0.02;
// How far apart in depth, as a share of it, the history and the pixel can be and be the same surface.
const float SAME_SURFACE = 0.03;

void main() {
    ivec2 cell = ivec2(gl_FragCoord.xy);
    vec4 raw = texelFetch(m_Raw, cell, 0);
    vec2 before = texCoord - texelFetch(m_Velocity, cell, 0).rg;
    vec4 history = texture2D(m_History, before);
    // Fresh targets hold whatever was in memory, NaN too, which fails every comparison: none of it is trusted.
    bool trusted = m_Fresh < 0.5 && raw.g > 0.0 && history.g > 0.0 && history.r >= 0.0 && all(greaterThan(before, vec2(0.0))) && all(lessThan(before, vec2(1.0)))
            && abs(history.g - raw.g) < SAME_SURFACE * raw.g;
    float onScreen = raw.b;
    float share = trusted ? mix(NONE, WHOLE, onScreen * onScreen * onScreen * onScreen) : 1.0;
    gl_FragColor = vec4(mix(history.r, raw.r, share), raw.g, 1.0, 1.0);
}
