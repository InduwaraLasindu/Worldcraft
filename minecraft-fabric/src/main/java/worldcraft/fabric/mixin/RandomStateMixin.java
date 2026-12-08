package worldcraft.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import raccoonman.reterraforged.world.worldgen.GeneratorContext;
import raccoonman.reterraforged.world.worldgen.RTFRandomState;
import worldcraft.fabric.WorldCraft;
import worldcraft.fabric.terrain.TerrainDiffusionRelief;
import worldcraft.fabric.terrain.BridgeSettings;
import worldcraft.fabric.terrain.WorldCraftHeightmap;

// Apply after ReTerraForged has added its initialize method to RandomState.
@Mixin(value = RandomState.class, priority = 900)
abstract class RandomStateMixin {
    @Unique private long worldcraft$seed;
    @Unique private int worldcraft$top;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void worldcraft$captureSeed(CallbackInfo callback, @Local(argsOnly = true) long seed,
                                        @Local(argsOnly = true) NoiseGeneratorSettings settings) {
        worldcraft$seed = seed;
        worldcraft$top = settings.noiseSettings().minY() + settings.noiseSettings().height();
    }

    @Inject(target = @Desc(value = "initialize", args = {RegistryAccess.class, ServerLevel.class}),
            at = @At("RETURN"), remap = false)
    private void worldcraft$attachBridge(CallbackInfo callback) {
        GeneratorContext context = ((RTFRandomState) (Object) this).generatorContext();
        if (context != null && context.noiseLookup.get(WorldCraft.TERRAIN_DIFFUSION).isPresent()) {
            int ceiling = Math.min(worldcraft$top, context.preset.world().properties.worldHeight);
            ((WorldCraftHeightmap) (Object) context.generator.getHeightmap())
                    .worldcraft$relief(new TerrainDiffusionRelief(worldcraft$seed, ceiling, BridgeSettings.read(context.noiseLookup)));
        }
    }
}
