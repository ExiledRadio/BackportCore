#version 150

// How much of the fog's color covers something this far away: none before the start, all of it from the end on.
vec4 linear_fog(vec4 inColor, float vertexDistance, float fogStart, float fogEnd, vec4 fogColor) {
    float cover = vertexDistance >= fogEnd ? 1.0 : smoothstep(fogStart, fogEnd, vertexDistance);
    return vertexDistance <= fogStart ? inColor : vec4(mix(inColor.rgb, fogColor.rgb, cover * fogColor.a), inColor.a);
}

// What is left of something that fades out in fog.
float linear_fog_fade(float vertexDistance, float fogStart, float fogEnd) {
    return vertexDistance <= fogStart ? 1.0 : vertexDistance >= fogEnd ? 0.0 : 1.0 - smoothstep(fogStart, fogEnd, vertexDistance);
}

// Shape 0 is a ball around the camera, any other an upright cylinder.
float fog_distance(mat4 modelViewMat, vec3 pos, int shape) {
    float around = length((modelViewMat * vec4(pos.x, 0.0, pos.z, 1.0)).xyz);
    float above = length((modelViewMat * vec4(0.0, pos.y, 0.0, 1.0)).xyz);
    return shape == 0 ? length((modelViewMat * vec4(pos, 1.0)).xyz) : max(around, above);
}
