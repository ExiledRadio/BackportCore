#ifndef BACKPORTCORE_MATRIX_GLSL
#define BACKPORTCORE_MATRIX_GLSL

mat2 mat2_rotate_z(float radians) {
    float c = cos(radians);
    float s = sin(radians);
    return mat2(c, -s, s, c);
}

#endif
