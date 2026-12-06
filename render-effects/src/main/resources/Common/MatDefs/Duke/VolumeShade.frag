#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/Lighting.glsllib"
#import "Common/MatDefs/Duke/VolumeCapture.glsllib"
// The bounce comes from the probes captured under the light there is now only.
#define VOLUME_SKIP_STALE
#import "Common/MatDefs/Duke/IrradianceVolume.glsllib"

const int BATCH = 8;
const int MOST_LIGHTS = 16;
const int SUNLESS = 16;
// The diffuse colour of what is not drawn by PBRLighting, whose own SceneBuffers write none.
const vec3 GREY = vec3(0.5);
const float PI = 3.14159265;

uniform int m_FaceSize;
uniform sampler2D m_Surface;
uniform sampler2D m_Marks;
uniform sampler2D m_Albedo;
uniform sampler2D m_Emissive;
uniform sampler2D m_Depth;
uniform vec3 m_Probes[BATCH];
uniform vec2 m_NearFar;
uniform vec3 m_SunDirection;
uniform vec3 m_SunColour;
uniform sampler2D m_SunMap;
uniform mat4 m_SunMatrix;
uniform vec2 m_SunBias;
uniform vec4 m_Lights[MOST_LIGHTS * 3];
uniform int m_LightCount;
uniform vec3 m_Sky[9];
uniform sampler2D m_Atlas;
uniform vec3 m_VolumeOrigin;
uniform float m_VolumeSpacing;
uniform vec3 m_VolumeCounts;
uniform vec3 m_VolumeFirst;
uniform vec3 m_SunlessFrom[SUNLESS];
uniform vec3 m_SunlessTo[SUNLESS];

vec3 sky(vec3 d) {
    vec3 radiance = m_Sky[0]
            + m_Sky[1] * d.y + m_Sky[2] * d.z + m_Sky[3] * d.x
            + m_Sky[4] * d.y * d.x + m_Sky[5] * d.y * d.z + m_Sky[6] * (3.0 * d.z * d.z - 1.0)
            + m_Sky[7] * d.z * d.x + m_Sky[8] * (d.x * d.x - d.y * d.y);
    return max(radiance, vec3(0.0));
}

// How much of the sun reaches the point: 2x2 taps of its depth map, weighted bilinearly; 1 outside the map.
float sunVisibility(vec3 point, vec3 normal) {
    vec4 at = m_SunMatrix * vec4(point + normal * m_SunBias.x, 1.0);
    vec3 uvz = at.xyz / at.w * 0.5 + 0.5;
    if (any(lessThan(uvz, vec3(0.0))) || any(greaterThan(uvz, vec3(1.0)))) {
        return 1.0;
    }
    ivec2 size = textureSize(m_SunMap, 0);
    vec2 st = uvz.xy * vec2(size) - 0.5;
    vec2 along = st - floor(st);
    ivec2 first = ivec2(floor(st));
    vec4 lit;
    for (int k = 0; k < 4; k++) {
        ivec2 texel = clamp(first + ivec2(k & 1, k >> 1), ivec2(0), size - 1);
        lit[k] = uvz.z - m_SunBias.y <= texelFetch(m_SunMap, texel, 0).r ? 1.0 : 0.0;
    }
    return mix(mix(lit.x, lit.y, along.x), mix(lit.z, lit.w, along.x), along.y);
}

// a: 0 where the ray met nothing (the sky), 0.5 a face's front, 1 its back (no light, as DDGI does).
void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    int face = pixel.x / m_FaceSize;
    int slot = pixel.y / m_FaceSize;
    vec3 ray = cubeDirection(face, cubeTexel(pixel - ivec2(face, slot) * m_FaceSize, m_FaceSize));
    float depth = texelFetch(m_Depth, pixel, 0).r;
    if (depth >= 1.0) {
        gl_FragColor = vec4(sky(normalize(ray)), 0.0);
        return;
    }
    if (texelFetch(m_Marks, pixel, 0).b > 0.5) {
        gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    float near = m_NearFar.x;
    float far = m_NearFar.y;
    // The ray's major axis is 1, so the view depth is how far along it the point is.
    vec3 point = m_Probes[slot] + ray * (near * far / (far - depth * (far - near)));

    // The face camera's view axes: x along s, y along t, z back toward the probe.
    vec3 forward = cubeDirection(face, vec2(0.0));
    vec3 right = cubeDirection(face, vec2(1.0, 0.0)) - forward;
    vec3 up = cubeDirection(face, vec2(0.0, 1.0)) - forward;
    vec3 seen = texelFetch(m_Surface, pixel, 0).xyz;
    vec3 normal = normalize(right * seen.x + up * seen.y - forward * seen.z);
    vec4 albedo = texelFetch(m_Albedo, pixel, 0);
    vec3 diffuse = albedo.a > 0.0 ? albedo.rgb : GREY;

    // Inside a room the sun never reaches the picture draws no directional light, the sun's or another's.
    bool sunless = false;
    for (int i = 0; i < SUNLESS; i++) {
        sunless = sunless || all(greaterThan(point, m_SunlessFrom[i])) && all(lessThan(point, m_SunlessTo[i]));
    }
    // No sun leaves its map and matrix unset, and their NaN would not be taken away by a colour of 0.
    vec3 light = vec3(0.0);
    if (!sunless && any(greaterThan(m_SunColour, vec3(0.0)))) {
        light = m_SunColour * max(0.0, dot(normal, -m_SunDirection)) * sunVisibility(point, normal);
    }
    for (int i = 0; i < m_LightCount; i++) {
        vec4 colour = m_Lights[i * 3];
        if (sunless && colour.w < 0.5) {
            continue;
        }
        vec4 lightDir;
        vec3 lightVec;
        lightComputeDir(point, colour.w, m_Lights[i * 3 + 1], lightDir, lightVec);
        float falloff = lightDir.w;
        if (colour.w > 1.0) {
            falloff *= computeSpotFalloff(m_Lights[i * 3 + 2], lightVec);
        }
        light += colour.rgb * max(0.0, dot(normal, lightDir.xyz)) * falloff;
    }
    // PBRLighting's lights are irradiance over pi already; the volume's is irradiance.
    vec3 bounce = volumeIrradiance(m_Atlas, m_VolumeOrigin, m_VolumeSpacing, m_VolumeCounts, m_VolumeFirst, point, normal, normal).rgb / PI;
    gl_FragColor = vec4(diffuse * (light + bounce) + texelFetch(m_Emissive, pixel, 0).rgb, 0.5);
}
