#version 330

uniform sampler2D MaskSampler;
uniform sampler2D HaloSampler;

layout(std140) uniform PlayerGlowConfig {
    // x = outline width (px), y = glow strength (0..1), z = search radius (px)
    vec4 Shape;
};

in vec2 texCoord;

out vec4 fragColor;

bool visibleAt(vec4 m) {
    return max(m.r, max(m.g, m.b)) > 0.01;
}

// Player Glow outline: a crisp band around the visible part of the mask plus a soft halo. Nothing is drawn on the
// model itself, nor over any part of it that the world hides (mask alpha), so the outline never reveals what you
// can't already see.
void main() {
    vec4 mask = texture(MaskSampler, texCoord);
    if (visibleAt(mask) || mask.a > 0.5) {
        discard;
    }

    vec4 halo = texture(HaloSampler, texCoord);
    if (halo.a < 0.002) {
        discard;
    }

    vec2 px = 1.0 / vec2(textureSize(MaskSampler, 0));
    float width = Shape.x;
    int radius = int(Shape.z);
    float best = 1000.0;
    vec3 rimColor = vec3(0.0);
    for (int y = -radius; y <= radius; y++) {
        for (int x = -radius; x <= radius; x++) {
            float d = length(vec2(float(x), float(y)));
            if (d < best && d <= width + 0.5) {
                vec4 s = texture(MaskSampler, texCoord + vec2(float(x), float(y)) * px);
                if (visibleAt(s)) {
                    best = d;
                    rimColor = s.rgb;
                }
            }
        }
    }

    float rim = 1.0 - smoothstep(width - 0.5, width + 0.5, best);
    vec3 haloColor = halo.rgb / max(halo.a, 0.0001);
    float glow = Shape.y * (1.0 - exp(-4.0 * halo.a));
    float alpha = rim + glow * (1.0 - rim);
    if (alpha <= 0.002) {
        discard;
    }
    fragColor = vec4(rimColor * rim + haloColor * glow * (1.0 - rim), alpha);
}
