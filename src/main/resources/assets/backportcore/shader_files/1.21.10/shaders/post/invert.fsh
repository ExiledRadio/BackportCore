#version 330

uniform sampler2D InSampler;
in vec2 texCoord;
layout(std140) uniform InvertConfig {
    float InverseAmount;
};
out vec4 fragColor;

void main() {
    vec3 color = texture(InSampler, texCoord).rgb;
    // Each color toward its opposite, as far as the setting says.
    fragColor = vec4(mix(color, 1.0 - color, InverseAmount), 1.0);
}
