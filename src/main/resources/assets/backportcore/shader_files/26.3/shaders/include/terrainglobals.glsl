#ifndef BACKPORTCORE_TERRAINGLOBALS_GLSL
#define BACKPORTCORE_TERRAINGLOBALS_GLSL

layout(std140) uniform TerrainUniform {
    mat4 ModelViewMat;
    ivec2 TextureSize;
};

#endif
