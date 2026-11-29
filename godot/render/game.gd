extends Node3D
## CrowdRush renderer. Every frame it asks the Kotlin game (Android plugin "RushBridge") to tick and record a
## frame, then mirrors that frame with Godot nodes: MultiMeshes for instanced batches, meshes for static
## geometry, a camera, a shadow-casting sun and a gradient sky. Protocol: app/.../engine/GodotFrame.kt.

const HEADER := 64
const STRIDE := 16
const K_LIT := 1
const K_STATIC_LIT := 2
const K_GROUND := 3
const K_FLAT := 4
const K_PART := 5
const K_TEXT := 6
const GC_FRAMES := 240

const SH_LIT := preload("res://render/shaders/lit.gdshader")
const SH_LIT_STATIC := preload("res://render/shaders/lit_static.gdshader")
const SH_LIT_ALPHA := preload("res://render/shaders/lit_alpha.gdshader")
const SH_LIT_ALPHA_NOCULL := preload("res://render/shaders/lit_alpha_nocull.gdshader")
const SH_GROUND := preload("res://render/shaders/ground.gdshader")
const SH_FLAT := preload("res://render/shaders/flat.gdshader")
const SH_FLAT_ADD := preload("res://render/shaders/flat_add.gdshader")
const SH_PART := preload("res://render/shaders/part.gdshader")
const SH_PART_ADD := preload("res://render/shaders/part_add.gdshader")
const SH_TEXT := preload("res://render/shaders/text.gdshader")
const SH_SKY := preload("res://render/shaders/sky.gdshader")
const SH_LIT_ULTRA := preload("res://render/shaders/lit_ultra.gdshader")
const SH_LIT_STATIC_ULTRA := preload("res://render/shaders/lit_static_ultra.gdshader")
const SH_GROUND_ULTRA := preload("res://render/shaders/ground_ultra.gdshader")

var bridge: Object
var cam: Camera3D
var sun: DirectionalLight3D
var env: Environment
var sky: MeshInstance3D
var meshes := {}        # mesh id -> ArrayMesh
var mesh_users := {}    # mesh id -> Array of node keys
var nodes := {}         # node key -> GeometryInstance3D
var node_seen := {}     # node key -> last frame drawn
var mats := {}          # material key -> ShaderMaterial
var frame_no := 0
var atlas_tex: ImageTexture
var atlas_ver := -1
var big_aabb := AABB(Vector3(-400, -100, -1200), Vector3(800, 400, 1500))
var last_quality := -1
var last_mode := -1
var ultra := false   # Graphics → Ultra: Godot sun with real-time shadows (shaded shader set)
var last_active := -1.0
var perf_t := 0.0
var perf_frames := 0

var ov_shadows := -1
var ov_msaa := -1
var ov_scale := 1.0

func _arg(name: String, def: String) -> String:
	for a in OS.get_cmdline_user_args():
		if a.begins_with(name + "="):
			return a.substr(name.length() + 1)
	return def

