#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 oneTexel = 1.0 / InSize;
    vec4 here = texture(InSampler, texCoord);
    float edge = 0.0;
    vec3 color = here.rgb * here.a;
    for (int i = 0; i < 4; i++) {
        float way = i % 2 == 0 ? -1.0 : 1.0;
        vec4 beside = texture(InSampler, texCoord + oneTexel * (i < 2 ? vec2(way, 0.0) : vec2(0.0, way)));
        edge += abs(here.a - beside.a);
        color += beside.rgb * beside.a;
    }
    fragColor = vec4(color * 0.2, min(edge, 1.0));
}
