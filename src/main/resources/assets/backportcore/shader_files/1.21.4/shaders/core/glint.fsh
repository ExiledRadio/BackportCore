#version 150

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;
uniform float FogStart;
uniform float FogEnd;
in float vertexDistance;
uniform vec4 ColorModulator;
uniform float GlintAlpha;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * ColorModulator;
    if (color.a < 0.1) {
        discard;
    }
    // The shine is added to what is there, so it fades to black.
    float strength = (linear_fog_fade(vertexDistance, FogStart, FogEnd)) * GlintAlpha;
    fragColor = vec4(color.rgb * strength, color.a);
}
