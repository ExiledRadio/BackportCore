#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
layout(std140) uniform LightmapInfo {
    float SkyFactor;
    float BlockFactor;
    float NightVisionFactor;
    float DarknessScale;
    float BossOverlayWorldDarkeningFactor;
    float BrightnessFactor;
    vec3 BlockLightTint;
    vec3 SkyLightColor;
    vec3 AmbientColor;
    vec3 NightVisionColor;
} lightmapInfo;

// Light falls off faster than its level: 15 is full, 7 about a fifth.
float curve(float level) {
    return level / (4.0 - 3.0 * level);
}

// The brightness setting lifts the dark and keeps the color.
vec3 lifted(vec3 color) {
    float most = max(color.r, max(color.g, color.b));
    float left = 1.0 - most;
    return most > 0.0 ? color * ((1.0 - left * left * left * left) / most) : color;
}

void main() {
    // Block light along the picture, sky light up it, 16 levels each.
    vec2 level = floor(texCoord * 16.0) / 15.0;
    float block = curve(level.x) * lightmapInfo.BlockFactor;
    float sky = curve(level.y) * lightmapInfo.SkyFactor;
    vec3 color = max(lightmapInfo.AmbientColor, lightmapInfo.NightVisionColor * lightmapInfo.NightVisionFactor) + lightmapInfo.SkyLightColor * sky;
    // A torch's own tint shows most at middle levels.
    float middle = 2.0 * level.x - 1.0;
    color += mix(lightmapInfo.BlockLightTint, vec3(1.0), 0.9 * middle * middle) * block;
    color *= mix(vec3(1.0), vec3(0.7, 0.6, 0.6), lightmapInfo.BossOverlayWorldDarkeningFactor);
    color = clamp(color - lightmapInfo.DarknessScale, 0.0, 1.0);
    fragColor = vec4(mix(color, lifted(color), lightmapInfo.BrightnessFactor), 1.0);
}
