// Full-screen gradient sky with sun glow and twinkling stars (port of Shaders.SKY_FS).
// Drawn as a quad pinned to the far plane: cheap on purpose (Godot's procedural sky costs ~20 fps on Mali-G57 MP1).
shader_type spatial;
render_mode unshaded, cull_disabled, shadows_disabled, fog_disabled, skip_vertex_transform, depth_draw_never;
#include "res://render/shaders/common.gdshaderinc"

global uniform vec3 cr_sky_top;
global uniform vec3 cr_sky_bottom;
global uniform vec3 cr_sky_glow;
global uniform float cr_stars;

varying vec2 v_p;

float sh(vec2 p) {
	p = fract(p * vec2(233.34, 851.73));
	p += dot(p, p + 23.45);
	return fract(p.x * p.y);
}

void vertex() {
	// full-screen quad placed in view space just inside the far plane (works with any depth convention)
	v_p = VERTEX.xz;
	float d = 200.0;
	VERTEX = vec3(v_p.x * d / PROJECTION_MATRIX[0][0], v_p.y * d / PROJECTION_MATRIX[1][1], -d);
}

void fragment() {
	float t = clamp(v_p.y * 0.5 + 0.5, 0.0, 1.0);
	vec3 c = mix(cr_sky_bottom, cr_sky_top, smoothstep(0.0, 1.0, t));
	float g = 1.0 - smoothstep(0.0, 1.2, length(v_p - vec2(0.55, 0.95)));
	c += cr_sky_glow * g * g;
	if (cr_stars > 0.0) {
		vec2 q = v_p * vec2(60.0, 110.0);
		vec2 cell = floor(q);
		float r = sh(cell);
		vec2 f = fract(q) - 0.5;
		float star = step(0.985, r) * (1.0 - smoothstep(0.05, 0.22, length(f)));
		float tw = 0.6 + 0.4 * sin(cr_time * 2.0 + r * 60.0);
		c += vec3(0.9, 0.95, 1.0) * star * tw * cr_stars * smoothstep(0.35, 0.9, t);
	}
	ALBEDO = clamp(c, 0.0, 1.0);
}
