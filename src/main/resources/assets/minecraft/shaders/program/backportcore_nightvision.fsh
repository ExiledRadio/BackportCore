#version 120

// Backport Core: Enchantments Encore's shaders/post/nightvision.fsh (the posteffect enchantencore:nightvision) in
// GLSL 1.20, with the values of its post_effect/nightvision.json written in. 26.x's GameTime (a day is 1.0) seeds
// the grain; 1.12.2's Time runs 0 to 1 each second, so it is slowed to the same pace.

uniform sampler2D DiffuseSampler;

varying vec2 texCoord;

uniform vec2 OutSize;
uniform float Time;

const float Gain = 2.5;
const float GammaExponent = 0.6;
const float NoiseAmount = 0.05;
const float VignetteAmount = 1.0;
const float VignetteSize = 1.0;
const float TintStrength = 0.85;

float luminance(vec3 color) {
    return dot(color, vec3(0.299, 0.587, 0.114));
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec3 color = texture2D(DiffuseSampler, texCoord).rgb;

    float amped = pow(clamp(luminance(color) * Gain, 0.0, 4.0), GammaExponent);
    vec3 greenTint = vec3(0.05, 1.0, 0.15) * amped;
    vec3 outColor = mix(color, greenTint, TintStrength);

    float grain = hash(texCoord * OutSize + Time * 97.0 / 1200.0) - 0.5;
    outColor += grain * NoiseAmount;

    vec2 centered = texCoord - 0.5;
    float dist = length(centered) * VignetteSize;
    float vignette = 1.0 - smoothstep(0.45, 0.72, dist) * VignetteAmount;
    outColor *= vignette;

    gl_FragColor = vec4(clamp(outColor, 0.0, 1.0), 1.0);
}
