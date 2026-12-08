package worldcraft.fabric.terrain;

final class TerrainNoise {
    private TerrainNoise() {}

    static long hash(long seed, long x, long z) {
        long value = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xD1B54A32D192ED03L;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    static double value(long seed, double x, double z) {
        long ix = (long) Math.floor(x);
        long iz = (long) Math.floor(z);
        double fx = smooth(x - ix);
        double fz = smooth(z - iz);
        return lerp(lerp(unit(seed, ix, iz), unit(seed, ix + 1, iz), fx),
                lerp(unit(seed, ix, iz + 1), unit(seed, ix + 1, iz + 1), fx), fz);
    }

    private static double unit(long seed, long x, long z) {
        return (hash(seed, x, z) >>> 11) * 0x1.0p-52 - 1.0;
    }

    static double smooth(double value) {
        double t = Math.clamp(value, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    static double lerp(double left, double right, double weight) {
        return left + (right - left) * weight;
    }
}
