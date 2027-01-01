#version 120
// The blocks of the world as 1.12.2's fixed drawing has them, and where each point is from the camera.

varying vec2 picture;
varying vec2 light;
varying vec3 fromCamera;
varying vec3 up;

void main() {
    gl_Position = ftransform(); // the same depth as the fixed drawing, for what is drawn onto the blocks
    gl_FrontColor = gl_Color;
    picture = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    fromCamera = (gl_ModelViewMatrix * gl_Vertex).xyz;
    up = normalize(gl_ModelViewMatrix[1].xyz); // each chunk only moves and scales the view, so this stays the sky's way
}
