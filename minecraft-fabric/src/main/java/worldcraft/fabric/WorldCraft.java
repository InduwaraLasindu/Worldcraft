package worldcraft.fabric;

import ai.onnxruntime.OrtException;
import java.io.IOException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import raccoonman.reterraforged.registries.RTFRegistries;
import raccoonman.reterraforged.registries.RTFBuiltInRegistries;
import raccoonman.reterraforged.world.worldgen.noise.module.Noise;
import worldcraft.fabric.terrain.CoarseDiffusion;
import worldcraft.fabric.terrain.BridgeSettings;

public final class WorldCraft implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("WorldCraft");
    public static final ResourceKey<Noise> ALPINE = ResourceKey.create(RTFRegistries.NOISE,
            Identifier.fromNamespaceAndPath("worldcraft", "alpine_v1"));
    public static final ResourceKey<Noise> TERRAIN_DIFFUSION = ResourceKey.create(RTFRegistries.NOISE,
            Identifier.fromNamespaceAndPath("worldcraft", "terrain_diffusion_v1"));
    public static final ResourceKey<Noise> ALPINE_STYLE = ResourceKey.create(RTFRegistries.NOISE,
            Identifier.fromNamespaceAndPath("worldcraft", "alpine_style_v1"));
    public static final ResourceKey<Noise> BRIDGE_SETTINGS = ResourceKey.create(RTFRegistries.NOISE,
            Identifier.fromNamespaceAndPath("worldcraft", "bridge_settings"));
    public static final ResourceKey<Noise> TREE_CATALOG = ResourceKey.create(RTFRegistries.NOISE,
            Identifier.fromNamespaceAndPath("worldcraft", "tree_catalog_v2"));
    private static CoarseDiffusion model;

    @Override
    public void onInitialize() {
        BridgeStatusPayload.register();
        Registry.register(RTFBuiltInRegistries.NOISE_TYPE, BRIDGE_SETTINGS.identifier(), BridgeSettings.CODEC);
        Registry.register(BuiltInRegistries.FEATURE, Identifier.fromNamespaceAndPath("worldcraft", "alpine_detail"),
                new AlpineDetailFeature());
        Registry.register(BuiltInRegistries.FEATURE, Identifier.fromNamespaceAndPath("worldcraft", "alpine_scree"),
                new AlpineDetailFeature(false));
        Registry.register(BuiltInRegistries.FEATURE, Identifier.fromNamespaceAndPath("worldcraft", "alpine_tree_v2"),
                new AlpineTreeFeature());
    }

    public static synchronized CoarseDiffusion model() {
        if (model == null) {
            try {
                model = new CoarseDiffusion(FabricLoader.getInstance().getGameDir().resolve("worldcraft-models"));
            } catch (IOException | OrtException error) {
                throw new IllegalStateException("WorldCraft could not load its pinned Terrain Diffusion model", error);
            }
        }
        return model;
    }
}
