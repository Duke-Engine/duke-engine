#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_Target;
uniform sampler2D m_Shown;
uniform float m_Rate;

// Drawn over the whole atlas. A probe's coefficients go a share of the way to the captured ones and its weight (c0's alpha)
// toward its validity, so that a capture is never a step in the picture; whether it is inside a wall (cx's alpha) is
// taken at once.
void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    int c = texel.x % 4;
    ivec2 first = ivec2(texel.x - c, texel.y);
    float target = texelFetch(m_Target, first, 0).a;
    float shown = texelFetch(m_Shown, first, 0).a;
    float inside = texelFetch(m_Target, first + ivec2(1, 0), 0).a;
    // A probe not yet shown takes its light at once and fades in by its weight: mixed up from nothing, it would darken
    // what its neighbours give.
    float rate = max(m_Rate, 1.0 - shown);
    vec3 rgb = mix(texelFetch(m_Shown, texel, 0).rgb, texelFetch(m_Target, texel, 0).rgb, rate);
    float weight = inside > 0.5 ? 0.0 : mix(shown, target, m_Rate);
    gl_FragColor = vec4(rgb, c == 0 ? weight : c == 1 ? inside : 1.0);
}
