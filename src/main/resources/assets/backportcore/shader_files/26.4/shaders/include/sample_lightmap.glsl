#ifndef BACKPORTCORE_SAMPLE_LIGHTMAP_GLSL
#define BACKPORTCORE_SAMPLE_LIGHTMAP_GLSL

// Block and sky light, 0 to 1 each, as a place in the 16 by 16 lightmap.
vec4 sample_lightmap(sampler2D lightMap, vec2 uv) {
    return texture(lightMap, clamp(uv + 0.5 / 16.0, 0.5 / 16.0, 15.5 / 16.0));
}

// The same light as whole numbers to 255.
vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return sample_lightmap(lightMap, vec2(uv) / 255.0);
}

#endif
