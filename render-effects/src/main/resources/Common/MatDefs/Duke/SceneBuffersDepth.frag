#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_Depth;
varying vec2 ndc;

// Eight steps of a 24-bit depth behind the drawn one: the lit pass works the same surface's depth out in another program,
// and a step's rounding the other way must not hide it.
const float LEEWAY = 8.0 / 16777216.0;

void main() {
    float depth = texture2D(m_Depth, ndc * 0.5 + 0.5).r;
    gl_FragDepth = depth < 1.0 ? min(depth + LEEWAY, 1.0) : 1.0;
}
