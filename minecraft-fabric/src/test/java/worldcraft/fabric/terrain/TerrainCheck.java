package worldcraft.fabric.terrain;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs without an interactive Minecraft client. Supply a model directory to exercise real inference. */
public final class TerrainCheck {
    private TerrainCheck() {}

    public static void main(String[] args) throws Exception {
        checkRegionalSampling();
        checkBridgeSampling();
        checkPersistentCache();
        if (args.length > 0) {
            checkRealModel(Path.of(args[0]));
        }
    }

    private static void checkRegionalSampling() {
        AtomicInteger tiles = new AtomicInteger();
        LearnedRelief relief = new LearnedRelief(1, (seed, x, z) -> {
            float[] data = new float[CoarseDiffusion.SIDE * CoarseDiffusion.SIDE];
            Arrays.fill(data, (float) (x * 0.012 + z * 0.018));
            tiles.incrementAndGet();
            return data;
        });

        require(relief.elevation(0, 0) == 0.0, "origin should use the center tile");
        require(relief.elevation(512, 512) == 0.0 && tiles.get() == 1,
                "nearby columns should reuse the same generated tile");

        for (int edge : new int[]{-9216, -3072, 3072, 9216}) {
            require(Math.abs(relief.elevation(edge - 0.25f, edge - 0.25f)
                    - relief.elevation(edge + 0.25f, edge + 0.25f)) < 0.00002,
                    "region borders must be continuous, including negative coordinates");
        }

        double original = relief.elevation(0, 0);
        for (int index = 2; index < 85; index++) {
            relief.elevation(index * 6144.0f, 0);
        }
        int before = tiles.get();
        require(relief.elevation(0, 0) == original && tiles.get() == before + 1,
                "an evicted tile must regenerate deterministically");
        System.out.println("Regional sampling and bounded eviction passed");
    }

    private static void checkBridgeSampling() {
        long seed = (1L << 32) + 231981;
        int scale = BridgeSettings.DEFAULT.blocksPerSample();
        LearnedRelief bridge = new LearnedRelief(seed, scale, 0, (requestedSeed, x, z) -> {
            require(requestedSeed == seed, "bridge lost high seed bits");
            int side = CoarseDiffusion.SIDE;
            float[] region = new float[side * side];
            for (int row = 0; row < side; row++) {
                for (int column = 0; column < side; column++) {
                    region[row * side + column] = (x + column) - 2 * (z + row);
                }
            }
            return region;
        });
        for (int x : new int[]{-6145, -6144, -6143, -1, 0, 1, 6143, 6144, 6145}) {
            for (int z : new int[]{-6145, -1, 0, 6144}) {
                require(Math.abs(bridge.elevation(x, z) - (x - 2 * z) / (double) scale) < 0.000001,
                        "bridge swapped axes or introduced a seam across a tile join");
            }
        }
        System.out.println("Bridge sampling preserved the 64-bit seed and coordinates across tile boundaries");
    }

    private static void checkPersistentCache() throws Exception {
        Path directory = Files.createTempDirectory("worldcraft-tile-check");
        try {
            float[] fake = new float[CoarseDiffusion.SIDE * CoarseDiffusion.SIDE];
            Arrays.fill(fake, 1.25f);
            new RegionTileStore(directory).get(7L, -48L, 0L, (seed, x, z) -> fake);
            float[] stored = new RegionTileStore(directory).get(7L, -48L, 0L, (seed, x, z) -> {
                throw new AssertionError("a valid persisted tile should be reused after reopening");
            });
            require(Arrays.equals(stored, fake), "cache changed the inferred sample");
            Files.write(directory.resolve("r-7_-48_0.tile"), new byte[]{0});
            float[] rebuilt = new RegionTileStore(directory).get(7L, -48L, 0L, (seed, x, z) -> fake);
            require(Arrays.equals(rebuilt, fake), "corrupt cache did not regenerate");
            System.out.println("Persistent regional cache and corrupt-tile recovery passed");
        } finally {
            try (var files = Files.list(directory)) {
                for (Path file : files.toList()) {
                    Files.deleteIfExists(file);
                }
            }
            Files.delete(directory);
        }
    }

    private static void checkRealModel(Path folder) throws Exception {
        try (CoarseDiffusion model = new CoarseDiffusion(folder)) {
            float[] first = model.generate(231981, 0, 0);
            float[] different = model.generate(231982, 0, 0);
            require(Arrays.equals(first, model.generate(231981, 0, 0)), "real model changed for a fixed seed");
            require(!Arrays.equals(first, different), "real model ignored the seed");
            float min = first[0];
            float max = first[0];
            for (float value : first) {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
            require(max - min > 0.25f, "real model produced flat relief");
            AlpineRelief relief = new AlpineRelief(231981, 576, model);
            float shaped = relief.shape(156, 62, true, 0, 0);
            require(shaped > 156 && shaped < 552, "learned relief failed to augment an inland mountain");
            require(relief.shape(60, 62, false, 0, 0) == 60, "terrain shaping changed the sea floor");
            System.out.printf("Pinned Terrain Diffusion: deterministic, seed-sensitive, output %.3f to %.3f, mountain %.1f%n",
                    min, max, shaped);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
