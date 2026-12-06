#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_Depth;
uniform sampler2D m_Surface;
uniform mat4 m_ProjectionInverse;
uniform float m_Radius;
uniform float m_Focal;
uniform int m_Frame;

varying vec2 texCoord;

// Ground truth ambient occlusion, Jimenez et al. 2016: for a few slices of the view through the pixel, the highest horizon
// each side finds, and the cosine-weighted share of the hemisphere in between, worked out in closed form.
// Four, not two: with two, the ground round thin grass found a blade in one frame's directions and none in the next, a
// grain the 5x5 and TAA could not hold still (the main part of what flickered in a forest standing still).
const int SLICES = 4;
const int STEPS = 5;
const float PI = 3.14159265;
const float HALF_PI = 1.57079633;
// A radius wider than this share of the picture's height (192 pixels at 1800 lines) is not walked to its end: far samples
// are cache misses for hardly any darkness. A share, not pixels: 192 pixels at 1080 lines reached 1.7 times as far in the
// world, so a crease's halo was 1.7 times as wide on the screen as at 1800 lines, and a fast turn that took the crease out
// of view changed enough of the picture at once to pop (romchi's stairs).
const float MOST_SHARE = 192.0 / 1800.0;
// A radius of less than this many pixels sees nothing a pixel does not; the occlusion fades out up to it.
const float FADE_FROM = 1.5;
const float FADE_TO = 4.0;
// What stands in the outer share of the radius that this is counts less and less, to nothing at the radius.
const float FALLOFF = 0.6;

vec3 viewAt(vec2 uv, float depth) {
    vec4 at = m_ProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return at.xyz / at.w;
}

// How far from the pixel centre p the screen's last pixel centres are along d, in pixels.
float roomTo(vec2 p, vec2 d, vec2 size) {
    vec2 room = vec2(1e9);
    if (d.x != 0.0) room.x = ((d.x > 0.0 ? size.x - 0.5 : 0.5) - p.x) / d.x;
    if (d.y != 0.0) room.y = ((d.y > 0.0 ? size.y - 0.5 : 0.5) - p.y) / d.y;
    return max(min(room.x, room.y), 0.0);
}

