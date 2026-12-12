#version 120

// Backport Core: 1.12.2's color_convolve without its saturation step (whose 1.8 default a post chain could not be
// trusted to override): each output channel is a dot product of the input color, then scaled and offset.
// Used by the posteffects enchantencore:achromatopsia, protanopia, deuteranopia, tritanopia and void_warp.

uniform sampler2D DiffuseSampler;

varying vec2 texCoord;

uniform vec3 RedMatrix;
uniform vec3 GreenMatrix;
uniform vec3 BlueMatrix;
uniform vec3 Offset;
uniform vec3 ColorScale;

void main() {
    vec3 c = texture2D(DiffuseSampler, texCoord).rgb;
    vec3 outColor = vec3(dot(c, RedMatrix), dot(c, GreenMatrix), dot(c, BlueMatrix)) * ColorScale + Offset;
    gl_FragColor = vec4(clamp(outColor, 0.0, 1.0), 1.0);
}
