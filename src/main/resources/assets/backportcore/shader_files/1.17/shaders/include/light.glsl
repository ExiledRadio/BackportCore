#version 150

#define MINECRAFT_LIGHT_POWER   (0.6)
#define MINECRAFT_AMBIENT_LIGHT (0.4)

// Light from two sides on top of what is always there.
vec4 minecraft_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {
    vec2 lit = max(vec2(dot(normal, lightDir0), dot(normal, lightDir1)), vec2(0.0));
    return vec4(color.rgb * min(MINECRAFT_AMBIENT_LIGHT + MINECRAFT_LIGHT_POWER * (lit.x + lit.y), 1.0), color.a);
}

// Block and sky light, 0 to 240 each, as a place in the 16 by 16 lightmap.
vec4 minecraft_sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp(vec2(uv) / 256.0, 0.5 / 16.0, 15.5 / 16.0));
}
