#version 330
#extension GL_ARB_separate_shader_objects : require

#include <protostar:hole.glsl>

// The hole of the interfaces: nothing is there to be bent, so it draws its own few stars.
layout(location = 1) in vec4 sheet;
layout(location = 2) flat in vec4 look;
layout(location = 3) flat in vec4 mealColor;
layout(location = 4) flat in vec3 mealSide;
layout(location = 5) flat in float time;

layout(location = 0) out vec4 fragColor;

float stars(vec3 way) {
    vec3 cell = floor(way * 42.0);
    vec3 random = hash3(cell);
    return random.x > 0.965 ? 0.25 + 0.75 * random.y : 0.0;
}

void main() {
    vec2 place = sheet.xy * SHADOW;
    if (length(place) >= FAR) {
        discard;
    }
    Hole hole = holeAround(normalize(mealSide));
    hole.time = time;
    hole.heat = heatOf(look.x);
    hole.open = 1.0;
    hole.bend = 1.0;
    hole.strain = look.y;
    hole.seed = look.z * 10.0;
    hole.trace = vec4(0.0);
    vec3 way = vec3(0.0, 0.0, -1.0);
    Ray ray = follow(hole, vec3(place, sqrt(FAR * FAR - dot(place, place))), way, 30, 1.0e6);
    float star = ray.caught ? 0.0 : stars(normalize(ray.way)) * (1.0 - smoothstep(6.0, 11.0, length(place)));
    vec3 light = ray.light + ray.left * star * vec3(0.79, 0.83, 0.88);
    float solid = max(1.0 - ray.left, max(star, clamp(max(light.r, max(light.g, light.b)), 0.0, 1.0)));
    if (solid < 0.004) {
        discard;
    }
    fragColor = vec4(light / max(solid, 0.004), solid);
}
