#version 150

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 Position;
out float vertexDistance;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = length((ModelViewMat * vec4(Position, 1.0)).xyz);
}