func _ready() -> void:
	ov_shadows = int(_arg("shadows", "-1"))
	ov_msaa = int(_arg("msaa", "-1"))
	ov_scale = float(_arg("scale", "1.0"))
	if ov_scale < 0.99:
		get_viewport().scaling_3d_scale = ov_scale
	var sq := int(_arg("sq", "-1"))
	if sq >= 0:
		RenderingServer.directional_soft_shadow_filter_set_quality(sq)
	var ss := int(_arg("ssize", "0"))
	if ss > 0:
		RenderingServer.directional_shadow_atlas_set_size(ss, true)
	bridge = Engine.get_singleton("RushBridge") if Engine.has_singleton("RushBridge") else null
	var we := WorldEnvironment.new()
	env = Environment.new()
	env.background_mode = Environment.BG_COLOR
	env.background_color = Color(0.055, 0.04, 0.13)
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color(0, 0, 0)
	env.ambient_light_energy = 0.0
	env.reflected_light_source = Environment.REFLECTION_SOURCE_DISABLED
	env.tonemap_mode = Environment.TONE_MAPPER_LINEAR
	we.environment = env
	add_child(we)

	# Lighting is computed inside our shaders (single pass). The sun node is kept for a future shadow map but
	# stays hidden: a visible shadowed light makes the Compatibility renderer redraw every object.
	sun = DirectionalLight3D.new()
	sun.visible = false
	sun.light_energy = 1.0
	sun.shadow_enabled = false
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
	sun.directional_shadow_max_distance = 75.0
	sun.shadow_bias = 0.06
	sun.shadow_normal_bias = 1.2
	sun.shadow_blur = 1.4
	add_child(sun)

	cam = Camera3D.new()
	cam.near = 0.5
	cam.far = 220.0
	cam.current = true
	add_child(cam)

	var pm := PlaneMesh.new()
	pm.size = Vector2(2, 2)
	sky = MeshInstance3D.new()
	sky.mesh = pm
	var sm := ShaderMaterial.new()
	sm.shader = SH_SKY
	sky.material_override = sm
	sky.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	sky.extra_cull_margin = 16384.0
	sky.custom_aabb = AABB(Vector3(-1000, -1000, -1000), Vector3(2000, 2000, 2000))
	sky.visible = false
	cam.add_child(sky)
	if bridge:
		bridge.godotReady()
	print("CrowdRush renderer ready bridge=", bridge != null, " renderer=", RenderingServer.get_current_rendering_method())

func _process(delta: float) -> void:
	if bridge == null:
		return
	_sync_meshes()
	_sync_atlas()
	var h: PackedFloat32Array = bridge.frame()
	if h.size() < HEADER:
		return
	frame_no += 1
	_apply_header(h)
	var n := int(h[45])
	for i in range(n):
		_draw_cmd(h, HEADER + i * STRIDE)
	_hide_and_collect()
	perf_frames += 1
	perf_t += delta
	if perf_t >= 5.0:
		print("RENDER fps=", Engine.get_frames_per_second(), " nodes=", nodes.size(), " meshes=", meshes.size(),
			" draws=", Performance.get_monitor(Performance.RENDER_TOTAL_DRAW_CALLS_IN_FRAME),
			" prims=", Performance.get_monitor(Performance.RENDER_TOTAL_PRIMITIVES_IN_FRAME))
		perf_t = 0.0

# ------------------------------------------------------------------ resources from Kotlin
func _sync_meshes() -> void:
	var added: PackedInt32Array = bridge.takeNewMeshes()
	for id in added:
		var info: PackedInt32Array = bridge.meshInfo(id)
		if info.size() < 2 or info[0] == 0:
			continue
		var arr := []
		arr.resize(Mesh.ARRAY_MAX)
		arr[Mesh.ARRAY_VERTEX] = (bridge.meshStream(id, 0) as PackedByteArray).to_vector3_array()
		arr[Mesh.ARRAY_NORMAL] = (bridge.meshStream(id, 1) as PackedByteArray).to_vector3_array()
		arr[Mesh.ARRAY_CUSTOM0] = (bridge.meshStream(id, 2) as PackedByteArray).to_float32_array()
		arr[Mesh.ARRAY_TEX_UV] = (bridge.meshStream(id, 3) as PackedByteArray).to_vector2_array()
		arr[Mesh.ARRAY_INDEX] = (bridge.meshStream(id, 4) as PackedByteArray).to_int32_array()
		var white := PackedColorArray()
		white.resize(info[0])
		white.fill(Color(1, 1, 1, 1))
		arr[Mesh.ARRAY_COLOR] = white
		var m := ArrayMesh.new()
		m.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, arr, [], {}, Mesh.ARRAY_CUSTOM_RGBA_FLOAT << Mesh.ARRAY_FORMAT_CUSTOM0_SHIFT)
		meshes[id] = m
		bridge.meshDone(id)
	var freed: PackedInt32Array = bridge.takeFreedMeshes()
	for id in freed:
		if mesh_users.has(id):
			for key in mesh_users[id]:
				_free_node(key)
			mesh_users.erase(id)
		meshes.erase(id)

