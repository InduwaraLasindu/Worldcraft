package worldcraft.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import worldcraft.fabric.SeedGenCompatibility;
import worldcraft.fabric.WorldCraft;

@Pseudo
@Mixin(targets = "mobius.seedrenderer.dh.SeedWorldGenBinding", remap = false)
abstract class SeedGenBindingMixin {
    @Inject(method = "register", at = @At("HEAD"), cancellable = true, require = 0)
    private static void worldcraft$guardDistantHorizonsBinding(CallbackInfo callback) {
        if (SeedGenCompatibility.blocked()) {
            WorldCraft.LOGGER.warn("{}; Distant Horizons retains its built-in generator", SeedGenCompatibility.statusLine());
            callback.cancel();
        }
    }
}
