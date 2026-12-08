package worldcraft.fabric.terrain;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The pinned Terrain Diffusion coarse ONNX checkpoint and EDM sampler. */
public final class CoarseDiffusion implements AutoCloseable {
    static final int SIDE = 64;
    private static final int PIXELS = SIDE * SIDE;
    private static final int STEPS = 12;
    private static final long[] IMAGE_SHAPE = {1, 11, SIDE, SIDE};
    private static final long[] SCALAR_SHAPE = {1};
    private static final float[] MEAN = {-37.70001f, 18.10249f, 332.83426f, 1332.2079f, 52.66009f};
    private static final float[] STD = {39.742f, 8.92147f, 321.76602f, 842.9294f, 31.07999f};
    private static final Logger LOGGER = LoggerFactory.getLogger("WorldCraft");
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final RegionTileStore tileStore;

    public CoarseDiffusion(Path folder) throws IOException, OrtException {
        Path file = ModelFile.ensure(folder);
        this.tileStore = new RegionTileStore(folder.resolve("alpine-v1-tiles"));
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            this.session = environment.createSession(file.toString(), options);
        }
    }

    synchronized float[] region(long seed, long startX, long startZ) {
        return tileStore.get(seed, startX, startZ, this::generate);
    }

    synchronized float[] generate(long seed, long startX, long startZ) {
        long startTime = System.nanoTime();
        EDMScheduler scheduler = new EDMScheduler(STEPS);
        float[] output = new float[6 * PIXELS];
        float[] input = new float[11 * PIXELS];
        fillConditioning(input, output, seed, startX, startZ, scheduler.sigmas[0]);

        try (OnnxTensor condition = scalar((float) Math.log(0.5 / 8.0))) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            for (int channel = 0; channel < 5; channel++) {
                inputs.put("cond_" + channel, condition);
            }

            for (int step = 0; step < STEPS; step++) {
                float sigma = scheduler.sigmas[step];
                float scale = 1.0f / (float) Math.sqrt(sigma * sigma + 0.25f);
                for (int index = 0; index < output.length; index++) {
                    input[index] = output[index] * scale;
                }
                try (OnnxTensor image = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), IMAGE_SHAPE);
                     OnnxTensor label = scalar(EDMScheduler.trigflowPreconditionNoise(sigma))) {
                    inputs.put("x", image);
                    inputs.put("noise_labels", label);
                    try (OrtSession.Result result = session.run(inputs)) {
                        FloatBuffer buffer = ((OnnxTensor) result.get(0)).getFloatBuffer();
                        if (buffer.remaining() != output.length) {
                            throw new IllegalStateException("Unexpected Terrain Diffusion output shape");
                        }
                        float[] prediction = new float[output.length];
                        buffer.get(prediction);
                        output = scheduler.step(prediction, output);
                    }
                }
            }
        } catch (OrtException error) {
            throw new IllegalStateException("Terrain Diffusion could not generate a region", error);
        }

        float[] relief = Arrays.copyOf(output, PIXELS);
        for (int index = 0; index < relief.length; index++) {
            if (!Float.isFinite(relief[index])) {
                throw new IllegalStateException("Terrain Diffusion returned a non-finite elevation");
            }
            relief[index] /= EDMScheduler.SIGMA_DATA;
        }
        LOGGER.info("WorldCraft learned region {}, {} generated in {} ms on CPU",
                startX, startZ, (System.nanoTime() - startTime) / 1_000_000);
        return relief;
    }

    private OnnxTensor scalar(float value) throws OrtException {
        return OnnxTensor.createTensor(environment, FloatBuffer.wrap(new float[]{value}), SCALAR_SHAPE);
    }

    private static void fillConditioning(float[] input, float[] sample, long seed, long startX, long startZ,
                                          float sigma) {
        double angle = Math.atan(0.5);
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) {
                long worldX = startX + x;
                long worldZ = startZ + z;
                int offset = z * SIDE + x;
                Random random = new Random(TerrainNoise.hash(seed, worldX, worldZ));
                double land = TerrainNoise.value(seed, worldX / 31.0, worldZ / 31.0);
                double relief = TerrainNoise.value(seed + 1, worldX / 11.0, worldZ / 11.0);
                double wetness = TerrainNoise.value(seed + 2, worldX / 23.0, worldZ / 23.0);
                double[] values = {-26.0 + land * 49.0 + relief * 20.0,
                        13.0 + land * 10.0 - relief * 6.0, 310.0,
                        1100.0 + wetness * 670.0, 54.0};
                for (int channel = 0; channel < 5; channel++) {
                    input[(6 + channel) * PIXELS + offset] = (float) (
                            Math.cos(angle) * (values[channel] - MEAN[channel]) / STD[channel]
                                    + Math.sin(angle) * random.nextGaussian());
                }
                for (int channel = 0; channel < 6; channel++) {
                    sample[channel * PIXELS + offset] = (float) (random.nextGaussian() * sigma);
                }
            }
        }
    }

    @Override
    public synchronized void close() throws OrtException {
        session.close();
    }
}
