#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform TintConfig {
    float Strength;
};

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 colour = texture(InSampler, texCoord).rgb;
    vec3 tinted = colour * vec3(0.92, 0.8, 1.12) + vec3(0.03, 0.0, 0.05);
    fragColor = vec4(mix(colour, tinted, Strength), 1.0);
}
