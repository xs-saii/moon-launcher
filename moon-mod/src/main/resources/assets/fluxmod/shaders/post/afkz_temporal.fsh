#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

in vec2 texCoord;
in vec2 oneTexel;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

// BlendSettings.r = blend factor (per-strength preset value)
// BlendSettings.g = blend mode: 0 = max, 1 = replace (reset), 2 = alpha decay
// BlendSettings.b = unused
layout(std140) uniform AfkzFragmentUniforms {
    vec3 BlendSettings;
};

out vec4 fragColor;

// Mode 0 (max): keep the brighter of decayed history and the current frame.
// Mode 1 (replace): output the current frame (reset pass clears history).
// Mode 2 (alpha decay): age the stored frame, then composite current over it.
void main() {
    vec4 currentTexel = texture(DiffuseSampler, texCoord);
    vec4 previousTexel = texture(PrevSampler, texCoord);
    float factor = BlendSettings.r;
    float mode = BlendSettings.g;

    if (mode > 1.5) {
        // Fast exponential temporal accumulation
        vec3 blendedRgb = mix(currentTexel.rgb, previousTexel.rgb, clamp(factor * 0.72, 0.0, 0.78));
        fragColor = vec4(blendedRgb, 1.0);
    } else if (mode == 0.0) {
        fragColor = vec4(max(previousTexel.rgb * vec3(factor), currentTexel.rgb), 1.0);
    } else {
        fragColor = vec4(mix(previousTexel.rgb, currentTexel.rgb, factor), 1.0);
    }
}
