#version 300 es
// Aurora: slow veils of colour. Kept dark at the top and the bottom, where the
// clock and the dock sit, so that icons stay readable.
precision highp float;

in vec2 vPos;                 // 0..1, origin at the bottom left
out vec4 outColor;

uniform vec2 uResolution;
uniform float uTime;
uniform float uIntensity;     // 0..1
uniform vec3 uBase;           // night colour
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform vec3 uColorC;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

// One veil: a crisp lower edge that wanders, light rising from it and fading out.
float veil(vec2 p, float level, float seed, float height, out float edge) {
    float t = uTime * 0.05;
    float wander = 0.16 * sin(p.x * 1.7 + t * 1.9 + seed * 4.1)
                 + 0.09 * sin(p.x * 3.9 - t * 2.7 + seed * 9.7)
                 + 0.10 * (noise(vec2(p.x * 1.4 + seed * 17.0, t * 1.6)) - 0.5);
    float d = p.y - level - wander;
    // Vertical rays, folded along the veil.
    float fold = p.x * 5.0 + 2.2 * sin(p.x * 2.1 + t * 2.0 + seed) + seed * 31.0;
    float rays = 0.42 + 0.58 * noise(vec2(fold, t * 3.0 + seed));
    rays *= 0.75 + 0.25 * noise(vec2(fold * 3.7, t * 5.0));
    float up = exp(-max(d, 0.0) / (height * (0.6 + 0.7 * rays)));
    float below = smoothstep(-0.055, 0.012, d);
    edge = exp(-abs(d - 0.012) * 42.0) * rays;
    return up * below * rays;
}

void main() {
    // Height always spans 0..1; width follows the screen shape.
    vec2 p = vec2((vPos.x - 0.5) * uResolution.x / uResolution.y, vPos.y);
    p.x *= 1.55;

    vec3 color = uBase * mix(1.25, 0.45, vPos.y);
    float strength = mix(0.35, 1.25, uIntensity);

    float e1, e2, e3;
    float v1 = veil(p, 0.30, 1.0, 0.26, e1);
    float v2 = veil(p * vec2(0.8, 1.0) + vec2(0.7, 0.0), 0.46, 2.3, 0.22, e2);
    float v3 = veil(p * vec2(1.25, 1.0) - vec2(0.4, 0.0), 0.61, 3.7, 0.17, e3);

    // Colour climbs from one tone to the next with height, as in a real aurora.
    vec3 c1 = mix(uColorA, uColorB, smoothstep(0.25, 0.70, p.y));
    vec3 c2 = mix(uColorB, uColorC, smoothstep(0.40, 0.85, p.y));
    vec3 c3 = mix(uColorC, uColorA, smoothstep(0.55, 1.00, p.y));

    color += strength * (c1 * v1 * 0.92 + c2 * v2 * 0.66 + c3 * v3 * 0.40);
    color += strength * (c1 * e1 * 0.46 + c2 * e2 * 0.34 + c3 * e3 * 0.18);

    // Soft shoulder instead of clipping, then keep the edges of the screen calm.
    color = 1.0 - exp(-color * 1.35);
    color *= mix(0.62, 1.0, smoothstep(1.02, 0.72, vPos.y));
    color *= mix(0.55, 1.0, smoothstep(-0.02, 0.24, vPos.y));

    // Dither: without it, dark gradients show bands on OLED screens.
    color += (hash(gl_FragCoord.xy) - 0.5) / 255.0;
    outColor = vec4(max(color, 0.0), 1.0);
}
