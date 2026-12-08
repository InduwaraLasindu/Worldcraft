package worldcraft.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class AlpineDetailFeature extends Feature<NoneFeatureConfiguration> {
    private static final BlockState[] ROCKS = {
        Blocks.STONE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(),
        Blocks.COBBLESTONE.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
        Blocks.MOSSY_COBBLESTONE.defaultBlockState()
    };
    private static final BlockState LOG = Blocks.SPRUCE_LOG.defaultBlockState();
    private static final BlockState LEAVES = Blocks.SPRUCE_LEAVES.defaultBlockState()
            .setValue(LeavesBlock.PERSISTENT, true);

    private static final BlockState BLOSSOM_LOG = Blocks.CHERRY_LOG.defaultBlockState();
    private static final BlockState BLOSSOM_LEAVES = Blocks.CHERRY_LEAVES.defaultBlockState()
            .setValue(LeavesBlock.PERSISTENT, true);
    private final boolean trees;

    AlpineDetailFeature() {
        this(true);
    }

    AlpineDetailFeature(boolean trees) {
        super(NoneFeatureConfiguration.CODEC);
        this.trees = trees;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int baseX = context.origin().getX() & ~15;
        int baseZ = context.origin().getZ() & ~15;

        boolean placed = false;
        for (int attempt = 0; attempt < 5; attempt++) {
            int x = baseX + 3 + random.nextInt(10);
            int z = baseZ + 3 + random.nextInt(10);
            int y = ground(level, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            BlockState substrate = level.getBlockState(pos);
            if (y < 83 || !level.getFluidState(pos).isEmpty() || !level.isEmptyBlock(pos.above())) {
                continue;
            }

            int slope = Math.abs(ground(level, x - 2, z) - ground(level, x + 2, z))
                    + Math.abs(ground(level, x, z - 2) - ground(level, x, z + 2));
            boolean blossom = attempt == 0 && level.getBiome(pos).is(Biomes.CHERRY_GROVE);
            if (trees && attempt == 0 && y < (blossom ? 310 : 232) && slope <= 5 && substrate.is(BlockTags.DIRT)
                    && random.nextFloat() < 0.52f) {
                placed |= blossom ? growBlossom(level, pos.above(), random) : growPine(level, pos.above(), random);
            } else if (slope <= 13 && (substrate.is(BlockTags.DIRT) || substrate.is(Blocks.STONE)
                    || substrate.is(Blocks.ANDESITE) || substrate.is(Blocks.COBBLESTONE)
                    || substrate.is(Blocks.GRAVEL) || substrate.is(Blocks.SNOW_BLOCK))
                    && random.nextFloat() < (y > 144 || slope > 4 ? 0.68f : 0.16f)) {
                placed |= placeScree(level, pos, random);
            }
        }
        return placed;
    }

    private static int ground(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }

    private static boolean placeScree(WorldGenLevel level, BlockPos center, RandomSource random) {
        int radius = random.nextFloat() < 0.24f ? 2 : 1;
        boolean placed = false;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int distance = dx * dx + dz * dz;
                if (distance > radius * radius || (distance > 0 && random.nextFloat() < 0.23f)) {
                    continue;
                }
                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                int groundY = ground(level, x, z);
                if (Math.abs(groundY - center.getY()) > 2) {
                    continue;
                }
                BlockPos target = new BlockPos(x, groundY + 1, z);
                if (level.isEmptyBlock(target)) {
                    BlockState material = ROCKS[random.nextInt(center.getY() < 166 ? ROCKS.length : ROCKS.length - 1)];
                    placed |= level.setBlock(target, material, 2);
                    if (radius == 2 && distance == 0 && level.isEmptyBlock(target.above())) {
                        level.setBlock(target.above(), ROCKS[random.nextInt(3)], 2);
                    }
                }
            }
        }
        return placed;
    }

    private static boolean growBlossom(WorldGenLevel level, BlockPos base, RandomSource random) {
        int height = 5 + random.nextInt(3);
        if (!canGrow(level, base, height + 2)) {
            return false;
        }
        for (int y = 0; y < height; y++) {
            level.setBlock(base.above(y), BLOSSOM_LOG, 2);
        }
        int xDirection = random.nextBoolean() ? 1 : -1;
        level.setBlock(base.offset(xDirection, height - 2, 0), BLOSSOM_LOG, 2);
        for (int y = height - 3; y <= height + 1; y++) {
            int radius = y == height + 1 ? 1 : y == height - 3 ? 2 : 3;
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (dx * dx + dz * dz > radius * radius + random.nextInt(2)) {
                        continue;
                    }
                    BlockPos leaf = base.offset(dx, y, dz);
                    if (level.isEmptyBlock(leaf)) {
                        level.setBlock(leaf, BLOSSOM_LEAVES, 2);
                    }
                }
            }
        }
        return true;
    }

    private static boolean canGrow(WorldGenLevel level, BlockPos base, int height) {
        if (base.getY() + height + 1 >= level.getMaxY()) {
            return false;
        }
        for (int y = 0; y <= height; y++) {
            if (!level.isEmptyBlock(base.above(y))) {
                return false;
            }
        }
        return true;
    }

    private static boolean growPine(WorldGenLevel level, BlockPos base, RandomSource random) {
        int shape = random.nextInt(3);
        int height = switch (shape) {
            case 0 -> 7 + random.nextInt(3);
            case 1 -> 10 + random.nextInt(5);
            default -> 13 + random.nextInt(5);
        };
        int leanX = shape == 0 ? random.nextInt(3) - 1 : 0;
        int leanZ = shape == 0 ? random.nextInt(3) - 1 : 0;
        int crownStart = height / 3;

        if (!canGrow(level, base, height)) {
            return false;
        }
        for (int y = 0; y < height; y++) {
            level.setBlock(base.above(y), LOG, 2);
        }
        for (int y = crownStart; y <= height; y++) {
            int radius = y >= height - 1 ? height - y : 1 + ((height - y) % 3 == 0 ? 1 : 0);
            if (shape == 2 && y < height - 4 && (y & 1) == 0) {
                radius = 3;
            }
            int shiftX = y < height / 2 || radius == 3 ? 0 : leanX;
            int shiftZ = y < height / 2 || radius == 3 ? 0 : leanZ;
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (dx * dx + dz * dz <= radius * radius + 1
                            && (Math.abs(dx) + Math.abs(dz) < radius || random.nextFloat() > 0.14f)) {
                        BlockPos leaf = base.offset(dx + shiftX, y, dz + shiftZ);
                        if (level.isEmptyBlock(leaf)) {
                            level.setBlock(leaf, LEAVES, 2);
                        }
                    }
                }
            }
        }
        return true;
    }
}
