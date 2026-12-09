#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    float dist = length(view.xyz);
    float pull = 0.02 + dist * 0.0008;
    view.xyz *= max(dist - pull, 0.0) / max(dist, 0.0001);
    gl_Position = ProjMat * view;
    texCoord0 = UV0;
    vertexColor = Color;
}
