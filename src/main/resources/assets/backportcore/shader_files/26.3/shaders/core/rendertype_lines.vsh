#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:fog.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Normal;
layout(location = 3) in float LineWidth;
layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;

void main() {
    // The line's place and where it heads on the screen, a little nearer than the block it lies on.
    const float NEARER = 255.0 / 256.0;
    vec4 here = ProjMat * vec4((ModelViewMat * vec4(Position, 1.0)).xyz * NEARER, 1.0);
    vec4 there = ProjMat * vec4((ModelViewMat * vec4(Position + Normal, 1.0)).xyz * NEARER, 1.0);
    vec2 along = normalize((there.xy / there.w - here.xy / here.w) * ScreenSize);
    // Two corners at each end, half the width to either side, always the same way round.
    vec2 aside = vec2(-along.y, along.x) * LineWidth / ScreenSize;
    aside = aside.x < 0.0 ? -aside : aside;
    if (gl_VertexIndex % 2 != 0) {
        aside = -aside;
    }
    gl_Position = vec4(here.xy + aside * here.w, here.zw);
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = Color;
}
