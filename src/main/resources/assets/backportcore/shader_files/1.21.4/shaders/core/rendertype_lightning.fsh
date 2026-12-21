#version 150

#moj_import <minecraft:fog.glsl>

uniform float FogStart;
uniform float FogEnd;
in float vertexDistance;
uniform vec4 ColorModulator;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    fragColor = vertexColor * ColorModulator * (linear_fog_fade(vertexDistance, FogStart, FogEnd));
}
