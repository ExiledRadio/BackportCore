#version 330

#moj_import <minecraft:fog.glsl>

in float vertexDistance;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    fragColor = vec4(vertexColor.rgb, vertexColor.a * (1.0 - linear_fog_value(vertexDistance, 0.0, FogCloudsEnd)));
}