void main() {
#ifdef HALF
    // Half the width and height (GtaoFilter): this pixel stands for the nearest of its 2x2 block of the depth's, which one
    // written in alpha for GtaoHold. The nearest: a blade of grass a pixel wide, in front of the ground, is traced wherever
    // it crosses a block; standing for the top left pixel, it was traced only in every other column and the rest of it took
    // the ground's light, which came and went as the view turned.
    ivec2 full = textureSize(m_Depth, 0);
    ivec2 block = ivec2(gl_FragCoord.xy) * 2;
    ivec2 home = min(block, full - 1);
    float depth = texelFetch(m_Depth, home, 0).r;
    float which = 0.0;
    for (int i = 1; i < 4; i++) {
        ivec2 other = min(block + ivec2(i & 1, i >> 1), full - 1);
        float d = texelFetch(m_Depth, other, 0).r;
        if (d < depth) {
            depth = d;
            home = other;
            which = float(i);
        }
    }
    vec2 homeUv = (vec2(home) + 0.5) / vec2(full);
    vec3 normal = texelFetch(m_Surface, home, 0).xyz;
    #define HOME_UV homeUv
    // The cap and the fade are reckoned in the screen's pixels, as at full size: the same reach, a crease as dark as it was.
    #define SCREEN_PIXELS 2.0
#else
    float depth = texture2D(m_Depth, texCoord).r;
    vec3 normal = texture2D(m_Surface, texCoord).xyz;
    #define HOME_UV texCoord
    #define SCREEN_PIXELS 1.0
#endif
    if (depth >= 1.0 || dot(normal, normal) < 0.5) {
        gl_FragColor = vec4(1.0, 0.0, 0.0, 1.0);
        return;
    }
    normal = normalize(normal);
    vec3 at = viewAt(HOME_UV, depth);
    vec3 toEye = normalize(-at);
#ifdef HALF
    vec2 size = vec2((full + 1) / 2);
    vec2 centre = floor(gl_FragCoord.xy) + 0.5;
#else
    vec2 size = vec2(textureSize(m_Depth, 0));
    vec2 centre = texCoord * size;
#endif

    float radiusPixels = m_Radius * m_Focal / -at.z;
    // The cap holds at the middle of the picture: off its axis a pixel is less of the world (by the cosine of the
    // angle off it), and a cap of the same pixels took less of the radius there, a crease paling as it turned to the edge.
    float pixels = min(radiusPixels, MOST_SHARE * float(textureSize(m_Depth, 0).y) / SCREEN_PIXELS * length(at) / -at.z);
    float falloffMul = -1.0 / (m_Radius * FALLOFF);
    float falloffAdd = 1.0 / FALLOFF;

    // Interleaved gradient noise (Jimenez 2014) for the direction and the offset along the steps, turned each TAA frame:
    // a fixed handful of offsets made every far sample cross an edge at the same place for a whole patch, so a deep crease
    // came out in square steps; noise that moves on each frame leaves a grain the next pass and TAA take away.
    // The second number must not be the first plus a constant (the noise is linear in the pixel), as in Ssgi.frag.
    vec2 turned = gl_FragCoord.xy + 5.588238 * float(m_Frame);
    float turn = fract(52.9829189 * fract(dot(turned, vec2(0.06711056, 0.00583715))));
    float stepJitter = fract(52.9829189 * fract(dot(turned.yx + vec2(47.0, 17.0), vec2(0.06711056, 0.00583715))));

    // The slices turn evenly round the view ray, not round the screen's axis: off the middle of the picture, directions even
    // on the screen bunch the slices round the ray, and a bare wall lost a few per cent of its sky as it turned to the edge
    // (the stairs' wall 4.6 luma over the gate's turn, 0.6 so). Each is marched on the screen along the line its plane makes.
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), toEye));
    vec3 up = cross(toEye, right);
    float visibility = 0.0;
    for (int slice = 0; slice < SLICES; slice++) {
        float phi = PI * (turn + float(slice)) / float(SLICES);
        vec3 plane = cos(phi) * right + sin(phi) * up;
        vec2 direction = normalize(plane.xy * -at.z + at.xy * plane.z);
        vec3 across = plane - dot(plane, toEye) * toEye;
        vec3 axis = normalize(cross(plane, toEye));
        vec3 inPlane = normal - axis * dot(normal, axis);
        float planeLength = length(inPlane);
        float cosNormal = clamp(dot(inPlane, toEye) / max(planeLength, 1e-5), -1.0, 1.0);
        float n = (dot(across, inPlane) < 0.0 ? -1.0 : 1.0) * acos(cosNormal);

        // Each side starts as low as the tangent plane and rises as the samples find something.
        float lowSide = cos(n + HALF_PI);
        float lowOther = cos(n - HALF_PI);
        float horizonSide = lowSide;
        float horizonOther = lowOther;
        // A step past the screen's edge is taken at the edge, on the slice: what stands off the screen is unknown, and the
        // last pixel the slice has (the near part of the wall of a corner turning out of view) is a horizon still, where a
        // step left out was none, and a crease brightened as its far side left the picture.
        vec2 room = vec2(roomTo(centre, direction, size), roomTo(centre, -direction, size));
        for (int step = 0; step < STEPS; step++) {
            float s = (float(step) + stepJitter) / float(STEPS);
            float along = s * s * pixels + 1.0;
            for (int side = 0; side < 2; side++) {
                vec2 pixel = floor(centre + (side == 0 ? direction * min(along, room.x) : -direction * min(along, room.y))) + 0.5;
                if (any(lessThan(pixel, vec2(0.0))) || any(greaterThan(pixel, size))) {
                    continue;
                }
#ifdef HALF
                // The depth's own pixel under the step, odd ones too: read only at even ones, a blade of grass a pixel
                // wide was there for every search in one frame and for none in the next as it crossed a column.
                vec2 offset = side == 0 ? direction * min(along, room.x) : -direction * min(along, room.y);
                ivec2 tap = clamp(ivec2(floor(vec2(home) + 0.5 + offset * 2.0)), ivec2(0), full - 1);
                vec2 uv = (vec2(tap) + 0.5) / vec2(full);
                float d = texelFetch(m_Depth, tap, 0).r;
#else
                vec2 uv = pixel / size;
                float d = texture2D(m_Depth, uv).r;
#endif
                if (d >= 1.0) {
                    continue;
                }
                // A pixel's centre is off the slice by up to half a pixel: what is measured is its place in the slice, so
                // that a flat floor finds its own tangent and nothing more.
                vec3 delta = viewAt(uv, d) - at;
                delta -= axis * dot(delta, axis);
                float dist = max(length(delta), 1e-5);
                float weight = clamp(dist * falloffMul + falloffAdd, 0.0, 1.0);
                if (side == 0) {
                    horizonSide = max(horizonSide, mix(lowSide, dot(delta, toEye) / dist, weight));
                } else {
                    horizonOther = max(horizonOther, mix(lowOther, dot(delta, toEye) / dist, weight));
                }
            }
        }
        float h0 = n + clamp(-acos(horizonOther) - n, -HALF_PI, HALF_PI);
        float h1 = n + clamp(acos(horizonSide) - n, -HALF_PI, HALF_PI);
        float sinN = sin(n);
        float arc0 = (cosNormal + 2.0 * h0 * sinN - cos(2.0 * h0 - n)) * 0.25;
        float arc1 = (cosNormal + 2.0 * h1 * sinN - cos(2.0 * h1 - n)) * 0.25;
        visibility += planeLength * (arc0 + arc1);
    }
    visibility = clamp(visibility / float(SLICES), 0.0, 1.0);
    visibility = mix(1.0, visibility, smoothstep(FADE_FROM, FADE_TO, radiusPixels * SCREEN_PIXELS));
    // How much of the search the screen holds, by the nearest edge: GtaoHold keeps the last frames' visibility where it is little.
    vec2 edge = min(centre, size - centre);
#ifdef HALF
    gl_FragColor = vec4(visibility, -at.z, clamp(min(edge.x, edge.y) / pixels, 0.0, 1.0), which);
#else
    gl_FragColor = vec4(visibility, -at.z, clamp(min(edge.x, edge.y) / pixels, 0.0, 1.0), 1.0);
#endif
}
