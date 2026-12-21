#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
in vec2 sampleStep;
uniform float Radius;
uniform float RadiusMultiplier;
out vec4 fragColor;

void main() {
    float reach = round(Radius * RadiusMultiplier);
    // Between two pixels the picture is already their average, so every second place does; the last pixel is alone.
    vec4 sum = texture(DiffuseSampler, texCoord + sampleStep * reach) * 0.5;
    for (float at = 0.5 - reach; at <= reach; at += 2.0) {
        sum += texture(DiffuseSampler, texCoord + sampleStep * at);
    }
    fragColor = sum / (reach + 0.5);
}
