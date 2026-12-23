#version 330
#extension GL_ARB_separate_shader_objects : require

#define DISC_PICTURE
#include <protostar:lens.glsl>
#include <protostar:hole.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 onto;
layout(location = 5) flat in mat4 back;

layout(location = 0) out vec4 fragColor;

// The scene behind is taken to hang this far from the hole: the ring of bent light then stays close to the disc, from anywhere.
const float BEHIND = 14.0;

// A white hole: the same bent light the other way round. Its middle is made of what comes out, and it shines on what is close.
vec3 white(Hole hole, Ray ray, vec3 behind) {
    if (ray.caught) {
        // Square grains that climb from the inside, always outwards.
        vec3 skin = floor(normalize(ray.place) * 22.0 + 0.5) / 22.0;
        float flow = valueNoise(skin * 4.0 + vec3(hole.seed, -hole.time * 0.7, hole.seed)) * 0.6 + valueNoise(skin * 11.0 - skin * hole.time * 0.9 + hole.seed) * 0.4;
        return mix(vec3(0.70, 0.84, 1.0), vec3(1.0, 0.985, 0.95), floor(smoothstep(0.25, 0.6, flow) * 6.0 + 0.5) / 6.0);
    }
    float level = dot(ray.light, vec3(0.42, 0.36, 0.22));
    vec3 light = mix(vec3(0.52, 0.66, 1.0), vec3(1.0, 0.97, 0.92), clamp(level * 1.2, 0.0, 1.0)) * level * 1.5;
    float near = max(0.0, 1.0 - ray.closest / 9.0);
    return light + ray.left * behind + vec3(0.80, 0.88, 1.0) * near * near * near * (0.55 + 0.45 * hole.heat);
}

void main() {
    vec3 eye = unproject(back, texCoord, 1.0).xyz;
    vec3 way = normalize(unproject(back, texCoord, 0.2).xyz - eye);
    float unit = Middle.w;
    vec3 from = (eye - Middle.xyz) / unit;
    // The ray enters the ball where light bends, or starts inside it.
    float along = -dot(from, way);
    float beside = dot(from, from) - along * along;
    float half_ = FAR * FAR - beside;
    if (half_ <= 0.0 || along + sqrt(half_) <= 0.0) {
        discard;
    }
    float enters = max(0.0, along - sqrt(half_));
    vec4 scene = texture(SceneSampler, texCoord);
    float reach = sceneAway(back, texCoord, eye, way) / unit;
    if (reach < enters) {
        discard;
    }
    Hole hole = holeAround(Axis.xyz);
    hole.time = Axis.w;
    hole.heat = Look.x;
    hole.open = Look.y;
    // What stands in front of the hole is seen through straight air.
    hole.bend = Look.z * smoothstep(along * 0.7, along, reach);
    hole.strain = Look.w;
    hole.seed = More.y;
    hole.trace = Trace;
    Ray ray = beside > PASSING * PASSING ? pass(hole, from + way * along, way) : follow(hole, from + way * enters, way, int(More.x), reach - enters);
    vec3 behind = scene.rgb;
    if (!ray.caught && hole.bend > 0.0) {
        vec3 seen = Middle.xyz + (ray.place + normalize(ray.way) * mix(BEHIND, 5.0, High.x)) * unit;
        vec2 bent = screenOf(onto, seen);
        // Out of the picture: what is just inside its edge is the best guess.
        vec2 folded = 1.0 - abs(1.0 - mod(bent, 2.0));
        float lost = bent.x < -8.0 ? 1.0 : smoothstep(0.0, 0.6, max(max(-bent.x, bent.x - 1.0), max(-bent.y, bent.y - 1.0)));
        vec2 place = mix(folded, clamp(bent, 0.0, 1.0), lost);
        // Something that stands in front of the hole must not leak around it: come back towards the straight line.
        // In the hall of a dome, the walls are close: far from the hole, they stay straight.
        place = mix(place, texCoord, High.x * smoothstep(3.0, 6.0, sqrt(beside)));
        if (High.x > 0.5 && sceneAway(back, place, eye, way) / unit < along) {
            // A lattice hangs there: what is behind it is seen straight, rather than in pieces.
            place = texCoord;
        }
        for (int back_ = 0; High.x < 0.5 && back_ < 4 && sceneAway(back, place, eye, way) / unit < along; back_++) {
            place = mix(place, texCoord, 0.34);
        }
        behind = texture(SceneSampler, place).rgb;
    }
    vec3 color = More.w > 0.5 ? white(hole, ray, behind) : ray.light + ray.left * behind;
    fragColor = vec4(mix(scene.rgb, color, More.z), 1.0);
}
