#version 150

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform mat4 ProjMat;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    // A beam is a few huge faces, so the distance comes from each pixel's depth, not from the corners.
    float away = ProjMat[3].z / (2.0 * gl_FragCoord.z - 1.0 + ProjMat[2].z);
    fragColor = linear_fog(color, away, FogStart, FogEnd, FogColor);
}
