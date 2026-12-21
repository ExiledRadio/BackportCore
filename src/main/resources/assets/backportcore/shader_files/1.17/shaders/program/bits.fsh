#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
uniform vec2 InSize;
uniform float Resolution;
uniform float Saturation;
uniform float MosaicSize;
out vec4 fragColor;

void main() {
    // The picture in blocks of MosaicSize pixels, its colors in Resolution steps.
    vec2 blocks = InSize / MosaicSize;
    vec3 color = texture(DiffuseSampler, floor(texCoord * blocks) / blocks).rgb;
    color -= fract(color * Resolution) / Resolution;
    float gray = dot(color, vec3(0.3, 0.59, 0.11));
    fragColor = vec4(gray + (color - gray) * Saturation, 1.0);
}
