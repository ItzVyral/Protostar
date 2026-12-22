#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Seen from the camera, along the axes of the world.
layout(location = 0) in vec3 Position;
// The last meal: its colour, and how strong its trace still is.
layout(location = 1) in vec4 Color;
// The surface: x and y of the direction from the middle. The halo and the flames: a place on their sheet.
layout(location = 2) in vec2 UV0;
// Heat and strain, in thousandths.
layout(location = 3) in ivec2 UV1;
// Seed and glare, in thousandths.
layout(location = 4) in ivec2 UV2;
// The surface: z of the direction, then the pixels on each side. The others: their size in pixels.
layout(location = 5) in vec2 UV3;
// Where the last meal came in.
layout(location = 6) in vec3 Normal;
// Time, in seconds.
layout(location = 7) in float LineWidth;

layout(location = 0) out vec3 position;
layout(location = 1) out vec4 sheet;
layout(location = 2) flat out vec4 look;
layout(location = 3) flat out vec4 mealColor;
layout(location = 4) flat out vec3 mealSide;
layout(location = 5) flat out float time;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    position = Position;
    sheet = vec4(UV0, UV3);
    look = vec4(vec2(UV1), vec2(UV2)) / 1000.0;
    mealColor = Color;
    mealSide = Normal;
    time = LineWidth;
}
