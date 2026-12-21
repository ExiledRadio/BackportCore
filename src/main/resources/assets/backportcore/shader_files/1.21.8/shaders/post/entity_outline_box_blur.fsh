#version 150

uniform sampler2D InSampler;
in vec2 texCoord;
in vec2 sampleStep;
layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius;
};
out vec4 fragColor;

void main() {
    // Five pixels: two pairs and one alone. The color is their average, the line stays as strong as all of them together.
    vec4 sum = texture(InSampler, texCoord - sampleStep * 1.5) + texture(InSampler, texCoord + sampleStep * 0.5) + texture(InSampler, texCoord + sampleStep * 2.0) * 0.5;
    fragColor = vec4(sum.rgb / 2.5, sum.a);
}
