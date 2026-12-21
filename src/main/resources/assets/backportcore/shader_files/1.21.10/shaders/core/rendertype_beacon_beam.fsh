#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

uniform sampler2D Sampler0;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    // A beam is a few huge faces, so the distance comes from each pixel's depth, not from the corners.
    float away = ProjMat[3].z / (2.0 * gl_FragCoord.z - 1.0 + ProjMat[2].z);
    fragColor = apply_fog(color, away, away, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
