#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/MatDefs/Duke/VolumeCapture.glsllib"
#import "Common/MatDefs/Duke/IrradianceVolume.glsllib"

// A probe that sees this share of back faces or more stands inside something: invalid (plan decision 5).
const float MOST_BACKS = 0.25;

uniform sampler2D m_Radiance;
uniform int m_FaceSize;
uniform int m_Slot;

varying vec2 texCoord;

// Drawn over the probe's four atlas texels: coefficient c of ShL1.project; in c0's alpha 1 for a valid probe, in cx's 1 for
// one inside a wall (both 0: not captured yet).
void main() {
    int c = int(texCoord.x * 4.0);
    vec3 sum = vec3(0.0);
    float hits = 0.0;
    float backs = 0.0;
    for (int face = 0; face < 6; face++) {
        for (int v = 0; v < m_FaceSize; v++) {
            for (int u = 0; u < m_FaceSize; u++) {
                ivec2 uv = ivec2(u, v);
                vec4 radiance = texelFetch(m_Radiance, ivec2(face, m_Slot) * m_FaceSize + uv, 0);
                vec3 d = normalize(cubeDirection(face, cubeTexel(uv, m_FaceSize)));
                float basis = c == 0 ? VOLUME_Y0 : VOLUME_Y1 * (c == 1 ? d.x : c == 2 ? d.y : d.z);
                sum += radiance.rgb * (basis * cubeSolidAngle(uv, m_FaceSize));
                hits += step(0.25, radiance.a);
                backs += step(0.75, radiance.a);
            }
        }
    }
    float valid = backs == 0.0 || backs < MOST_BACKS * hits ? 1.0 : 0.0;
    gl_FragColor = vec4(sum, c == 0 ? valid : c == 1 ? 1.0 - valid : 1.0);
}
