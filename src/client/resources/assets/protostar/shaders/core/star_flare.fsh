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
    float seed = look.z * 100.0;
    // x runs along the arch, y from its feet to its top.
    vec2 place = (floor(sheet.xy * sheet.zw) + 0.5) / sheet.zw;
    float along = place.x;
    float outward = place.y;
    // A high flame has more threads, not bigger ones.
    float fine = clamp(sheet.w / 34.0, 1.0, 3.2);
    // The matter runs along nested threads, from one foot to the other.
    float bent = outward + 0.1 * (valueNoise(vec3(along * 4.0, seed, time * 0.15)) - 0.5);
    float threads = valueNoise(vec3(bent * 9.0 * fine, along * 1.6 * sqrt(fine) - time * 0.12, seed));
    float grains = valueNoise(vec3((along * 16.0 - time * 1.6 / fine) * fine, bent * 14.0 * fine, seed + 5.0));
    float rim = smoothstep(0.62, 0.9, bent) * (1.0 - smoothstep(0.93, 1.02, bent));
    float foot = pow(abs(along * 2.0 - 1.0), 3.0);
    float light = rim * 0.5 + smoothstep(0.42, 0.8, threads) * 0.75 * smoothstep(0.02, 0.35, bent) + foot * 0.25 + grains * 0.5 - 0.5;
    // Torn when it dies.
    light -= look.w * (0.2 + 1.0 * grains);
    if (light <= 0.06) {
        discard;
    }
    light = floor(light * 7.0 + 1.0) / 7.0;
    vec3 fire = starStep(kind, max(heat, 0.38) * 0.72 + light * (kind > 0.5 ? 0.5 : 0.32));
    // The flames of a giant are as pale as the sky of the day: a dark blue hem and more body keep them in sight.
    float giant = step(0.5, kind) * step(kind, 1.5);
    fire = mix(fire, mix(starStep(kind, 0.25), fire, smoothstep(0.06, 0.3, light)), giant);
    vec4 color = vec4(mix(fire, mealColor.rgb, step(0.99, mealColor.a) * 0.6), clamp(mix(0.2, 0.45, giant) + light * 1.2, 0.0, 1.0)) * ColorModulator;
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
