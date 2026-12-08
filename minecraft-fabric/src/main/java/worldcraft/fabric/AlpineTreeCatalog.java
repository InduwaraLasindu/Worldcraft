package worldcraft.fabric;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

final class AlpineTreeCatalog {
    private static final int[] HEIGHTS = {3, 6, 9, 13, 17, 21, 25};
    static final List<Variant> VARIANTS = Arrays.stream(Species.values())
            .flatMap(species -> Arrays.stream(HEIGHTS).mapToObj(height -> new Variant(species, height)))
            .toList();

    private AlpineTreeCatalog() {}

    enum Species {
        FIR(Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, 0.20, 0.35),
        WIND_PINE(Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, 0.22, 0.56),
        BIRCH(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 0.19, 0.55),
        ASPEN(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 0.14, 0.41),
        OAK(Blocks.OAK_LOG, Blocks.OAK_LEAVES, 0.29, 0.48),
        DARK_OAK(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, 0.31, 0.53),
        CHERRY(Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 0.32, 0.61),
        WILLOW(Blocks.OAK_LOG, Blocks.MANGROVE_LEAVES, 0.31, 0.54);

        final BlockState trunk;
        final BlockState foliage;
        final double width;
        final double crownStart;

        Species(Block trunk, Block foliage, double width, double crownStart) {
            this.trunk = trunk.defaultBlockState();
            this.foliage = foliage.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            this.width = width;
            this.crownStart = crownStart;
        }
    }

    record Variant(Species species, int height) {
        Map<BlockPos, BlockState> blocks(BlockPos base, RandomSource random) {
            Map<BlockPos, BlockState> tree = new LinkedHashMap<>();
            int crownBase = Math.max(1, (int) (height * species.crownStart));
            int width = Math.clamp((int) Math.round(height * species.width), 1, 6);
            boolean bends = species == Species.WIND_PINE || species == Species.WILLOW;
            boolean hasFork = species == Species.ASPEN || species == Species.CHERRY || species == Species.OAK;
            int direction = random.nextBoolean() ? 1 : -1;
            int bend = bends && height >= 9 ? direction : 0;

            for (int y = 0; y < height; y++) {
                int shift = y >= crownBase ? bend : 0;
                tree.put(base.offset(shift, y, 0), species.trunk);
                if (y == crownBase && bend != 0) {
                    tree.put(base.above(y), species.trunk);
                }
                if (species == Species.DARK_OAK && height >= 13 && y < crownBase) {
                    tree.put(base.offset(1, y, 0), species.trunk);
                    tree.put(base.offset(0, y, 1), species.trunk);
                    tree.put(base.offset(1, y, 1), species.trunk);
                }
            }
            if (hasFork && width >= 2) {
                int branchHeight = crownBase + 1;
                for (int step = 1; step <= width / 2; step++) {
                    tree.put(base.offset(direction * step, branchHeight + step - 1, 0), species.trunk);
                    if (step > 1) {
                        tree.put(base.offset(direction * (step - 1), branchHeight + step - 1, 0), species.trunk);
                    }
                }
            }

            for (int y = crownBase; y <= height; y++) {
                double t = (y - crownBase) / (double) (height - crownBase);
                int radius = radius(width, t, y - crownBase);
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        int distance = dx * dx + dz * dz;
                        if (distance > radius * radius + 1 || distance == radius * radius && random.nextInt(4) == 0) {
                            continue;
                        }
                        tree.putIfAbsent(base.offset(bend + dx, y, dz), species.foliage);
                        if (species == Species.WILLOW && y == crownBase && distance >= radius * radius - 2) {
                            for (int length = 1, limit = random.nextInt(Math.min(4, crownBase)); length <= limit; length++) {
                                tree.putIfAbsent(base.offset(bend + dx, y - length, dz), species.foliage);
                            }
                        }
                    }
                }
            }
            return tree;
        }

        private int radius(int width, double level, int layer) {
            double profile = switch (species) {
                case FIR -> (1.0 - level) * (layer % 3 == 1 ? 0.68 : 1.0);
                case WIND_PINE -> Math.sin(Math.PI * Math.pow(level, 0.66)) * (layer % 2 == 0 ? 1.0 : 0.72);
                case BIRCH -> Math.sin(Math.PI * level) * 0.8 + 0.13;
                case ASPEN -> 0.6 + 0.35 * Math.sin(Math.PI * level);
                case OAK -> Math.sqrt(Math.max(0.0, 1.0 - Math.pow(level * 2.0 - 1.0, 2)));
                case DARK_OAK -> 0.92 - Math.pow(level, 3.0) * 0.64;
                case CHERRY -> 1.0 - 0.8 * Math.pow(level, 1.7);
                case WILLOW -> 1.0 - 0.9 * Math.pow(level, 1.2);
            };
            return (int) Math.round(profile * width);
        }
    }
}
