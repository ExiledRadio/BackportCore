#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
in vec2 sampleStep;
out vec4 fragColor;

void main() {
    // Five pixels: two pairs and one alone. The color is their average, the line stays as strong as all of them together.
    vec4 sum = texture(DiffuseSampler, texCoord - sampleStep * 1.5) + texture(DiffuseSampler, texCoord + sampleStep * 0.5) + texture(DiffuseSampler, texCoord + sampleStep * 2.0) * 0.5;
    fragColor = vec4(sum.rgb / 2.5, sum.a);
}
