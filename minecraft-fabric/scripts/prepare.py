#!/usr/bin/env python3
"""Fetch pinned build inputs and create the opt-in Alpine world datapack."""
import hashlib
import json
import pathlib
import sys
import tempfile
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEPS = ROOT / "dependencies"
RTF = "https://github.com/Vladeezyy/reterraforged/releases/download/v0.0.35-1.21.11/"
RTF_JAR = "reterraforged-0.0.35-fabric-1.21.11.jar"
TD = "https://github.com/xandergos/terrain-diffusion-mc/releases/download/v2.2.0/"
TD_JAR = "terrain-diffusion-mc-2.2.0-cpu+1.21.11.jar"
WORLD_TOP = 576
WORLD_DEPTH = 64


def fetch(name, url, digest):
    DEPS.mkdir(exist_ok=True)
    target = DEPS / name
    if not target.exists():
        request = urllib.request.Request(url, headers={"User-Agent": "WorldCraft-Fabric-build"})
        temporary = None
        try:
            hash_ = hashlib.sha256()
            with tempfile.NamedTemporaryFile(dir=DEPS, delete=False) as download:
                temporary = pathlib.Path(download.name)
                with urllib.request.urlopen(request, timeout=60) as response:
                    while piece := response.read(1024 * 1024):
                        hash_.update(piece)
                        download.write(piece)
            if hash_.hexdigest() != digest:
                raise ValueError(f"{name} checksum differs from the pinned file")
            temporary.replace(target)
        finally:
            if temporary is not None:
                temporary.unlink(missing_ok=True)
    with target.open('rb') as existing:
        if hashlib.file_digest(existing, 'sha256').hexdigest() != digest:
            raise ValueError(f"Remove {target} and fetch a clean copy")
    return target


def block(name):
    return {"type": "minecraft:block", "result_state": {"Name": f"minecraft:{name}"}}


def when(test, rule):
    return {"type": "minecraft:condition", "if_true": test, "then_run": rule}


def sequence(*rules):
    return {"type": "minecraft:sequence", "sequence": rules}


def over(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": y},
            "surface_depth_multiplier": 0, "add_stone_depth": False}


def patches(key, threshold):
    return {"type": "minecraft:noise_threshold", "noise": f"minecraft:{key}",
            "min_threshold": threshold, "max_threshold": 2.0}


def cliff_palette():
    top = {"type": "minecraft:stone_depth", "offset": 0, "add_surface_depth": False,
           "secondary_depth_range": 0, "surface_type": "floor"}
    mantle = {**top, "offset": 2}
    exposed = sequence(
        when(patches("surface_secondary", 0.29), block("cobblestone")),
        when(patches("surface", 0.03), block("andesite")),
        when(patches("calcite", 0.46), block("calcite")),
        when(patches("gravel", 0.46), block("gravel")),
        block("stone"),
    )
    return when({"type": "minecraft:above_preliminary_surface"}, sequence(
        when(over(198), when({"type": "minecraft:steep"}, when(mantle, exposed))),
        when(over(254), when(top, sequence(
            when(patches("powder_snow", 0.50), block("stone")),
            when(patches("surface", -0.22), block("snow_block")),
        ))),
    ))


def extend_vertical_limits(value):
    if isinstance(value, dict):
        if value.get("type") == "minecraft:find_top_surface" and value.get("upper_bound") == 320:
            value["upper_bound"] = WORLD_TOP
        if value.get("input") == "minecraft:y" and value.get("max_exclusive") == 321:
            value["max_exclusive"] = WORLD_TOP + 1
        for subvalue in value.values():
            extend_vertical_limits(subvalue)
    elif isinstance(value, list):
        for subvalue in value:
            extend_vertical_limits(subvalue)


def tree_entries(entries):
    for feature in ("alpine_tree_v2", "alpine_scree"):
        entries[f"data/worldcraft/worldgen/configured_feature/{feature}.json"] = {
            "type": f"worldcraft:{feature}", "config": {}}
        entries[f"data/worldcraft/worldgen/placed_feature/{feature}.json"] = {
            "feature": f"worldcraft:{feature}", "placement": []}
    entries["data/worldcraft/reterraforged/worldgen/noise/tree_catalog_v2.json"] = 1.0
    tree_biomes = [f"minecraft:{name}" for name in (
        "grove", "meadow", "taiga", "snowy_taiga", "old_growth_spruce_taiga", "old_growth_pine_taiga",
        "forest", "birch_forest", "old_growth_birch_forest", "windswept_forest", "windswept_hills",
        "snowy_slopes", "cherry_grove", "dark_forest", "swamp",
    )]
    entries["data/worldcraft/forge/biome_modifier/alpine_trees_v2.json"] = {
        "type": "reterraforged:add", "step": "vegetal_decoration", "order": "prepend",
        "biomes": {"behavior": "whitelist", "biomes": tree_biomes}, "features": "worldcraft:alpine_tree_v2"}