func _sync_atlas() -> void:
	var ver: int = bridge.atlasVersion()
	if ver == atlas_ver or ver <= 0:
		return
	var info: PackedInt32Array = bridge.atlasInfo()
	var img := Image.create_from_data(info[0], info[1], false, Image.FORMAT_RGBA8, bridge.atlasBytes())
	img.generate_mipmaps()
	atlas_tex = ImageTexture.create_from_image(img)
	atlas_ver = ver
	if mats.has(-1):
		(mats[-1] as ShaderMaterial).set_shader_parameter("atlas", atlas_tex)

# ------------------------------------------------------------------ globals, camera, light
func _apply_header(h: PackedFloat32Array) -> void:
	var mode := int(h[1])
	var eye := Vector3(h[2], h[3], h[4])
	var tgt := Vector3(h[5], h[6], h[7])
	if mode != 0 and h[8] >= 1.0:
		cam.fov = h[8]
		cam.near = h[9]
		cam.far = h[10]
		if eye.distance_to(tgt) > 0.001:
			cam.look_at_from_position(eye, tgt, Vector3.UP)
	var sd := Vector3(h[11], h[12], h[13])
	if sd.length() > 0.01:
		var up := Vector3.UP if abs(sd.normalized().y) < 0.98 else Vector3.FORWARD
		sun.basis = Basis.looking_at(-sd.normalized(), up)
	var rs := RenderingServer
	rs.global_shader_parameter_set("cr_sun_dir", sd)
	rs.global_shader_parameter_set("cr_sun_col", Vector3(h[14], h[15], h[16]))
	rs.global_shader_parameter_set("cr_sky_amb", Vector3(h[17], h[18], h[19]))
	rs.global_shader_parameter_set("cr_ground_amb", Vector3(h[20], h[21], h[22]))
	rs.global_shader_parameter_set("cr_rim", Vector3(h[23], h[24], h[25]))
	rs.global_shader_parameter_set("cr_fog_col", Vector3(h[26], h[27], h[28]))
	rs.global_shader_parameter_set("cr_fog", Vector3(h[29], h[30], h[31]))
	rs.global_shader_parameter_set("cr_sky_top", Vector3(h[32], h[33], h[34]))
	rs.global_shader_parameter_set("cr_sky_bottom", Vector3(h[35], h[36], h[37]))
	rs.global_shader_parameter_set("cr_sky_glow", Vector3(h[38], h[39], h[40]))
	rs.global_shader_parameter_set("cr_stars", h[41])
	rs.global_shader_parameter_set("cr_time", h[42])
	rs.global_shader_parameter_set("cr_shadow", h[49])
	rs.global_shader_parameter_set("cr_blob", h[46])
	rs.global_shader_parameter_set("cr_outline", Vector3(h[50], h[51], h[52]))
	sky.visible = mode != 0 and _arg("nosky", "0") != "1"
	if mode != last_mode:
		last_mode = mode
		print("HEADER mode=", mode, " sun=", Vector3(h[14], h[15], h[16]), " sky=", Vector3(h[17], h[18], h[19]), " gnd=", Vector3(h[20], h[21], h[22]),
			" fogc=", Vector3(h[26], h[27], h[28]), " fog=", Vector3(h[29], h[30], h[31]), " sundir=", sd, " cmds=", int(h[45]))
	var msaa_on := h[47] > 0.5 if ov_msaa < 0 else ov_msaa > 0
	var mq := 1 if msaa_on else 0
	if mq != last_quality:
		last_quality = mq
		get_viewport().msaa_3d = Viewport.MSAA_2X if msaa_on else Viewport.MSAA_DISABLED
	var want_shadows := (h[44] > 0.5) if ov_shadows < 0 else ov_shadows > 0
	ultra = want_shadows
	sun.visible = want_shadows
	sun.shadow_enabled = want_shadows
	var active := h[48]
	if active != last_active:
		last_active = active
		Engine.max_fps = 0 if active > 0.5 else 12

