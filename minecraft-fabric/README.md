# WorldCraft Alpine for Fabric

**Prototype 0.1.0-alpha.2 · Minecraft Java 1.21.11 · Java 21**

WorldCraft connects the original Terrain Diffusion mod to ReTerraForged: From the Ashes. It samples Terrain Diffusion's native coarse stage for regional elevation and blends it into ReTerraForged's terrain before its river pass. ReTerraForged provides the local detail, coastline, biomes, rivers, and lakes. WorldCraft uses the world's full 64-bit seed in a separate pipeline instance backed by Terrain Diffusion's shared model sessions. Full-resolution base and decoder inference remains experimental for live chunk generation.

## Play a new world

1. Install Fabric Loader **0.18.6** or newer for Minecraft **1.21.11**, Fabric API **0.141.6+1.21.11**, ReTerraForged: From the Ashes **0.0.35** for Fabric, and the original Terrain Diffusion **2.2.0** for Fabric 1.21.11. Add the WorldCraft Fabric JAR to `mods`. Use one Terrain Diffusion JAR for your inference device. Terrain Diffusion downloads and validates roughly 2.3 GB of model assets on first launch, then builds its own optimized model cache.
2. For the included alpine landscape, open **Create New World** and set ReTerraForged's **World Generation** switch to **Vanilla** before importing the pack. Under **More → Data Packs**, copy in and enable `worldcraft-alpine-bridge-v1.zip`. Pick **WorldCraft Alpine Bridge** on the **World** tab. The pack includes ReTerraForged's world settings and WorldCraft's cliffs, snow, scree, and custom trees.
3. To use your own ReTerraForged preset instead, enable `worldcraft-bridge-v1.zip` alongside that preset. This small add-on only opts the preset into elevation blending. Enable one WorldCraft datapack per new world.
4. New regions may take significant time to generate on CPU. Terrain Diffusion's CPU build automatically selects available CPU or CoreML inference. WorldCraft caches up to 128 elevation tiles per Terrain Diffusion release variant under `worldcraft-models/bridge-coarse-v1`.

On a dedicated server, put the alpine bridge ZIP in `world/datapacks` before first boot and set `level-type=worldcraft:alpine_bridge` in `server.properties`. Keep the datapacks and inference configuration fixed for a save. Existing Alpine v1 worlds can continue using alpha.1. With alpha.2 and the CPU build of Terrain Diffusion installed, retain the original `worldcraft-alpine-v1.zip` and `worldcraft-models` folder to keep the prior relief recipe. Switching an explored world to the bridge can produce chunk borders.

### Rendering and rivers

With Distant Horizons **3.4.0**, start with the **Pre-existing Only** chunk generator mode so it renders terrain the game has generated. Distant Horizons' native distant generation and SeedGen require separate agreement tests against actual bridge chunks. The alpine climate setting is 5,200 blocks, with boundaries shaped by climate, rivers, and elevation. Long uninterrupted views depend on location.

The bridge leaves ReTerraForged's biome and decoration pipeline in place. Streams Reflowing, third-party biome packs, the DirectML and CUDA inference builds, and Voxy require their own runtime tests. The alpha remains pinned to Fabric 1.21.11.

## Build and verify

Requires JDK 21 and Python 3 for preparing build inputs. The mod does not require Python during play.

```sh
python3 scripts/prepare.py
./gradlew build
./gradlew terrainCheck -PmodelDirectory=/path/to/worldcraft-models
```

Build outputs are under `build/libs/` and the three generated datapacks are under `build/`. The Gradle checks cover region joins, negative coordinates, cache eviction and recovery. Pass a model directory to check legacy coarse inference, elevation shaping, and seed repeatability. The original Terrain Diffusion mod supplies the runtime for actual bridge-world tests.

## Release plan

| Milestone | Acceptance test |
| --- | --- |
| 1. Fabric prototype | Generate and re-open a real 1.21.11 world. Verify the AI changed elevation before the river pass, negative-coordinate tile seams agree, and custom details generate. Record cold inference and warm chunk costs. |
| 2. Watersheds and landmarks | Route downhill from high ground to an ocean or lake. Test tributary joins, water levels and tile crossings. Add waterfalls and selected cave entrances with multiple shape and flow checks. |
| 3. Art and scale | Tune exposed stone, snow pockets, talus, stream banks and clustered trees. Compare blind seeds at walking height and 128-chunk distance. Measure the contiguous biome spans and add custom biomes after measuring the defaults. |
| 4. Compatibility and load | Test separate Sodium/Iris/Distant Horizons and Sodium/Iris/Voxy clients. Compare native distant generation to real chunks, add SeedGen only after agreement, and test Biomes O' Plenty and other packs one at a time. Benchmark exploration and pregeneration on representative CPUs and GPUs. |
| 5. Release builds | Port the tested generator to 26.x supported point releases and evaluate 1.21.1 separately. Preserve versioned generation for existing Alpine worlds. Ship pinned dependencies, notices, build artifacts, a repeatable showcase seed and test results. |

See [third-party notices](THIRD_PARTY_NOTICES.md).
