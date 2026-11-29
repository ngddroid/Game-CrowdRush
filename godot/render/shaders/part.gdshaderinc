// Camera-facing particles (port of Shaders.PART_VS / PART_FS).
// MultiMesh instance: transform = translation + uniform size, COLOR = rgba, INSTANCE_CUSTOM = shape, rotation, stretch, extra.
#include "res://render/shaders/common.gdshaderinc"

varying vec2 v_uv;
varying vec4 v_col;
varying float v_shape;
varying float v_extra;

void vertex() {
	vec4 par = INSTANCE_CUSTOM;
	float size = MODEL_MATRIX[0][0];
	vec3 pos = MODEL_MATRIX[3].xyz;
	float c = cos(par.y);
	float s = sin(par.y);
	vec2 q = vec2(VERTEX.x, VERTEX.z * (1.0 + par.z));
	vec2 r = vec2(q.x * c - q.y * s, q.x * s + q.y * c);
	vec3 w = pos + (INV_VIEW_MATRIX[0].xyz * r.x + INV_VIEW_MATRIX[1].xyz * r.y) * size;
	v_uv = VERTEX.xz;
	VERTEX = (VIEW_MATRIX * vec4(w, 1.0)).xyz;
	v_col = COLOR;
	v_shape = par.x;
	v_extra = par.w;
}

void fragment() {
	float r = length(v_uv);
	vec3 col = v_col.rgb;
	float a;
	if (v_shape < 0.5) {                 // soft dot
		a = 1.0 - smoothstep(0.2, 1.0, r);
	} else if (v_shape < 1.5) {          // glossy droplet
		a = 1.0 - smoothstep(0.82, 1.0, r);
		float hl = 1.0 - smoothstep(0.0, 0.32, length(v_uv - vec2(-0.32, 0.34)));
		col = mix(col * 0.8, col, 1.0 - r) + hl * 0.75;
	} else if (v_shape < 2.5) {          // four point sparkle
		vec2 q = abs(v_uv);
		float star = max(1.0 - smoothstep(0.0, 0.14, q.x * q.y * 6.0 + min(q.x, q.y) * 0.6), 0.0);
		a = star * (1.0 - smoothstep(0.5, 1.0, r)) + (1.0 - smoothstep(0.0, 0.35, r)) * 0.6;
		col = mix(col, vec3(1.0), 0.5 * (1.0 - r));
	} else if (v_shape < 3.5) {          // confetti chip
		vec2 q = abs(v_uv);
		a = step(q.x, 0.9) * step(q.y, 0.55);
		col *= 0.85 + 0.3 * step(0.0, v_uv.y);
	} else if (v_shape < 4.5) {          // ring
		a = smoothstep(0.62, 0.8, r) * (1.0 - smoothstep(0.86, 1.0, r));
	} else if (v_shape < 5.5) {          // smoke puff
		float n = sin(v_uv.x * 7.0 + v_extra * 5.0) * sin(v_uv.y * 6.0 - v_extra * 3.0) * 0.12;
		a = 1.0 - smoothstep(0.35 + n, 1.0, r);
	} else if (v_shape < 6.5) {          // coin
		float rim = smoothstep(0.62, 0.7, r);
		a = 1.0 - smoothstep(0.92, 1.0, r);
		col = mix(vec3(1.0, 0.86, 0.25), vec3(0.95, 0.58, 0.08), rim);
		col += (1.0 - smoothstep(0.0, 0.3, length(v_uv - vec2(-0.25, 0.3)))) * 0.5;
	} else if (v_shape < 7.5) {          // big glow
		a = pow(max(1.0 - r, 0.0), 2.2);
	} else {                             // HP bar (long axis = uv.y, fill fraction in extra)
		float t = 0.5 - 0.5 * v_uv.y;
		float e = step(0.62, abs(v_uv.x)) + step(0.9, abs(v_uv.y));
		vec3 fill_c = col * (0.85 + 0.3 * step(0.0, v_uv.x));
		col = mix(vec3(0.07, 0.08, 0.12), fill_c, step(t, v_extra));
		col = mix(col, vec3(0.02), clamp(e, 0.0, 1.0));
		a = 1.0;
	}
	ALBEDO = clamp(col, 0.0, 1.0);
	ALPHA = clamp(v_col.a * a, 0.0, 1.0);
}
