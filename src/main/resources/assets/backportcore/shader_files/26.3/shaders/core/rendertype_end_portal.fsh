#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:matrix.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) in vec4 texProj0;
layout(location = 1) in float sphericalVertexDistance;
layout(location = 2) in float cylindricalVertexDistance;
layout(location = 0) out vec4 fragColor;

// How each layer is tinted, the one at the back first.
const vec3[] TINTS = vec3[](
    vec3(0.022087, 0.098399, 0.110818),
    vec3(0.011892, 0.095924, 0.089485),
    vec3(0.027636, 0.101689, 0.100326),
    vec3(0.046564, 0.109883, 0.114838),
    vec3(0.064901, 0.117696, 0.097189),
    vec3(0.063761, 0.086895, 0.123646),
    vec3(0.084817, 0.111994, 0.166380),
    vec3(0.097489, 0.154120, 0.091064),
    vec3(0.106152, 0.131144, 0.195191),
    vec3(0.097721, 0.110188, 0.187229),
    vec3(0.133516, 0.138278, 0.148582),
    vec3(0.070006, 0.243332, 0.235792),
    vec3(0.196766, 0.142899, 0.214696),
    vec3(0.047281, 0.315338, 0.321970),
    vec3(0.204675, 0.390010, 0.302066),
    vec3(0.080955, 0.314821, 0.661491)
);

// Where a layer of the star picture shows at this place on the screen: drifting with the time, scaled and turned by its number.
vec4 layerPlace(vec4 screen, float number) {
    vec2 drift = vec2(17.0 / number, (2.0 + number / 1.5) * GameTime * 1.5);
    float turn = radians((number * number * 4321.0 + number * 9.0) * 2.0);
    float size = 9.0 - number * 0.5;
    vec2 at = (screen.xy * size) * mat2_rotate_z(turn);
    return vec4((at + screen.w * drift) * 0.5 + screen.w * 0.25, screen.zw);
}

void main() {
    vec3 color = textureProj(Sampler0, texProj0).rgb * TINTS[0];
    for (int i = 0; i < PORTAL_LAYERS; i++) {
        color += textureProj(Sampler1, layerPlace(texProj0, float(i + 1))).rgb * TINTS[i];
    }
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
