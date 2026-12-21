#version 150

#moj_import <fog.glsl>

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 Position;
in vec2 UV0;
in vec4 Color;
out vec2 texCoord0;
uniform int FogShape;
out float vertexDistance;
out vec4 vertexColor;

void main() {
    vec3 pos = Position;
    texCoord0 = UV0;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_distance((ModelViewMat * vec4(pos, 1.0)).xyz, FogShape);
    vertexColor = Color;
}
