#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fullscreen_triangle.glsl>

layout(location = 0) out vec2 texCoord;

void main() {
    texCoord = fullscreen_triangle_position() * 0.5 + 0.5;
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
}
