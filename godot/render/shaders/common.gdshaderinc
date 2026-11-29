// Shared globals for every CrowdRush shader. Values are set each frame by render/game.gd from the Kotlin
// frame header. All colours are sRGB: the Compatibility renderer converts ALBEDO from sRGB to linear itself
// (scene.glsl: albedo = srgb_to_linear(albedo)) and back on output, so shaders output sRGB like the classic engine.
global uniform vec3 cr_sun_dir;
global uniform vec3 cr_sun_col;
global uniform vec3 cr_sky_amb;
global uniform vec3 cr_ground_amb;
global uniform vec3 cr_rim;
global uniform vec3 cr_fog_col;
global uniform vec3 cr_fog;      // near, far, max
global uniform float cr_time;
global uniform float cr_shadow;  // 0 = shadows invisible, 1 = full strength
global uniform float cr_blob;    // multiplier for soft blob shadows (lower when real shadows are on)

// sRGB -> linear (fast polynomial fit; stays monotonic above 1.0 for over-bright toon light)
vec3 cr_lin(vec3 c) {
	return c * (c * (c * 0.305306011 + 0.682171111) + 0.012522878);
}

float cr_h21(vec2 p) {
	p = fract(p * vec2(123.34, 456.21));
	p += dot(p, p + 45.32);
	return fract(p.x * p.y);
}

float cr_noise(vec2 p) {
	vec2 i = floor(p);
	vec2 f = fract(p);
	float a = cr_h21(i);
	float b = cr_h21(i + vec2(1.0, 0.0));
	float c = cr_h21(i + vec2(0.0, 1.0));
	float d = cr_h21(i + vec2(1.0, 1.0));
	vec2 u = f * f * (3.0 - 2.0 * f);
	return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}
