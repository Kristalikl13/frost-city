#version 150 compatibility
// «Стужа» — лёгкие шейдеры для мода «Город Стужи»: холодная цветокоррекция, морозная дымка по глубине,
// мягкое свечение тёплых огней (окна, фонари, генератор), виньетка и плёночное зерно. Без теней — быстрые.
uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform float near, far, viewWidth, viewHeight, frameTimeCounter, rainStrength;
uniform int isEyeInWater;
uniform vec3 fogColor;
in vec2 uv;

#define GRADE 0.65      // [0.0 0.25 0.5 0.65 0.8 1.0]
#define HAZE 0.55       // [0.0 0.25 0.4 0.55 0.7 0.9]
#define GLOW 0.7        // [0.0 0.35 0.5 0.7 0.9 1.2]
#define VIGNETTE 0.35   // [0.0 0.2 0.35 0.5]
#define GRAIN 0.025     // [0.0 0.015 0.025 0.04]

float lin(float d) { return 2.0 * near * far / (far + near - (d * 2.0 - 1.0) * (far - near)); }

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec3 c = texture(colortex0, uv).rgb;
    float d = lin(texture(depthtex0, uv).r);
    // свечение: тёплые яркие пиксели вокруг
    vec2 px = 1.0 / vec2(viewWidth, viewHeight);
    vec3 glow = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 2.39996;
        float r = 3.0 + float(i) * 1.6;
        vec2 o = vec2(cos(a), sin(a)) * r * px * 2.0;
        vec3 s = texture(colortex0, uv + o).rgb;
        float warm = max(0.0, s.r - s.b) * smoothstep(0.55, 0.95, luma(s));
        float w = 1.0 / (1.0 + r * 0.15);
        glow += s * warm * w;
        wsum += w;
    }
    c += glow / wsum * GLOW * 2.2;
    // морозная дымка: дальше — светлее и голубее, в снегопад сильнее
    float haze = (1.0 - exp(-d * (0.004 + 0.01 * rainStrength))) * HAZE;
    vec3 hazeCol = mix(vec3(0.62, 0.70, 0.80), fogColor, 0.5);
    if (isEyeInWater == 0 && texture(depthtex0, uv).r < 1.0) c = mix(c, hazeCol, haze);
    // сжатие светов: снег не слепит
    float l0 = luma(c);
    float lc = l0 < 0.42 ? l0 : 0.42 + (l0 - 0.42) * mix(1.0, 0.45, GRADE);
    c *= lc / max(l0, 1e-4);
    // цветокоррекция: приглушить насыщенность, холодные тени, тёплые света остаются тёплыми
    float l = luma(c);
    vec3 desat = mix(vec3(l), c, 0.72);
    vec3 cold = desat * vec3(0.90, 0.97, 1.08);
    vec3 warmKeep = mix(cold, desat * vec3(1.06, 0.98, 0.88), smoothstep(0.55, 0.9, l) * step(0.05, c.r - c.b));
    c = mix(c, warmKeep, GRADE);
    c = (c - 0.5) * 1.06 + 0.5;          // чуть контраста
    // виньетка и зерно
    vec2 q = uv - 0.5;
    c *= 1.0 - dot(q, q) * VIGNETTE * 1.6;
    float n = fract(sin(dot(uv * vec2(viewWidth, viewHeight) + frameTimeCounter * 61.0, vec2(12.9898, 78.233))) * 43758.5453);
    c += (n - 0.5) * GRAIN;
    gl_FragData[0] = vec4(clamp(c, 0.0, 1.0), 1.0);
}
