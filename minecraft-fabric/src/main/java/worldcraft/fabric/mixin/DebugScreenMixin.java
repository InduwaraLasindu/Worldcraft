package worldcraft.fabric.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import worldcraft.fabric.WorldCraftClient;

@Mixin(DebugScreenOverlay.class)
abstract class DebugScreenMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;renderLines(Lnet/minecraft/client/gui/GuiGraphics;Ljava/util/List;Z)V"),
            index = 1)
    private List<String> worldcraft$bridgeProgress(List<String> lines) {
        String status = WorldCraftClient.debugStatus();
        if (status == null) {
            return lines;
        }
        List<String> extended = new ArrayList<>(lines);
        extended.add("");
        status.lines().forEach(extended::add);
        return extended;
    }
}
