#version 330
#extension GL_ARB_separate_shader_objects : require

#include <protostar:star.glsl>

layout(location = 0) in vec3 position;
layout(location = 1) in vec4 sheet;
layout(location = 2) flat in vec4 look;
layout(location = 3) flat in vec4 mealColor;
layout(location = 4) flat in vec3 mealSide;
layout(location = 5) flat in float time;

layout(location = 0) out vec4 fragColor;

// The surface is cut into square pixels, on the six sides of a cube blown into a ball.
vec3 toPixel(vec3 direction, float side) {
    vec3 size = abs(direction);
    vec3 flat3;
    if (size.x >= size.y && size.x >= size.z) {
        flat3 = direction / size.x;
    } else if (size.y >= size.z) {
        flat3 = direction / size.y;
    } else {
        flat3 = direction / size.z;
    }
    // With angles instead of lengths, all the pixels have nearly the same size.
    vec3 angle = atan(flat3) * (4.0 / 3.14159265);
    vec3 snapped = (floor((angle * 0.5 + 0.5) * side) + 0.5) / side * 2.0 - 1.0;
    vec3 whole = step(0.9999, abs(flat3));
    return normalize(mix(tan(snapped * 0.78539816), flat3, whole));
}

vec3 turn(vec3 v, float angle, float tilt) {
    float c = cos(angle);
    float s = sin(angle);
    v.xy = mat2(cos(tilt), sin(tilt), -sin(tilt), cos(tilt)) * v.xy;
    v.xz = mat2(c, s, -s, c) * v.xz;
    return v;
}

