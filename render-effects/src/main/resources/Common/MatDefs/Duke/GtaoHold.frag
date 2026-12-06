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
// By that share alone the kept visibility still gave way while the far wall was leaving the picture (a pixel near its
// radius from the edge takes most of this frame's). So b also holds the share the kept visibility had, and a last frame's:
// while a surface turns to the edge (this frame's share is less than last frame's), and after until the kept share has
// come down to within this of this frame's, the kept visibility takes only NONE of this frame's. In 16 bits a 2% step
// stops short of where it goes by up to 1.2%: closer than this is settled.
const float SETTLED = 1.0 / 64.0;
// How far apart in depth, as a share of it, the history and the pixel can be and be the same surface.
const float SAME_SURFACE = 0.03;

void main() {
    ivec2 cell = ivec2(gl_FragCoord.xy);
    vec4 raw = texelFetch(m_Raw, cell, 0);
#ifdef HALF
    // The motion of the pixel this one stands for, the one of its 2x2 block the trace wrote in alpha; texCoord is this
    // pixel's own centre, where the history's pixels are too, so a still picture reads its history without blending its
    // neighbours in.
    int which = int(raw.a + 0.5);
    ivec2 home = min(cell * 2 + ivec2(which & 1, which >> 1), textureSize(m_Velocity, 0) - 1);
    vec2 before = texCoord - texelFetch(m_Velocity, home, 0).rg;
#else
    vec2 before = texCoord - texelFetch(m_Velocity, cell, 0).rg;
#endif
    vec4 history = texture2D(m_History, before);
    // Fresh targets hold whatever was in memory, NaN too, which fails every comparison: none of it is trusted, in any channel.
    // A NaN in the kept share alone (b) left the visibility trusted but never held, and the bilinear read spread it over the
    // whole picture: at 1920x1080 nothing was held at all, and a wall's crease brightened as its far side left the view.
    bool trusted = m_Fresh < 0.5 && raw.g > 0.0 && history.g > 0.0 && all(greaterThanEqual(history, vec4(0.0)))
            && all(greaterThan(before, vec2(0.0))) && all(lessThan(before, vec2(1.0))) && abs(history.g - raw.g) < SAME_SURFACE * raw.g;
    bool holding = trusted && raw.b < history.b && (raw.b < history.a || raw.b < history.b - SETTLED);
    float onScreen = raw.b;
    float share = holding ? NONE : mix(NONE, WHOLE, onScreen * onScreen * onScreen * onScreen);
    // Not trusted: this frame's alone, not mixed with a share of 1, which keeps a NaN of the history.
    gl_FragColor = trusted ? vec4(mix(history.r, raw.r, share), raw.g, mix(history.b, raw.b, share), raw.b) : raw.rgbb;
}
