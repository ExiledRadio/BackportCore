#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(std140) uniform CloudInfo {
    vec4 CloudColor;
    vec3 CloudOffset;
    vec3 CellSize;
};
uniform isamplerBuffer CloudFaces;
layout(location = 0) out float vertexDistance;
layout(location = 1) out vec4 vertexColor;

// One of the four corners of a cell's face, each of x, y and z either 0 or 1.
// Faces: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east.
vec3 corner(int face, int number) {
    float a = number == 1 || number == 2 ? 1.0 : 0.0;   // the corners go around the face
    float b = number >= 2 ? 1.0 : 0.0;
    if (face == 0) {
        return vec3(1.0 - b, 0.0, a);
    }
    if (face == 1) {
        return vec3(b, 1.0, a);
    }
    if (face == 2) {
        return vec3(b, a, 0.0);
    }
    if (face == 3) {
        return vec3(1.0 - b, a, 1.0);
    }
    return face == 4 ? vec3(0.0, a, 1.0 - b) : vec3(1.0, a, b);
}

// The top is brightest, then east and west, north and south, and the bottom.
float shade(int face) {
    return face == 1 ? 1.0 : face >= 4 ? 0.9 : face >= 2 ? 0.8 : 0.7;
}

void main() {
    // Three numbers a face: half the cell's x and z, then the side (bits 0 to 2) and what else there is to know.
    int at = gl_VertexIndex / 4 * 3;
    int info = texelFetch(CloudFaces, at + 2).r;
    int face = info & 7;
    bool inside = (info & 16) != 0;
    bool asTop = (info & 32) != 0;
    ivec2 cell = ivec2(texelFetch(CloudFaces, at).r, texelFetch(CloudFaces, at + 1).r) * 2 + ivec2((info >> 7) & 1, (info >> 6) & 1);
    int number = gl_VertexIndex % 4;
    vec3 pos = (corner(face, inside ? 3 - number : number) + vec3(cell.x, 0.0, cell.y)) * CellSize + CloudOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_spherical_distance(pos);
    vertexColor = vec4(vec3(shade(asTop ? 1 : face)), 1.0) * CloudColor;
}
