#version 120

// Backport Core: the picture with left and right swapped (the posteffect enchantencore:mirror_h).

uniform sampler2D DiffuseSampler;

varying vec2 texCoord;

void main() {
    gl_FragColor = vec4(texture2D(DiffuseSampler, vec2(1.0 - texCoord.x, texCoord.y)).rgb, 1.0);
}
