#version 330
#extension GL_ARB_separate_shader_objects : require

#define LENS_NUMBERS_ONLY
#include <minecraft:fullscreen_triangle.glsl>
#include <minecraft:projection.glsl>
#include <protostar:lens.glsl>

layout(location = 0) out vec2 texCoord;
// From the world, seen from the camera, to the screen, and back: worked out three times, and not two million.
layout(location = 1) flat out mat4 onto;
layout(location = 5) flat out mat4 back;

void main() {
    vec2 position = fullscreen_triangle_position();
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    float z = 0.0;
    #else
    float z = -1.0;
    #endif
    gl_Position = vec4(position, z, 1.0);
    texCoord = position * 0.5 + 0.5;
    onto = ProjMat * View;
    back = inverse(onto);
}
