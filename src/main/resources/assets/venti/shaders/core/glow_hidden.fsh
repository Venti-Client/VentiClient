#version 330

uniform sampler2D Sampler0;

in vec2 texCoord0; // @location 0
in vec4 vertexColor; // @location 1

out vec4 fragColor;

// Player Glow mask, whole silhouette: drawn without the depth test into the alpha channel only. The outline pass uses
// it only to leave pixels out (no outline over the hidden part, along the edge of a block in front); it never draws
// anything there.
void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) {
        discard;
    }
    fragColor = vec4(0.0, 0.0, 0.0, 1.0);
}
