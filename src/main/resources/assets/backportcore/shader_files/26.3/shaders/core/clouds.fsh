#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(location = 0) in float vertexDistance;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = vec4(vertexColor.rgb, vertexColor.a * (1.0 - linear_fog_value(vertexDistance, 0.0, FogCloudsEnd)));
}
