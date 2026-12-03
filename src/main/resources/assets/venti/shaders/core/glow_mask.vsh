#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position; // @location 0
in vec2 UV0; // @location 1
in vec4 Color; // @location 2

out vec2 texCoord0; // @location 0
out vec4 vertexColor; // @location 1

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    // Pulled a hair towards the camera (same spot on screen, slightly nearer depth) so the model is not hidden by the
    // depth it already wrote itself. A few centimetres up close, a little more far away for depth precision.
    float dist = length(view.xyz);
    float pull = 0.02 + dist * 0.0008;
    view.xyz *= max(dist - pull, 0.0) / max(dist, 0.0001);
    gl_Position = ProjMat * view;
    texCoord0 = UV0;
    vertexColor = Color;
}
