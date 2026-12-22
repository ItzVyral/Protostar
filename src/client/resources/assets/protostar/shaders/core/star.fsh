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
    float spin = TURN * time / 200.0;

    vec3 surface = toPixel(turn(normalize(vec3(sheet.xy, sheet.z)), spin, tilt), sheet.w);
    vec3 eye = turn(normalize(-position), spin, tilt);
    float facing = clamp(dot(surface, eye), 0.0, 1.0);

    // What glows under the surface: the same ray, a little deeper. It slides behind the crust when the player walks.
    float depth = 0.86;
    float inside = facing * facing - (1.0 - depth * depth);
    vec3 deep = normalize(surface - eye * (facing - sqrt(max(inside, 0.0))));

    float loop = TURN * time / 150.0;
    vec3 drift = vec3(sin(loop), cos(loop), sin(loop + 2.0)) * 3.0 + seed;
    vec3 swirl = vec3(clouds(surface * 1.7 + drift), clouds(surface * 1.7 - drift.yzx), clouds(surface * 1.7 + drift.zxy));

    // An ember has a crust, a golden star only has grains and a few spots.
    float ember = kind < 0.5 ? 1.0 - smoothstep(0.34, 0.54, heat) : 0.0;
    float level = heat;

    if (kind > 1.5) {
        // Smooth as a pearl, with a shiver, and two poles where its light escapes.
        vec3 axis = turn(normalize(mealSide + vec3(0.0, 0.0001, 0.0)), spin, tilt);
        float pole = abs(dot(surface, axis));
        level = 0.97 + 0.12 * clouds(surface * 3.6 + drift * 1.4) - 0.5 * smoothstep(0.7, 0.9, pole) + 0.75 * smoothstep(0.93, 0.98, pole);
    } else if (kind > 0.5) {
        // Winds that shear huge cells into bands, and lightnings of white between them.
        float swing = 0.75 * sin(surface.y * 4.6 + loop * 5.0 + seed) + 0.35 * sin(surface.y * 9.7 - loop * 7.0);
        vec3 blown = surface;
        blown.xz = mat2(cos(swing), sin(swing), -sin(swing), cos(swing)) * blown.xz;
        vec3 cell = cells(blown * vec3(2.5, 3.9, 2.5) + swirl * 0.75 + drift * 0.2, time * 0.8);
        float band = valueNoise(vec3(surface.y * 7.0 + swirl.x * 1.6, seed, 3.0 * sin(loop * 2.0)));
        float vein = 1.0 - smoothstep(0.05, 0.2, cell.y);
        // White fire between the cells, dark blue in their middle: a star, not a planet.
        float wide = clouds(deep * 1.7 + swirl * 0.9 + drift * 0.7);
        float white = smoothstep(0.05, 0.6, wide + 0.35 * (band - 0.5));
        level += 0.34 * (0.5 - cell.x) + 0.2 * (band - 0.5) + 0.22 * wide + vein * (0.12 + 0.3 * white + 0.22 * strain) + 0.16 * white;
        level -= 0.42 * pow(1.0 - facing, 1.9);
    } else if (ember < 1.0) {
        vec3 grain = cells(surface * 6.5 + swirl * 0.9 + drift * 0.15, time * 0.55);
        float wide = clouds(deep * 2.3 + swirl * 0.7 + drift * 0.6);
        float golden = 0.15 * (0.55 - grain.x) + 0.05 * step(0.13, grain.y) - 0.04 + wide * 0.19;
        // Spots, away from the poles, with a paler border.
        float spot = clouds(surface * 1.9 + drift.zxy * 0.35 + 11.0) - 0.36 - 0.5 * abs(abs(surface.y) - 0.35) + strain * 0.25;
        golden -= smoothstep(0.0, 0.05, spot) * 0.2 + smoothstep(0.06, 0.12, spot) * 0.17;
        level += golden * (1.0 - ember);
    }
    if (ember > 0.0) {
        vec3 plate = cells(surface * 2.7 + swirl * 0.55 + drift * 0.06, time * 0.16);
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
    // The trace of the last meal spreads from the side where it came in.
    float reach = dot(surface, turn(normalize(mealSide + vec3(0.0, 0.0001, 0.0)), spin, tilt)) + swirl.z * 0.25;
    float edge = mix(1.05, 0.5, mealColor.a);
    float trace = smoothstep(edge, edge + 0.2, reach) * step(0.004, mealColor.a);
    color = mix(color, mealColor.rgb * (0.25 + 1.5 * clamp(level, 0.0, 1.0)), floor(trace * 5.0 + 0.5) / 5.0);
    fragColor = vec4(mix(color, vec3(1.0), glare), 1.0);
}
