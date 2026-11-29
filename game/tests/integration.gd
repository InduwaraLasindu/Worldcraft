extends SceneTree

func _initialize() -> void:
	call_deferred("_check")


func _check() -> void:
	if not ClassDB.class_exists("WorldcraftNative"):
		push_error("Rust bridge was not registered")
		quit(1)
		return
	var world: Object = ClassDB.instantiate("WorldcraftNative")
	var info: Dictionary = world.create_world("42", 9)
	assert(info.seed_text == "42", "numeric seed changed")
	var pine: Dictionary = world.tree_meshes(1, 2, false)
	var distant_pine: Dictionary = world.tree_meshes(1, 2, true)
	assert(pine.leaves.indices.size() > distant_pine.leaves.indices.size())
	assert(pine.wood.positions == world.tree_meshes(1, 2, false).wood.positions)
	assert(world.tree_atlas().size() == 1024 * 512 * 4)
	assert(world.tree_view(1).size() == 6)
	var network: Dictionary = world.river()
	assert(not network.is_empty(), "River Valley mesh is missing")
	assert(network.plunge.is_finite() && network.plunge_half_width > 0.0)
	assert(network.plunge.y > world.ground_height(network.plunge.x, network.plunge.z), "Spray must spawn above the channel bed")
	var aerated := false
	for color: Color in network.colors:
		aerated = aerated || color.r > 0.8
	assert(aerated, "The waterfall is missing its plunge-pool turbulence mask")
	var x := floori(info.x / 128.0)
	var z := floori(info.z / 128.0)
	assert(world.request_tile(x, z, 0, 0, Vector4i.ZERO))
	var tile := await _poll(world)
	assert(not tile.is_empty() && tile.positions.size() > 1000)
	assert(tile.indices.size() >= 32 * 32 * 6)
	var objects := 0
	for batch: Dictionary in tile.nature:
		var buffer: PackedFloat32Array = batch.buffer
		assert(buffer.size() > 0 && buffer.size() % 16 == 0)
		for at in range(0, buffer.size(), 16):
			assert(buffer[at + 3] >= 0.0 && buffer[at + 3] < 128.0)
			assert(is_finite(buffer[at + 7]))
			assert(buffer[at + 11] >= 0.0 && buffer[at + 11] < 128.0)
		objects += buffer.size() >> 4
	assert(objects > 0, "Scenery worker returned no renderable objects")
	var tufts := 0
	for patch: PackedFloat32Array in tile.turf:
		assert(patch.size() % 16 == 0)
		tufts += patch.size() >> 4
	assert(tufts > 200 && tile.turf.size() <= 16)
	assert(world.request_tile(x, z, 0, 0, Vector4i.ZERO))
	var again := await _poll(world)
	assert(tile.positions == again.positions && tile.nature == again.nature && tile.turf == again.turf)
	assert(world.request_tile(x, z, 0, 1, Vector4i.ZERO))
	var desert: Dictionary = world.create_world("326", 3)
	var desert_x := floori(desert.x / 128.0)
	var desert_z := floori(desert.z / 128.0)
	assert(world.request_tile(desert_x, desert_z, 0, 1, Vector4i.ZERO))
	var changed := await _poll(world)
	assert(not changed.is_empty() && changed.positions != tile.positions)
	var desert_sand := false
	for substrate: Vector2 in changed.uv:
		desert_sand = desert_sand || substrate.x > 0.25
	assert(desert_sand, "The desert mesh is missing its sand material weights")
	assert(world.river().is_empty())
	var sample_x: float = floorf(desert.x / 4.0) * 4.0
	var sample_z: float = floorf(desert.z / 4.0) * 4.0
	var before: float = world.ground_height(sample_x, sample_z)
	assert(world.brush(sample_x, sample_z, 0, 24.0, 5.0, 3))
	assert(is_equal_approx(world.ground_height(sample_x, sample_z), before + 5.0))
	assert(world.undo(false) && is_equal_approx(world.ground_height(sample_x, sample_z), before))
	assert(world.undo(true) && is_equal_approx(world.ground_height(sample_x, sample_z), before + 5.0))
	var file := ProjectSettings.globalize_path("user://integration.worldcraft.json")
	assert(world.save_world(file, desert.x, desert.y, desert.z, 0.12, -0.15) == "")
	var loaded: Dictionary = world.open_world(file)
	assert(loaded.seed_text == "326" && is_equal_approx(loaded.yaw, 0.12))
	assert(is_equal_approx(world.ground_height(sample_x, sample_z), before + 5.0))
	DirAccess.remove_absolute(file)
	var alpine: Dictionary = world.create_world("324", 1)
	var lakes: Array = world.lakes(alpine.x, alpine.z)
	assert(lakes.size() > 1, "The alpine region must contain multiple seeded lakes")
	for basin: Dictionary in lakes:
		assert(basin.positions.size() == 129 && basin.indices.size() == 384)
		assert(world.ground_height(basin.x, basin.z) < basin.y)
	var regional: Dictionary = world.create_regional_world("42", 0)
	assert(regional.generator_version == 6)
	var rx := floori(regional.x / 128.0)
	var rz := floori(regional.z / 128.0)
	assert(world.request_tile(rx, rz, 0, 1, Vector4i.ZERO))
	var terrain := await _poll(world, 750)
	assert(not terrain.is_empty() && terrain.positions.size() >= 33 * 33)
	assert(is_equal_approx(world.ground_height(rx * 128.0, rz * 128.0), terrain.positions[0].y))
	assert(world.save_world(file, regional.x, regional.y, regional.z, 0.0, -0.15) == "")
	var regional_save: Dictionary = world.open_world(file)
	assert(regional_save.generator_version == 6 && regional_save.seed_text == "42")
	DirAccess.remove_absolute(file)
	await _check_streaming()
	print("WORLDCRAFT_INTEGRATION_OK derived mesh, seed, river, stale chunks and saved world")
	quit()


func _poll(world: Object, attempts: int = 150) -> Dictionary:
	for unused in attempts:
		var data: Dictionary = world.poll_chunk()
		if not data.is_empty():
			return data
		await create_timer(0.02).timeout
	return {}


func _check_streaming() -> void:
	var scene = load("res://world.tscn").instantiate()
	scene.quality = 0
	root.add_child(scene)
	await process_frame
	await process_frame
	assert(not scene.requested.is_empty())
	var old_origin: Vector2i = scene.origin
	scene.camera.position.x += 768.0
	await process_frame
	assert(await _wait_for_stream(scene), "Moving during a pending request left a gap in the stream")
	assert(scene.origin.x != old_origin.x)
	var previous_tile: Node3D = scene.tiles[scene.center].node
	var previous_id := previous_tile.get_instance_id()
	var site: Vector3 = scene._site()
	assert(scene.native.brush(site.x, site.z, 0, 24.0, 5.0, 3))
	scene._refresh_terrain()
	assert(await _wait_for_stream(scene), "Terrain edit did not refill the stream")
	assert(scene.tiles[scene.center].node.get_instance_id() != previous_id)
	scene.queue_free()


func _wait_for_stream(scene: Node) -> bool:
	var deadline := Time.get_ticks_msec() + 20_000
	while Time.get_ticks_msec() < deadline:
		if scene.wanted.size() == 9 && scene.tiles.size() == 9 && scene.order.is_empty() && scene.requested.is_empty() && scene.horizon_center == scene.center:
			return true
		await process_frame
	return false
