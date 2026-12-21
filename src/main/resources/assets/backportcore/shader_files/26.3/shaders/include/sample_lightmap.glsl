#ifndef BACKPORTCORE_SAMPLE_LIGHTMAP_GLSL
#define BACKPORTCORE_SAMPLE_LIGHTMAP_GLSL

// Block and sky light, 0 to 240 each, as a place in the 16 by 16 lightmap: the middle of a cell for a whole level.
vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp(vec2(uv) / 256.0 + 0.5 / 16.0, 0.5 / 16.0, 15.5 / 16.0));
}

#endif
