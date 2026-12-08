package worldcraft.fabric.terrain;

import com.github.xandergos.terraindiffusionmc.pipeline.PipelineModels;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipeline;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import worldcraft.fabric.WorldCraft;

/** Samples the original mod's regional relief without sharing its mutable explorer seed. */
public final class TerrainDiffusionRelief implements Relief {
    private static final String PROVIDER_VERSION = FabricLoader.getInstance()
            .getModContainer("terrain-diffusion-mc").orElseThrow().getMetadata().getVersion().getFriendlyString();
    private static final Path TILE_DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("worldcraft-models")
            .resolve("bridge-coarse-v1").resolve(PROVIDER_VERSION);
    private static final RegionTileStore STORE = new RegionTileStore(TILE_DIRECTORY);
    private static final int SIDE = CoarseDiffusion.SIDE;
    private final LearnedRelief learned;
    private final int ceiling;
    private final BridgeSettings settings;
    private WorldPipeline pipeline;
    private volatile int tileRequests;
    private volatile int generatedTiles;
    private volatile long lastTileMillis;
    private volatile String stage = "ready";

    public TerrainDiffusionRelief(long seed, int ceiling, BridgeSettings settings) {
        this.ceiling = ceiling;
        this.settings = settings;
        this.learned = new LearnedRelief(seed, settings.blocksPerSample(), 0.0,
                this::readOrGenerate);
        WorldCraft.LOGGER.info("Terrain Diffusion bridge active for seed {} using {} at {} blocks per sample",
                seed, PROVIDER_VERSION, settings.blocksPerSample());
    }

    public String status() {
        return "WorldCraft bridge: " + (settings.usesLearnedRelief() ? stage : "relief disabled")
                + " | Scale: " + settings.blocksPerSample() + " blocks/sample"
                + "\nWorldCraft tiles: " + generatedTiles + " inferred / " + tileRequests + " requested"
                + " | Last inference: " + (generatedTiles == 0 ? "none" : lastTileMillis + " ms");
    }

    private float[] readOrGenerate(long seed, long x, long z) {
        tileRequests++;
        stage = "checking tile cache";
        try {
            float[] elevations = STORE.get(seed, x, z, this::generate);
            stage = "ready";
            return elevations;
        } catch (RuntimeException error) {
            stage = "tile failed";
            throw error;
        }
    }

    @Override
    public float shape(float stockY, int seaLevel, boolean mountain, float x, float z) {
        double rise = stockY - seaLevel;
        double blend = mountain ? settings.mountainBlend() : settings.lowlandBlend();
        if (blend == 0 || rise <= settings.coastBuffer() || ceiling <= seaLevel + 24) {
            return stockY;
        }

        // Keep ReTerraForged's coastline and ease the learned contribution in above it.
        double inland = TerrainNoise.smooth((rise - settings.coastBuffer()) / settings.coastFade());
        double elevation = seaLevel + Math.max(0.0, learned.elevation(x, z)) / 16.0 * settings.verticalScale();
        double delta = Math.clamp(elevation - stockY, -64.0, 108.0);
        return (float) Math.clamp(stockY + delta * inland * blend,
                seaLevel + 2.0, ceiling - 16.0);
    }

    private float[] generate(long seed, long x, long z) {
        if (pipeline == null) {
            stage = "waiting for Terrain Diffusion models";
            PipelineModels.awaitLoad();
            pipeline = new WorldPipeline(seed, PipelineModels.getInstance());
        }
        stage = "sampling Terrain Diffusion";
        long started = System.nanoTime();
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
        lastTileMillis = (System.nanoTime() - started) / 1_000_000L;
        generatedTiles++;
        return heights;
    }
}
