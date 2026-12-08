package worldcraft.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import raccoonman.reterraforged.world.worldgen.GeneratorContext;
import raccoonman.reterraforged.world.worldgen.cell.Cell;
import raccoonman.reterraforged.world.worldgen.cell.heightmap.Heightmap;
import raccoonman.reterraforged.world.worldgen.cell.heightmap.Levels;
import worldcraft.fabric.WorldCraft;
import worldcraft.fabric.terrain.AlpineRelief;
import worldcraft.fabric.terrain.WorldCraftHeightmap;

@Mixin(value = Heightmap.class, remap = false)
abstract class HeightmapMixin implements WorldCraftHeightmap {
    @Unique private AlpineRelief worldcraft$relief;

    @Override
    public void worldcraft$relief(AlpineRelief relief) {
        this.worldcraft$relief = relief;
    }

    @Inject(method = "make", at = @At("RETURN"))
    private static void worldcraft$attach(GeneratorContext context, CallbackInfoReturnable<Heightmap> callback) {
        if (context.noiseLookup.get(WorldCraft.ALPINE).isPresent()) {
            AlpineRelief relief = new AlpineRelief(context.seed.root(),
                    context.preset.world().properties.worldHeight, WorldCraft.model());
            ((WorldCraftHeightmap) (Object) callback.getReturnValue()).worldcraft$relief(relief);
        }
    }

    @Inject(method = "applyTerrain", at = @At("RETURN"))
    private void worldcraft$applyBeforeRivers(Cell cell, float x, float z, CallbackInfo callback) {
        if (worldcraft$relief == null) {
            return;
        }
        Levels levels = ((Heightmap) (Object) this).levels();
        float y = cell.height * levels.worldHeight;
        cell.height = worldcraft$relief.shape(y, levels.waterY, cell.terrain.isMountain(), x, z) * levels.unit;
    }
}
