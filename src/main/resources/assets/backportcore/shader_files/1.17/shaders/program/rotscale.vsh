#version 150

uniform mat4 ProjMat;
in vec4 Position;
uniform vec2 OutSize;
out vec2 texCoord;
uniform vec2 InScale;
uniform vec2 InOffset;
uniform float InRotation;
out vec2 scaledCoord;

void main() {
    texCoord = Position.xy / OutSize;
    gl_Position = vec4((ProjMat * vec4(Position.xy, 0.0, 1.0)).xy, 0.2, 1.0);
    float turn = radians(InRotation);
    mat2 turned = mat2(cos(turn), sin(turn), -sin(turn), cos(turn));
    scaledCoord = turned * texCoord * InScale + InOffset;
}
