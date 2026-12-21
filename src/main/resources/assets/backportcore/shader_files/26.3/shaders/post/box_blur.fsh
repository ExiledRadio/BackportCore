#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius;
};
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 sampleStep = BlurDir / InSize;
    float reach = Radius >= 0.5 ? round(Radius) : float(MenuBlurRadius);
    // Between two pixels the picture is already their average, so every second place does; the last pixel is alone.
    vec4 sum = texture(InSampler, texCoord + sampleStep * reach) * 0.5;
    for (float at = 0.5 - reach; at <= reach; at += 2.0) {
        sum += texture(InSampler, texCoord + sampleStep * at);
    }
    fragColor = sum / (reach + 0.5);
}
