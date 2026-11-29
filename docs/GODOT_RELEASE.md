# Worldcraft 0.2.0-alpha.18

This desktop alpha uses Godot Forward+ and the Rust Worldcraft generator.
Choose one of eleven presets or reuse a seed. The game starts in a seeded
Temperate wilderness world.
Existing world files, including baked learned regions and saved edits, can be
opened from the Load dialog.

On Windows 10 or 11, run **Worldcraft-Setup-0.2.0-alpha.18.exe** and launch
Worldcraft from the Start menu. The installer works per user. For the portable
build, extract the entire Windows ZIP and open **Worldcraft.exe** in the
extracted folder. Use a current graphics driver with Vulkan support for
Forward+ rendering.

## Path-traced lighting preview

- Press **F8** in the world to freeze the current camera and let the image
  accumulate. Press **F8** or **Esc** to resume. High and Ultra retain
  real-time SDFGI during exploration when Global illumination is enabled.
- The preview traces five light bounces through a snapshot of the seeded
  terrain, nearby trees, grass, and water. It evaluates shadows from a finite
  solar disk, sky and surface bounce light, GGX reflections, thin foliage
  transmission, and water refraction and absorption. Its material set and
  scene radius are bounded separately from the full raster scene.
- Vulkan ray queries use acceleration structures on compatible GPUs. The
  same integrator runs with a compute BVH on other Forward+ Vulkan devices.
  Release checks compile the ray-query shader and render a compute capture.
  Hardware ray-query execution and frame rates require physical GPU testing.
- The preview renders at up to 768 pixels wide, with a lower budget selected
  on software Vulkan. Native 4K remains available for real-time exploration.

## Woodland foliage and grass

- Distant silhouettes use eight seeded views of the same procedural branch
  and foliage meshes used nearby. Godot blends adjacent views on one
  upright quad per tree. Each world builds a shared, mipmapped atlas on
  the terrain worker for all five tree families.
- Dense grass uses a tighter placement grid, slender bent blades, and
  translucent yellow-green tips in sunlight. Tuft geometry drops from 72
  blades near the player to 36 and 20 farther away. The ground material uses
  a softer rooted-grass layer where it meets the blades.

## Terrain and streaming performance

- Thermal erosion stores three rows of outgoing flux. Terrain meshing shares
  its height samples and gradients across shading and normals, and nearby
  chunks reuse valid samples from the padded region cache.
- The streaming queue computes tile layouts when coverage changes. Lake meshes
  refresh when the player crosses a lake-region boundary. Weather parameters
  are shared across terrain, foliage, water, and fog shaders.
- In a matched cloud CPU test of five 1 m region bakes, median bake time dropped
  from 229 ms to 161 ms and peak process memory fell from about 117 MiB to
  49 MiB. Generated maps and tested version 5 and 6 tile data matched exactly.

## Regional terrain generation

- New worlds use the regional terrain backend. Seeded tectonic uplift and
  climate drive mountain ranges, rain shadows, and vegetation. Padded terrain
  bakes add local rock strata, desert dunes, and thermal erosion.
- The game generates terrain on its background worker and reuses `.wcr` cache
  files. Walking uses the streamed surface. Saves keep the generator version
  originally used to create the world.
- The installed and portable packages include `worldcraft-bake` for offline
  preparation. It accepts a cache directory, seed, preset index, region X,
  region Z, and square radius. On Windows, this bakes the origin region for
  Temperate wilderness seed `42` into the game's cache and reports drainage.

  ```powershell
  .\worldcraft-bake.exe "$env:APPDATA\Godot\app_userdata\Worldcraft\world_cache" 42 0 0 0 0 --drainage
  ```

- The Terrain3D adapter is verified in a separate integration fixture. The
  playable client streams the terrain through its Godot mesh renderer.
  The regional drainage pass serves offline analysis. Rivers and lakes in
  play still use the established preset water system.

## Natural light and native 4K

- Solar elevation and color follow the seed's solar path and the time of day.
  Clear weather gives direct sun sharper contact shadows. Cloud cover reduces
  the beam and raises diffuse fill. The procedural sky contributes ambient
  illumination and gives distant terrain the color of the atmosphere.
- HDR exposure and the AgX curve preserve contrast in shade and detail in
  highlights. Sunlight scatters in low mist. Leaves and grass transmit light
  through thin surfaces, with stronger transmission where the foliage is lit.
- Ground materials resolve detail by their world size and screen footprint.
  Rocky terrain has distinct beds and gullies, with finer silhouette geometry
  around steep mountain landscapes.
- Choose **Native 4K (3840 × 2160)** in the display menu on a 4K or larger
  desktop for a locked 100% render scale. Native Forward+ uses SMAA. FSR 2
  and adaptive scaling are available in Windowed and Desktop fullscreen.
  Choose **Materials 4096 px** separately for the largest procedural map.
- The gallery includes an actual 3840 × 2160 frame with 4096-pixel material
  maps. The export audit checks both sizes and the render scale.

## Procedural landscapes

