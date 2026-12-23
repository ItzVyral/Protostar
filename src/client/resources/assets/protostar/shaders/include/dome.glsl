#ifndef PROTOSTAR_DOME_GLSL
#define PROTOSTAR_DOME_GLSL

// One dome: see DomeRenderer, which writes exactly this. Everything is seen from the middle of its anchor, along the axes of the world.
layout(std140) uniform Dome {
    // From the world, seen from the camera, to the eye. The projection of the game does the rest.
    mat4 View;
    // Its middle, from the camera, then how much smaller it is drawn when it stands past the end of the picture.
    vec4 Middle;
    // The time in seconds, how far the shutters are closed, how far the crown is there, the strips.
    vec4 State;
    // The upper cap: how low it hangs, how far it has turned. The lower one: how open it is, how far it has turned.
    vec4 Caps;
    // The middle of the star or of the hole, and its radius.
    vec4 Star;
    // Its colour, and how strong it is.
    vec4 StarLight;
    // The light of the sky on what stands outside.
    vec4 Sky;
    // What the air inside looks like from far, and how thick it is.
    vec4 Haze;
    vec4 Strip;
    // One number for each side, twice four.
    vec4 Ribs[2];
    vec4 Shut[2];
    vec4 Mount[2];
    vec4 Walk[2];
    // For each cannon: its two turns, how far its barrel is drawn in, how hot it is.
    vec4 Aim[8];
    // How many of its rings are lit, between 0 and 1.
    vec4 Power[2];
    // How much each side glows: something comes that way.
    vec4 Alert[2];
    // How far a rib that was torn off is on its way to the hole.
    vec4 Torn[2];
};

const float SLIDE_AWAY = 7.0;
const vec3 PIVOT = vec3(0.0, 34.6, 47.6);
const float TURN = 0.78539816;

float of(vec4 one, vec4 two, int side) {
    return side < 4 ? one[side] : two[side - 4];
}

#endif
