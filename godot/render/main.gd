extends Node3D
## Entry point. "lab" in the user args runs the performance lab; otherwise the CrowdRush renderer.

func _ready() -> void:
	get_tree().quit_on_go_back = false
	if "lab" in OS.get_cmdline_user_args():
		add_child(load("res://render/lab.gd").new())
	else:
		add_child(load("res://render/game.gd").new())
