#ifndef PROTOSTAR_LENS_GLSL
#define PROTOSTAR_LENS_GLSL

// One thing that bends the picture behind it: see LensPass, which writes exactly this.
layout(std140) uniform Lens {
    // From the world, seen from the camera, to the eye. The projection of the game does the rest, with the steps of the player.
    mat4 View;
    // Its middle, from the camera, and the length that everything else is measured with.
    vec4 Middle;
    // Which way its axis points, then the time in seconds.
    vec4 Axis;
    vec4 Look;
    vec4 More;
    vec4 Trace;
    vec4 High;
    vec4 Low;
};

#ifndef LENS_NUMBERS_ONLY
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

vec4 unproject(mat4 back, vec2 screen, float depth) {
    #ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    depth = depth * 2.0 - 1.0;
    #endif
    vec4 place = back * vec4(screen * 2.0 - 1.0, depth, 1.0);
    return vec4(place.xyz / place.w, 1.0);
}

// How far the scene is behind this place of the screen, along the ray. The sky is further than anything.
float sceneAway(mat4 back, vec2 screen, vec3 eye, vec3 way) {
    float depth = texture(DepthSampler, screen).r;
    return depth <= 0.0 ? 1.0e6 : dot(unproject(back, screen, depth).xyz - eye, way);
}

vec2 screenOf(mat4 onto, vec3 place) {
    vec4 clip = onto * vec4(place, 1.0);
    return clip.w <= 0.001 ? vec2(-9.0) : clip.xy / clip.w * 0.5 + 0.5;
}
#endif

#endif
