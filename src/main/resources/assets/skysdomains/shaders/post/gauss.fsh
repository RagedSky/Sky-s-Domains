#version 330
#extension GL_ARB_separate_shader_objects : require

// Separable gaussian blur (9 taps with bilinear pairing = 5 fetches). Dir is (1,0) or (0,1),
// Scale widens the kernel in texels of the input.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GaussConfig {
    vec2 Dir;
    float Scale;
    float Pad;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 step = Dir * Scale / InSize;
    vec3 sum = texture(InSampler, texCoord).rgb * 0.2270270270;
    sum += texture(InSampler, texCoord + step * 1.3846153846).rgb * 0.3162162162;
    sum += texture(InSampler, texCoord - step * 1.3846153846).rgb * 0.3162162162;
    sum += texture(InSampler, texCoord + step * 3.2307692308).rgb * 0.0702702703;
    sum += texture(InSampler, texCoord - step * 3.2307692308).rgb * 0.0702702703;
    fragColor = vec4(sum, 1.0);
}
