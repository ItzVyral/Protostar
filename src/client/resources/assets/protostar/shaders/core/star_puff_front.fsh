#version 420
#extension GL_ARB_separate_shader_objects : require

// The same, for the graphics cards that can be told where the depth of a ball stops: see puff.glsl.
#define FRONT_PUFF
#include <protostar:puff.glsl>
