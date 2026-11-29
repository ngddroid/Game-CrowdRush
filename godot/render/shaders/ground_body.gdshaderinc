// World-space procedural ground patterns (port of Shaders.GROUND_FS), single pass with in-shader lighting.
// CR_ULTRA: the sun goes through Godot's light() so the ground receives real-time shadows.
#ifdef CR_ULTRA
render_mode cull_back, fog_disabled;
#else
render_mode unshaded, cull_back, fog_disabled;
#endif
#include "res://render/shaders/common.gdshaderinc"

uniform int pattern = 0;
uniform vec3 col_a = vec3(0.5);
uniform vec3 col_b = vec3(0.4);

varying vec3 v_w;
varying vec3 v_c;
varying vec3 v_nw;
varying float v_fog;
varying float v_edge;
#ifdef CR_ULTRA
varying vec3 v_hemi;
#endif

void vertex() {
	v_w = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
	v_nw = (MODEL_MATRIX * vec4(NORMAL, 0.0)).xyz;
	v_c = CUSTOM0.rgb;
	v_edge = UV.x;
	float d = length(v_w - CAMERA_POSITION_WORLD);
	v_fog = clamp((d - cr_fog.x) / (cr_fog.y - cr_fog.x), 0.0, 1.0) * cr_fog.z;
}

void fragment() {
	vec2 p = v_w.xz;
	vec3 base = col_a;
	float emi = 0.0;
	float t = cr_time;
	if (pattern == 1) {            // candy tiles
		vec2 g = p * 0.5;
		vec2 f = fract(g) - 0.5;
		float ch = mod(floor(g.x) + floor(g.y), 2.0);
		float grout = smoothstep(0.47, 0.5, max(abs(f.x), abs(f.y)));
		base = mix(col_a, col_b, ch * 0.55);
		base *= 1.0 - grout * 0.25;
		base *= 0.95 + 0.1 * cr_noise(p * 3.0);
	} else if (pattern == 2) {     // sand: tone patches, curved wind ripples with lit crests, grain and glints
		float n = cr_noise(p * 0.12) * 0.6 + cr_noise(p * 0.4) * 0.4;
		float warp = cr_noise(p * 0.3) * 3.5 + cr_noise(p * 0.9) * 0.8;
		float rip = sin(p.y * 2.8 + p.x * 0.7 + warp);
		float crest = smoothstep(0.55, 0.95, rip);
		float trough = smoothstep(0.45, 0.95, -rip);
		base = mix(col_b, col_a, 0.35 + n * 0.65);
		base *= 1.0 + crest * 0.09 - trough * 0.08;
		base *= 0.95 + 0.1 * cr_noise(p * 9.0);
		vec2 gc = floor(p * 16.0);
		float g = step(0.993, cr_h21(gc));
		emi = g * (0.4 + 0.4 * sin(t * 3.0 + cr_h21(gc + 7.0) * 40.0));
	} else if (pattern == 3) {     // snow with sparkle
		float n = cr_noise(p * 1.3);
		base = mix(col_a, col_b, n * 0.6);
		float sp = step(0.985, cr_h21(floor(p * 14.0))) * (0.5 + 0.5 * sin(t * 4.0 + cr_h21(floor(p * 14.0)) * 30.0));
		emi = sp * 0.6;
	} else if (pattern == 4) {     // stone bricks
		vec2 g = vec2(p.x * 0.7, p.y * 1.1);
		g.x += mod(floor(g.y), 2.0) * 0.5;
		vec2 f = fract(g) - 0.5;
		float grout = smoothstep(0.43, 0.5, max(abs(f.x), abs(f.y)));
		float tone = cr_h21(floor(g));
		base = mix(col_a, col_b, tone * 0.6) * (1.0 - grout * 0.35);
		base *= 0.92 + 0.12 * cr_noise(p * 5.0);
	} else if (pattern == 5) {     // metal plates with rivets
		vec2 g = p * 0.4;
		vec2 f = fract(g) - 0.5;
		float seam = smoothstep(0.46, 0.5, max(abs(f.x), abs(f.y)));
		float riv = smoothstep(0.06, 0.03, length(abs(f) - vec2(0.38)));
		base = mix(col_a, col_b, cr_noise(p * 0.8) * 0.4) * (1.0 - seam * 0.4) + riv * 0.15;
	} else if (pattern == 6) {     // mowed grass stripes
		float s = step(0.5, fract(p.y * 0.22));
		base = mix(col_a, col_b, s * 0.5);
		base *= 0.9 + 0.2 * cr_noise(p * 4.0);
	} else if (pattern == 7) {     // water
		float w1 = sin(p.x * 0.9 + t * 1.3) * cos(p.y * 0.7 - t * 1.1);
		float w2 = cr_noise(p * 0.8 + vec2(t * 0.35, -t * 0.25));
		base = mix(col_a, col_b, w2 * 0.6 + w1 * 0.15 + 0.2);
		float foam = smoothstep(0.75, 1.0, v_edge + (w2 - 0.5) * 0.25);
		base = mix(base, vec3(1.0), foam * 0.8);
		float glint = smoothstep(0.82, 0.9, cr_noise(p * 2.5 + vec2(t * 0.6, t * 0.3)));
		emi = glint * 0.35;
	} else if (pattern == 8) {     // lava
		float n = cr_noise(p * 0.7 + vec2(t * 0.15, t * 0.1)) + 0.5 * cr_noise(p * 2.1 - vec2(t * 0.2));
		float crust = smoothstep(0.55, 0.85, n);
		base = mix(col_b, col_a, crust);
		emi = (1.0 - crust) * 0.9;
	} else if (pattern == 9) {     // candy stripes
		float s = step(0.5, fract((p.x + p.y) * 0.25));
		base = mix(col_a, col_b, s * 0.6);
		base *= 0.95 + 0.08 * cr_noise(p * 5.0);
	} else if (pattern == 10) {    // neon grid
		vec2 f = abs(fract(p * 0.5) - 0.5);
		float line = smoothstep(0.46, 0.5, max(f.x, f.y));
		base = mix(col_a, col_b, line);
		emi = line * 0.8;
	} else {                        // soft noise ground
		float n = cr_noise(p * 0.35) * 0.6 + cr_noise(p * 1.7) * 0.4;
		base = mix(col_a, col_b, n);
	}
	vec3 nn = normalize(v_nw);
#ifdef CR_ULTRA
	v_hemi = mix(cr_ground_amb, cr_sky_amb, nn.y * 0.5 + 0.5);
	ALBEDO = clamp(base * v_c * (1.0 - v_fog), 0.0, 1.0);
	EMISSION = clamp(base * emi * (1.0 - v_fog) + cr_fog_col * v_fog, 0.0, 1.0);
	ROUGHNESS = 1.0;
	SPECULAR = 0.0;
	METALLIC = 0.0;
#else
	float ndl = max(dot(nn, cr_sun_dir), 0.0);
	vec3 lit = mix(cr_ground_amb, cr_sky_amb, nn.y * 0.5 + 0.5) + cr_sun_col * (0.35 + 0.55 * ndl);
	vec3 c = base * v_c * lit + base * emi;
	c = mix(c, cr_fog_col, v_fog);
	ALBEDO = clamp(c, 0.0, 1.0);
#endif
}

#ifdef CR_ULTRA
void light() {
	float ndl = max(dot(NORMAL, LIGHT), 0.0);
	float sh = mix(1.0, ATTENUATION, cr_shadow);
	DIFFUSE_LIGHT += cr_lin(v_hemi + cr_sun_col * (0.35 * mix(0.55, 1.0, sh) + 0.55 * ndl * sh));
}
#endif
