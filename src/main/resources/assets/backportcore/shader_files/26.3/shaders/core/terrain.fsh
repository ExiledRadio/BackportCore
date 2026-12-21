#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:chunksection.glsl>
#include <minecraft:texture_sampling.glsl>
#include <minecraft:terrainglobals.glsl>

uniform sampler2D Sampler0;
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in float chunkVisibility;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 pixelSize = 1.0 / vec2(TextureSize);
    vec4 color = UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, pixelSize) : sampleNearest(Sampler0, texCoord0, pixelSize);
    color *= vertexColor;
    // A chunk that has just come into view fades in from the fog.
    color = mix(vec4(FogColor.rgb, FogColor.a * color.a), color, chunkVisibility);
#ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
#endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
