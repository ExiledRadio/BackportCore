#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec2 scaledCoord;
uniform sampler2D BlurSampler;
layout(std140) uniform SpiderConfig {
    vec4 Scissor;
    vec4 Vignette;
};
layout(location = 0) out vec4 fragColor;

// One side of the eye. Past its edge only the blurred picture; from the edge to the rim's inner side the view comes in.
vec3 side(vec3 view, vec3 behind, float place, float edge, float inner) {
    float way = sign(inner - edge);
    return (inner - place) * way > 0.0 ? mix(behind, view, (edge - place) / (edge - inner)) : view;
}

void main() {
    vec3 behind = texture(BlurSampler, texCoord).rgb;
    vec3 view = texture(InSampler, scaledCoord).rgb;
    if (any(lessThan(scaledCoord, Scissor.xy)) || any(greaterThan(scaledCoord, Scissor.zw))) {
        view = behind;
    }
    view = side(view, behind, scaledCoord.x, Scissor.x, Vignette.x);
    view = side(view, behind, scaledCoord.y, Scissor.y, Vignette.y);
    view = side(view, behind, scaledCoord.x, Scissor.z, Vignette.z);
    view = side(view, behind, scaledCoord.y, Scissor.w, Vignette.w);
    fragColor = vec4(view, 1.0);
}
