#version 150

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
in float vertexDistance;
uniform vec4 ColorModulator;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    // The picture is one round spot: no second one beside it.
    vec4 color = texture(Sampler0, clamp(texCoord0, 0.0, 1.0)) * vertexColor * ColorModulator;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
