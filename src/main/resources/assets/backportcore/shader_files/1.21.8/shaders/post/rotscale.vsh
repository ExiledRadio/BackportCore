#version 150

#moj_import <minecraft:projection.glsl>

in vec4 Position;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
out vec2 texCoord;
layout(std140) uniform RotScaleConfig {
    vec2 InScale;
    vec2 InOffset;
    float InRotation;
};
out vec2 scaledCoord;

void main() {
    texCoord = Position.xy;
    gl_Position = vec4((ProjMat * vec4(Position.xy * OutSize, 0.0, 1.0)).xy, 0.2, 1.0);
    float turn = radians(InRotation);
    mat2 turned = mat2(cos(turn), sin(turn), -sin(turn), cos(turn));
    scaledCoord = turned * texCoord * InScale + InOffset;
}
