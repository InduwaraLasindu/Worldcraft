package worldcraft.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import raccoonman.reterraforged.registries.RTFRegistries;
import worldcraft.fabric.AlpineTreeCatalog.Species;
import worldcraft.fabric.AlpineTreeCatalog.Variant;
import worldcraft.fabric.terrain.BridgeSettings;

final class AlpineTreeFeature extends Feature<NoneFeatureConfiguration> {
    AlpineTreeFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var random = context.random();
        var settings = BridgeSettings.read(level.registryAccess().lookupOrThrow(RTFRegistries.NOISE));
        if (random.nextFloat() >= settings.treeDensity()) {
            return false;
        }

        // Crowns are at most seven blocks off center. Keeping each tree in its source chunk
        // avoids neighbor-order dependencies and edits to chunks outside the decoration region.
        int x = (context.origin().getX() & ~15) + 7 + random.nextInt(2);
        int z = (context.origin().getZ() & ~15) + 7 + random.nextInt(2);
        var base = new BlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), z);
        if (!level.getBlockState(base.below()).is(BlockTags.DIRT) || !level.getFluidState(base).isEmpty()) {
            return false;
        }

        List<Species> palette = palette(level.getBiome(base));
        var variants = AlpineTreeCatalog.VARIANTS.stream()
                .filter(tree -> palette.contains(tree.species()) && tree.height() >= settings.treeMinHeight()
                        && tree.height() <= settings.treeMaxHeight()).toList();
        if (variants.isEmpty()) {
            return false;
        }
        Variant variant = variants.get(random.nextInt(variants.size()));
        if (base.getY() + variant.height() >= level.getMaxY()) {
            return false;
        }
        var blocks = variant.blocks(base, random);
        for (var block : blocks.entrySet()) {
            var position = block.getKey();
            var previous = level.getBlockState(position);
            if (block.getValue().is(BlockTags.LOGS) && !previous.isAir() && !previous.is(Blocks.SNOW)) {
                return false;
            }
        }
        boolean placed = false;
        for (var entry : blocks.entrySet()) {
            var position = entry.getKey();
            if (level.isEmptyBlock(position) || level.getBlockState(position).is(Blocks.SNOW)) {
                placed |= level.setBlock(position, entry.getValue(), 2);
            }
        }
        return placed;
    }

    private static List<Species> palette(Holder<Biome> biome) {
        if (biome.is(Biomes.CHERRY_GROVE)) {
            return List.of(Species.CHERRY, Species.ASPEN);
        }
        if (biome.is(Biomes.DARK_FOREST) || biome.is(Biomes.SWAMP)) {
            return List.of(Species.DARK_OAK, Species.WILLOW, Species.OAK);
        }
        if (biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)
                || biome.is(Biomes.MEADOW) || biome.is(Biomes.FOREST)) {
            return List.of(Species.BIRCH, Species.ASPEN, Species.OAK);
        }
        return List.of(Species.FIR, Species.WIND_PINE);
    }
}
