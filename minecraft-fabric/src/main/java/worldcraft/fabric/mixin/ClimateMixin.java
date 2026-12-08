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
import worldcraft.fabric.terrain.BridgeSettings;

@Mixin(value = Climate.class, remap = false)
abstract class ClimateMixin {
    @Redirect(method = "make", at = @At(value = "INVOKE",
            target = "Lraccoonman/reterraforged/data/worldgen/preset/settings/Preset;climate()Lraccoonman/reterraforged/data/worldgen/preset/settings/ClimateSettings;"))
    private static ClimateSettings worldcraft$enlargeRegions(Preset preset, Continent continent,
                                                             GeneratorContext context) {
        ClimateSettings original = preset.climate();
        boolean legacy = context.noiseLookup.get(WorldCraft.ALPINE).isPresent();
        boolean bridge = context.noiseLookup.get(WorldCraft.TERRAIN_DIFFUSION).isPresent();
        boolean alpine = context.noiseLookup.get(WorldCraft.ALPINE_STYLE).isPresent();
        int chosen = bridge ? BridgeSettings.read(context.noiseLookup).biomeRegionSize() : -1;
        int size = chosen < 0 ? (legacy || alpine ? 5200 : 0) : chosen;
        if (size == 0) {
            return original;
        }
        // The upstream editor clamps the input to 2000. Use a copy for this world only.
        ClimateSettings adjusted = original.copy();
        adjusted.biomeShape.biomeSize = size;
        return adjusted;
    }
}
