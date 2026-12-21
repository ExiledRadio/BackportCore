#version 150

uniform mat4 ProjMat;
in vec4 Position;
uniform vec2 InSize;
uniform vec2 OutSize;
out vec2 texCoord;
out vec2 oneTexel;

void main() {
    texCoord = Position.xy;
    gl_Position = vec4((ProjMat * vec4(Position.xy * OutSize, 0.0, 1.0)).xy, 0.2, 1.0);
    oneTexel = 1.0 / InSize;
}
