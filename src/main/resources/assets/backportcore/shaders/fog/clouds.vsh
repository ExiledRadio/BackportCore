#version 120

varying vec3 fromCamera;

void main() {
    gl_Position = ftransform();
    gl_FrontColor = gl_Color;
    fromCamera = (gl_ModelViewMatrix * gl_Vertex).xyz;
}
