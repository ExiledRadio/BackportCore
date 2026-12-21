#ifndef BACKPORTCORE_PROJECTION_GLSL
#define BACKPORTCORE_PROJECTION_GLSL

layout(std140) uniform Projection {
    mat4 ProjMat;
};

// A place on the screen from a projected one: x and y from 0 to w instead of -w to w.
vec4 projection_from_position(vec4 position) {
    return vec4((position.xy + position.w) * 0.5, position.zw);
}

#endif
