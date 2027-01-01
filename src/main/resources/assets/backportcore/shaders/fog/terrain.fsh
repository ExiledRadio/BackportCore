#version 120
// 1.21.6's two fogs over the blocks: a haze that is full far off, and the fog at the edge of the render distance.
// 26.4's Improved Fog blends that edge into the sky behind it.

uniform sampler2D Blocks;
uniform sampler2D Light;
uniform sampler2D Sky;
uniform vec4 Distances;  // the haze's start and end, the edge's start and end
uniform vec2 SkySize;    // of the texture, in pixels
uniform vec2 SkyCorner;  // where the view starts in the window, in pixels
uniform float SkyBehind; // 1 with Improved Fog, else 0
uniform float Visible;   // under 1 while Chunk Fade brings a chunk in

varying vec2 picture;
varying vec2 light;
varying vec3 fromCamera;
varying vec3 up;

float fogAt(float distance, float start, float end) {
    return end > start ? clamp((distance - start) / (end - start), 0.0, 1.0) : step(end, distance);
}

void main() {
    vec4 color = texture2D(Blocks, picture) * gl_Color * texture2D(Light, light);

    float height = dot(fromCamera, up);
    float haze = fogAt(length(fromCamera), Distances.x, Distances.y);
    float edge = fogAt(max(length(fromCamera - up * height), abs(height)), Distances.z, Distances.w);

    vec3 fog = gl_Fog.color.rgb;
    vec3 behind = fog;
    if (SkyBehind > 0.5) {
        behind = texture2D(Sky, (gl_FragCoord.xy - SkyCorner) / SkySize).rgb;
        fog = mix(fog, behind, max(smoothstep(0.9, 1.0, haze), edge));
    }
    color.rgb = mix(behind, mix(color.rgb, fog, max(haze, edge)), Visible);
    gl_FragColor = color;
}
