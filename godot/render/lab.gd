extends Node3D
## Performance lab: a representative battle load (crowd, citadel, shadows, glow) driven by Kotlin data.
## Args (after "++"): count=N shadows=0|1 glow=0|1 msaa=0|2|4 scale=0.5..1

var bridge: Object
var mm: MultiMesh
var acc := 0.0
var frames := 0
var count := 600
var log_t := 0.0

func _arg(name: String, def: String) -> String:
	for a in OS.get_cmdline_user_args():
		if a.begins_with(name + "="):
			return a.substr(name.length() + 1)
	return def

func _ready() -> void:
	bridge = Engine.get_singleton("RushBridge") if Engine.has_singleton("RushBridge") else null
	count = int(_arg("count", "600"))
	var shadows := _arg("shadows", "1") == "1"
	var glow := _arg("glow", "1") == "1"
	var msaa := int(_arg("msaa", "2"))
	var scale := float(_arg("scale", "1.0"))
	get_viewport().msaa_3d = Viewport.MSAA_DISABLED if msaa == 0 else (Viewport.MSAA_2X if msaa == 2 else Viewport.MSAA_4X)
	get_viewport().scaling_3d_scale = scale

	var we := WorldEnvironment.new()
	var e := Environment.new()
	e.background_mode = Environment.BG_SKY
	var sky := Sky.new()
	var psm := ProceduralSkyMaterial.new()
	psm.sky_top_color = Color(0.32, 0.55, 0.95)
	psm.sky_horizon_color = Color(0.95, 0.85, 0.9)
	sky.sky_material = psm
	e.sky = sky
	e.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
	e.ambient_light_energy = 0.9
	e.tonemap_mode = Environment.TONE_MAPPER_ACES
	e.glow_enabled = glow
	e.glow_intensity = 0.6
	e.glow_hdr_threshold = 0.9
	e.fog_enabled = true
	e.fog_density = 0.006
	if _arg("bare", "0") == "1":
		e.background_mode = Environment.BG_COLOR
		e.background_color = Color(0.4, 0.6, 0.9)
		e.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
		e.ambient_light_color = Color(0.6, 0.6, 0.7)
		e.fog_enabled = false
		e.tonemap_mode = Environment.TONE_MAPPER_LINEAR
		if _arg("tm", "") == "aces": e.tonemap_mode = Environment.TONE_MAPPER_ACES
		if _arg("tm", "") == "agx": e.tonemap_mode = Environment.TONE_MAPPER_AGX
		if _arg("fog", "0") == "1": e.fog_enabled = true
	we.environment = e
	add_child(we)

	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-52, -28, 0)
	sun.light_energy = 1.2
	sun.shadow_enabled = shadows
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_PARALLEL_2_SPLITS
	sun.directional_shadow_max_distance = 70.0
	add_child(sun)

	var cam := Camera3D.new()
	cam.fov = 40
	add_child(cam)
	cam.position = Vector3(0, 33, 24)
	cam.look_at(Vector3(0, 0, -12.2))
	cam.current = true

	var gmat := StandardMaterial3D.new()
	gmat.albedo_color = Color(0.55, 0.42, 0.3)
	var ground := MeshInstance3D.new()
	var pm := PlaneMesh.new()
	pm.size = Vector2(14, 140)
	ground.mesh = pm
	ground.position.z = -50
	ground.material_override = gmat
	add_child(ground)

	# citadel stand-in: towers + keep
	var smat := StandardMaterial3D.new()
	smat.albedo_color = Color(0.55, 0.4, 0.8)
	for i in range(5):
		var t := MeshInstance3D.new()
		var cy := CylinderMesh.new()
		cy.top_radius = 1.2
		cy.bottom_radius = 1.4
		cy.height = 6
		cy.radial_segments = 24
		t.mesh = cy
		t.material_override = smat
		t.position = Vector3(-6 + i * 3, 3, -30)
		add_child(t)

	var shader := Shader.new()
	shader.code = """
shader_type spatial;
render_mode cull_back;
void vertex() {
	float t = TIME * 16.0 + INSTANCE_CUSTOM.x;
	VERTEX.y += abs(sin(t)) * 0.05;
	VERTEX.x += sin(t + VERTEX.y * 4.0) * 0.03;
}
void fragment() {
	ALBEDO = COLOR.rgb;
	ROUGHNESS = 0.45;
	RIM = 0.35;
	RIM_TINT = 0.5;
}
"""
	var mat := ShaderMaterial.new()
	mat.shader = shader
	var sm := SphereMesh.new()
	sm.radius = 0.25
	sm.height = 0.7
	var lo := _arg("lo", "0") == "1"
	sm.radial_segments = 8 if lo else 20
	sm.rings = 5 if lo else 14
	mm = MultiMesh.new()
	mm.transform_format = MultiMesh.TRANSFORM_3D
	mm.use_colors = true
	mm.use_custom_data = true
	mm.mesh = sm
	mm.instance_count = count
	mm.custom_aabb = AABB(Vector3(-50, -5, -200), Vector3(100, 40, 260))
	var mmi := MultiMeshInstance3D.new()
	mmi.multimesh = mm
	mmi.material_override = mat
	add_child(mmi)
	print("LAB ready bridge=", bridge != null, " count=", count, " shadows=", shadows, " glow=", glow, " msaa=", msaa, " scale=", scale,
		" renderer=", RenderingServer.get_current_rendering_method(), " driver=", RenderingServer.get_current_rendering_driver_name())

func _process(delta: float) -> void:
	if bridge and _arg("nobridge", "0") != "1":
		var buf: PackedFloat32Array = bridge.labFrame(count)
		if buf.size() == count * 20:
			mm.buffer = buf
	frames += 1
	log_t += delta
	if log_t >= 2.0:
		print("LAB fps=", Engine.get_frames_per_second(), " proc_ms=", snappedf(Performance.get_monitor(Performance.TIME_PROCESS) * 1000.0, 0.01),
			" prims=", Performance.get_monitor(Performance.RENDER_TOTAL_PRIMITIVES_IN_FRAME),
			" draws=", Performance.get_monitor(Performance.RENDER_TOTAL_DRAW_CALLS_IN_FRAME))
		log_t = 0.0
