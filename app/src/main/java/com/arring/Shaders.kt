package com.arring

const val BACKGROUND_VERTEX = """#version 300 es
uniform vec2 uScale;
out vec2 vUv;
void main() {
    vec2 corner = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1));
    vUv = vec2(corner.x, 1.0 - corner.y);
    gl_Position = vec4((corner * 2.0 - 1.0) * uScale, 0.0, 1.0);
}
"""

const val BACKGROUND_FRAGMENT = """#version 300 es
precision mediump float;
uniform sampler2D uImage;
in vec2 vUv;
out vec4 color;
void main() {
    color = vec4(texture(uImage, vUv).rgb, 1.0);
}
"""

const val MESH_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
uniform mat4 uModel;
uniform mat4 uProjection;
out vec3 vNormal;
out vec3 vLocal;
void main() {
    mat3 model = mat3(uModel);
    vNormal = model * (aNormal / vec3(dot(model[0], model[0]), dot(model[1], model[1]), dot(model[2], model[2])));
    vLocal = aPosition;
    gl_Position = uProjection * uModel * vec4(aPosition, 1.0);
}
"""

const val METAL_FRAGMENT = """#version 300 es
precision highp float;
uniform mat4 uModel;
uniform float uTime;
in vec3 vNormal;
in vec3 vLocal;
out vec4 color;

float hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 cell = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 o = vec2(0.0, 1.0);
    return mix(
        mix(mix(hash(cell), hash(cell + o.yxx), f.x), mix(hash(cell + o.xyx), hash(cell + o.yyx), f.x), f.y),
        mix(mix(hash(cell + o.xxy), hash(cell + o.yxy), f.x), mix(hash(cell + o.xyy), hash(cell + o.yyy), f.x), f.y),
        f.z
    );
}

float studio(vec3 d) {
    float sky = mix(0.5, 1.0, smoothstep(-0.7, 0.9, d.y));
    float key = smoothstep(0.6, 0.95, dot(d, normalize(vec3(-0.5, 0.75, 0.6))));
    float rim = smoothstep(0.8, 0.98, dot(d, normalize(vec3(0.85, 0.1, 0.4))));
    float sweep = smoothstep(0.9, 1.0, dot(d, normalize(vec3(sin(uTime * 0.9), 0.4, 0.8))));
    return sky + key * 0.7 + rim * 0.4 + sweep * 0.9;
}

