#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include <protostar:dome.glsl>

// Written once by DomeMesh: where it stands, and where it was before its part moved.
layout(location = 0) in vec3 Place;
layout(location = 1) in vec3 Before;
layout(location = 2) in vec4 Facing;
layout(location = 3) in vec2 Sheet;
// What it is made of, what moves it, which side, and when it comes.
layout(location = 4) in uvec4 Kind;
layout(location = 5) in vec4 Baked;

layout(location = 0) out vec3 place;
layout(location = 1) out vec3 facing;
layout(location = 2) out vec2 sheet;
layout(location = 3) out vec2 baked;
layout(location = 4) flat out ivec4 kind;
layout(location = 5) flat out vec4 own;
layout(location = 6) out float alarm;

const float RIB_PIECES = 36.0;

vec3 turned(vec3 point, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return vec3(point.x * c - point.z * s, point.y, point.x * s + point.z * c);
}

void main() {
    int group = int(Kind.y);
    int side = int(Kind.z);
    vec3 at = Place;
    vec3 out_ = Facing.xyz;
    float there = 1.0;
    own = vec4(0.0);
    if (group == 0) {
        float grown = of(Ribs[0], Ribs[1], side) * (RIB_PIECES + 1.0) - float(Kind.w);
        there = clamp(grown, 0.0, 1.0);
        at = mix(Before, Place, there);
        // What has just come out is still hot.
        own.x = clamp(1.5 - grown * 0.18, 0.0, 1.0) * step(grown, 9.0);
    } else if (group == 1) {
        float shut = of(Shut[0], Shut[1], side);
        there = step(0.001, shut);
        at = mix(Before, Place, shut);
    } else if (group == 2) {
        there = State.z;
        at = turned(mix(Before, Place, Caps.x), Caps.y);
        out_ = turned(out_, Caps.y);
    } else if (group == 3) {
        there = State.z;
        at = mix(Before, Place, min(Caps.z, 1.0));
        // During a fight, the petals lie down on the floor: nothing stands between the helm and the hole.
        at.y = mix(at.y, 0.12 + at.y * 0.04, clamp(Caps.z - 1.0, 0.0, 1.0) * smoothstep(6.9, 12.0, length(at.xz)));
        at = turned(at, Caps.w);
        out_ = turned(out_, Caps.w);
    } else if (group == 4 || group == 5) {
        float mounted = of(Mount[0], Mount[1], side);
        there = step(0.001, mounted);
        float angle = float(side) * TURN;
        vec3 away = vec3(sin(angle), 0.0, -cos(angle));
        vec3 beside = vec3(cos(angle), 0.0, sin(angle));
        vec3 up = vec3(0.0, 1.0, 0.0);
        vec3 ahead = -away;
        if (group == 4) {
            vec4 aim = Aim[side];
            at.z -= Before.x * aim.z;
            vec3 swung = ahead * cos(aim.x) + beside * sin(aim.x);
            beside = beside * cos(aim.x) - ahead * sin(aim.x);
            ahead = swung * cos(aim.y) + up * sin(aim.y);
            up = up * cos(aim.y) - swung * sin(aim.y);
        }
        vec3 pivot = away * (PIVOT.z + SLIDE_AWAY * (1.0 - mounted)) + vec3(0.0, PIVOT.y, 0.0);
        at = pivot + beside * at.x + up * at.y + ahead * at.z;
        out_ = beside * out_.x + up * out_.y + ahead * out_.z;
        own.x = Aim[side].w;
        own.y = of(Power[0], Power[1], side);
    } else if (group == 6) {
        there = State.z;
    } else {
        there = step(float(Kind.w) / 255.0, of(Walk[0], Walk[1], side) * 1.01 - 0.005);
    }
    float torn = group == 0 || group == 4 || group == 5 || group == 7 ? of(Torn[0], Torn[1], side) : 0.0;
    if (torn > 0.0) {
        // The top goes first, and everything turns as it falls in.
        float late = group == 0 ? 1.0 - float(Kind.w) / RIB_PIECES : 0.35;
        float gone = clamp(torn * 1.9 - late * 0.9, 0.0, 1.0);
        vec3 fall = turned(at - Star.xyz, gone * gone * 2.2);
        at = Star.xyz + fall * (1.0 - gone * gone);
        there = gone >= 1.0 ? 0.0 : 1.0;
    }
    alarm = group == 2 || group == 3 || group == 6 ? 0.0 : of(Alert[0], Alert[1], side);
    if (group == 1) {
        // A shutter hangs between two ribs.
        alarm = mix(alarm, of(Alert[0], Alert[1], (side + 1) % 8), clamp(Sheet.x / 36.0 + 0.5, 0.0, 1.0)) * 0.7;
    }
    place = at;
    facing = out_;
    sheet = Sheet;
    baked = Baked.xy;
    kind = ivec4(int(Kind.x), group, int(Baked.z * 255.0 + 0.5), int(Baked.w * 255.0 + 0.5));
    // What is not there yet is folded into nothing.
    gl_Position = there <= 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : ProjMat * View * vec4((Middle.xyz + at * 1.0) * Middle.w, 1.0);
}