def write_pack(source, target, bridge=False, trees=False):
    with zipfile.ZipFile(source) as original:
        files = {item.filename: original.read(item) for item in original.infolist()
                 if not item.is_dir() and "/neoforge/" not in item.filename}
    entries = {name: json.loads(contents) for name, contents in files.items()}
    name = "WorldCraft Alpine Bridge" if bridge else "WorldCraft Alpine v1"
    entries["pack.mcmeta"]["pack"]["description"] = f"{name} | ReTerraForged + Terrain Diffusion"
    preset = entries["data/reterraforged/reterraforged/worldgen/preset/preset.json"]
    preset["world"]["properties"].update(worldHeight=WORLD_TOP, spawnType="ISLANDS")
    preset["world"]["continent"]["continentScale"] = 8900
    preset["terrain"]["general"].update(globalHorizontalScale=1.5, terrainRegionSize=2800)
    preset["terrain"]["mountains"].update(horizontalScale=1.65, verticalScale=1.30)
    preset["climate"]["biomeShape"].update(biomeSize=2000, biomeWarpScale=500,
                                          biomeWarpStrength=245, macroNoiseSize=18)
    preset["rivers"]["mainRivers"].update(bankWidth=38, bedWidth=15, bedDepth=7)
    preset["rivers"]["branchRivers"].update(bankWidth=22, bedWidth=8, bedDepth=5)

    overworld = entries["data/minecraft/dimension_type/overworld.json"]
    overworld.update(height=WORLD_TOP + WORLD_DEPTH, logical_height=WORLD_TOP + WORLD_DEPTH)
    overworld["attributes"]["minecraft:visual/cloud_height"] = 488.0
    settings = entries["data/minecraft/worldgen/noise_settings/overworld.json"]
    settings["noise"]["height"] = WORLD_TOP + WORLD_DEPTH
    settings["surface_rule"]["sequence"].insert(0, cliff_palette())
    depth = entries["data/minecraft/worldgen/density_function/overworld/depth.json"]["argument1"]
    depth.update(to_y=WORLD_TOP, to_value=1.0 - WORLD_TOP / 128.0)
    for path, entry in entries.items():
        if "/density_function/" in path or "/noise_settings/" in path:
            extend_vertical_limits(entry)

    marker = "terrain_diffusion_v1" if bridge else "alpine_v1"
    entries[f"data/worldcraft/reterraforged/worldgen/noise/{marker}.json"] = 1.0
    if bridge:
        entries["data/worldcraft/reterraforged/worldgen/noise/alpine_style_v1.json"] = 1.0
    entries["data/worldcraft/worldgen/configured_feature/alpine_detail.json"] = {
        "type": "worldcraft:alpine_detail", "config": {}}
    entries["data/worldcraft/worldgen/placed_feature/alpine_detail.json"] = {
        "feature": "worldcraft:alpine_detail", "placement": []}
    alpine_biomes = [
        "minecraft:grove", "minecraft:meadow", "minecraft:taiga", "minecraft:snowy_taiga",
        "minecraft:old_growth_spruce_taiga", "minecraft:old_growth_pine_taiga",
        "minecraft:forest", "minecraft:windswept_forest", "minecraft:windswept_hills",
        "minecraft:windswept_gravelly_hills", "minecraft:stony_peaks", "minecraft:jagged_peaks",
        "minecraft:frozen_peaks", "minecraft:snowy_slopes", "minecraft:cherry_grove",
    ]
    entries["data/worldcraft/forge/biome_modifier/alpine_detail.json"] = {
        "type": "reterraforged:add", "step": "vegetal_decoration", "order": "prepend",
        "biomes": {"behavior": "whitelist", "biomes": alpine_biomes},
        "features": "worldcraft:alpine_scree" if trees else "worldcraft:alpine_detail"}
    if trees:
        tree_entries(entries)
    world_preset = "alpine_bridge" if bridge else "alpine"
    entries["data/minecraft/tags/worldgen/world_preset/normal.json"] = {
        "replace": False, "values": [f"worldcraft:{world_preset}"]}
    entries[f"data/worldcraft/worldgen/world_preset/{world_preset}.json"] = {
        "dimensions": {
            "minecraft:overworld": {"type": "minecraft:overworld", "generator": {
                "type": "minecraft:noise", "settings": "minecraft:overworld", "biome_source": {
                    "type": "minecraft:multi_noise", "preset": "minecraft:overworld"}}},
            "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
                "type": "minecraft:noise", "settings": "minecraft:nether", "biome_source": {
                    "type": "minecraft:multi_noise", "preset": "minecraft:nether"}}},
            "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
                "type": "minecraft:noise", "settings": "minecraft:end",
                "biome_source": {"type": "minecraft:the_end"}}},
        }}
    target.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as out:
        for name, data in sorted(entries.items()):
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            out.writestr(info, json.dumps(data, indent=2) + "\n", zipfile.ZIP_DEFLATED)
        for path in sorted((ROOT / "licenses").glob("ReTerraForged-*.txt")):
            out.write(path, f"licenses/{path.name}")


