package worldcraft.fabric.terrain;

import com.github.xandergos.terraindiffusionmc.pipeline.PipelineModels;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipeline;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import worldcraft.fabric.WorldCraft;

/** Samples the original mod's regional relief without sharing its mutable explorer seed. */
public final class TerrainDiffusionRelief implements Relief {
    static final int BLOCKS_PER_PIXEL = 128;
    private static final String PROVIDER_VERSION = FabricLoader.getInstance()
            .getModContainer("terrain-diffusion-mc").orElseThrow().getMetadata().getVersion().getFriendlyString();
    private static final Path TILE_DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("worldcraft-models")
            .resolve("bridge-coarse-v1").resolve(PROVIDER_VERSION);
    private static final RegionTileStore STORE = new RegionTileStore(TILE_DIRECTORY);
    private static final int SIDE = CoarseDiffusion.SIDE;
    private final LearnedRelief learned;
    private final int ceiling;
    private WorldPipeline pipeline;

    public TerrainDiffusionRelief(long seed, int ceiling) {
        this.ceiling = ceiling;
        this.learned = new LearnedRelief(seed, BLOCKS_PER_PIXEL, 0.0,
                (worldSeed, x, z) -> STORE.get(worldSeed, x, z, this::generate));
        WorldCraft.LOGGER.info("Terrain Diffusion bridge active for seed {} using {}", seed, PROVIDER_VERSION);
    }

    @Override
    public float shape(float stockY, int seaLevel, boolean mountain, float x, float z) {
        double rise = stockY - seaLevel;
        if (rise <= 5.0 || ceiling <= seaLevel + 24) {
            return stockY;
        }

        // Keep ReTerraForged's coastline and ease the learned contribution in above it.
        double inland = TerrainNoise.smooth((rise - 5.0) / 36.0);
        double elevation = seaLevel + Math.max(0.0, learned.elevation(x, z)) / 16.0;
        double delta = Math.clamp(elevation - stockY, -64.0, 108.0);
        return (float) Math.clamp(stockY + delta * inland * (mountain ? 0.58 : 0.28),
                seaLevel + 2.0, ceiling - 16.0);
    }

    private float[] generate(long seed, long x, long z) {
        if (pipeline == null) {
            PipelineModels.awaitLoad();
            pipeline = new WorldPipeline(seed, PipelineModels.getInstance());
        }
        int column = Math.toIntExact(x);
        int row = Math.toIntExact(z);
        float[] coarse = pipeline.getCoarseSlice(row, column, row + SIDE, column + SIDE).data;
        int pixels = SIDE * SIDE;
        if (coarse.length != 7 * pixels) {
            throw new IllegalStateException("Unexpected Terrain Diffusion elevation tile size");
        }
        float[] heights = new float[pixels];
        for (int i = 0; i < pixels; i++) {
            // The upstream coarse tensor carries weighted signed square-root metres in channel 0.
            float weight = coarse[6 * pixels + i];
            float elevationRoot = coarse[i] / weight;
            float elevation = Math.copySign(elevationRoot * elevationRoot, elevationRoot);
            if (!(weight > 0.0f) || !Float.isFinite(elevation)) {
                throw new IllegalStateException("Invalid Terrain Diffusion elevation at " + x + ", " + z);
            }
            heights[i] = elevation;
        }
        return heights;
    }
}
