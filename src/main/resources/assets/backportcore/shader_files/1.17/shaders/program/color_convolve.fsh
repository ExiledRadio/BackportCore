#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
uniform vec3 Gray;
uniform vec3 RedMatrix;
uniform vec3 GreenMatrix;
uniform vec3 BlueMatrix;
uniform vec3 Offset;
uniform vec3 ColorScale;
uniform float Saturation;
out vec4 fragColor;

void main() {
    vec3 old = texture(DiffuseSampler, texCoord).rgb;
    // Each new color is a mix of the old three.
    vec3 color = vec3(dot(old, RedMatrix), dot(old, GreenMatrix), dot(old, BlueMatrix));
    color = color * ColorScale + Offset;
    // Away from its own gray: above 1 stronger, below 1 paler.
    float gray = dot(color, Gray);
    fragColor = vec4(gray + (color - gray) * Saturation, 1.0);
}
