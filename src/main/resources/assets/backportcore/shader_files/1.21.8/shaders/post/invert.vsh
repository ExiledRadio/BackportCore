#version 150

#moj_import <minecraft:projection.glsl>

in vec4 Position;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
out vec2 texCoord;

void main() {
    texCoord = Position.xy;
    gl_Position = vec4((ProjMat * vec4(Position.xy * OutSize, 0.0, 1.0)).xy, 0.2, 1.0);
    // This one is upside down.
    vec2 share = OutSize / InSize;
    texCoord = vec2(texCoord.x, 1.0 - texCoord.y) * share;
}
