#ifndef BACKPORTCORE_FULLSCREEN_TRIANGLE_GLSL
#define BACKPORTCORE_FULLSCREEN_TRIANGLE_GLSL

// A triangle that covers the screen, which goes from -1 to 1: its corners are (-1, -1), (3, -1) and (-1, 3).
vec2 fullscreen_triangle_position() {
    return vec2(gl_VertexIndex == 1 ? 3.0 : -1.0, gl_VertexIndex == 2 ? 3.0 : -1.0);
}

#endif
