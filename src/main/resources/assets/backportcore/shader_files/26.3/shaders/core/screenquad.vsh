#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) out vec2 texCoord;

void main() {
    // A triangle twice as wide and high as the screen: (0, 0), (2, 0), (0, 2).
    texCoord = vec2(gl_VertexIndex == 1 ? 2.0 : 0.0, gl_VertexIndex == 2 ? 2.0 : 0.0);
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
}
