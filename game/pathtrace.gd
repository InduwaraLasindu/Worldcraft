extends Control
## Progressive photo preview of a frozen snapshot of the current world.

const SOURCE := "res://shaders/path_trace.glsl.txt"
var worker: Thread
var mutex := Mutex.new()
var stop := false
var update := {}
var preview: TextureRect
var caption: Label
var frame: Image
var backend := ""
var error := ""
var samples := 0


func _ready() -> void:
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_STOP
	var background := ColorRect.new()
	background.color = Color(0.017, 0.020, 0.024)
	add_child(background)
	background.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	preview = TextureRect.new()
	preview.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	preview.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	add_child(preview)
	preview.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	caption = Label.new()
	caption.position = Vector2(20, 16)
	caption.add_theme_constant_override("outline_size", 5)
	add_child(caption)
	hide()


func open() -> void:
	preview.texture = null
	frame = null
	samples = 0
	error = ""
	backend = ""
	caption.text = "Preparing path-traced preview · F8 to return"
	show()


func start_scene(data: Dictionary, parameters: PackedFloat32Array, size: Vector2i, limit: int, check_hardware: bool) -> void:
	worker = Thread.new()
	mutex.lock()
	stop = false
	update.clear()
	mutex.unlock()
	var result := worker.start(_render.bind(data, parameters, size, limit, check_hardware))
	if result != OK:
		worker = null
		error = "Could not start the rendering thread"
		caption.text = error + " · F8 to return"


func _process(_delta: float) -> void:
	if not visible:
		return
	mutex.lock()
	var latest := update
	update = {}
	mutex.unlock()
	if latest.has("error"):
		error = latest.error
		caption.text = error + " · F8 to return"
	elif latest.has("pixels"):
		var size: Vector2i = latest.size
		frame = Image.create_from_data(size.x, size.y, false, Image.FORMAT_RGBA8, latest.pixels)
		if preview.texture == null:
			preview.texture = ImageTexture.create_from_image(frame)
		else:
			(preview.texture as ImageTexture).update(frame)
		samples = latest.samples
		backend = latest.backend
		caption.text = "%s · %d samples per pixel · F8 to return" % [backend, samples]
	if worker != null && not worker.is_alive():
		worker.wait_to_finish()
		worker = null


func close() -> void:
	mutex.lock()
	stop = true
	update.clear()
	mutex.unlock()
	if worker != null:
		worker.wait_to_finish()
		worker = null
	hide()


func _exit_tree() -> void:
	close()


func _publish(result: Dictionary) -> bool:
	mutex.lock()
	var active := not stop
	if active:
		update = result
	mutex.unlock()
	return active


func _render(data: Dictionary, parameters: PackedFloat32Array, size: Vector2i, limit: int, check_hardware: bool) -> void:
	var rd := RenderingServer.create_local_rendering_device()
	if rd == null:
		_publish({"error": "Path tracing requires a Vulkan rendering device"})
		return
	var resources: Array[RID] = []
	var failure := _render_device(rd, resources, data, parameters, size, limit, check_hardware)
	resources.reverse()
	for id in resources:
		rd.free_rid(id)
	rd.free()
	if not failure.is_empty():
		_publish({"error": failure})


func _record(resources: Array[RID], id: RID) -> RID:
	if id.is_valid():
		resources.append(id)
	return id


func _acceleration(rd: RenderingDevice, resources: Array[RID], bytes: PackedByteArray) -> RID:
	if bytes.is_empty() || not rd.has_feature(RenderingDevice.SUPPORTS_RAY_QUERY):
		return RID()
	var vertices := _record(resources, rd.vertex_buffer_create(bytes.size(), bytes,
		RenderingDevice.BUFFER_CREATION_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT))
	if not vertices.is_valid():
		return RID()
	var geometry := RDAccelerationStructureGeometry.new()
	geometry.vertex_buffer = vertices
	geometry.vertex_count = int(bytes.size() / 12.0)
	geometry.vertex_stride = 12
	geometry.vertex_format = RenderingDevice.DATA_FORMAT_R32G32B32_SFLOAT
	var mesh := _record(resources, rd.blas_create([geometry], RenderingDevice.ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT))
	if not mesh.is_valid() || rd.blas_build(mesh) != OK:
		return RID()
	var scene := _record(resources, rd.tlas_create(1, RenderingDevice.ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT))
	if not scene.is_valid():
		return RID()
	var instance := RDAccelerationStructureInstance.new()
	instance.blas = mesh
	instance.flags = RenderingDevice.ACCELERATION_STRUCTURE_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT
	return scene if rd.tlas_build(scene, [instance]) == OK else RID()


