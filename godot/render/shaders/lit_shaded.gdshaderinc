// ULTRA variant of lit.gdshaderinc: same model animation, but the sun term goes through Godot's light() so
// models receive and cast real-time shadows (costly on Mali-class GPUs: the Compatibility renderer redraws
// every shaded object for a shadowed light). Toon lighting is summed in sRGB and linearised once.
// Lighting is computed here (unshaded) instead of through Godot lights: on Mali-class GPUs the Compatibility
// renderer draws every lit object again for a shadowed light, which halves the frame rate.
// Instance data (MultiMesh): transform, COLOR = tint rgb + tint amount, INSTANCE_CUSTOM = phase, amp, type+flash, emissive.
// Vertex data: CUSTOM0 = colour rgb + tint mask, UV = (emissive, sway / limb code).
// Variants define CR_ALPHA (transparent) or CR_STATIC (merged scenery, wind sway type 4).
#include "res://render/shaders/common.gdshaderinc"

uniform float gloss = 0.15;
uniform float sss = 0.0;
uniform float edge = 0.0;
uniform float alpha_mul = 1.0;

varying vec3 v_col;
varying float v_emi;
varying float v_flash;
varying float v_fog;
varying vec3 v_nw;
varying vec3 v_w;
varying vec3 v_hemi;
varying float v_keep;

void vertex() {
#ifdef CR_STATIC
	float type = 4.0;
	float phase = 0.0;
	float amp = 1.0;
	float flash = 0.0;
	float emi_i = 0.0;
#else
	vec4 cu = INSTANCE_CUSTOM;
	float type = floor(cu.z + 0.002);
	float flash = clamp(cu.z - type, 0.0, 1.0);
	float phase = cu.x;
	float amp = cu.y;
	float emi_i = cu.w;
#endif
	vec3 mp = VERTEX;
	vec3 mn = NORMAL;
	if (type > 5.5 && type < 7.5) {
		// humanoid run (6) / march (7): limb code in the sway channel, pivots at hip 0.25 and shoulder 0.445
		float freq = type < 6.5 ? 16.0 : 10.0;
		float ph = cr_time * freq + phase;
		float sw = sin(ph);
		float limb = floor(UV.y * 4.0 + 0.5);
		if (limb > 0.5) {
			float side = mod(limb, 2.0) > 0.5 ? 1.0 : -1.0;
			float is_leg = step(limb, 2.5);
			float py = mix(0.445, 0.25, is_leg);
			float ang = mix(-0.95, 0.85, is_leg) * sw * side * amp;
			float c = cos(ang);
			float s = sin(ang);
			float dy = mp.y - py;
			mp = vec3(mp.x, py + dy * c - mp.z * s, dy * s + mp.z * c);
			mn = vec3(mn.x, mn.y * c - mn.z * s, mn.y * s + mn.z * c);
		}
		mp.y += abs(cos(ph)) * 0.024 * amp;
		mp.z -= max(mp.y - 0.25, 0.0) * 0.16 * amp;
	} else if (type > 1.5 && type < 2.5) {
		// vegetation / flag sway, weighted by the vertex sway channel
		vec3 ip = MODEL_MATRIX[3].xyz;
		float sw = sin(cr_time * 1.6 + phase + ip.x * 0.37 + ip.z * 0.21) * amp * UV.y;
		mp.x += sw;
		mp.z += sw * 0.35;
	} else if (type > 2.5 && type < 3.5) {
		mp *= 1.0 + sin(cr_time * 7.0 + phase) * amp;
	} else if (type > 3.5 && type < 4.5) {
		float sw = sin(cr_time * 1.5 + VERTEX.x * 0.45 + VERTEX.z * 0.3) * amp * UV.y;
		mp.x += sw;
		mp.z += sw * 0.3;
	} else if (type > 4.5 && type < 5.5) {
		float ph = cr_time * 18.0 + phase;
		mp.x += sin(ph + VERTEX.y * 2.0) * amp * VERTEX.y;
	}
	VERTEX = mp;
	NORMAL = mn;
	vec4 vc = CUSTOM0;
#ifdef CR_STATIC
	v_col = vc.rgb;
#else
	float mask = vc.a * COLOR.a;
	v_col = vc.rgb * mix(vec3(1.0), COLOR.rgb, mask);
#endif
	v_emi = UV.x + emi_i;
	v_flash = flash;
	v_w = (MODEL_MATRIX * vec4(mp, 1.0)).xyz;
	v_nw = normalize((MODEL_NORMAL_MATRIX * mn));
	float d = length(v_w - CAMERA_POSITION_WORLD);
	v_fog = clamp((d - cr_fog.x) / (cr_fog.y - cr_fog.x), 0.0, 1.0) * cr_fog.z;
}

void fragment() {
	vec3 n = normalize(v_nw);
	vec3 v = normalize(CAMERA_POSITION_WORLD - v_w);
	float nv = max(dot(n, v), 0.0);
	float edge_k = 1.0 - smoothstep(0.62, 0.9, 1.0 - nv) * edge;
	float keep = edge_k * (1.0 - v_flash) * (1.0 - v_fog);
	v_hemi = mix(cr_ground_amb, cr_sky_amb, n.y * 0.5 + 0.5);
	v_keep = keep;
	float fr = pow(1.0 - nv, 3.0);
	ALBEDO = clamp(v_col * keep, 0.0, 1.0);
	EMISSION = clamp(cr_rim * fr * (0.3 + gloss * 0.35) * keep + v_col * v_emi * (1.0 - v_flash) * (1.0 - v_fog)
		+ vec3(1.0, 1.0, 0.96) * v_flash * (1.0 - v_fog) + cr_fog_col * v_fog, 0.0, 1.0);
	ROUGHNESS = 1.0;
	SPECULAR = 0.0;
	METALLIC = 0.0;
#ifdef CR_ALPHA
	ALPHA = alpha_mul;
#endif
}

void light() {
	float ndl = dot(NORMAL, LIGHT);
	float sh = mix(1.0, ATTENUATION, cr_shadow);
	float d1 = smoothstep(-0.04, 0.06, ndl) * sh;
	float d2 = smoothstep(0.52, 0.58, ndl) * sh;
	DIFFUSE_LIGHT += cr_lin(v_hemi + cr_sun_col * (d1 * 0.70 + d2 * 0.20) + vec3(sss * (1.0 - d1) * 0.45));
	vec3 h = normalize(LIGHT + VIEW);
	float sp = pow(max(dot(NORMAL, h), 0.0), 48.0);
	SPECULAR_LIGHT += cr_lin(vec3(gloss * (smoothstep(0.30, 0.40, sp) * 0.6 + sp * 0.2))) * sh * v_keep;
}
