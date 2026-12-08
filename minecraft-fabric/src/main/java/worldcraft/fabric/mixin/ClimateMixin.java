package worldcraft.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import raccoonman.reterraforged.data.worldgen.preset.settings.ClimateSettings;
import raccoonman.reterraforged.data.worldgen.preset.settings.Preset;
import raccoonman.reterraforged.world.worldgen.GeneratorContext;
import raccoonman.reterraforged.world.worldgen.cell.climate.Climate;
import raccoonman.reterraforged.world.worldgen.cell.continent.Continent;
import worldcraft.fabric.WorldCraft;

@Mixin(value = Climate.class, remap = false)
abstract class ClimateMixin {
    @Redirect(method = "make", at = @At(value = "INVOKE",
            target = "Lraccoonman/reterraforged/data/worldgen/preset/settings/Preset;climate()Lraccoonman/reterraforged/data/worldgen/preset/settings/ClimateSettings;"))
    private static ClimateSettings worldcraft$enlargeRegions(Preset preset, Continent continent,
                                                             GeneratorContext context) {
        ClimateSettings original = preset.climate();
        if (context.noiseLookup.get(WorldCraft.ALPINE).isEmpty()
                && context.noiseLookup.get(WorldCraft.ALPINE_STYLE).isEmpty()) {
            return original;
        }
        // The upstream editor clamps the input to 2000. Use a copy for this world only.
        ClimateSettings alpine = original.copy();
        alpine.biomeShape.biomeSize = 5200;
        return alpine;
    }
}
