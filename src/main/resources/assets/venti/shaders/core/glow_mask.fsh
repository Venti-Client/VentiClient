#version 330

uniform sampler2D Sampler0;

in vec2 texCoord0; // @location 0
in vec4 vertexColor; // @location 1

out vec4 fragColor;

// Player Glow mask, visible part: drawn depth-tested against the world and written to the colour channels only.
// A small floor keeps a black outline colour distinguishable from "nothing here".
void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) {
        discard;
    }
    fragColor = vec4(max(vertexColor.rgb, vec3(0.03)), 1.0);
}
