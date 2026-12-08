# WorldCraft Alpine for Fabric

**Prototype 0.1.0-alpha.3 · Minecraft Java 1.21.11 · Java 21**

WorldCraft connects the original Terrain Diffusion mod to ReTerraForged: From the Ashes. It samples Terrain Diffusion's native coarse stage for regional elevation and blends it into ReTerraForged's terrain before its river pass. ReTerraForged provides the local detail, coastline, biomes, rivers, and lakes. WorldCraft uses the world's full 64-bit seed in a separate pipeline instance backed by Terrain Diffusion's shared model sessions. Full-resolution base and decoder inference remains experimental for live chunk generation.

## Play a new world

1. Install Fabric Loader **0.18.6** or newer for Minecraft **1.21.11**, Fabric API **0.141.6+1.21.11**, ReTerraForged: From the Ashes **0.0.35** for Fabric, and the original Terrain Diffusion **2.2.0** for Fabric 1.21.11. Add the WorldCraft Fabric JAR to `mods`. Use one Terrain Diffusion JAR for your inference device. Terrain Diffusion downloads and validates roughly 2.3 GB of model assets on first launch, then builds its own optimized model cache.
2. For the included alpine landscape, open **Create New World** and set ReTerraForged's **World Generation** switch to **Vanilla** before importing the pack. Under **More → Data Packs**, copy in and enable `worldcraft-alpine-bridge-v2.zip`. Pick **WorldCraft Alpine Bridge** on the **World** tab. Try seed `231981` for a mountain spawn.
3. To use your own ReTerraForged preset, enable `worldcraft-bridge-v1.zip` alongside it. Add `worldcraft-tree-catalog-v2.zip` if you want the new trees with that preset. The alpine v2 pack already includes the tree catalog.
4. New regions may take significant time to generate on CPU. Terrain Diffusion's CPU build automatically selects available CPU or CoreML inference. WorldCraft caches up to 128 elevation tiles per Terrain Diffusion release variant under `worldcraft-models/bridge-coarse-v1`.

On a dedicated server, put the alpine bridge ZIP in `world/datapacks` before first boot and set `level-type=worldcraft:alpine_bridge` in `server.properties`. Keep the original datapacks in older worlds to preserve their terrain and tree generation. Changes to scale, relief or biome size apply to newly generated chunks and can create borders in explored worlds.

## Customize a new world

Copy the `worldcraft-bridge-settings` folder into the new world's datapack folder. Edit `data/worldcraft/reterraforged/worldgen/noise/bridge_settings.json` inside that folder, then enable the settings pack alongside the bridge pack or the separate tree catalog. These values are scoped to that save. The two packs can be enabled through **More → Data Packs** when creating the world.

| Setting | Default | What it changes |
| --- | --- | --- |
| `blocks_per_sample` | `128` | Horizontal Terrain Diffusion scale from `32` to `1024`. `256` makes learned landforms twice as wide as the default. |
| `vertical_scale` | `1.0` | Learned elevation amplitude from `0` to `4`, before ReTerraForged blending. |
| `mountain_blend`, `lowland_blend` | `0.58`, `0.28` | How strongly learned elevation shapes each terrain class, from `0` to `1`. Two zero values disable learned relief. |
| `coast_buffer`, `coast_fade` | `5`, `36` | Blocks above sea level protected from the blend, and how gradually blending starts beyond that buffer. |
| `biome_region_size` | `-1` | `-1` inherits the bridge preset's biome size. `0` uses the ReTerraForged setting. Positive values set the size directly. |
| `preserve_generator_spawn` | `true` | Keeps ReTerraForged in charge of spawn. `false` allows Terrain Diffusion's spawn search, which uses its own terrain model. |
| `tree_density` | `0.65` | Chance of a custom tree attempt per eligible chunk, from `0` to `1`. Vanilla vegetation still uses the biome's normal rules. |
| `tree_min_height`, `tree_max_height` | `3`, `25` | Include tree size classes within the range. The catalog uses nominal sizes `3`, `6`, `9`, `13`, `17`, `21`, and `25`. |

The v2 catalog contains 56 variants across fir, wind pine, birch, aspen, oak, dark oak, cherry, and willow. The biome picks the palette. Trees check for solid ground and fit inside their source chunk. Press **F3** to see bridge activity, the effective horizontal scale, tile requests, completed inferences, the last inference time, and the tree catalog status.

### Rendering and rivers

With Distant Horizons **3.4.0**, start with **Pre-existing Only** so it renders terrain the game has generated. The alpine climate setting is 5,200 blocks by default, with boundaries shaped by climate, rivers, and elevation.

WorldCraft checks for a known SeedGen mismatch with Distant Horizons. When SeedGen expects a `HashMap` and the installed Distant Horizons build uses a different field type, WorldCraft disables SeedGen's Distant Horizons integration and preserves Distant Horizons' built-in generator. The F3 screen reports this decision. The included `config/worldcraft-compatibility.properties` file uses `seedgen_integration=auto`. Set it to `off` to disable the integration regardless of version, then restart Minecraft. With alpha.2, remove or disable the SeedGen mod in the launcher to avoid this failure.

The bridge leaves ReTerraForged's biome and decoration pipeline in place. Streams Reflowing, third-party biome packs, the DirectML and CUDA inference builds, and Voxy require their own runtime tests. The alpha remains pinned to Fabric 1.21.11.

## Build and verify

Requires JDK 21 and Python 3 for preparing build inputs. The mod does not require Python during play.

```sh
python3 scripts/prepare.py
./gradlew build
./gradlew terrainCheck -PmodelDirectory=/path/to/worldcraft-models
```

Build outputs are under `build/libs/`, with the generated datapacks and settings folder under `build/`. The Gradle checks cover 56 distinct tree geometries, region joins, negative coordinates, cache eviction and recovery. Pass a model directory to check legacy coarse inference, elevation shaping, and seed repeatability. The original Terrain Diffusion mod supplies the runtime for actual bridge-world tests.

## Release plan

| Milestone | Acceptance test |
| --- | --- |
| 1. Fabric prototype | Generate and re-open a real 1.21.11 world. Verify the AI changed elevation before the river pass, negative-coordinate tile seams agree, and custom details generate. Record cold inference and warm chunk costs. |
| 2. Watersheds and landmarks | Route downhill from high ground to an ocean or lake. Test tributary joins, water levels and tile crossings. Add waterfalls and selected cave entrances with multiple shape and flow checks. |
| 3. Art and scale | Tune exposed stone, snow pockets, talus, stream banks and clustered trees. Compare blind seeds at walking height and 128-chunk distance. Measure the contiguous biome spans and add custom biomes after measuring the defaults. |
| 4. Compatibility and load | Test separate Sodium/Iris/Distant Horizons and Sodium/Iris/Voxy clients. Compare native distant generation to real chunks, add SeedGen only after agreement, and test Biomes O' Plenty and other packs one at a time. Benchmark exploration and pregeneration on representative CPUs and GPUs. |
| 5. Release builds | Port the tested generator to 26.x supported point releases and evaluate 1.21.1 separately. Preserve versioned generation for existing Alpine worlds. Ship pinned dependencies, notices, build artifacts, a repeatable showcase seed and test results. |

See [third-party notices](THIRD_PARTY_NOTICES.md).
