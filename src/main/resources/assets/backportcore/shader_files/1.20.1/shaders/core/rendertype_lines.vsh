#version 150

#moj_import <fog.glsl>

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 Position;
in vec4 Color;
in vec3 Normal;
uniform float LineWidth;
uniform vec2 ScreenSize;
uniform int FogShape;
out float vertexDistance;
out vec4 vertexColor;

void main() {
    // The line's place and where it heads on the screen, a little nearer than the block it lies on.
    const float NEARER = 255.0 / 256.0;
    vec4 here = ProjMat * vec4((ModelViewMat * vec4(Position, 1.0)).xyz * NEARER, 1.0);
    vec4 there = ProjMat * vec4((ModelViewMat * vec4(Position + Normal, 1.0)).xyz * NEARER, 1.0);
    vec2 along = normalize((there.xy / there.w - here.xy / here.w) * ScreenSize);
    // Two corners at each end, half the width to either side, always the same way round.
    vec2 aside = vec2(-along.y, along.x) * LineWidth / ScreenSize;
    aside = aside.x < 0.0 ? -aside : aside;
    if (gl_VertexID % 2 != 0) {
        aside = -aside;
    }
    gl_Position = vec4(here.xy + aside * here.w, here.zw);
    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);
    vertexColor = Color;
}
