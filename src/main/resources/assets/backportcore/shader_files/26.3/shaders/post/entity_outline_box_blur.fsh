#version 330
#extension GL_ARB_separate_shader_objects : require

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
    // Five pixels: two pairs and one alone. The color is their average, the line stays as strong as all of them together.
    vec4 sum = texture(InSampler, texCoord - sampleStep * 1.5) + texture(InSampler, texCoord + sampleStep * 0.5) + texture(InSampler, texCoord + sampleStep * 2.0) * 0.5;
    fragColor = vec4(sum.rgb / 2.5, sum.a);
}
