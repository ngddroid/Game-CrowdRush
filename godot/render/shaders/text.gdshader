// Billboard glyphs from the Kotlin TextAtlas (port of Shaders.TEXT_VS / TEXT_FS). Always on top.
// MultiMesh raw instance: transform row 0 = (x, y, z, size), row 1 = (offset x, offset y, half w, half h),
// COLOR = fill rgba, INSTANCE_CUSTOM = glyph uv rect (u0, v0, u1, v1).
shader_type spatial;
render_mode unshaded, blend_mix, depth_draw_never, depth_test_disabled, cull_disabled, shadows_disabled, fog_disabled, skip_vertex_transform;
#include "res://render/shaders/common.gdshaderinc"

global uniform vec3 cr_outline;
uniform sampler2D atlas : filter_linear_mipmap, repeat_disable;

varying vec2 v_uv;
varying vec4 v_col;

void vertex() {
	vec3 pos = vec3(MODEL_MATRIX[0][0], MODEL_MATRIX[1][0], MODEL_MATRIX[2][0]);
	float size = MODEL_MATRIX[3][0];
	vec4 off = vec4(MODEL_MATRIX[0][1], MODEL_MATRIX[1][1], MODEL_MATRIX[2][1], MODEL_MATRIX[3][1]);
	vec4 uvr = INSTANCE_CUSTOM;
	vec2 c = VERTEX.xz * 0.5 + 0.5;
	vec2 q = vec2(off.x + VERTEX.x * off.z, off.y - VERTEX.z * off.w);
	vec3 w = pos + (INV_VIEW_MATRIX[0].xyz * q.x + INV_VIEW_MATRIX[1].xyz * q.y) * size;
	VERTEX = (VIEW_MATRIX * vec4(w, 1.0)).xyz;
	v_uv = vec2(mix(uvr.x, uvr.z, c.x), mix(uvr.y, uvr.w, c.y));
	v_col = COLOR;
}

void fragment() {
	vec4 t = texture(atlas, v_uv);
	vec3 c = mix(cr_outline, v_col.rgb, t.r);
	c += vec3(0.25) * t.g * t.r; // top gloss baked in the green channel
	ALBEDO = clamp(c, 0.0, 1.0);
	ALPHA = clamp(t.a * v_col.a, 0.0, 1.0);
}
