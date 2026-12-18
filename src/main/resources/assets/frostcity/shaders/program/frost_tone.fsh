#version 150
// Холодная цветокоррекция «Города Стужи»: гасит слепящий снег (сжатие светов), приглушает цвета,
// тени уводит в синеву, тёплые огни оставляет тёплыми, лёгкая виньетка.
uniform sampler2D DiffuseSampler;
in vec2 texCoord;
out vec4 fragColor;

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    float l = luma(c);
    // сжатие светов: белый снег становится серо-голубым, а не слепящим
    float lc = l < 0.40 ? l : 0.40 + (l - 0.40) * 0.42;
    c *= lc / max(l, 1e-4);
    // приглушить насыщенность, кроме тёплых огней
    float warm = smoothstep(0.08, 0.35, c.r - c.b) * smoothstep(0.25, 0.6, l);
    vec3 g = vec3(luma(c));
    c = mix(g, c, mix(0.62, 1.0, warm));
    // холодные тени и средние тона
    vec3 cold = c * vec3(0.90, 0.96, 1.07) + vec3(-0.008, -0.002, 0.012);
    c = mix(cold, c, warm);
    // контраст и виньетка
    c = (c - 0.42) * 1.08 + 0.42;
    vec2 q = texCoord - 0.5;
    c *= 1.0 - dot(q, q) * 0.55;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
