#version 330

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
    // A triangle twice as wide and high as the screen: (0, 0), (2, 0), (0, 2).
    texCoord = vec2(gl_VertexID == 1 ? 2.0 : 0.0, gl_VertexID == 2 ? 2.0 : 0.0);
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
    float turn = radians(InRotation);
    mat2 turned = mat2(cos(turn), sin(turn), -sin(turn), cos(turn));
    scaledCoord = turned * texCoord * InScale + InOffset;
}
