package worldcraft.fabric.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderGetter;
import raccoonman.reterraforged.world.worldgen.noise.module.Noise;
import worldcraft.fabric.WorldCraft;

/** A world-scoped settings record stored in the ReTerraForged datapack registry. */
public record BridgeSettings(int blocksPerSample, double mountainBlend, double lowlandBlend,
                             double verticalScale, int coastBuffer, int coastFade, int biomeRegionSize,
                             boolean preserveGeneratorSpawn, float treeDensity, int treeMinHeight,
                             int treeMaxHeight) implements Noise {
    public static final BridgeSettings DEFAULT = new BridgeSettings(128, 0.58, 0.28, 1.0, 5, 36,
            -1, true, 0.65f, 3, 25);
    public static final MapCodec<BridgeSettings> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            Codec.intRange(32, 1024).optionalFieldOf("blocks_per_sample", DEFAULT.blocksPerSample).forGetter(BridgeSettings::blocksPerSample),
            Codec.doubleRange(0, 1).optionalFieldOf("mountain_blend", DEFAULT.mountainBlend).forGetter(BridgeSettings::mountainBlend),
            Codec.doubleRange(0, 1).optionalFieldOf("lowland_blend", DEFAULT.lowlandBlend).forGetter(BridgeSettings::lowlandBlend),
            Codec.doubleRange(0, 4).optionalFieldOf("vertical_scale", DEFAULT.verticalScale).forGetter(BridgeSettings::verticalScale),
            Codec.intRange(0, 96).optionalFieldOf("coast_buffer", DEFAULT.coastBuffer).forGetter(BridgeSettings::coastBuffer),
            Codec.intRange(1, 160).optionalFieldOf("coast_fade", DEFAULT.coastFade).forGetter(BridgeSettings::coastFade),
            Codec.intRange(-1, 12000).optionalFieldOf("biome_region_size", DEFAULT.biomeRegionSize).forGetter(BridgeSettings::biomeRegionSize),
            Codec.BOOL.optionalFieldOf("preserve_generator_spawn", true).forGetter(BridgeSettings::preserveGeneratorSpawn),
            Codec.floatRange(0, 1).optionalFieldOf("tree_density", DEFAULT.treeDensity).forGetter(BridgeSettings::treeDensity),
            Codec.intRange(3, 25).optionalFieldOf("tree_min_height", DEFAULT.treeMinHeight).forGetter(BridgeSettings::treeMinHeight),
            Codec.intRange(3, 25).optionalFieldOf("tree_max_height", DEFAULT.treeMaxHeight).forGetter(BridgeSettings::treeMaxHeight)
    ).apply(builder, BridgeSettings::new));

    public static BridgeSettings read(HolderGetter<Noise> noises) {
        return noises.get(WorldCraft.BRIDGE_SETTINGS)
                .map(holder -> holder.value() instanceof BridgeSettings settings ? settings : DEFAULT)
                .orElse(DEFAULT);
    }

    public boolean usesLearnedRelief() {
        return mountainBlend > 0f || lowlandBlend > 0f;
    }

    @Override public float compute(float x, float z, int seed) { return 1f; }
    @Override public float minValue() { return 1f; }
    @Override public float maxValue() { return 1f; }
    @Override public Noise mapAll(Visitor visitor) { return visitor.apply(this); }
    @Override public MapCodec<BridgeSettings> codec() { return CODEC; }
}
