shader_type spatial;
render_mode cull_disabled, diffuse_burley, specular_disabled;
#include "res://shaders/world_parameters.gdshaderinc"

uniform sampler2D crown_atlas : repeat_disable, filter_linear_mipmap;
uniform uint family;
uniform vec3 pigment : source_color;
varying float angle_index;
varying vec2 camera_axis;
varying float variation;

void vertex() {
    vec2 eye = CAMERA_POSITION_WORLD.xz - MODEL_MATRIX[3].xz;
    vec2 local_eye = normalize(vec2(dot(eye, MODEL_MATRIX[0].xz), dot(eye, MODEL_MATRIX[2].xz)));
    vec2 right = vec2(local_eye.y, -local_eye.x);
    VERTEX.xz = VERTEX.x * right;
    camera_axis = normalize(eye);
    angle_index = atan(local_eye.x, local_eye.y) * (8.0 / 6.28318530718) + 8.0;
    variation = INSTANCE_CUSTOM.b;
}

vec4 view_sample(float view, vec2 coordinate) {
    vec2 tile = vec2(mod(view, 8.0), float(family));
    return texture(crown_atlas, (tile + coordinate) / vec2(8.0, 5.0));
}

void fragment() {
    vec2 coordinate = vec2(UV.x, 0.98 - UV.y * 0.96);
    float view = floor(angle_index);
    vec4 crown = mix(view_sample(view, coordinate), view_sample(view + 1.0, coordinate), fract(angle_index));
    float minified = smoothstep(0.03, 0.17, max(fwidth(UV.x), fwidth(UV.y)));
    if (crown.a < mix(0.42, 0.27, minified)) { discard; }
    crown.rgb /= crown.a;
    float leaf = smoothstep(0.13, 0.69, crown.b);
    vec3 bark = vec3(0.076, 0.051, 0.029);
    vec3 green = pigment * (0.65 + 0.56 * crown.r) * (0.56 + crown.g * 0.48);
    vec3 colour = mix(bark, green, leaf) * (0.80 + variation * 0.29);
    float snow = weather_snowfall * leaf * smoothstep(0.52, 1.0, UV.y) * 0.63;
    ALBEDO = mix(colour, vec3(0.67, 0.72, 0.79), snow);
    float across = UV.x * 2.0 - 1.0;
    vec2 right = vec2(camera_axis.y, -camera_axis.x);
    vec2 horizontal = right * across + camera_axis * sqrt(max(0.2, 1.0 - across * across));
    vec3 normal = normalize(vec3(horizontal.x, mix(0.06, 0.65, leaf) * UV.y, horizontal.y));
    NORMAL = normalize((VIEW_MATRIX * vec4(normal, 0.0)).xyz);
    AO = mix(0.64 + 0.31 * crown.g, 1.0, snow);
    AO_LIGHT_AFFECT = 0.28;
    ROUGHNESS = 0.92;
    BACKLIGHT = vec3(0.78, 1.0, 0.41) * leaf * 0.19 * (1.0 - snow);
}
