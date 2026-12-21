#version 150

in vec3 Position;
out vec2 texCoord;

void main() {
    // The corners come as 0 or 1.
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.0, 1.0);
    texCoord = Position.xy;
}
