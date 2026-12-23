#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include <protostar:lens.glsl>
#include <protostar:hole.glsl>

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// The scene behind is taken to hang this far from the hole: the ring of bent light then stays close to the disc, from anywhere.
const float BEHIND = 14.0;

vec2 screenOf(vec3 place) {
    vec4 clip = ProjMat * View * vec4(place, 1.0);
    return clip.w <= 0.001 ? vec2(-9.0) : clip.xy / clip.w * 0.5 + 0.5;
}

void main() {
    mat4 back = inverse(ProjMat * View);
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
    Ray ray = follow(hole, from + way * enters, way, int(More.x), reach - enters);
    vec3 behind = scene.rgb;
    if (!ray.caught && hole.bend > 0.0) {
        vec3 seen = Middle.xyz + (ray.place + normalize(ray.way) * BEHIND) * unit;
        vec2 bent = screenOf(seen);
        // Out of the picture: what is just inside its edge is the best guess.
        vec2 folded = 1.0 - abs(1.0 - mod(bent, 2.0));
        float lost = bent.x < -8.0 ? 1.0 : smoothstep(0.0, 0.6, max(max(-bent.x, bent.x - 1.0), max(-bent.y, bent.y - 1.0)));
        vec2 place = mix(folded, clamp(bent, 0.0, 1.0), lost);
        // Something that stands in front of the hole must not leak around it: come back towards the straight line.
        for (int back_ = 0; back_ < 4 && sceneAway(back, place, eye, way) / unit < along; back_++) {
            place = mix(place, texCoord, 0.34);
        }
        behind = texture(SceneSampler, place).rgb;
    }
    vec3 color = ray.light + ray.left * behind;
    fragColor = vec4(mix(scene.rgb, color, More.z), 1.0);
}
