#version 150

#moj_import <minecraft:projection.glsl>

in vec4 Position;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
out vec2 texCoord;
layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius;
};
out vec2 sampleStep;

void main() {
    texCoord = Position.xy;
    gl_Position = vec4((ProjMat * vec4(Position.xy * OutSize, 0.0, 1.0)).xy, 0.2, 1.0);
    sampleStep = BlurDir / InSize;
}
