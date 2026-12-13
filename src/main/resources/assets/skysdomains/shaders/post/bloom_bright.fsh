#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom pass 1: keep only what is brighter than the threshold (soft knee), so that emissive
// things (sphere rim, cracks, planets, glow sprites) bleed light in the following blur passes.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BloomConfig {
    float Threshold;
    float Knee;
    float Boost;
    float Saturation;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float l = max(c.r, max(c.g, c.b));
    float knee = Threshold * Knee;
    float soft = clamp(l - Threshold + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee + 1.0e-4);
    float contribution = max(soft, l - Threshold) / max(l, 1.0e-4);
    vec3 bright = c * contribution * Boost;
    // Push the glow colour towards the hue of the source so white-ish pixels still carry colour.
    float grey = dot(bright, vec3(0.299, 0.587, 0.114));
    bright = mix(vec3(grey), bright, Saturation);
    fragColor = vec4(max(bright, vec3(0.0)), 1.0);
}
