#ifndef BACKPORTCORE_FOG_GLSL
#define BACKPORTCORE_FOG_GLSL

layout(std140) uniform Fog {
    vec4 FogColor;
    float FogEnvironmentalStart;
    float FogEnvironmentalEnd;
    float FogRenderDistanceStart;
    float FogRenderDistanceEnd;
    float FogSkyEnd;
    float FogCloudsEnd;
};

// 0 up to the start, 1 from the end on, a straight line between.
float linear_fog_value(float vertexDistance, float fogStart, float fogEnd) {
    if (vertexDistance <= fogStart) {
        return 0.0;
    }
    return vertexDistance >= fogEnd ? 1.0 : (vertexDistance - fogStart) / (fogEnd - fogStart);
}

// The thicker of the air's own fog (a ball) and the one that hides the edge of the world (a cylinder).
float total_fog_value(float sphericalVertexDistance, float cylindricalVertexDistance, float airStart, float airEnd, float edgeStart, float edgeEnd) {
    return max(linear_fog_value(sphericalVertexDistance, airStart, airEnd), linear_fog_value(cylindricalVertexDistance, edgeStart, edgeEnd));
}

vec4 apply_fog(vec4 inColor, float sphericalVertexDistance, float cylindricalVertexDistance, float airStart, float airEnd, float edgeStart,
        float edgeEnd, vec4 fogColor) {
    float cover = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, airStart, airEnd, edgeStart, edgeEnd);
    return vec4(mix(inColor.rgb, fogColor.rgb, cover * fogColor.a), inColor.a);
}

float fog_spherical_distance(vec3 pos) {
    return length(pos);
}

float fog_cylindrical_distance(vec3 pos) {
    return max(length(pos.xz), abs(pos.y));
}

#endif
