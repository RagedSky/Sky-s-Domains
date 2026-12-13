#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom pass 3: adds the three blurred mip levels back onto the scene. Highlights are rolled off
// softly so the result never clips into flat white.

uniform sampler2D InSampler;
uniform sampler2D B0Sampler;
uniform sampler2D B1Sampler;
uniform sampler2D B2Sampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CombineConfig {
    float Strength;
    float Wide;
    float Rolloff;
    float Pad;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 scene = texture(InSampler, texCoord).rgb;
    vec3 bloom = texture(B0Sampler, texCoord).rgb * 0.5
               + texture(B1Sampler, texCoord).rgb * 0.75
               + texture(B2Sampler, texCoord).rgb * Wide;
    vec3 c = scene + bloom * Strength;
    // Soft shoulder: keep everything below 0.8 untouched, compress the rest towards 1.
    vec3 over = max(c - 0.8, vec3(0.0));
    c = min(c, vec3(0.8)) + over / (1.0 + over * Rolloff);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
