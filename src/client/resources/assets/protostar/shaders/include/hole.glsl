#ifndef PROTOSTAR_HOLE_GLSL
#define PROTOSTAR_HOLE_GLSL

#include <protostar:star.glsl>

// Everything is measured with the radius of the horizon, from the middle of the hole.
// How big the horizon looks once its own light is bent.
const float SHADOW = 2.6;
const float INNER = 3.0;
const float OUTER = 7.3;
// Past this one, the light goes straight.
const float FAR = 12.0;
// A ray that stays further than this never meets the disc: one line is enough to know where it goes.
const float PASSING = 7.6;
// The disc is cut into square pixels, all along its turns.
const float CELLS = 256.0;
const float CELL = TURN / CELLS;
const float ROWS = 36.0;
// In seconds: how long the closest ember takes to go round, and how long a pattern lasts before it is replaced.
const float INNER_TURN = 8.0;
const float PATTERN = 24.0;

struct Hole {
    vec3 axis;
    vec3 east;
    vec3 north;
    float time;
    float heat;
    // How much of the disc is lit, from the inside out.
    float open;
    float bend;
    float strain;
    float seed;
    vec4 trace;
};

Hole holeAround(vec3 axis) {
    Hole hole;
    hole.axis = axis;
    hole.east = normalize(cross(axis, abs(axis.x) > 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    hole.north = cross(axis, hole.east);
    return hole;
}

#ifdef DISC_PICTURE
// The same streaks, drawn beforehand: see DiscPicture.
uniform sampler2D PictureSampler;

float streaks(float cell, float row, float layer) {
    return texelFetch(PictureSampler, ivec2(int(mod(cell, CELLS)), int(row) + int(layer) * int(ROWS)), 0).r;
}
#else
// Soft spots along a ring. Every turn has the same number of them, so nothing breaks where it closes.
float ringNoise(float cell, float row, float spots, float seed) {
    float along = cell / CELLS * spots;
    vec2 corner = floor(vec2(along, row));
    vec2 f = vec2(along, row) - corner;
    f = f * f * (3.0 - 2.0 * f);
    float first = mod(corner.x, spots);
    float second = mod(corner.x + 1.0, spots);
    return mix(mix(hash3(vec3(first, corner.y, seed)).x, hash3(vec3(second, corner.y, seed)).x, f.x),
        mix(hash3(vec3(first, corner.y + 1.0, seed)).x, hash3(vec3(second, corner.y + 1.0, seed)).x, f.x), f.y);
}

float streaks(float cell, float row, float layer) {
    float seed = 13.0 * layer;
    return ringNoise(cell, row * 0.33, 13.0, seed) * 0.5 + ringNoise(cell, row * 0.8, 40.0, seed + 40.0) * 0.3 + ringNoise(cell, row, 128.0, seed + 80.0) * 0.2;
}
#endif

// The light of the disc where a ray crosses it: its colour, and how much it hides.
vec4 discLight(Hole hole, vec3 place, vec3 way) {
    float away = length(place);
    float row = floor(log(away / INNER) / CELL);
    float middle = INNER * exp((row + 0.5) * CELL);
    float out_ = (row + 0.5) / ROWS;
    if (row < 0.0 || out_ >= 1.0) {
        return vec4(0.0);
    }
    float angle = atan(dot(place, hole.north), dot(place, hole.east));
    // Closer is faster. Two patterns take turns, or the rings would wind up for ever.
    float speed = TURN / INNER_TURN * pow(INNER / middle, 1.5);
    float grain = 0.0;
    for (int layer = 0; layer < 2; layer++) {
        float life = fract(hole.time / PATTERN + 0.5 * float(layer));
        float cell = floor((angle - speed * (life - 0.5) * PATTERN) / CELL);
        grain += (1.0 - abs(2.0 * life - 1.0)) * streaks(cell + 0.5 + floor(hole.seed * 7.0), row, float(layer));
    }
    grain = (grain - 0.5) * 2.0;
    // What comes towards the eye is brighter than what runs away.
    vec3 run = cross(hole.axis, place) / away;
    float towards = -dot(run, way) * sqrt(INNER / middle);
    float inside = 1.0 - out_;
    float level = 0.16 + 0.70 * pow(inside, 1.25) + 0.30 * grain * (0.45 + 0.55 * out_) + 0.20 * towards;
    level *= 0.52 + 0.48 * smoothstep(0.0, 0.7, hole.heat);
    level += hole.strain * 0.12 * sin(hole.time * 9.0 + angle * 3.0 + row * 0.7);
    float lit = 1.0 - smoothstep(hole.open * 1.25 - 0.25, hole.open * 1.25, out_);
    float solid = smoothstep(0.0, 0.05, out_ + 0.02) * (1.0 - smoothstep(0.55, 1.0, out_ - grain * 0.34)) * (0.80 + 0.35 * grain + 0.2 * inside);
    solid *= lit * smoothstep(0.0, 0.10, hole.heat);
    vec3 color = starColor(3.0, floor(clamp(level, 0.0, 1.0) * 18.0 + 0.5) / 18.0);
    // Under a quasar, blue white from edge to edge.
    float quasar = clamp(hole.heat - 1.0, 0.0, 1.0);
    vec3 blaze = mix(mix(vec3(0.10, 0.24, 0.85), vec3(0.50, 0.74, 1.0), smoothstep(0.05, 0.42, level)), vec3(1.0), smoothstep(0.36, 0.72, level)) * (0.85 + 0.55 * clamp(level, 0.0, 1.0));
    color = mix(color, floor(blaze * 18.0 + 0.5) / 18.0, quasar);
    // White hot on the side that comes: more light than the palette can hold.
    color *= 1.0 + 0.35 * max(0.0, towards) * inside;
    // What it has just swallowed goes round once as a ring.
    color = mix(color, hole.trace.rgb, hole.trace.a * (1.0 - smoothstep(0.0, 0.16, abs(out_ - (1.0 - hole.trace.a) * 0.4 - 0.1))));
    return vec4(color, clamp(solid, 0.0, 1.0));
}

struct Ray {
    vec3 place;
    vec3 way;
    vec3 light;
    // What is left of what comes from behind.
    float left;
    float closest;
    bool caught;
};

// The same for a ray that only passes by: what bends it is known in advance.
// closest: where it would pass if it went straight.
Ray pass(Hole hole, vec3 closest, vec3 way) {
    float beside = length(closest);
    float turn = (2.0 / beside + 2.95 / (beside * beside)) * hole.bend * (1.0 - smoothstep(5.0, FAR, beside));
    vec3 bent = way * cos(turn) - closest / beside * sin(turn);
    return Ray(closest + bent * sqrt(max(0.0, FAR * FAR - beside * beside)), bent, vec3(0.0), 1.0, beside, false);
}

// Follows the light backwards, from the eye to where it came from.
// reach: how far the ray may go before it meets something of the world.
Ray follow(Hole hole, vec3 place, vec3 way, int steps, float reach) {
    Ray ray = Ray(place, way, vec3(0.0), 1.0, 1.0e6, false);
    vec3 turning = cross(place, way);
    float beside = length(turning);
    float pull = 1.5 * beside * beside * hole.bend * (1.0 - smoothstep(5.0, FAR, beside));
    // When the light goes straight, the shadow is a plain ball of the same size.
    float horizon = mix(SHADOW, 1.0, hole.bend);
    float stride = 4.8 / float(steps);
    float gone = 0.0;
    float haze = 0.0;
    float high = dot(ray.place, hole.axis);
    for (int step_ = 0; step_ < steps + 24; step_++) {
        float away = length(ray.place);
        ray.closest = min(ray.closest, away);
        if (away < horizon) {
            ray.caught = gone < reach;
            break;
        }
        if (away > FAR && dot(ray.place, ray.way) > 0.0 || gone > reach) {
            break;
        }
        float t = stride * away * (away < 4.0 ? 0.8 : 1.0);
        float near = 1.0 / away;
        float near2 = near * near;
        ray.way -= pull * near2 * near2 * near * t * ray.place;
        vec3 next = ray.place + ray.way * t;
        float after = dot(next, hole.axis);
        if (high * after < 0.0 && ray.left > 0.02) {
            float part = high / (high - after);
            vec4 disc = gone + part * t > reach ? vec4(0.0) : discLight(hole, mix(ray.place, next, part), normalize(ray.way));
            ray.light += ray.left * disc.a * disc.rgb;
            ray.left *= 1.0 - disc.a;
        }
        // The disc glows a little above and below itself.
        if (abs(after) < 1.6 && away < OUTER + 1.0) {
            float flat_ = length(next - hole.axis * after);
            haze += ray.left * t * exp(-abs(after) * 2.6) * smoothstep(INNER - 0.6, INNER + 0.4, flat_) * (1.0 - smoothstep(INNER, OUTER, flat_));
        }
        high = after;
        gone += t;
        ray.place = next;
    }
    float warm = smoothstep(0.0, 0.5, hole.heat) * hole.open;
    float quasar = clamp(hole.heat - 1.0, 0.0, 1.0);
    ray.light += mix(starColor(3.0, 0.42 + 0.2 * hole.heat) * 0.10, vec3(0.42, 0.66, 1.0) * 0.17, quasar) * haze * warm;
    // The thread of light that went all the way round before it escaped.
    if (!ray.caught && hole.bend > 0.5) {
        ray.light += ray.left * mix(starColor(3.0, 0.92), vec3(0.9, 0.96, 1.0) * 1.3, quasar) * exp(-pow((ray.closest - 1.56) / 0.09, 2.0)) * 0.9 * warm;
    }
    if (ray.caught) {
        ray.left = 0.0;
    }
    return ray;
}

#endif