- Meadow and woodland turf grows in patches seeded by climate, rock slope and
  terrain edits. Individual blades bend in the wind and catch light through the
  grass canopy. Patch culling and a distance fade bound the field around the
  player. Forests extend beyond the near meshes with lightweight silhouettes.
- Cool, wet mountain regions generate multiple lakes, gravel shelves and steep
  rocky headwalls. Try creating an **Alpine mountains** world to start on a
  seeded shore. Earlier world files retain their generator and benefit from
  the new renderer when loaded.
- Shores use scene-depth refraction and water absorption. High and Ultra add
  screen-space reflections of visible terrain and canopies. Procedural clouds
  use layered density and sun scattering. Rocky faces and snow retain fine
  color detail across the distant terrain rings.

## Procedural trees

- Rust generates tapered trunks, flared roots, curved branches and connected
  twig layers. Pine, oak, birch, acacia and palm each have their own growth
  profile. Palms use geometry for their curved fronds and individual leaflets.
- Each family has 2,048 seeded combinations of branch layout, crown width,
  height and branch clearance. Site scale and orientation also vary. Four
  indexed mesh prototypes per family and detail level keep the GPU batches
  reusable. Distant trees retain the same skeleton with fewer branches and
  foliage surfaces.
- Needles and broadleaf sprigs use a generated mipmapped texture with veins
  and twig silhouettes. Bark and leaves bend together in wind. Leaf flutter,
  subsurface transmission, wetness and snow respond to local lighting and weather.

## Procedural scenery

- A seeded ground-cover layer places flowers, moss, scree, brush, deadfall,
  succulents and driftwood alongside the existing trees and undergrowth. Habitat,
  coast height, slope and river waterlines determine what grows at each spot.
- River Valley seed `42` streams more than 10,000 scenery objects in nine tiles.
  The status bar shows the number of loaded objects. Counting uses placement
  records, so a tree's trunk and crown count as one tree.
- Rust seats the new objects on the drawn terrain triangles and prepares the
  instance buffers off the main thread. Godot uploads one buffer per prototype
  and tile. Eco and distant tiles select a sparse subset of the same positions.
- The release includes a screenshot gallery rendered from the exported game.

## Landscape rendering

- River Valley has animated foam and a turbulent plunge pool. The waterfall's
  spray and fog follow its seeded location and receive the scene's lighting.
- Terrain uses the world's sand, volcanic ash, snow and canopy weights.
  Exposed rock shows bedding and fractures, and forest soil has layered litter
  and gravel. Distant slopes use canopy shading beyond the full tree meshes.
- Conifers have more varied branch silhouettes. Trees have exposed roots at
  close range, and ferns, shrubs, grass and reeds have distinct silhouettes.
- Cloud volume is integrated at half resolution and composited with the sky.
  The high wispy layer and lower banks share the seeded weather front.

## Settings and controls

- The seeded terrain, rock, bark, foliage, water and sky materials are evaluated
  in Godot shaders. A shared seamless noise texture generates on a background
  thread at the selected resolution from 512 to 4096 pixels.
- Godot's shadow maps, leaf transmission and local volumetric fog create
  sunlight shafts. The Global illumination switch enables SDFGI. Ultra also
  adds screen-space indirect lighting and reflections.
- High and Ultra use Forward+. Eco reduces the streamed radius, cloud samples,
  and lighting cost. FSR 2 and the optional adaptive resolution control use
  the same Godot path on compatible NVIDIA and AMD GPUs.
- WASD explores, Tab toggles flight, and F2 hides the UI. Use Edit to paint
  terrain and habitat changes or undo and redo a stroke. Press F to recapture
  the mouse while editing.

This release is an environment rendering preview. Software Vulkan captures
verify visual integration. Gaming frame-rate certification requires physical
graphics hardware.

## Rendering references

- [Godot material and subsurface documentation](https://docs.godotengine.org/en/stable/tutorials/3d/standard_material_3d.html)
- [Godot volumetric fog and fog volumes](https://docs.godotengine.org/en/stable/tutorials/3d/volumetric_fog.html)
- [Godot freely moving global illumination](https://docs.godotengine.org/en/stable/tutorials/3d/global_illumination/using_sdfgi.html)
- [Godot RenderingDevice and Vulkan acceleration structures](https://docs.godotengine.org/en/stable/classes/class_renderingdevice.html)
- [Godot MultiMesh batching and linear instance buffers](https://docs.godotengine.org/en/stable/tutorials/performance/using_multimesh.html)
- [Godot sky shader subpasses](https://docs.godotengine.org/en/stable/tutorials/shaders/shader_reference/sky_shader.html)
- [Godot tone mapping and aerial perspective](https://docs.godotengine.org/en/stable/classes/class_environment.html)
- [Godot reverse-Z scene depth](https://docs.godotengine.org/en/stable/tutorials/shaders/advanced_postprocessing.html)
- [Terrain3D 1.1.0 stable](https://github.com/TokisanGames/Terrain3D/releases/tag/v1.1.0-stable)
