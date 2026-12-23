#version 330
#extension GL_ARB_separate_shader_objects : require

#include <protostar:dome.glsl>

layout(location = 0) in vec3 place;
layout(location = 1) in vec3 facing;
layout(location = 2) in vec2 sheet;
layout(location = 3) in vec2 baked;
layout(location = 4) flat in ivec4 kind;
layout(location = 5) flat in vec4 own;
layout(location = 6) in float alarm;

layout(location = 0) out vec4 fragColor;

const int HOUSING = 0;
const int STRIP = 1;
const int LOUVRE = 2;
const int BRASS = 3;
const int PLATE = 4;
const int LATTICE = 5;
const int ARMOR = 6;
const int RING = 7;
const int EMBER = 8;
const int VIOLET = 9;
const int GRATE = 10;
const int RAIL = 11;
const int SHELL = 12;
const int DARK = 13;
const int GUIDE = 14;
const int SCREEN = 15;
const int GLIMMER = 16;

float hash(vec2 at) {
    vec3 p = fract(vec3(at.xyx) * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

// How much of a line is seen, whatever the distance: 1 on it, 0 beside it. Too far, only its share is left.
float line(float at, float wide, float wider) {
    float soft = max(fwidth(at), 1.0e-4);
    float covered = clamp((wide * 0.5 - abs(at)) / soft + 0.5, 0.0, 1.0);
    return mix(covered, wide / wider, clamp(soft / wider * 2.0 - 0.6, 0.0, 1.0));
}

float seam(float at, float every, float wide) {
    float inside = (fract(at / every + 0.5) - 0.5) * every;
    float soft = max(fwidth(at), 1.0e-4);
    float covered = clamp((wide * 0.5 - abs(inside)) / soft + 0.5, 0.0, 1.0);
    return mix(covered, wide / every, clamp(soft / every * 2.0 - 0.4, 0.0, 1.0));
}

void main() {
    int made = kind.x;
    vec3 eye = -Middle.xyz;
    vec3 way = place - eye;
    float away = length(way);
    way /= max(away, 1.0e-4);
    vec3 normal = normalize(facing);
    if (dot(normal, way) > 0.0) {
        normal = -normal;
    }
    bool outside = made == SHELL || made == GLIMMER || made == BRASS && kind.y == 0 && kind.z == 7;
    // The pixels of the mod: an eighth of a block, that melt together with the distance.
    float near = clamp(1.6 - max(fwidth(sheet.x), fwidth(sheet.y)) * 8.0, 0.0, 1.0);
    vec2 pixel = floor(sheet * 8.0);
    float grain = (floor(hash(pixel + float(made) * 17.0) * 4.0) / 3.0 - 0.5) * near;

    vec3 base = vec3(0.10, 0.13, 0.20);
    vec3 shine = vec3(0.0);
    float gloss = 0.15;
    float lit = 1.0;
    if (made == STRIP) {
        float on = State.w;
        float core = 1.0 - abs(sheet.x) * 1.2;
        shine = mix(Strip.rgb, vec3(1.0), 0.62 * core) * on * Strip.w;
        base = vec3(0.09, 0.11, 0.15);
    } else if (made == GUIDE) {
        shine = vec3(0.30, 0.88, 1.0) * State.w;
        base = vec3(0.1);
    } else if (made == GLIMMER) {
        // The spine of a rib, seen from the land: a thread of light behind small windows.
        base = vec3(0.10, 0.12, 0.18);
        float thread = line(sheet.x, 0.34, 1.2) * (1.0 - seam(sheet.y, 1.735, 0.5));
        shine = mix(vec3(0.52, 0.42, 1.0), Strip.rgb, 0.35) * thread * State.w * 0.95;
    } else if (made == SCREEN) {
        // Lines that write themselves, a curve that runs, and a frame.
        vec2 at = sheet;
        vec2 dots = floor(at * vec2(30.0, 18.0));
        float frame = step(min(min(at.x, 1.0 - at.x) * 30.0, min(at.y, 1.0 - at.y) * 18.0), 1.0);
        float row = floor(dots.y / 2.0);
        float text = step(hash(vec2(row, float(kind.z))), 0.75) * step(dots.x, 4.0 + 20.0 * hash(vec2(row + floor(State.x * 0.4), float(kind.z) + 3.0))) * step(0.5, fract(dots.y / 2.0)) * step(2.0, dots.x) * step(0.35, hash(dots));
        float wave = 1.0 - step(0.8, abs(dots.y - 11.0 - floor(3.5 * sin(dots.x * 0.5 + State.x * 3.0 + float(kind.z)))));
        float ink = at.y < 0.42 ? text : wave;
        base = vec3(0.02, 0.05, 0.08);
        shine = (vec3(0.02, 0.09, 0.13) + vec3(0.30, 0.92, 1.0) * max(ink, frame * 0.7)) * State.w;
    } else if (made == HOUSING) {
        base = vec3(0.30, 0.36, 0.47);
        float joint = seam(sheet.y, 3.47, 0.14);
        float groove = seam(sheet.x + 0.4, 0.9, 0.1);
        base *= 1.0 - 0.55 * joint - 0.22 * groove;
        gloss = 0.35;
    } else if (made == LOUVRE) {
        // One slat: a lit edge at its foot, then the shadow of the one above.
        float up = sheet.y;
        base = vec3(0.105, 0.128, 0.195) * (0.62 + 0.5 * (1.0 - smoothstep(0.0, 0.78, up)));
        base = mix(base, vec3(0.24, 0.29, 0.40), line(up - 0.05, 0.1, 1.0));
        base *= 1.0 - 0.75 * smoothstep(0.7, 0.86, up);
        lit = baked.y;
    } else if (made == BRASS) {
        base = vec3(0.37, 0.265, 0.12);
        base *= 1.0 - 0.5 * seam(sheet.y, 2.0, 0.12);
        gloss = 0.7;
    } else if (made == PLATE) {
        base = vec3(0.115, 0.138, 0.205);
        float joint = max(seam(sheet.y, 5.2, 0.16), seam(sheet.x, 2.1, 0.12));
        base *= 1.0 - 0.6 * joint;
        base = mix(base, vec3(0.20, 0.24, 0.33), seam(sheet.y - 0.16, 5.2, 0.12) * 0.7);
    } else if (made == SHELL) {
        base = vec3(0.155, 0.185, 0.27);
        float joint = seam(sheet.y, 5.2, 0.18);
        base *= 1.0 - 0.55 * joint;
        base = mix(base, vec3(0.52, 0.37, 0.17), seam(sheet.y - 2.6, 10.4, 0.22));
        gloss = 0.3;
        // The light that gets out between two leaves.
        if (kind.y == 1) {
            float wide = 5.5;
            float leak = 1.0 - smoothstep(0.02, 0.10, min(baked.x, 1.0 - baked.x) * wide / 3.0);
            shine = StarLight.rgb * StarLight.w * leak * (0.55 + 0.45 * sin(place.y * 0.9 + State.x * 0.7 + place.x)) * smoothstep(0.9, 1.0, State.y);
        }
    } else if (made == LATTICE) {
        vec3 middle = kind.y == 2 ? vec3(0.0, 58.0, 0.0) : vec3(0.0, 24.0, 0.0);
        float turnedOut = dot(facing, normalize(place - middle));
        base = turnedOut > 0.35 ? vec3(0.17, 0.19, 0.25) : vec3(0.40, 0.29, 0.135);
        // One edge of each beam catches the light.
        base *= 0.8 + 0.6 * step(sheet.x, 0.10);
        gloss = 0.6;
    } else if (made == ARMOR) {
        base = vec3(0.15, 0.18, 0.285);
        float joint = max(seam(sheet.y, 2.3, 0.09), seam(sheet.x, 1.7, 0.07));
        base = mix(base * (1.0 - 0.55 * joint), vec3(0.62, 0.45, 0.20), seam(sheet.y + 0.25, 4.6, 0.07));
        gloss = 0.55;
    } else if (made == RING || made == EMBER) {
        int ring = kind.z;
        float power = own.y;
        vec3 cool = vec3(0.24, 0.95, 0.92);
        vec3 glow = own.x < 0.5 ? mix(cool, vec3(1.0, 0.98, 0.94), own.x * 2.0) : mix(vec3(1.0, 0.98, 0.94), vec3(1.0, 0.42, 0.12), own.x * 2.0 - 1.0);
        if (made == EMBER) {
            glow = mix(vec3(1.0, 0.45, 0.12), vec3(1.0, 0.25, 0.05), own.x);
            power = smoothstep(0.55, 0.9, power + float(ring) * -0.1);
        } else if (ring == 3) {
            glow = cool;
            power = State.w;
        } else {
            power = smoothstep(float(ring) * 0.28, float(ring) * 0.28 + 0.25, power);
        }
        // Slits, as in a lamp.
        float slit = made == RING && ring != 3 ? 1.0 - 0.45 * seam(sheet.x, 0.42, 0.1) : 1.0;
        shine = glow * power * slit * (made == EMBER ? 1.0 : 1.05);
        base = vec3(0.10, 0.13, 0.17);
    } else if (made == VIOLET) {
        base = vec3(0.26, 0.15, 0.46);
        shine = vec3(0.30, 0.16, 0.60) * 0.28 * State.w;
    } else if (made == GRATE) {
        // Bars and holes. Far away, one only sees that there is something.
        vec2 holes = vec2(kind.zw);
        vec2 cell = sheet * holes;
        vec2 soft = max(fwidth(cell), vec2(1.0e-4));
        vec2 inside = abs(fract(cell) - 0.5);
        float bars = max(smoothstep(0.30 - soft.x, 0.30 + soft.x, inside.x), smoothstep(0.30 - soft.y, 0.30 + soft.y, inside.y));
        vec2 rim = min(sheet, 1.0 - sheet) * holes / 8.0;
        float border = 1.0 - smoothstep(0.10, 0.13, min(rim.x, rim.y));
        float flat_ = clamp(max(soft.x, soft.y) * 1.8 - 0.55, 0.0, 1.0);
        if (border < 0.5 && flat_ < 0.5 && bars < 0.5) {
            discard;
        }
        base = mix(vec3(0.115, 0.125, 0.16), vec3(0.20, 0.215, 0.27), border) * mix(1.0, 0.75, flat_ * (1.0 - border));
        grain *= 0.6;
        gloss = 0.4;
    } else if (made == RAIL) {
        base = vec3(0.20, 0.22, 0.285);
        gloss = 0.4;
    } else if (made == DARK) {
        base = vec3(0.065, 0.075, 0.105);
    }
    bool metal = made == BRASS || made == LATTICE;
    base *= 1.0 + (metal ? 0.07 : 0.16) * grain;

    // What falls on it: the sky outside, then the strips, then what hangs in the middle.
    float closed = State.y;
    float sheltered = outside ? 0.0 : closed;
    vec3 light = Sky.rgb * (0.62 + 0.38 * normal.y) * (1.0 - 0.985 * sheltered);
    light += vec3(0.055, 0.062, 0.085) * closed * float(!outside);
    // From the land, even at night, one must see how big it is.
    light += vec3(0.045, 0.055, 0.095) * float(outside) * (0.6 + 0.4 * normal.y);
    float strips = outside ? 0.0 : baked.x * State.w * Strip.w * (0.35 + 0.65 * closed);
    light += Strip.rgb * strips * 1.9;
    if (made == ARMOR || made == RAIL || made == GRATE) {
        // The glow of the strips above, on what is big enough to have a back.
        light += vec3(0.34, 0.40, 0.72) * max(0.0, normal.y * 0.8 + 0.2) * State.w * closed * (made == ARMOR ? 1.0 : 0.35);
    }
    vec3 to = Star.xyz - place;
    float far = length(to);
    to /= max(far, 1.0e-4);
    float seen = max(0.0, dot(normal, to) * 0.86 + 0.14);
    float reach = 1.0 / (1.0 + pow(max(0.0, far - Star.w) / 26.0, 2.0));
    float star = StarLight.w * reach * (outside ? 0.0 : 1.0) * (0.25 + 0.75 * closed);
    light += StarLight.rgb * star * seen * 1.7;
    // As many steps as a star has colours.
    float level = max(light.r, max(light.g, light.b));
    light *= (floor(level * 20.0 + 0.5 + grain * 0.8) / 20.0 + 0.012) / max(level, 0.012);
    vec3 color = base * light * lit;
    // Polished metal gives back a little of what it sees.
    vec3 mirror = reflect(way, normal);
    float spark = pow(max(0.0, dot(mirror, to)), 18.0) * star;
    color += (StarLight.rgb * spark * 0.55 + Strip.rgb * strips * 0.10) * gloss;
    // Something comes this way: the plates turn to embers, wave after wave, from the ground up.
    if (alarm > 0.0 && !outside) {
        float wave = 0.55 + 0.45 * sin(place.y * 0.22 - State.x * 7.0);
        shine += vec3(1.0, 0.30, 0.07) * alarm * wave * (made == HOUSING ? 0.55 : made == STRIP ? 0.0 : 0.16) * lit;
        shine = made == STRIP ? mix(shine, vec3(1.0, 0.36, 0.10), alarm) : shine;
    }
    // What has just unfolded.
    if (kind.y == 0) {
        shine += vec3(0.55, 0.40, 1.0) * own.x * 0.8;
    }
    color += shine;

    // The air of a closed hall: without it, nobody would see how far the other side is.
    if (!outside) {
        float thick = (1.0 - exp(-away * Haze.w)) * closed;
        vec3 through = eye + way * clamp(dot(Star.xyz - eye, way), 0.0, away) - Star.xyz;
        float glow = 1.0 / (1.0 + dot(through, through) / (Star.w * Star.w * 3.0 + 60.0));
        vec3 air = Haze.rgb * (0.6 + 0.4 * State.w) + StarLight.rgb * StarLight.w * glow * 0.20;
        color = mix(color, air, thick * (made == STRIP ? 0.35 : 1.0));
    }
    fragColor = vec4(color, 1.0);
}
