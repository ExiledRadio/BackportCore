#version 150

uniform sampler2D InSampler;
in vec2 texCoord;
layout(std140) uniform BlitConfig {
    vec4 ColorModulate;
};
out vec4 fragColor;

void main() {
    fragColor = texture(InSampler, texCoord) * ColorModulate;
}