void main() {
    float kind = kindOf(look.x);
    float heat = heatOf(look.x);
    float strain = look.y;
    float seed = look.z * 100.0;
    float glare = look.w;
    float tilt = 0.3 + 0.2 * sin(seed);
    bool giant = kind > 0.5 && kind < 1.5;
    // The bigger the kind of star, the slower: the same numbers as in StarLook. Never the size itself, or the picture would jump.
    float spin = TURN * time / (giant ? 900.0 : kind < 0.5 ? 300.0 : 200.0);
    float pace = giant ? 0.4 : 1.0;
    // How many times bigger than a star of six blocks: its grains keep their size, so it has more of them.
    float grown = max(1.0, sheet.w / 72.0);

    vec3 surface = toPixel(turn(normalize(vec3(sheet.xy, sheet.z)), spin, tilt), sheet.w);
    vec3 eye = turn(normalize(-position), spin, tilt);
    float facing = clamp(dot(surface, eye), 0.0, 1.0);

    // What glows under the surface: the same ray, a little deeper. It slides behind the crust when the player walks.
    float depth = 0.86;
    float inside = facing * facing - (1.0 - depth * depth);
    vec3 deep = normalize(surface - eye * (facing - sqrt(max(inside, 0.0))));

    float loop = TURN * time / (giant ? 400.0 : 150.0);
    vec3 drift = vec3(sin(loop), cos(loop), sin(loop + 2.0)) * 3.0 + seed;
    float broad = giant ? 2.3 : 1.7;
    vec3 swirl = vec3(mist(surface * broad + drift), mist(surface * broad - drift.yzx), 0.0);
    swirl.z = 1.4 * swirl.x * swirl.y + 0.5 * (swirl.x - swirl.y);

    // An ember has a crust, a golden star only has grains and a few spots.
    float ember = kind < 0.5 ? 1.0 - smoothstep(0.34, 0.54, heat) : 0.0;
    float level = heat;

    if (kind > 1.5) {
        // Smooth as a pearl, with a shiver, and two poles where its light escapes.
        vec3 axis = turn(normalize(mealSide + vec3(0.0, 0.0001, 0.0)), spin, tilt);
        float pole = abs(dot(surface, axis));
        level = 0.97 + 0.12 * clouds(surface * 3.6 + drift * 1.4) - 0.5 * smoothstep(0.7, 0.9, pole) + 0.75 * smoothstep(0.93, 0.98, pole);
    } else if (kind > 0.5) {
        // Winds that shear huge cells into bands, each of them as wide as a house, and lightnings of white between them.
        float swing = 0.6 * sin(surface.y * 5.2 + loop * 5.0 + seed) + 0.3 * sin(surface.y * 13.0 - loop * 7.0);
        vec3 blown = surface;
        blown.xz = mat2(cos(swing), sin(swing), -sin(swing), cos(swing)) * blown.xz;
        float many = 0.45 + 0.55 * grown;
        vec3 place = blown * vec3(2.5, 3.9, 2.5) * many + swirl * (0.5 + 0.45 * grown) + drift * 0.2;
        vec2 cell = grains(place, time * 0.8 * pace);
        float height = surface.y * 9.0 * sqrt(grown) + swirl.x * 2.4;
        float band = 0.5 + 0.25 * sin(height * 1.7 + seed + loop * 2.0) + 0.25 * sin(height * 0.73 - seed * 1.3);
        float ridge = 1.0 - abs(2.0 * valueNoise(place * 0.8 + swirl.yxz * 1.4 + 9.0) - 1.0);
        float vein = smoothstep(0.86, 0.98, ridge);
        // White fire between the cells, dark blue in their middle: a star, not a planet.
        float wide = valueNoise(deep * 2.6 + swirl * 1.1 + drift * 0.7) * 1.7 - 0.85;
        float white = smoothstep(0.05, 0.6, wide + 0.35 * (band - 0.5));
        level += 0.03 + 0.34 * (0.5 - cell.x) + 0.2 * (band - 0.5) + 0.3 * wide + vein * (0.14 + 0.4 * white + 0.22 * strain) + 0.2 * white;
        // The skin of the giant: thousands of grains no bigger than a cow, that boil slowly.
        float fine = smoothstep(1.1, 2.0, grown);
        if (fine > 0.0) {
            vec2 grain = grains(blown * 8.5 * grown + swirl * 3.0 + drift, time * 1.3 * pace);
            level += fine * (0.22 * (0.46 - grain.x) - 0.1 * smoothstep(0.5, 0.75, grain.x));
            // Here and there one of them bursts, white, then sinks again.
            float burst = fract(grain.y * 37.0 + time * 0.05);
            level += fine * 0.5 * step(0.9, grain.y) * smoothstep(0.62, 0.1, grain.x) * smoothstep(0.0, 0.08, burst) * smoothstep(0.4, 0.1, burst);
        }
        // Even where it is white, one still sees that it boils.
        level = min(level, 0.8 + max(level - 0.8, 0.0) * 0.42);
        level -= 0.42 * pow(1.0 - facing, 1.9);
    } else if (ember < 1.0) {
        // Slower than an ember, and finer and finer as it grows. Wide plains brighter and darker than the others keep it from looking like a wall.
        vec2 grain = grains(surface * 6.5 * pow(grown, 1.5) + swirl * 0.9 * grown + drift * 0.15, time * 0.38);
        float wide = mist(deep * 2.3 * sqrt(grown) + swirl * 0.7 + drift * 0.6);
        float golden = 0.17 * (0.5 - grain.x) - 0.07 * smoothstep(0.54, 0.66, grain.x) + 0.01 + wide * 0.19;
        if (grown > 1.05) {
            // The net of the storms, on top of the grains.
            float net = 1.0 - abs(2.0 * valueNoise(surface * 3.8 * grown + swirl * 1.9 - drift * 0.4) - 1.0);
            golden += 0.12 * smoothstep(1.05, 1.4, grown) * (smoothstep(0.82, 0.98, net) - 0.18);
        }
        // Spots, away from the poles, with a paler border.
        float spot = mist(surface * 1.9 + drift.zxy * 0.35 + 11.0) - 0.36 - 0.5 * abs(abs(surface.y) - 0.35) + strain * 0.25;
        golden -= smoothstep(0.0, 0.05, spot) * 0.2 + smoothstep(0.06, 0.12, spot) * 0.17;
        level += golden * (1.0 - ember);
    }
    if (ember > 0.0) {
        vec3 plate = cells(surface * 2.7 * (0.5 + 0.5 * grown) + swirl * 0.55 + drift * 0.06, time * 0.16);
        float molten = clouds(deep * 2.0 + swirl * 0.8 + drift);
        float open = 0.1 + 0.16 * smoothstep(-0.25, 0.55, molten) + 0.12 * strain;
        float crack = 1.0 - smoothstep(open * 0.35, open, plate.y);
        float crust = -0.12 + 0.08 * (plate.z - 0.5) + 0.12 * clouds(surface * 5.0 + swirl) * (1.0 - crack);
        float fire = 0.26 + 0.2 * molten + 0.1 * strain;
        level += mix(crust, fire, crack) * ember;
    }

    // The edge of a ball of gas is darker and redder: that is what makes it round.
    level -= (kind > 1.5 ? 0.12 : 0.24) * pow(1.0 - facing, 2.2);
    // Slipping away, it flickers in patches.
    level += strain * 0.12 * sin(time * 9.0 + swirl.x * 9.0) * step(0.1, swirl.y);

    vec3 color = starStep(kind, level);
    if (giant) {
        // So much light in front of its edge that it looks far away, as mountains do.
        color = mix(color, starColor(kind, 0.66), 0.55 * pow(1.0 - facing, 4.0) * smoothstep(1.0, 2.0, grown));
    }
    // The trace of the last meal spreads from the side where it came in.
    float reach = dot(surface, turn(normalize(mealSide + vec3(0.0, 0.0001, 0.0)), spin, tilt)) + swirl.z * 0.25;
    float edge = mix(1.05, 0.5, mealColor.a);
    float trace = smoothstep(edge, edge + 0.2, reach) * step(0.004, mealColor.a);
    color = mix(color, mealColor.rgb * (0.25 + 1.5 * clamp(level, 0.0, 1.0)), floor(trace * 5.0 + 0.5) / 5.0);
    fragColor = vec4(mix(color, vec3(1.0), glare), 1.0);
}
