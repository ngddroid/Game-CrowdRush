// Ground decals: blob shadows, splats, rings, glow discs, gate pads, danger stripes (port of Shaders.FLAT_FS).
// MultiMesh instance: transform = position + yaw + size on the unit XZ quad, COLOR = rgba, INSTANCE_CUSTOM = shape, seed.
#include "res://render/shaders/common.gdshaderinc"

varying vec2 v_uv;
varying vec4 v_col;
varying float v_shape;
varying float v_seed;

void vertex() {
	v_uv = VERTEX.xz;
	vec4 vp = MODELVIEW_MATRIX * vec4(VERTEX, 1.0);
	vp.xyz *= 0.996; // depth bias toward the camera (no polygon offset in GLES via Godot)
	VERTEX = vp.xyz;
	v_col = COLOR;
	v_shape = INSTANCE_CUSTOM.x;
	v_seed = INSTANCE_CUSTOM.y;
}

void fragment() {
	float r = length(v_uv);
	float a;
	vec3 col = v_col.rgb;
	if (v_shape < 0.5) {               // soft shadow
		a = (1.0 - smoothstep(0.25, 1.0, r)) * cr_blob;
	} else if (v_shape < 1.5) {        // splat with wobbly edge
		float ang = atan(v_uv.y, v_uv.x);
		float e = 0.62 + 0.16 * sin(ang * 5.0 + v_seed * 7.0) + 0.1 * sin(ang * 9.0 + v_seed * 13.0);
		a = 1.0 - smoothstep(e - 0.06, e, r);
		float dots = 1.0 - smoothstep(0.08, 0.12, length(v_uv - vec2(0.75 * cos(v_seed * 6.0), 0.75 * sin(v_seed * 6.0))));
		a = max(a, dots);
	} else if (v_shape < 2.5) {        // ring / shockwave
		a = smoothstep(0.70, 0.86, r) * (1.0 - smoothstep(0.90, 1.0, r));
	} else if (v_shape < 3.5) {        // glow disc
		a = pow(max(1.0 - r, 0.0), 2.0);
	} else if (v_shape > 4.5) {        // diagonal danger stripes band
		vec2 q = abs(v_uv);
		float band = 1.0 - smoothstep(0.85, 1.0, q.y);
		float st = step(0.5, fract(v_uv.x * 6.0 + v_uv.y * 1.6));
		a = band * st * (1.0 - smoothstep(0.9, 1.0, q.x));
	} else {                           // rounded pad with bright rim (gate floor)
		vec2 q = abs(v_uv);
		float d = length(max(q - vec2(0.8, 0.45), 0.0)) - 0.18;
		float fill = 1.0 - smoothstep(-0.02, 0.02, d);
		float rim = smoothstep(-0.16, -0.04, d);
		col = mix(col, vec3(1.0), rim * 0.55);
		a = fill * (0.55 + rim * 0.45);
	}
	ALBEDO = col;
	ALPHA = clamp(v_col.a * a, 0.0, 1.0);
}
