#ifndef BACKPORTCORE_LIGHT_GLSL
#define BACKPORTCORE_LIGHT_GLSL

#define MINECRAFT_LIGHT_POWER   (0.6)
#define MINECRAFT_AMBIENT_LIGHT (0.4)

layout(std140) uniform Lighting {
    vec3 Light0_Direction;
    vec3 Light1_Direction;
};

// How squarely a face looks at each of the two lights; below 0 it looks away.
vec2 minecraft_compute_light(vec3 lightDir0, vec3 lightDir1, vec3 normal) {
    return vec2(dot(normal, lightDir0), dot(normal, lightDir1));
}

vec4 minecraft_mix_light_separate(vec2 light, vec4 color) {
    vec2 lit = max(light, vec2(0.0));
    return vec4(color.rgb * min(MINECRAFT_AMBIENT_LIGHT + MINECRAFT_LIGHT_POWER * (lit.x + lit.y), 1.0), color.a);
}

vec4 minecraft_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {
    return minecraft_mix_light_separate(minecraft_compute_light(lightDir0, lightDir1, normal), color);
}

#endif
