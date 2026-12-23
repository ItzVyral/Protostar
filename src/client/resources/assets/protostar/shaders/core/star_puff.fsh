#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <protostar:star.glsl>

// A ball of fire or of smoke, painted on a flat square. With FLAT_PUFF, its depth stays that of the square: the graphics card then
// skips what is hidden before painting it, and that is worth it for fires that fill the screen. See star.vsh for the names; here they mean:
// sheet: the place on the square, how far it has rolled, and the pixels of its radius.
// look: heat, how much of it is gone, seed, and how strong the light of the fire is on it.
// mealColor: the light of the sky, and how much of it is dust of the ground. mealSide: where the fire is.
layout(location = 0) in vec3 position;
layout(location = 1) in vec4 sheet;
layout(location = 2) flat in vec4 look;
layout(location = 3) flat in vec4 mealColor;
layout(location = 4) flat in vec3 mealSide;
layout(location = 5) flat in float time;

layout(location = 0) out vec4 fragColor;

// The depth of a place, as the screen keeps it.
float depthOf(vec3 place) {
    vec4 clip = ProjMat * ModelViewMat * vec4(place, 1.0);
    float depth = clip.z / clip.w;
    #ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    depth = depth * 0.5 + 0.5;
    #endif
    return clamp(depth, 0.0, 1.0);
}

void main() {
    // The radius of the ball in blocks. Asked before anything is discarded: afterwards the answer would be wrong.
    float ball = length(dFdx(position)) / max(length(dFdx(sheet.xy)), 1.0e-6);
    float heat = look.x;
    float gone = look.y;
    float seed = look.z * 97.0;
    vec2 place = (floor(sheet.xy * sheet.w) + 0.5) / sheet.w;
    float away = length(place);
    vec2 side = place / max(away, 0.001);
    // Its outline is a cauliflower, never a circle.
    // A cloud as big as a hill has folds as big as houses, and folds as big as people on them.
    float vast = smoothstep(7.0, 18.0, ball);
    float edge = 0.66 + 0.24 * valueNoise(vec3(side * 1.9, seed + sheet.z * 0.6)) + 0.1 * valueNoise(vec3(side * mix(4.6, 8.4, vast), seed + 9.0 + sheet.z));
    if (away > edge) {
        discard;
    }
    vec3 seen = vec3(place / edge, sqrt(max(0.0, 1.0 - away * away / (edge * edge))));
    // Back to the axes of the world: the folds stay on the ball when the player turns around it.
    vec3 normal = transpose(mat3(ModelViewMat)) * seen;
    vec3 folded = normal * 1.6 + vec3(seed, seed * 0.7 - sheet.z, seed * 1.3);
    float wide = valueNoise(folded);
    float fine = valueNoise(folded * 2.7 + 4.0);
    if (vast > 0.0) {
        float small = valueNoise(folded * 7.7 + 1.0);
        fine = mix(fine, fine * 0.5 + (1.0 - abs(2.0 * small - 1.0)) * 0.5, vast);
    }
    // High on the bulges, low in the creases between them.
    float relief = (1.0 - abs(2.0 * wide - 1.0)) * 0.6 + fine * 0.4;
    // Smoke has torn edges, fire a sharp one.
    float torn = max(gone, (0.2 + 0.12 * mealColor.a) * clamp(1.0 - heat * 1.6, 0.0, 1.0));
    if (fine * 0.5 + wide * 0.25 + seen.z * 0.25 < torn) {
        discard;
    }

    // The fire shines through the creases long after the crust has gone dark.
    float fire = heat * 1.12 - relief * 0.42 * clamp(1.25 - heat, 0.42 * vast, 1.0) - (1.0 - seen.z) * 0.16;
    float shade = clamp(0.28 + 0.36 * normal.y + 0.5 * (relief - 0.4) + 0.12 * seen.z, 0.0, 1.0);
    shade = floor(shade * 5.0 + 0.5) / 5.0;
    vec3 dark = mix(vec3(0.085, 0.07, 0.09), vec3(0.25, 0.2, 0.16), mealColor.a);
    vec3 pale = mix(vec3(0.47, 0.42, 0.42), vec3(0.78, 0.68, 0.56), mealColor.a);
    vec3 smoke = mix(dark, pale, shade) * mealColor.rgb;
    float lit = look.w * pow(clamp(dot(normal, mealSide) * 0.5 + 0.5, 0.0, 1.0), 2.0);
    smoke += vec3(1.0, 0.4, 0.15) * floor(lit * (0.35 + 0.65 * relief) * 6.0 + 0.5) / 6.0 * 0.75;
    vec3 color = mix(smoke, heatStep(clamp(fire, 0.0, 0.88 - 0.1 * relief)), smoothstep(0.1, 0.2, fire));
    fragColor = vec4(color, 1.0) * ColorModulator;
    #ifndef FLAT_PUFF
    // The square is flat, the ball is round: it meets the ground and the other balls along curves, never along straight lines.
    // Never as far as the eye, for the one who stands inside.
    float far = length(position);
    gl_FragDepth = depthOf(position * (1.0 - min(ball * seen.z * 0.8, far * 0.9) / max(far, 1.0e-6)));
    #endif
}
