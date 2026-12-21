#ifndef BACKPORTCORE_TEXTURE_SAMPLING_GLSL
#define BACKPORTCORE_TEXTURE_SAMPLING_GLSL

// Pixel art that stays sharp up close and smooth at an angle: the edge between two texels is blended over one pixel of the screen.
vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv, vec2 texelScreenSize) {
    vec2 texel = uv / pixelSize;
    vec2 edge = round(texel);
    vec2 past = clamp((texel - edge) * pixelSize / texelScreenSize, -0.5, 0.5);
    return textureGrad(source, (edge + past) * pixelSize, du, dv);
}

vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    return sampleNearest(source, uv, pixelSize, du, dv, sqrt(du * du + dv * dv));
}

// Four samples on a turned grid within the pixel. 1.12.2 has no such setting, so Core never asks for it.
vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    vec2 size = sqrt(du * du + dv * dv);
    return 0.25 * (sampleNearest(source, uv + du * 0.125 + dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.375 + dv * 0.125, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.125 - dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv + du * 0.375 - dv * 0.125, pixelSize, du, dv, size));
}

#endif