def overlay_metadata(source, description):
    # Copy the pack format metadata from the pinned RTF release, without overriding its registries.
    with zipfile.ZipFile(source) as preset:
        metadata = json.loads(preset.read("pack.mcmeta"))
    metadata["pack"]["description"] = description
    return metadata


def write_bridge_overlay(source, target):
    metadata = overlay_metadata(source, "WorldCraft Terrain Diffusion bridge for ReTerraForged presets")
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta", json.dumps(metadata, indent=2) + "\n")
        pack.writestr("data/worldcraft/reterraforged/worldgen/noise/terrain_diffusion_v1.json", "1.0\n")


def write_tree_overlay(source, target):
    entries = {"pack.mcmeta": overlay_metadata(source, "WorldCraft tree catalog for ReTerraForged presets")}
    tree_entries(entries)
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as pack:
        for name, value in entries.items():
            pack.writestr(name, json.dumps(value, indent=2) + "\n")


def write_settings_overlay(source, directory):
    settings_path = directory / "data/worldcraft/reterraforged/worldgen/noise/bridge_settings.json"
    settings_path.parent.mkdir(parents=True, exist_ok=True)
    (directory / "pack.mcmeta").write_text(json.dumps(
        overlay_metadata(source, "Editable WorldCraft bridge settings"), indent=2) + "\n")
    if not settings_path.exists():
        settings = {
            "type": "worldcraft:bridge_settings", "blocks_per_sample": 128,
            "mountain_blend": 0.58, "lowland_blend": 0.28, "vertical_scale": 1.0,
            "coast_buffer": 5, "coast_fade": 36, "biome_region_size": -1,
            "preserve_generator_spawn": True, "tree_density": 0.65,
            "tree_min_height": 3, "tree_max_height": 25,
        }
        settings_path.write_text(json.dumps(settings, indent=2) + "\n")


if __name__ == "__main__":
    fetch(RTF_JAR, RTF + RTF_JAR, "40c78344ac0a2ffcac5b9710f30c952c6036fa994694fc78eee0dc16964170aa")
    preset_zip = fetch("rtf-preset.zip", RTF + "reterraforged-preset-1.21.11.zip",
                       "5b490207c292186fbdef1c17996f9537278ed08ab5512293daa523229cdd5f6b")
    fetch(TD_JAR, TD + TD_JAR.replace("+", "%2B"),
          "953e5c461fb952bdc9e0f0a98ed17534bd2d090da31e7c42e17182636c6f97eb")
    output = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "build/worldcraft-alpine-v1.zip"
    write_pack(preset_zip, output)
    write_pack(preset_zip, output.with_name("worldcraft-alpine-bridge-v1.zip"), bridge=True)
    write_pack(preset_zip, output.with_name("worldcraft-alpine-bridge-v2.zip"), bridge=True, trees=True)
    write_bridge_overlay(preset_zip, output.with_name("worldcraft-bridge-v1.zip"))
    write_tree_overlay(preset_zip, output.with_name("worldcraft-tree-catalog-v2.zip"))
    write_settings_overlay(preset_zip, output.with_name("worldcraft-bridge-settings"))
    print(output)
