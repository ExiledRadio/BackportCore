#version 150

#moj_import <minecraft:fog.glsl>

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 Position;
in vec4 Color;
uniform vec3 ModelOffset;
uniform vec4 ColorModulator;
uniform int FogShape;
out float vertexDistance;
out vec4 vertexColor;

void main() {
    vec3 pos = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_distance(pos, FogShape);
    vertexColor = Color * ColorModulator;
}
