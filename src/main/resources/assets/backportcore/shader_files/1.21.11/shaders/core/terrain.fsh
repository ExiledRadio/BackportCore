#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>

uniform sampler2D Sampler0;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

// Pixel art that stays sharp up close and smooth at an angle: the edge between two texels is blended over one pixel of the screen.
vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv, vec2 texelScreenSize) {
    vec2 texel = uv / pixelSize;
    vec2 edge = round(texel);
    vec2 past = clamp((texel - edge) * pixelSize / texelScreenSize, -0.5, 0.5);
    return textureGrad(source, (edge + past) * pixelSize, du, dv);
}

vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    return sampleNearest(source, uv, pixelSize, du, dv, sqrt(du * du + dv * dv));
}

// Four samples on a turned grid within the pixel. 1.12.2 has no such setting, so Core never asks for it.
vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    vec2 size = sqrt(du * du + dv * dv);
    return 0.25 * (sampleNearest(source, uv + du * 0.125 + dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.375 + dv * 0.125, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.125 - dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv + du * 0.375 - dv * 0.125, pixelSize, du, dv, size));
}

void main() {
    vec2 pixelSize = 1.0 / vec2(TextureSize);
    vec4 color = UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, pixelSize) : sampleNearest(Sampler0, texCoord0, pixelSize);
    color *= vertexColor;
    // A chunk that has just come into view fades in from the fog.
    color = mix(vec4(FogColor.rgb, FogColor.a * color.a), color, ChunkVisibility);
#ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
#endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
