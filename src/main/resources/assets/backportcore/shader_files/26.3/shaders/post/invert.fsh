#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform InvertConfig {
    float InverseAmount;
};
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 color = texture(InSampler, texCoord).rgb;
    // Each color toward its opposite, as far as the setting says.
    fragColor = vec4(mix(color, 1.0 - color, InverseAmount), 1.0);
}