# ------------------------------------------------------------------ commands
# Node keys and material keys are integers so a frame allocates no strings or lambdas.
func _draw_cmd(h: PackedFloat32Array, o: int) -> void:
	var kind := int(h[o])
	var res := int(h[o + 1])
	var mesh_id := int(h[o + 2])
	var count := int(h[o + 3])
	var slot := int(h[o + 5])
	if not meshes.has(mesh_id):
		return
	var key: int
	var node: GeometryInstance3D
	match kind:
		K_LIT:
			var alpha := h[o + 8]
			var transparent := alpha < 0.999
			key = res * 16 + (1 if transparent else 0)
			node = _mm_node(key, mesh_id)
			var shader: Shader = SH_LIT_ALPHA_NOCULL if h[o + 10] > 0.5 else (SH_LIT_ALPHA if transparent else (SH_LIT_ULTRA if ultra else SH_LIT))
			_set_mat(node, key, _lit_mat(h, o, shader, 11 if (ultra and not transparent) else 1))
			_shadow_cast(node, ultra and h[o + 11] > 0.5)
			_fill(node, bridge.cmdData(slot), count)
		K_STATIC_LIT:
			key = -(mesh_id * 16 + 1)
			node = _mesh_node(key, mesh_id)
			_set_mat(node, key, _lit_mat(h, o, SH_LIT_STATIC_ULTRA if ultra else SH_LIT_STATIC, 12 if ultra else 2))
			_shadow_cast(node, ultra)
		K_GROUND:
			key = -(mesh_id * 16 + 2)
			node = _mesh_node(key, mesh_id)
			_set_mat(node, key, _ground_mat(h, o))
		K_FLAT, K_PART:
			var add := h[o + 6] > 0.5
			key = res * 16 + (3 if add else 2)
			node = _mm_node(key, mesh_id)
			_set_mat(node, key, _fx_mat(kind, add))
			_fill(node, bridge.cmdData(slot), count)
		K_TEXT:
			key = res * 16 + 4
			node = _mm_node(key, mesh_id)
			_set_mat(node, key, _text_mat())
			_fill(node, bridge.cmdData(slot), count)
		_:
			return
	node_seen[key] = frame_no
	if not node.visible:
		node.visible = true

func _lit_mat(h: PackedFloat32Array, o: int, shader: Shader, variant: int) -> ShaderMaterial:
	# gloss, sss, alpha, edge quantised so animated alphas reuse a handful of materials
	var mk := ((((variant * 64 + int(h[o + 6] * 50.0)) * 64 + int(h[o + 7] * 50.0)) * 64 + int(h[o + 8] * 40.0)) * 64 + int(h[o + 9] * 50.0)) * 2 + int(h[o + 10])
	var m: ShaderMaterial = mats.get(mk)
	if m == null:
		m = ShaderMaterial.new()
		m.shader = shader
		m.set_shader_parameter("gloss", h[o + 6])
		m.set_shader_parameter("sss", h[o + 7])
		m.set_shader_parameter("alpha_mul", h[o + 8])
		m.set_shader_parameter("edge", h[o + 9])
		if h[o + 8] < 0.999:
			m.render_priority = 2
		mats[mk] = m
	return m

func _ground_mat(h: PackedFloat32Array, o: int) -> ShaderMaterial:
	var mk := -int(h[o + 6]) - (50 if ultra else 0) - 100 * (int(h[o + 7] * 255.0) + 256 * int(h[o + 8] * 255.0) + 65536 * int(h[o + 9] * 255.0)) \
		- 1000000000 * (int(h[o + 10] * 31.0) + 32 * int(h[o + 11] * 31.0) + 1024 * int(h[o + 12] * 31.0) + 1)
	var m: ShaderMaterial = mats.get(mk)
	if m == null:
		m = ShaderMaterial.new()
		m.shader = SH_GROUND_ULTRA if ultra else SH_GROUND
		m.set_shader_parameter("pattern", int(h[o + 6]))
		m.set_shader_parameter("col_a", Vector3(h[o + 7], h[o + 8], h[o + 9]))
		m.set_shader_parameter("col_b", Vector3(h[o + 10], h[o + 11], h[o + 12]))
		mats[mk] = m
	return m

