package worldcraft.fabric.terrain;

@FunctionalInterface
public interface Relief {
    float shape(float stockY, int seaLevel, boolean mountain, float x, float z);
}
