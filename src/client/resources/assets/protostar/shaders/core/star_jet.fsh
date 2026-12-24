#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>
#include <protostar:star.glsl>

// The jet of a quasar: a column of light drawn on a ribbon that faces the eye, as if it were round.
layout(location = 0) in vec3 position;
// Across, from -1 to 1. Along, in blocks from the hole. Half of its width there, in blocks. How big its grains are, in blocks.
layout(location = 1) in vec4 sheet;
// Whether it is the glare around the hole, how much it is torn, the seed.
layout(location = 2) flat in vec4 look;
// Its colour, and how strong it is.
layout(location = 3) in vec4 mealColor;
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

const vec3 PALE = vec3(0.74, 0.87, 1.0);
const vec3 DEEP = vec3(0.16, 0.36, 1.0);

// Two ribbons that wind around the column, one the other way round from the other.
float strands(float angle, float along, float turn) {
    float one = 0.5 + 0.5 * sin(angle * 2.0 + along * 0.105 - time * turn);
    float two = 0.5 + 0.5 * sin(angle * 3.0 - along * 0.061 + time * turn * 0.7 + 1.7);
    return pow(one, 5.0) + 0.6 * pow(two, 7.0);
}

// Knots of light that run outwards, never quite regular.
float knots(float along) {
    float light = 0.0;
    for (int kind = 0; kind < 2; kind++) {
        float place = along / (kind == 0 ? 74.0 : 43.0) - time * (kind == 0 ? 1.05 : 1.55) + 0.37 * float(kind);
        float cell = floor(place);
        vec3 any = hash3(vec3(cell, look.z * 7.0, 3.0 + float(kind)));
        float inside = place - cell - 0.3 - 0.4 * any.y;
        light += step(0.35, any.x) * any.x * exp(-inside * inside * (24.0 + 90.0 * any.z));
    }
    return min(1.0, light);
}

void main() {
    float strength = mealColor.a;
    vec3 light;
    float alpha;
    if (look.x > 1.5) {
        // The air around it, lit from very close.
        float across = abs(sheet.x);
        alpha = pow(max(0.0, 1.0 - across), 2.2) * (0.30 + 0.22 * knots(sheet.y)) * smoothstep(0.0, 14.0, sheet.y);
        light = mix(DEEP, PALE, clamp(alpha * 1.5, 0.0, 1.0));
    } else if (look.x > 0.5) {
        // The glare: a soft ball, and four long points.
        float away = length(sheet.xy);
        float star_ = max(0.0, 1.0 - abs(sheet.x) * 26.0) * max(0.0, 1.0 - abs(sheet.y)) + max(0.0, 1.0 - abs(sheet.y) * 26.0) * max(0.0, 1.0 - abs(sheet.x));
        alpha = pow(max(0.0, 1.0 - away), 2.6) * 0.75 + star_ * star_ * 0.35;
        light = mix(DEEP, PALE, clamp(alpha * 1.6, 0.0, 1.0));
    } else {
        // Square grains, as long as they are bigger than the pixels of the screen.
        vec2 blocks = vec2(sheet.x * sheet.z, sheet.y);
        float sharp = 1.0 - smoothstep(0.25, 0.6, fwidth(blocks.x) / sheet.w);
        vec2 cells = (floor(blocks / sheet.w) + 0.5) * sheet.w;
        blocks = mix(blocks, cells, sharp);
        float across = clamp(blocks.x / sheet.z, -0.999, 0.999);
        float along = blocks.y;
        float knot = knots(along);
        float round_ = sqrt(1.0 - across * across);
        float angle = asin(across);
        float torn = look.y * (valueNoise(vec3(along * 0.4, time * 9.0, 1.0)) - 0.5);
        float wide = 0.29 * (1.0 + 0.65 * knot + 0.10 * sin(time * 5.0 + along * 0.2) + torn);
        float core = 1.0 - smoothstep(wide * 0.72, wide, abs(across));
        float glow = exp(-across * across / (wide * wide * 3.2));
        // The sheath: its near side, then its far side seen through it.
        float flow = 0.6 + 0.8 * valueNoise(vec3(angle * 2.5 + look.z, along * 0.16 - time * 7.0, look.z));
        float sheath = (strands(angle, along, 2.4) + 0.45 * strands(3.14159 - angle, along, 2.4)) * (0.35 + 0.65 * abs(across)) * flow;
        float edge = 1.0 - smoothstep(0.72, 1.0, abs(across));
        float level = glow * (0.62 + 0.5 * knot) + sheath * 0.42 * edge + 0.10 * round_;
        level = mix(level, floor(level * 9.0 + 0.5) / 9.0, sharp);
        light = mix(DEEP, PALE, clamp(level * 1.15, 0.0, 1.0));
        light = mix(light, vec3(1.0), max(core, clamp(knot * glow * 1.2, 0.0, 1.0)));
        alpha = clamp(max(core * 0.96, level) * edge, 0.0, 1.0);
        // It leaves the pole of the hole in a point.
        alpha *= smoothstep(0.0, 5.0, along);
    }
    vec4 color = vec4(light, alpha * strength) * ColorModulator;
    if (color.a < 0.004) {
        discard;
    }
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
