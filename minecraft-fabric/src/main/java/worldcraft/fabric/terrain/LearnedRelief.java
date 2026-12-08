package worldcraft.fabric.terrain;

import java.util.LinkedHashMap;

public final class LearnedRelief {
    private static final int STRIDE = 48;
    private static final int OVERLAP = CoarseDiffusion.SIDE - STRIDE;
    private static final int PIXEL_BLOCKS = 128;
    private static final int CACHE_SIZE = 64;
    private final long seed;
    private final int blocksPerPixel;
    private final double originOffset;
    private final TileSource source;
    private final LinkedHashMap<TilePosition, Tile> cache = new LinkedHashMap<>(CACHE_SIZE, 0.75f, true);
    private final ThreadLocal<Window> lastWindow = new ThreadLocal<>();

    public LearnedRelief(long seed, CoarseDiffusion model) {
        this(seed, model::region);
    }

    LearnedRelief(long seed, TileSource source) {
        this(seed, PIXEL_BLOCKS, STRIDE * 0.5, source);
    }

    LearnedRelief(long seed, int blocksPerPixel, double originOffset, TileSource source) {
        this.seed = seed;
        this.blocksPerPixel = blocksPerPixel;
        this.originOffset = originOffset;
        this.source = source;
    }

    public double elevation(float blockX, float blockZ) {
        double x = blockX / blocksPerPixel + originOffset;
        double z = blockZ / blocksPerPixel + originOffset;
        int ix = (int) Math.floor(x / STRIDE);
        int iz = (int) Math.floor(z / STRIDE);
        double localX = x - (long) ix * STRIDE;
        double localZ = z - (long) iz * STRIDE;
        boolean west = localX < OVERLAP - 1;
        boolean north = localZ < OVERLAP - 1;
        Window previous = lastWindow.get();
        Window window = previous;
        if (previous == null || !previous.matches(ix, iz, west, north)) {
            window = new Window(ix, iz, west, north, tile(ix, iz),
                    west ? tile(ix - 1, iz) : null,
                    north ? tile(ix, iz - 1) : null,
                    west && north ? tile(ix - 1, iz - 1) : null);
            lastWindow.set(window);
        }

        double xBlend = TerrainNoise.smooth(localX / (OVERLAP - 1));
        double zBlend = TerrainNoise.smooth(localZ / (OVERLAP - 1));
        double near = window.center().sample(localX, localZ);
        if (west) {
            near = TerrainNoise.lerp(window.west().sample(localX + STRIDE, localZ), near, xBlend);
        }
        if (!north) {
            return near;
        }
        double far = window.north().sample(localX, localZ + STRIDE);
        if (west) {
            far = TerrainNoise.lerp(window.northwest().sample(localX + STRIDE, localZ + STRIDE), far, xBlend);
        }
        return TerrainNoise.lerp(far, near, zBlend);
    }

    private synchronized Tile tile(int x, int z) {
        TilePosition position = new TilePosition(x, z);
        Tile tile = cache.get(position);
        if (tile != null) {
            return tile;
        }
        Tile generated = new Tile(source.generate(seed, (long) x * STRIDE, (long) z * STRIDE));
        cache.put(position, generated);
        if (cache.size() > CACHE_SIZE) {
            cache.pollFirstEntry();
        }
        return generated;
    }

    @FunctionalInterface
    interface TileSource {
        float[] generate(long seed, long x, long z);
    }

    private record TilePosition(int x, int z) {}

    private record Window(int x, int z, boolean overlapsWest, boolean overlapsNorth,
                          Tile center, Tile west, Tile north, Tile northwest) {
        boolean matches(int x, int z, boolean west, boolean north) {
            return this.x == x && this.z == z && overlapsWest == west && overlapsNorth == north;
        }
    }

    private record Tile(float[] values) {
        double sample(double x, double z) {
            int ix = Math.min((int) x, CoarseDiffusion.SIDE - 2);
            int iz = Math.min((int) z, CoarseDiffusion.SIDE - 2);
            int row = iz * CoarseDiffusion.SIDE + ix;
            double westEast = x - ix;
            return TerrainNoise.lerp(TerrainNoise.lerp(values[row], values[row + 1], westEast),
                    TerrainNoise.lerp(values[row + CoarseDiffusion.SIDE],
                            values[row + CoarseDiffusion.SIDE + 1], westEast), z - iz);
        }
    }
}
