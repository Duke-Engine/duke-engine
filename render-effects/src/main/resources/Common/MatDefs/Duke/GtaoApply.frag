#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/MultiSample.glsllib"

uniform COLORTEXTURE m_Texture;
uniform sampler2D m_Occlusion;
uniform sampler2D m_Albedo;
#ifdef HALF
uniform sampler2D m_Depth;
uniform sampler2D m_Surface;
uniform mat4 m_ProjectionInverse;
#endif

varying vec2 texCoord;

// The integral is a lower bound of what a crease keeps from the sky; a power over it shows it as the eye expects.
const float STRENGTH = 1.6;
// How far apart in depth, as a share of it, two pixels can be and still count as one surface.
const float SAME_SURFACE = 0.03;

// Jimenez 2016: light that bounces between the walls of a crease comes back, more of it the lighter they are.
vec3 multiBounce(float visibility, vec3 albedo) {
    vec3 a = 2.0404 * albedo - 0.3324;
    vec3 b = -4.7951 * albedo + 0.6417;
    vec3 c = 2.7552 * albedo + 0.6903;
    return max(vec3(visibility), ((visibility * a + b) * visibility + c) * visibility);
}

void main() {
    vec4 colour = getColor(m_Texture, texCoord);
#ifdef HALF
    // The occlusion is half the size: this pixel's own distance along the view (0 where nothing solid stands, as the
    // trace writes it) is what its 5x5 is gathered against.
    float depth = texture2D(m_Depth, texCoord).r;
    vec3 normal = texture2D(m_Surface, texCoord).xyz;
    vec4 at = m_ProjectionInverse * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
    vec2 centre = vec2(1.0, depth < 1.0 && dot(normal, normal) >= 0.5 ? -at.z / at.w : 0.0);
#else
    vec2 centre = texture2D(m_Occlusion, texCoord).rg;
#endif
    // Water (0.5 in the albedo's alpha) is a surface of its own to look through, not a crease to darken.
    if (centre.g <= 0.0 || abs(texture2D(m_Albedo, texCoord).a - 0.5) < 0.25) {
        #ifdef ONLY_OCCLUSION
            gl_FragColor = vec4(1.0);
        #else
            gl_FragColor = colour;
        #endif
        return;
    }
    // The first pass left a grain of directions and offsets, a new one each TAA frame: a 5x5 patch takes it back
    // together, over what is the same surface and only that.
    float sum = 0.0;
    float total = 0.0;
#ifdef HALF
    // The 5x5 of the half-size occlusion round this pixel's 2x2 block. A surface too thin for any of its pixels to have
    // been traced takes the visibility of the one nearest it in depth.
    ivec2 block = ivec2(gl_FragCoord.xy) / 2;
    ivec2 last = textureSize(m_Occlusion, 0) - 1;
    float nearest = 1e30;
    float nearestVisibility = 1.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 tap = texelFetch(m_Occlusion, clamp(block + ivec2(x, y), ivec2(0), last), 0).rg;
            float off = abs(tap.g - centre.g);
            if (tap.g > 0.0 && off < nearest) {
                nearest = off;
                nearestVisibility = tap.r;
            }
            float weight = tap.g > 0.0 ? max(0.0, 1.0 - off / (SAME_SURFACE * centre.g)) : 0.0;
            sum += tap.r * weight;
            total += weight;
        }
    }
    float visibility = pow(total > 0.0 ? sum / total : nearestVisibility, STRENGTH);
#else
    vec2 texel = 1.0 / vec2(textureSize(m_Occlusion, 0));
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 tap = texture2D(m_Occlusion, texCoord + vec2(x, y) * texel).rg;
            float weight = tap.g > 0.0 ? max(0.0, 1.0 - abs(tap.g - centre.g) / (SAME_SURFACE * centre.g)) : 0.0;
            sum += tap.r * weight;
            total += weight;
        }
    }
    float visibility = pow(sum / total, STRENGTH);
#endif
    #ifdef ONLY_OCCLUSION
        // The window turns linear to sRGB: undone, so a pixel of the shot reads as the visibility does.
        gl_FragColor = vec4(vec3(pow(visibility, 2.2)), 1.0);
    #else
        // shortcut: the lit colour squeezed into 0..1 stands for the surface's own, SceneBuffers holds no albedo; give
        // it a channel when something else needs the albedo too.
        vec3 albedo = colour.rgb / (colour.rgb + 1.0);
        gl_FragColor = vec4(colour.rgb * multiBounce(visibility, albedo), colour.a);
    #endif
}