func _fx_mat(kind: int, add: bool) -> ShaderMaterial:
	var mk := -10 - kind * 2 - (1 if add else 0)
	var m: ShaderMaterial = mats.get(mk)
	if m == null:
		m = ShaderMaterial.new()
		if kind == K_FLAT:
			m.shader = SH_FLAT_ADD if add else SH_FLAT
			m.render_priority = 1 if add else 0
		else:
			m.shader = SH_PART_ADD if add else SH_PART
			m.render_priority = 4 if add else 3
		mats[mk] = m
	return m

func _text_mat() -> ShaderMaterial:
	var m: ShaderMaterial = mats.get(-1)
	if m == null:
		m = ShaderMaterial.new()
		m.shader = SH_TEXT
		m.render_priority = 10
		if atlas_tex:
			m.set_shader_parameter("atlas", atlas_tex)
		mats[-1] = m
	return m

func _shadow_cast(node: GeometryInstance3D, on: bool) -> void:
	var want := GeometryInstance3D.SHADOW_CASTING_SETTING_ON if on else GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	if node.cast_shadow != want:
		node.cast_shadow = want

func _set_mat(node: GeometryInstance3D, key: int, m: ShaderMaterial) -> void:
	if node.material_override != m:
		node.material_override = m

func _mm_node(key: int, mesh_id: int) -> MultiMeshInstance3D:
	var node: MultiMeshInstance3D = nodes.get(key)
	if node == null:
		node = MultiMeshInstance3D.new()
		var mm := MultiMesh.new()
		mm.transform_format = MultiMesh.TRANSFORM_3D
		mm.use_colors = true
		mm.use_custom_data = true
		mm.mesh = meshes[mesh_id]
		mm.custom_aabb = big_aabb
		node.multimesh = mm
		node.extra_cull_margin = 1000.0
		add_child(node)
		nodes[key] = node
		_add_user(mesh_id, key)
		node.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	elif node.multimesh.mesh != meshes[mesh_id]:
		node.multimesh.mesh = meshes[mesh_id]
		_add_user(mesh_id, key)
	return node

func _mesh_node(key: int, mesh_id: int) -> MeshInstance3D:
	var node: MeshInstance3D = nodes.get(key)
	if node == null:
		node = MeshInstance3D.new()
		node.mesh = meshes[mesh_id]
		node.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		add_child(node)
		nodes[key] = node
		_add_user(mesh_id, key)
	return node

func _add_user(mesh_id: int, key: int) -> void:
	if not mesh_users.has(mesh_id):
		mesh_users[mesh_id] = []
	if not (key in mesh_users[mesh_id]):
		mesh_users[mesh_id].append(key)

func _fill(node: MultiMeshInstance3D, data: PackedFloat32Array, count: int) -> void:
	var mm := node.multimesh
	var cap := data.size() / 20
	if cap <= 0:
		mm.visible_instance_count = 0
		return
	if mm.instance_count != cap:
		mm.instance_count = cap
	mm.buffer = data
	mm.visible_instance_count = mini(count, cap)

func _hide_and_collect() -> void:
	var stale := []
	for key in node_seen:
		var seen: int = node_seen[key]
		if seen != frame_no:
			var node: Node3D = nodes.get(key)
			if node and node.visible:
				node.visible = false
			if frame_no - seen > GC_FRAMES:
				stale.append(key)
	for key in stale:
		_free_node(key)

func _free_node(key) -> void:
	var node: Node = nodes.get(key)
	if node:
		node.queue_free()
	nodes.erase(key)
	node_seen.erase(key)
