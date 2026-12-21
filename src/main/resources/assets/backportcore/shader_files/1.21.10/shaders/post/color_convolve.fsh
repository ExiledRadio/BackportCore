#version 330

uniform sampler2D InSampler;
in vec2 texCoord;
layout(std140) uniform ColorConfig {
    vec3 RedMatrix;
    vec3 GreenMatrix;
    vec3 BlueMatrix;
};
out vec4 fragColor;

const vec3 Gray = vec3(0.3, 0.59, 0.11);
const float Saturation = 1.8;

void main() {
    vec3 old = texture(InSampler, texCoord).rgb;
    // Each new color is a mix of the old three.
    vec3 color = vec3(dot(old, RedMatrix), dot(old, GreenMatrix), dot(old, BlueMatrix));
    // Away from its own gray: above 1 stronger, below 1 paler.
    float gray = dot(color, Gray);
    fragColor = vec4(gray + (color - gray) * Saturation, 1.0);
}
