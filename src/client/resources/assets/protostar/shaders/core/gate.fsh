#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include <protostar:lens.glsl>
#include <protostar:star.glsl>

// Everything around the other gate, all the way round, from the top of its sky to its ground. Nothing is drawn where the sky is.
uniform sampler2D PictureSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// In radii of the ball: past it, the light goes straight.
const float FAR = 3.4;
const float BEHIND = 6.0;
const vec3 VIOLET = vec3(0.6157, 0.5255, 1.0);
const vec3 PALE = vec3(0.8627, 0.8235, 1.0);

vec2 screenOf(vec3 place) {
    vec4 clip = ProjMat * View * vec4(place, 1.0);
    return clip.w <= 0.001 ? vec2(-9.0) : clip.xy / clip.w * 0.5 + 0.5;
}

vec3 otherSide(vec3 way) {
    vec2 place = vec2(fract(atan(way.z, way.x) / TURN), acos(clamp(way.y, -1.0, 1.0)) / 3.14159265);
    vec4 seen = Look.y > 0.5 ? texture(PictureSampler, place) : vec4(0.0);
    vec3 sky = mix(Low.rgb, High.rgb, smoothstep(0.0, 0.5, way.y));
    float night = 1.0 - smoothstep(0.05, 0.4, max(sky.r, max(sky.g, sky.b)));
    vec3 random = hash3(floor(way * 46.0));
    sky += night * step(0.985, random.x) * step(0.02, way.y) * (0.3 + 0.6 * random.y);
    if (Look.y <= 0.5) {
        // Nobody has ever looked on that side: only a deep violet, that moves.
        sky = mix(vec3(0.06, 0.04, 0.16), VIOLET * 0.5, clouds(way * 2.4 + Axis.w * 0.07) * 0.5 + 0.4);
    }
    return mix(sky, seen.rgb, seen.a);
}

void main() {
    mat4 back = inverse(ProjMat * View);
    vec3 eye = unproject(back, texCoord, 1.0).xyz;
    vec3 way = normalize(unproject(back, texCoord, 0.2).xyz - eye);
    float unit = Middle.w;
    vec3 from = (eye - Middle.xyz) / unit;
    float along = -dot(from, way);
    float beside = sqrt(max(0.0, dot(from, from) - along * along));
    bool within = dot(from, from) < 1.0;
    if (beside >= FAR || along <= 0.0 && !within) {
        discard;
    }
    float enters = beside < 1.0 ? max(0.0, along - sqrt(1.0 - beside * beside)) : along;
    float reach = sceneAway(back, texCoord, eye, way) / unit;
    if (reach < enters) {
        discard;
    }
    vec3 scene = texture(SceneSampler, texCoord).rgb;
    // From the middle of the ball to where the ray passes closest: that is the way it is pushed.
    vec3 side = from + way * along;
    side = length(side) < 1.0e-4 ? vec3(0.0) : normalize(side);
    vec3 color;
    if (beside < 1.0) {
        // Straight on in the middle, and the whole of the other world squeezed along the rim.
        float ripple = 0.03 * sin(beside * 24.0 - Axis.w * 3.0) * Look.z;
        float turn = (2.5 * pow(beside, 5.0) + ripple) * mix(0.35, 1.0, Look.z);
        color = otherSide(normalize(way * cos(turn) + side * sin(turn)));
        float rim = pow(beside, 7.0);
        color = mix(color, VIOLET, 0.55 * rim) + PALE * 0.7 * pow(beside, 26.0);
    } else {
        float near = 1.0 - smoothstep(1.0, FAR, beside);
        float turn = 0.85 * near * near / (beside * beside) * Look.z;
        vec3 seen = Middle.xyz + (from + way * along + normalize(way * cos(turn) - side * sin(turn)) * BEHIND) * unit;
        vec2 bent = screenOf(seen);
        vec2 place = bent.x < -8.0 ? texCoord : 1.0 - abs(1.0 - mod(bent, 2.0));
        for (int back_ = 0; back_ < 4 && sceneAway(back, place, eye, way) / unit < along; back_++) {
            place = mix(place, texCoord, 0.34);
        }
        color = texture(SceneSampler, place).rgb;
        color += VIOLET * (0.75 * exp(-(beside - 1.0) * 11.0) + 0.16 * exp(-(beside - 1.0) * 2.6));
    }
    fragColor = vec4(mix(scene, color, More.z), 1.0);
}
