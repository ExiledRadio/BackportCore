#version 150

in vec2 texCoord;
out vec4 fragColor;
layout(std140) uniform LightmapInfo {
    float AmbientLightFactor;
    float SkyFactor;
    float BlockFactor;
    int UseBrightLightmap;
    float NightVisionFactor;
    float DarknessScale;
    float DarkenWorldFactor;
    float BrightnessFactor;
    vec3 SkyLightColor;
} lightmapInfo;

// Light falls off faster than its level: 15 is full, 7 about a fifth.
float curve(float level) {
    return level / (4.0 - 3.0 * level);
}

// The brightness setting lifts the dark and leaves black and white.
vec3 lifted(vec3 color) {
    vec3 left = 1.0 - color;
    return 1.0 - left * left * left * left;
}

void main() {
    // Block light along the picture, sky light up it, 16 levels each.
    vec2 level = floor(texCoord * 16.0) / 15.0;
    float block = mix(curve(level.x), 1.0, lightmapInfo.AmbientLightFactor) * lightmapInfo.BlockFactor;
    float sky = mix(curve(level.y), 1.0, lightmapInfo.AmbientLightFactor) * lightmapInfo.SkyFactor;
    // A torch is yellow where it is weak and white up close.
    vec3 color = block * vec3(1.0, (block * 0.6 + 0.4) * 0.6 + 0.4, block * block * 0.6 + 0.4);
    if (lightmapInfo.UseBrightLightmap != 0) {
        // the End
        color = clamp(mix(color, vec3(0.99, 1.12, 1.0), 0.25), 0.0, 1.0);
    } else {
        color = mix(color + lightmapInfo.SkyLightColor * sky, vec3(0.75), 0.04);
        color *= mix(vec3(1.0), vec3(0.7, 0.6, 0.6), lightmapInfo.DarkenWorldFactor);
    }
    // Night vision: as bright as can be without changing the color.
    float most = max(color.r, max(color.g, color.b));
    if (lightmapInfo.NightVisionFactor > 0.0 && most < 1.0) {
        color = mix(color, color / most, lightmapInfo.NightVisionFactor);
    }
    if (lightmapInfo.UseBrightLightmap == 0) {
        color -= lightmapInfo.DarknessScale;
    }
    color = clamp(color, 0.0, 1.0);
    color = mix(color, lifted(color), lightmapInfo.BrightnessFactor);
    fragColor = vec4(mix(color, vec3(0.75), 0.04), 1.0);
}
