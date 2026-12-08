# WorldCraft Alpine for Fabric

**Prototype 0.1.0-alpha.1 · Minecraft Java 1.21.11 · Java 21**

WorldCraft Alpine combines Terrain Diffusion's 22.5 MB coarse model with ReTerraForged: From the Ashes 0.0.35. It uses ReTerraForged's Overworld generator, river networks, lakes, climate and trees. WorldCraft blends learned regional relief into the terrain before ReTerraForged carves its waterways, enlarges the biome regions, and adds lithology, scree and three spruce silhouettes and spreading cherry crowns. The release target is a physically coherent, lightly fantastical landscape that feels composed from ground level and across a 128-chunk view.

## Play a new world

1. Install Fabric Loader 0.18.6 or newer for Minecraft **1.21.11**, Fabric API for the same game version, and ReTerraForged: From the Ashes **0.0.35** for Fabric.
2. Put the WorldCraft Fabric JAR in the instance's `mods` folder. The JAR includes the CPU inference runtime. If supplied, copy the `worldcraft-models` folder to the instance root. Otherwise WorldCraft downloads and verifies the pinned Terrain Diffusion checkpoint on first use.
3. Open **Create New World**. If ReTerraForged applied its own default preset automatically, set its **World Generation** switch to **Vanilla** before adding the Alpine pack. Under **More → Data Packs**, open the pack folder and copy in `worldcraft-alpine-v1.zip`. Enable that datapack, and choose **WorldCraft Alpine** in the **World** tab.
4. Use seed `231981` to reproduce the first server smoke test. Starting chunks may pause while the CPU generates the first regional tile. Unexplored regions can trigger another tile bake. Inferred tiles are reused across launches and the disk cache holds up to 128 tiles. Do not add or remove the Alpine datapack in a world you already play.

On a dedicated server, put the Alpine ZIP in `world/datapacks` before first boot and set `level-type=worldcraft:alpine` in `server.properties`. Use the same versions of Fabric API, ReTerraForged and WorldCraft. A standard seed is sufficient to regenerate this prototype on the same inference backend and generator version.

### Rendering and rivers

Sodium, Iris, Distant Horizons and Voxy are optional. The versions selected for the compatibility checks are Sodium 0.8.12, Iris 1.10.8, Distant Horizons 3.4.0 and Voxy 0.2.16-beta, all for 1.21.11. Test Distant Horizons and Voxy separately. Use generated chunks as the initial source for distant rendering. Distant Horizons' native distant generator and SeedGen require separate agreement tests against actual WorldCraft chunks. The render distance goal is 128 chunks (2,048 blocks in each direction). Region spacing is 5,200 blocks and the actual biome boundary still follows climate, rivers and elevation. Long uninterrupted views depend on location.

This prototype uses ReTerraForged's rivers and lakes. Natural waterfalls with routed cave passages are release work. Compatibility with Streams Reflowing and third-party biome packs requires pairwise tests. The current decoration runs in selected vanilla biomes with vanilla blocks.

## Build and verify

Requires JDK 21 and Python 3 for preparing build inputs. The mod does not require Python during play.

```sh
python3 scripts/prepare.py
./gradlew build
./gradlew terrainCheck -PmodelDirectory=/path/to/worldcraft-models
```

Build outputs are under `build/libs/`, and the opt-in pack is `build/worldcraft-alpine-v1.zip`. The Gradle check verifies region joins, cache eviction, on-disk reuse and corrupt-cache recovery. Pass a model directory to also exercise pinned-model inference, elevation shaping and seed repeatability. The standalone desktop project and its saved worlds use their own generator.

## Release plan

| Milestone | Acceptance test |
| --- | --- |
| 1. Fabric prototype | Generate and re-open a real 1.21.11 world. Verify the AI changed elevation before the river pass, negative-coordinate tile seams agree, and custom details generate. Record cold inference and warm chunk costs. |
| 2. Watersheds and landmarks | Route downhill from high ground to an ocean or lake. Test tributary joins, water levels and tile crossings. Add waterfalls and selected cave entrances with multiple shape and flow checks. |
| 3. Art and scale | Tune exposed stone, snow pockets, talus, stream banks and clustered trees. Compare blind seeds at walking height and 128-chunk distance. Measure the contiguous biome spans and add custom biomes after measuring the defaults. |
| 4. Compatibility and load | Test separate Sodium/Iris/Distant Horizons and Sodium/Iris/Voxy clients. Compare native distant generation to real chunks, add SeedGen only after agreement, and test Biomes O' Plenty and other packs one at a time. Benchmark exploration and pregeneration on representative CPUs and GPUs. |
| 5. Release builds | Port the tested generator to 26.x supported point releases and evaluate 1.21.1 separately. Preserve versioned generation for existing Alpine worlds. Ship pinned dependencies, notices, build artifacts, a repeatable showcase seed and test results. |

See [third-party notices](THIRD_PARTY_NOTICES.md).
