#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
uniform float InverseAmount;
out vec4 fragColor;

void main() {
    vec3 color = texture(DiffuseSampler, texCoord).rgb;
    // Each color toward its opposite, as far as the setting says.
    fragColor = vec4(mix(color, 1.0 - color, InverseAmount), 1.0);
}
