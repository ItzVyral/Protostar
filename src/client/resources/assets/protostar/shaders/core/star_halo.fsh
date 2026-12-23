#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <protostar:star.glsl>

layout(location = 0) in vec3 position;
layout(location = 1) in vec4 sheet;
layout(location = 2) flat in vec4 look;
layout(location = 3) flat in vec4 mealColor;
layout(location = 4) flat in vec3 mealSide;
layout(location = 5) flat in float time;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif
    return color;
}

void main() {
    float kind = kindOf(look.x);
    float heat = heatOf(look.x);
    float strain = look.y;
    float seed = look.z * 100.0;
    float glare = look.w;
    // Square pixels, as big as those of the surface.
    vec2 place = sheet.w > 0.0 ? (floor(sheet.xy * sheet.w) + 0.5) / sheet.w : sheet.xy;
    float away = length(place);
    float edge = sheet.z;
    vec2 side = place / max(away, 0.001);

    // Long rays that turn slowly, some one way and some the other.
    float slow = TURN * time / 300.0;
    float rays = valueNoise(vec3(side * 3.4, seed + 6.0 * sin(slow))) * 0.5 + valueNoise(vec3(side * 8.0, seed - 9.0 * cos(slow))) * 0.5;
    rays = smoothstep(0.32, 0.78, rays);
    float waves = valueNoise(vec3(side * 2.4 + 20.0, away * 1.6 - time * 0.22 + seed));
    float out01 = clamp((away - 0.97) / (edge - 0.97), 0.0, 1.0);
    float close = exp(-out01 * (15.0 - 6.0 * rays - 3.0 * waves));
    float wide = pow(1.0 - out01, 2.4) * (0.1 + 0.3 * rays + 0.12 * waves) * (1.0 + 0.4 * strain) * mealColor.r * (kind > 0.5 && kind < 1.5 ? 1.7 : 1.0);
    float light = close * 0.8 + wide;
    // More steps where it is faint: otherwise they draw lines, like those of a map.
    light = floor(sqrt(light) * 22.0 + 0.5) / 22.0;
    light *= light;

    // White at the edge, then golden, then red: a pale light would only look grey against the night.
    vec3 tint = mix(heatColor(heat + 0.06), heatColor(min(heat - 0.1, 0.5)), smoothstep(0.0, 0.16, out01));
    if (kind > 0.5) {
        tint = mix(starColor(kind, heat + 0.12), starColor(kind, kind > 1.5 ? 0.42 : 0.34), smoothstep(0.0, 0.2, out01));
    }
    tint = mix(tint, vec3(0.616, 0.525, 1.0), mealColor.b);
    vec4 color = vec4(mix(tint, vec3(1.0), glare * 0.7), clamp(light * mealColor.a, 0.0, 1.0)) * ColorModulator;
    if (color.a < 0.004) {
        discard;
    }
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
