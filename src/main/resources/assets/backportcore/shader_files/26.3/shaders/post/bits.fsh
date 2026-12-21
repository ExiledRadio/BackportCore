#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
layout(std140) uniform BitsConfig {
    float Resolution;
    float MosaicSize;
};
layout(location = 0) out vec4 fragColor;

const float Saturation = 1.5;

void main() {
    // The picture in blocks of MosaicSize pixels, its colors in Resolution steps.
    vec2 blocks = InSize / MosaicSize;
    vec3 color = texture(InSampler, floor(texCoord * blocks) / blocks).rgb;
    color -= fract(color * Resolution) / Resolution;
    float gray = dot(color, vec3(0.3, 0.59, 0.11));
    fragColor = vec4(gray + (color - gray) * Saturation, 1.0);
}