void main() {
    float depth = (mat3(uModel) * vLocal).z / length(uModel[0].xyz);
    if (depth < -0.1) discard;
    vec3 n = normalize(vNormal);
    float t = uTime;
    float around = atan(vLocal.z, vLocal.x);
    float v = vLocal.y / 0.3675;

    vec3 gold = vec3(1.0, 0.77, 0.45);
    vec3 silver = vec3(0.92, 0.95, 1.0);
    vec3 dark = vec3(0.07, 0.07, 0.1);

    float tideA = 0.5 + 0.5 * sin(around * 2.0 + t * 0.55 + 1.3 * sin(around * 3.0 - t * 0.4) + v * 0.7);
    float tideB = 0.5 + 0.5 * sin(around * 3.0 - t * 0.45 + 1.1 * sin(around * 2.0 + t * 0.33) - v * 0.9 + 2.0);
    float goldness = smoothstep(0.35, 0.8, tideA);
    float silverness = smoothstep(0.45, 0.9, tideB) * (1.0 - goldness);
    vec3 base = mix(mix(dark, silver * 0.8, silverness), gold * 0.85, goldness);
    float paleness = max(goldness, silverness);

    float engraving = sin(v * 28.0 + 3.0 * sin(around * 7.0 + t * 0.5)) * sin(v * 28.0 - 3.0 * sin(around * 5.0 - t * 0.4));
    base *= 1.0 + 0.16 * engraving;

    float n0 = 1e-4 + fwidth(v) * 0.3675;
    vec3 strands = vec3(0.0);
    float cover = 0.0;
    float pulses = 0.0;
    for (int family = 0; family < 4; family++) {
        float f = float(family);
        float waves = 4.0 + f * 3.0;
        float travel = t * (0.5 + 0.17 * f) * (family % 2 == 0 ? 1.0 : -1.0);
        for (int strand = 0; strand < 3; strand++) {
            float phase = waves * around + travel + f * 1.7 + float(strand) * 0.45;
            float swell = 0.5 + 0.35 * sin(around * 2.0 + t * 0.3 + f * 2.1);
            float path = swell * sin(phase);
            float slope = swell * waves * cos(phase) * 0.322;
            float away = abs(v - path) * 0.3675 / sqrt(1.0 + slope * slope);
            float line = 1.0 - smoothstep(0.009, 0.009 + max(n0 * 1.2, 0.006), away);
            float pulse = pow(0.5 + 0.5 * sin(around * 3.0 + f * 1.9 - travel * 4.0), 14.0);
            vec3 bright = family % 2 == 0 ? gold : silver;
            vec3 shade = mix(bright * 1.15, dark, smoothstep(0.45, 0.85, paleness) * (1.0 - pulse));
            strands = mix(strands, shade, line);
            cover = max(cover, line);
            pulses += line * pulse;
        }
    }
    vec3 metal = mix(base, strands, cover * 0.9);

    float fresnel = pow(1.0 - clamp(abs(n.z), 0.0, 1.0), 4.0);
    vec3 bounced = reflect(vec3(0.0, 0.0, -1.0), n);
    float light = studio(bounced);
    vec3 lit = mix(metal, vec3(0.9), 0.35 * fresnel) * light;
    lit += vec3(0.16, 0.17, 0.2) * max(light - 0.9, 0.0);

    float twinkle = noise(vLocal * 24.0 + 40.0 + bounced * 5.0 + vec3(0.0, t * 1.5, t));
    float glimmer = smoothstep(0.78, 0.95, twinkle) * cover;
    lit += mix(silver, gold, goldness) * (glimmer * 1.8 + min(pulses, 1.5) * 1.1);
    color = vec4(lit / (1.0 + 0.2 * lit), 1.0);
}
"""

const val SHADOW_FRAGMENT = """#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vLocal;
out vec4 color;
void main() {
    float along = (vLocal.y - 0.5) * 1.8;
    float band = 1.0 - smoothstep(0.32, 0.68, abs(along + 0.05));
    float facing = smoothstep(0.0, 0.4, normalize(vNormal).z);
    float shade = 0.22 * band * facing;
    color = vec4(vec3(0.16, 0.07, 0.04) * shade, shade);
}
"""

const val SPRITE_VERTEX = """#version 300 es
uniform vec2 uCenter;
uniform vec2 uView;
uniform float uSize;
uniform float uRotation;
out vec2 vPoint;
void main() {
    vPoint = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
    float c = cos(uRotation);
    float s = sin(uRotation);
    vec2 offset = mat2(c, s, -s, c) * vPoint * uSize;
    gl_Position = vec4((uCenter + offset) / uView * 2.0 - 1.0, 0.0, 1.0);
}
"""

const val SPRITE_FRAGMENT = """#version 300 es
precision highp float;
uniform int uKind;
uniform vec4 uColor;
in vec2 vPoint;
out vec4 color;

float heart(vec2 p) {
    vec2 q = vec2(abs(p.x) * 0.65, p.y * 0.65 + 0.55);
    if (q.x + q.y > 1.0) return length(q - vec2(0.25, 0.75)) - 0.35355;
    vec2 a = q - vec2(0.0, 1.0);
    vec2 b = q - 0.5 * max(q.x + q.y, 0.0);
    return sqrt(min(dot(a, a), dot(b, b))) * sign(q.x - q.y);
}

void main() {
    float r = length(vPoint);
    if (uKind == 0) {
        float d = heart(vPoint);
        float edge = fwidth(d);
        float cover = smoothstep(edge, -edge, d) * uColor.a;
        float rim = smoothstep(-0.16, 0.0, d);
        float shine = smoothstep(0.2, 0.05, length((vPoint - vec2(-0.42, 0.42)) * vec2(1.0, 1.3)));
        vec3 tint = uColor.rgb * mix(0.88, 1.06, vPoint.y * 0.5 + 0.5);
        tint = mix(tint, tint * 0.72 + 0.28, rim * 0.6);
        tint = mix(tint, vec3(1.0), shine * 0.85);
        color = vec4(tint, 1.0) * cover;
    } else {
        vec2 p = abs(vPoint);
        vec2 d = abs(mat2(0.7071, 0.7071, -0.7071, 0.7071) * vPoint);
        float rays = exp(-p.x * 45.0 - p.y * 3.2) + exp(-p.y * 45.0 - p.x * 3.2);
        float small = exp(-d.x * 55.0 - d.y * 8.0) + exp(-d.y * 55.0 - d.x * 8.0);
        float core = exp(-r * r * 70.0);
        float fade = 1.0 - smoothstep(0.6, 1.0, r);
        vec3 tint = mix(vec3(1.0), uColor.rgb, smoothstep(0.02, 0.4, r));
        color = vec4(tint * (rays + 0.5 * small + core) * fade * uColor.a, 0.0);
    }
}
"""
