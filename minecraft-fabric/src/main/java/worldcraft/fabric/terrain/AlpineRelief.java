package worldcraft.fabric.terrain;

public final class AlpineRelief implements Relief {
    private final long seed;
    private final LearnedRelief learned;
    private final int ceiling;

    public AlpineRelief(long seed, int ceiling, CoarseDiffusion model) {
        this.seed = seed;
        this.ceiling = ceiling;
        this.learned = new LearnedRelief(seed, model);
    }

    @Override
    public float shape(float stockY, int seaLevel, boolean mountain, float x, float z) {
        double stockRise = stockY - seaLevel;
        if (stockRise <= 5.0) {
            return stockY;
        }

        double inland = TerrainNoise.smooth((stockRise - 5.0) / 30.0);
        double warping = TerrainNoise.value(seed + 27, x / 1450.0, z / 1450.0) * 220.0;
        double region = Math.clamp(learned.elevation((float) (x + warping), (float) (z - warping)),
                -1.8, 2.6);
        double mountainMass = mountain ? 1.0 : TerrainNoise.smooth((stockRise - 38) / 96);
        double upland = Math.max(0.0, region + 0.70);
        double shoulder = TerrainNoise.value(seed + 40, x / 72.0, z / 72.0);
        double fractures = TerrainNoise.value(seed + 68, (x + z * 0.28) / 18.0, z / 28.0);
        double learnedRise = region * 26.0 + upland * mountainMass * 43.0;
        double localRise = mountainMass * (stockRise * 0.52 + shoulder * 9 + fractures * 3.5);

        double height = stockY + inland * (learnedRise + localRise);
        return (float) Math.clamp(height, seaLevel + 2.0, ceiling - 24.0);
    }
}
