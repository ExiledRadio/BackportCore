#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
in vec2 oneTexel;
out vec4 fragColor;

void main() {
    vec4 here = texture(DiffuseSampler, texCoord);
    float edge = 0.0;
    vec3 color = here.rgb * here.a;
    for (int i = 0; i < 4; i++) {
        float way = i % 2 == 0 ? -1.0 : 1.0;
        vec4 beside = texture(DiffuseSampler, texCoord + oneTexel * (i < 2 ? vec2(way, 0.0) : vec2(0.0, way)));
        edge += abs(here.a - beside.a);
        color += beside.rgb * beside.a;
    }
    fragColor = vec4(color * 0.2, min(edge, 1.0));
}
