#ifndef BACKPORTCORE_DYNAMICTRANSFORMS_GLSL
#define BACKPORTCORE_DYNAMICTRANSFORMS_GLSL

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

#endif
