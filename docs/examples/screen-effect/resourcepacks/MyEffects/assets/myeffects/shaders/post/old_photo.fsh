#version 150

uniform sampler2D InSampler;

in vec2 texCoord;

// the values come from post_effect/old_photo.json
uniform float Strength;
uniform vec3 Tint;

out vec4 fragColor;

void main() {
    vec3 color = texture(InSampler, texCoord).rgb;
    float gray = dot(color, vec3(0.30, 0.59, 0.11));
    vec3 photo = gray * Tint;
    // darker toward the corners
    float edge = 1.0 - 0.9 * dot(texCoord - 0.5, texCoord - 0.5);
    fragColor = vec4(mix(color, photo * edge, Strength), 1.0);
}
