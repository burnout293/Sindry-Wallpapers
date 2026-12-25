#version 300 es
// The street behind the window: out-of-focus lights. Drawn once into a small
// texture, which the rain then samples.
precision highp float;

in vec2 vPos;
out vec4 outColor;

uniform vec2 uResolution;
uniform vec3 uBase;
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform vec3 uColorC;

vec3 hash3(float n) {
    return fract(sin(vec3(n, n + 1.7, n + 4.3) * vec3(12.9898, 78.233, 37.719)) * vec3(4375.85, 2263.31, 9834.12));
}

void main() {
    float aspect = uResolution.x / uResolution.y;
    vec2 p = vec2(vPos.x * aspect, vPos.y);

    vec3 color = uBase * mix(1.3, 0.5, vPos.y);
    // Glow of the street, low in the picture.
    color += uColorC * 0.15 * exp(-pow((vPos.y - 0.30) * 3.4, 2.0));
    color += uColorA * 0.08 * exp(-pow((vPos.y - 0.62) * 3.0, 2.0));

    for (int i = 0; i < 46; i++) {
        float n = float(i);
        vec3 h = hash3(n * 3.17 + 1.0);
        vec3 k = hash3(n * 7.31 + 5.0);
        // Most lights gather around the street; a few are windows higher up.
        float y = k.x < 0.68 ? 0.12 + 0.36 * h.y : 0.42 + 0.46 * h.y;
        vec2 c = vec2(h.x * aspect, y);
        float r = mix(0.018, 0.062, h.z * h.z) * (k.x < 0.68 ? 1.0 : 0.6);
        float d = length(p - c) / r;
        // Bokeh: flat disc with a slightly brighter rim.
        float disc = smoothstep(1.0, 0.86, d) * (0.62 + 0.38 * smoothstep(0.35, 0.95, d));
        vec3 tone = k.y < 0.36 ? uColorA : (k.y < 0.68 ? uColorB : uColorC);
        tone = mix(tone, vec3(1.0, 0.95, 0.88), 0.12 * k.z);
        color += tone * disc * mix(0.25, 1.05, k.z);
    }
    outColor = vec4(1.0 - exp(-color * 1.25), 1.0);
}
