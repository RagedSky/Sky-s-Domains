#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

// Per-domain colour grading: exposure, saturation, contrast, gamma, tint, split toning
// (shadows / highlights), lifted blacks, vignette and film grain. One shader, one JSON per look.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GradeConfig {
    vec4 Tint;          // rgb multiply
    vec4 ShadowTint;    // rgb added into shadows, a = strength
    vec4 HighlightTint; // rgb multiplied into highlights, a = strength
    vec4 Params;        // x saturation, y contrast, z gamma, w vignette
    vec4 Params2;       // x exposure, y grain, z lift (milky blacks), w unused
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    c *= Params2.x;
    float l = luma(c);
    c = mix(vec3(l), c, Params.x);
    c = (c - 0.5) * Params.y + 0.5;
    c = pow(max(c, vec3(0.0)), vec3(1.0 / max(Params.z, 0.01)));
    c *= Tint.rgb;
    float l2 = luma(c);
    float shadows = 1.0 - smoothstep(0.0, 0.55, l2);
    c += ShadowTint.rgb * ShadowTint.a * shadows;
    float highlights = smoothstep(0.45, 1.0, l2);
    c = mix(c, c * HighlightTint.rgb, HighlightTint.a * highlights);
    c = c + Params2.z * (vec3(1.0) - c) * 0.18;
    vec2 d = (texCoord - 0.5) * vec2(InSize.x / InSize.y, 1.0);
    float vig = smoothstep(0.35, 1.05, length(d) * 1.1);
    c *= 1.0 - Params.w * vig;
    float grain = hash(texCoord * InSize + fract(GameTime * 371.0) * 97.0) - 0.5;
    c += grain * Params2.y;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
