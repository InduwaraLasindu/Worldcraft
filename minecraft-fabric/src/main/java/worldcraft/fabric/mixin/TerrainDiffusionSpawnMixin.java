package worldcraft.fabric.mixin;

import com.bawnorton.mixinsquared.TargetHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MinecraftServer.class, priority = 1500)
abstract class TerrainDiffusionSpawnMixin {
    @TargetHandler(mixin = "com.github.xandergos.terraindiffusionmc.mixin.MinecraftServerMixin",
            name = "overrideWorldSpawn")
    @Inject(method = "@MixinSquared:Handler", at = @At("HEAD"), cancellable = true, remap = false)
    private static void worldcraft$keepGeneratorSpawn(ServerLevel level, ServerLevelData data, boolean bonusChest,
                                                       boolean debugWorld, LevelLoadListener progress,
                                                       CallbackInfo upstream, CallbackInfo handler) {
        String biomeSource = level.getChunkSource().getGenerator().getBiomeSource().getClass().getName();
        if (!biomeSource.equals("com.github.xandergos.terraindiffusionmc.world.TerrainDiffusionBiomeSource")) {
            handler.cancel();
        }
    }
}
