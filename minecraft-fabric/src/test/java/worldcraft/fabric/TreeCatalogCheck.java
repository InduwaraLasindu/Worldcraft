package worldcraft.fabric;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

public final class TreeCatalogCheck {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Set<Map<BlockPos, BlockState>> silhouettes = new HashSet<>();
        Set<Integer> heights = new HashSet<>();
        BlockPos origin = new BlockPos(7, 120, 7);
        for (var variant : AlpineTreeCatalog.VARIANTS) {
            var tree = variant.blocks(origin, RandomSource.create(321L));
            if (!silhouettes.add(tree) || !tree.containsKey(origin)
                    || tree.keySet().stream().anyMatch(pos -> pos.getX() >> 4 != 0 || pos.getZ() >> 4 != 0)) {
                throw new AssertionError("Duplicate, unrooted or out-of-chunk tree: " + variant);
            }
            heights.add(variant.height());
        }
        if (silhouettes.size() != 56 || heights.size() != 7) {
            throw new AssertionError("Expected 56 distinct trees in seven size classes");
        }
        System.out.println("Verified 56 deterministic tree geometries in seven size classes");
    }
}
