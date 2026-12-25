#version 300 es
// Rain on a window. The glass is misted, so the street is blurred; drops and the
// tracks they leave are clear and bend the picture like small lenses.
precision highp float;

in vec2 vPos;
out vec4 outColor;

uniform vec2 uResolution;
uniform float uTime;
uniform float uIntensity;     // 0..1
uniform sampler2D uStreet;    // mipmapped

// Mist: four taps at a finer level hide the squares a single blurred tap shows.
vec3 street(vec2 p, float blur) {
    float lod = max(blur - 1.0, 0.0);
    vec2 r = vec2(0.34, 0.14) * exp2(blur) / vec2(textureSize(uStreet, 0));
    vec3 sum = textureLod(uStreet, p + r, lod).rgb + textureLod(uStreet, p - r, lod).rgb
             + textureLod(uStreet, p + vec2(-r.y, r.x), lod).rgb + textureLod(uStreet, p + vec2(r.y, -r.x), lod).rgb;
    return sum * 0.25;
}

float hash1(float n) { return fract(sin(n * 127.1) * 43758.5453); }

vec3 hash3(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yxz + 33.33);
    return fract((q.xxy + q.yzz) * q.zyx);
}

// Water at one point: xy = slope of the surface, z = how clear the glass is.
vec3 lens(vec2 delta, float radius) {
    float d = length(delta) / radius;
    float inside = smoothstep(1.0, 0.82, d);
    return vec3(delta / radius * inside * (0.45 + 0.55 * d), inside);
}

// Small still drops that appear, stay a while, and dry out.
vec3 beads(vec2 uv, float cells, float amount) {
    uv *= cells;
    vec2 id = floor(uv);
    vec2 f = fract(uv) - 0.5;
    vec3 h = hash3(id + cells);
    float life = fract(uTime * 0.045 * (0.6 + 0.8 * h.z) + h.x * 7.0);
    float size = smoothstep(0.0, 0.06, life) * smoothstep(1.0, 0.70, life);
    float present = step(1.0 - amount, fract(h.z * 13.7));
    float radius = mix(0.10, 0.26, h.y * h.y) * size * present + 1e-4;
    return lens(f - (h.xy - 0.5) * 0.5, radius);
}

// Drops that slide: each column falls at its own pace, sticking and slipping.
vec3 runners(vec2 uv, float columns, float seed, float amount) {
    vec2 grid = vec2(columns, columns * 0.30);
    vec2 st = uv * grid;
    float column = floor(st.x);
    float shift = hash1(column + seed * 57.0);
    float pace = 0.16 + 0.14 * hash1(column * 1.7 + seed);
    st.y += shift * 10.0 + uTime * pace;
    vec2 id = vec2(column, floor(st.y));
    vec3 h = hash3(id + seed * 19.0);
    if (h.z > amount) return vec3(0.0);

    vec2 f = vec2(fract(st.x) - 0.5, fract(st.y));
    // Stick and slip, inside the cell: long pauses, quick slides.
    float t = fract(uTime * pace * 0.9 + h.x);
    float fall = t + 0.13 * sin(t * 6.2832) + 0.045 * sin(t * 12.5664);
    float y = mix(0.88, 0.14, clamp(fall, 0.0, 1.0));
    float wobble = 0.10 * sin(uv.y * 34.0 + h.y * 40.0) * sin(uv.y * 13.0 + h.x * 20.0);
    float x = (h.x - 0.5) * 0.55 + wobble;

    vec2 cell = vec2(1.0, grid.x / grid.y);           // back to square units
    float fade = smoothstep(0.0, 0.05, t) * smoothstep(1.0, 0.93, t);
    float radius = mix(0.13, 0.21, h.y) * fade + 1e-4;
    vec2 delta = vec2(f.x - x, f.y - y) * cell;
    delta.y *= delta.y > 0.0 ? 0.72 : 1.0;            // a tail above, round below
    vec3 water = lens(delta, radius);

    // The track above the drop: clear glass, with a few droplets left behind.
    float above = (f.y - y) * cell.y;
    float length_ = (0.96 - y) * cell.y;
    float along = clamp(above / max(length_, 1e-3), 0.0, 1.0);
    float width = radius * mix(0.72, 0.30, along);
    float track = smoothstep(width, width * 0.55, abs(f.x - x))
                * step(0.0, above) * smoothstep(1.0, 0.72, along) * fade;
    float bead = fract(uv.y * grid.y * 9.0 + h.y) - 0.5;
    vec2 beadDelta = vec2(f.x - x, bead * cell.y / 9.0);
    vec3 left = lens(beadDelta, radius * 0.34 * (1.0 - along) + 1e-4) * step(radius, above) * fade;

    vec3 result = water.z > left.z ? water : left;
    result.z = max(result.z, track * 0.80);
    return result;
}

void main() {
    vec2 uv = vec2(vPos.x * uResolution.x / uResolution.y, vPos.y);
    float amount = mix(0.22, 1.0, uIntensity);

    vec3 water = beads(uv, 34.0, amount * 0.62);
    vec3 fine = beads(uv + 3.7, 61.0, amount * 0.50);
    water = fine.z > water.z ? fine : water;
    vec3 near = runners(uv, 11.0, 1.0, amount * 0.78);
    water = near.z > water.z ? near : water;
    vec3 far = runners(uv * 1.0 + 0.37, 19.0, 2.0, amount * 0.62);
    water = far.z > water.z ? far : water;

    float clear = water.z;
    // A drop is a tiny lens: it shows the street upside down.
    vec2 bend = -water.xy * vec2(0.20, 0.16);
    float blur = mix(4.3, 0.6, clear);
    vec3 color = street(vPos + bend, blur);

    // Mist scatters light a little; clear glass is deeper.
    vec3 haze = textureLod(uStreet, vPos, 6.5).rgb;
    color = mix(color * 0.92 + haze * 0.07, color * 1.16, clear);

    // Light from above: a bright lower rim, a dark upper one.
    float slope = water.y;
    color += (haze * 0.5 + 0.10) * smoothstep(0.30, 0.95, -slope) * clear;
    color *= 1.0 - 0.42 * smoothstep(0.25, 0.95, slope) * clear;

    color *= mix(0.72, 1.0, smoothstep(1.0, 0.75, vPos.y));
    color += (hash3(gl_FragCoord.xy).x - 0.5) / 255.0;
    outColor = vec4(max(color, 0.0), 1.0);
}
