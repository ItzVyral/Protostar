#ifndef PROTOSTAR_STAR_GLSL
#define PROTOSTAR_STAR_GLSL

const float TURN = 6.2831853;

// The colour of heat, the same as HeatColor in the code: a test compares the two lists.
const vec3 HEAT[8] = vec3[8](
    vec3(0.2902, 0.1686, 0.1882),
    vec3(0.5569, 0.1647, 0.1804),
    vec3(0.7882, 0.2471, 0.2000),
    vec3(1.0000, 0.4157, 0.2392),
    vec3(1.0000, 0.6275, 0.2902),
    vec3(1.0000, 0.8588, 0.4902),
    vec3(1.0000, 0.9686, 0.8627),
    vec3(0.8667, 0.9529, 1.0000)
);

const vec3 BLUES[5] = vec3[5](
    vec3(0.0784, 0.1412, 0.3608),
    vec3(0.1412, 0.3137, 0.7843),
    vec3(0.2980, 0.5765, 1.0000),
    vec3(0.6039, 0.8157, 1.0000),
    vec3(0.9412, 0.9804, 1.0000)
);

const vec3 VIOLETS[5] = vec3[5](
    vec3(0.1686, 0.1294, 0.3451),
    vec3(0.3569, 0.2706, 0.7686),
    vec3(0.6157, 0.5255, 1.0000),
    vec3(0.8627, 0.8235, 1.0000),
    vec3(1.0000, 1.0000, 1.0000)
);

const vec3 EMBERS[5] = vec3[5](
    vec3(0.1686, 0.0588, 0.0784),
    vec3(0.5569, 0.1647, 0.1804),
    vec3(1.0000, 0.4157, 0.2392),
    vec3(1.0000, 0.8588, 0.4902),
    vec3(1.0000, 0.9686, 0.8627)
);

vec3 heatColor(float heat) {
    float position = clamp(heat, 0.0, 1.0) * 7.0;
    int index = min(int(position), 6);
    return mix(HEAT[index], HEAT[index + 1], position - float(index));
}

// A colour of the palette, in clear steps like the textures of the game.
vec3 heatStep(float heat) {
    return heatColor(floor(heat * 21.0 + 0.5) / 21.0);
}

// The heat and the kind of star travel in the same number: see StarMesh.
float kindOf(float packed) {
    return floor(packed * 0.5);
}

float heatOf(float packed) {
    return packed - 2.0 * kindOf(packed);
}

// The colour of a star of any age: 0 for an ember or gold, 1 for a giant, 2 for a pulsar, 3 for the disc of a black hole.
vec3 starColor(float kind, float heat) {
    if (kind < 0.5) {
        return heatColor(heat);
    }
    float position = clamp(heat, 0.0, 1.0) * 4.0;
    int index = min(int(position), 3);
    if (kind > 2.5) {
        return mix(EMBERS[index], EMBERS[index + 1], position - float(index));
    }
    return kind < 1.5 ? mix(BLUES[index], BLUES[index + 1], position - float(index)) : mix(VIOLETS[index], VIOLETS[index + 1], position - float(index));
}

vec3 starStep(float kind, float heat) {
    return starColor(kind, floor(heat * 21.0 + 0.5) / 21.0);
}

// Numbers between 0 and 1 for whole places, always the same. Made of fractions: a graphics card multiplies whole numbers four times slower.
vec3 hash3(vec3 cell) {
    vec3 p = fract(cell * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

// The eight corners of a cell at once, with what they share worked out only once: this is what costs the most in a fire that fills the screen.
float valueNoise(vec3 p) {
    vec3 cell = floor(p);
    vec3 f = p - cell;
    f = f * f * (3.0 - 2.0 * f);
    vec3 a = fract(cell * 0.1031);
    vec3 b = fract((cell + 1.0) * 0.1031);
    vec4 x = vec4(a.x, b.x, a.x, b.x);
    vec4 z = vec4(a.z, a.z, b.z, b.z);
    vec4 both = 2.0 * x * z + 31.32 * (x + z);
    vec4 low = both + a.y * (a.y + 31.32);
    vec4 high = both + b.y * (b.y + 31.32);
    vec4 sides = mix(fract((x + a.y + 2.0 * low) * (z + low)), fract((x + b.y + 2.0 * high) * (z + high)), f.y);
    vec2 row = mix(sides.xz, sides.yw, f.x);
    return mix(row.x, row.y, f.z);
}

// Between -1 and 1, mostly near 0.
float clouds(vec3 p) {
    return (valueNoise(p) * 0.57 + valueNoise(p * 2.07 + 7.3) * 0.28 + valueNoise(p * 4.1 + 3.1) * 0.15) * 2.0 - 1.0;
}

// Nearly a sine, for a phase counted in turns, and four times cheaper.
vec3 sway(vec3 turns) {
    vec3 t = fract(turns) * 2.0 - 1.0;
    return 4.0 * t * (abs(t) - 1.0);
}

// Cells that push each other: x is the distance to the closest middle, y how close the border is, z a number for the cell.
vec3 cells(vec3 p, float time) {
    vec3 cell = floor(p);
    float first = 9.0;
    float second = 9.0;
    float name = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                vec3 other = cell + vec3(x, y, z);
                vec3 random = hash3(other);
                vec3 middle = other + 0.5 + 0.36 * sway(time * (0.6 + random.z) / TURN + random);
                float away = distance(middle, p);
                if (away < first) {
                    second = first;
                    first = away;
                    name = random.y;
                } else if (away < second) {
                    second = away;
                }
            }
        }
    }
    return vec3(first, second - first, name);
}

// The same for small ones, eight times cheaper: x is the distance to the closest middle, y a number for the cell.
vec2 grains(vec3 p, float time) {
    vec3 cell = floor(p - 0.5);
    float first = 9.0;
    float name = 0.0;
    for (int corner = 0; corner < 8; corner++) {
        vec3 other = cell + vec3(corner & 1, corner >> 1 & 1, corner >> 2);
        vec3 random = hash3(other);
        float away = distance(other + 0.5 + 0.26 * sway(time * (0.6 + random.z) / TURN + random), p);
        if (away < first) {
            first = away;
            name = random.y;
        }
    }
    return vec2(first, name);
}

// Two sizes of clouds instead of three.
float mist(vec3 p) {
    return (valueNoise(p) * 0.66 + valueNoise(p * 2.07 + 7.3) * 0.34) * 2.0 - 1.0;
}

#endif
