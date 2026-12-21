#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
#ifdef IS_GRAYSCALE
    color = color.rrrr;
#endif
    color *= vertexColor;
#ifdef IS_SEE_THROUGH
    if (color.a < 0.1) {
        discard;
    }
    color *= ColorModulator;
#else
    color *= ColorModulator;
    if (color.a < 0.1) {
        discard;
    }
#endif
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
    fragColor = color;
}