func _compile(rd: RenderingDevice, source: String, hardware: bool) -> RDShaderSPIRV:
	var shader := RDShaderSource.new()
	shader.source_compute = source.replace("#version 460\n", "#version 460\n#define HARDWARE_RAYS\n") if hardware else source
	return rd.shader_compile_spirv_from_source(shader)


func _render_device(rd: RenderingDevice, resources: Array[RID], data: Dictionary, parameters: PackedFloat32Array,
		size: Vector2i, limit: int, check_hardware: bool) -> String:
	var source := FileAccess.get_file_as_string(SOURCE).replace("\r\n", "\n")
	if source.is_empty():
		return "Could not read the path trace shader"
	var scene := _acceleration(rd, resources, data.vertices)
	var hardware := scene.is_valid()
	if check_hardware && not hardware:
		var check := _compile(rd, source, true)
		if check == null || not check.get_stage_compile_error(RenderingDevice.SHADER_STAGE_COMPUTE).is_empty():
			return "Ray query shader compilation failed: " + (check.get_stage_compile_error(RenderingDevice.SHADER_STAGE_COMPUTE) if check != null else "no SPIR-V")
	var spirv := _compile(rd, source, hardware)
	if spirv == null || not spirv.get_stage_compile_error(RenderingDevice.SHADER_STAGE_COMPUTE).is_empty():
		return "Path trace shader compilation failed: " + (spirv.get_stage_compile_error(RenderingDevice.SHADER_STAGE_COMPUTE) if spirv != null else "no SPIR-V")
	var shader := _record(resources, rd.shader_create_from_spirv(spirv))
	if not shader.is_valid():
		return "Could not create the path trace shader"
	var pipeline := _record(resources, rd.compute_pipeline_create(shader))
	if not pipeline.is_valid():
		return "Could not create the path trace pipeline"
	var count := size.x * size.y
	var triangle_buffer := _record(resources, rd.storage_buffer_create(data.triangles.size(), data.triangles))
	if not hardware:
		scene = _record(resources, rd.storage_buffer_create(data.nodes.size(), data.nodes))
	var foliage := _record(resources, rd.storage_buffer_create(data.leaf_texture.size(), data.leaf_texture))
	var sum := _record(resources, rd.storage_buffer_create(count * 16))
	var bitmap := _record(resources, rd.storage_buffer_create(count * 4))
	var bindings: Array[RDUniform] = []
	var buffers := [triangle_buffer, scene, foliage, sum, bitmap]
	for slot in buffers.size():
		var uniform := RDUniform.new()
		uniform.binding = slot
		uniform.uniform_type = RenderingDevice.UNIFORM_TYPE_ACCELERATION_STRUCTURE if hardware && slot == 1 else RenderingDevice.UNIFORM_TYPE_STORAGE_BUFFER
		uniform.add_id(buffers[slot])
		bindings.append(uniform)
	var set := _record(resources, rd.uniform_set_create(bindings, shader, 0))
	if not set.is_valid():
		return "Could not bind the path trace scene"
	for sample in limit:
		mutex.lock()
		var stopped := stop
		mutex.unlock()
		if stopped:
			break
		parameters[30] = float(sample)
		var bytes := parameters.to_byte_array()
		var list := rd.compute_list_begin()
		rd.compute_list_bind_compute_pipeline(list, pipeline)
		rd.compute_list_bind_uniform_set(list, set, 0)
		rd.compute_list_set_push_constant(list, bytes, bytes.size())
		rd.compute_list_dispatch(list, ceili(size.x / 8.0), ceili(size.y / 8.0), 1)
		rd.compute_list_end()
		rd.submit()
		rd.sync()
		if sample == 0 || (sample + 1) % 4 == 0 || sample + 1 == limit:
			if not _publish({"pixels": rd.buffer_get_data(bitmap), "size": size, "samples": sample + 1,
					"backend": "Hardware ray queries" if hardware else "Compute path tracing"}):
				break
	return ""
