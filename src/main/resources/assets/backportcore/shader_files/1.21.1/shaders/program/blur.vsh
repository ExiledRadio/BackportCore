#version 150

uniform mat4 ProjMat;
in vec4 Position;
uniform vec2 InSize;
uniform vec2 OutSize;
out vec2 texCoord;
uniform vec2 BlurDir;
out vec2 sampleStep;

void main() {
    texCoord = Position.xy / OutSize;
    gl_Position = vec4((ProjMat * vec4(Position.xy, 0.0, 1.0)).xy, 0.2, 1.0);
    sampleStep = BlurDir / InSize;
}
