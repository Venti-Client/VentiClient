#version 330

uniform sampler2D InSampler;

layout(std140) uniform GlowSpread {
    vec2 Step;
    float Threshold;
};

in vec2 texCoord;

out vec4 fragColor;

const float WEIGHTS[7] = float[](0.1553, 0.1443, 0.1155, 0.0798, 0.0475, 0.0244, 0.0109);

// First pass (Threshold 1): reads the mask and keeps only its visible part, as premultiplied colour with coverage.
vec4 tap(vec2 uv) {
    vec4 c = texture(InSampler, uv);
    if (Threshold > 0.5) {
        float visible = step(0.01, max(c.r, max(c.g, c.b)));
        return vec4(c.rgb * visible, visible);
    }
    return c;
}

void main() {
    vec4 sum = tap(texCoord) * WEIGHTS[0];
    for (int i = 1; i < 7; i++) {
        vec2 offset = Step * float(i);
        sum += (tap(texCoord + offset) + tap(texCoord - offset)) * WEIGHTS[i];
    }
    fragColor = sum;
}
