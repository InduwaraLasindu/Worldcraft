package worldcraft.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import raccoonman.reterraforged.world.worldgen.RTFRandomState;
import worldcraft.fabric.terrain.TerrainDiffusionRelief;
import worldcraft.fabric.terrain.WorldCraftHeightmap;

public record BridgeStatusPayload(String status) implements CustomPacketPayload {
    public static final Type<BridgeStatusPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("worldcraft", "bridge_status_v1"));
    public static final StreamCodec<FriendlyByteBuf, BridgeStatusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1024), BridgeStatusPayload::status, BridgeStatusPayload::new);

    @Override public Type<BridgeStatusPayload> type() { return TYPE; }

    static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (ServerPlayNetworking.canSend(player, TYPE)) {
                    String compatibility = SeedGenCompatibility.statusLine();
                    String status = describe(player);
                    ServerPlayNetworking.send(player, new BridgeStatusPayload(
                            compatibility.isEmpty() ? status : status + "\n" + compatibility));
                }
            }
        });
    }

    private static String describe(ServerPlayer player) {
        Object state = player.level().getChunkSource().randomState();
        if (state instanceof RTFRandomState rtf) {
            var context = rtf.generatorContext();
            if (context != null) {
                String status = (Object) context.generator.getHeightmap() instanceof WorldCraftHeightmap worldcraft
                        && worldcraft.worldcraft$relief() instanceof TerrainDiffusionRelief relief
                        ? relief.status() : "WorldCraft bridge: inactive in this dimension";
                return status + (context.noiseLookup.get(WorldCraft.TREE_CATALOG).isPresent()
                        ? "\nWorldCraft trees: " + AlpineTreeCatalog.VARIANTS.size() + " catalog variants" : "");
            }
        }
        return "WorldCraft bridge: inactive in this dimension";
    }
}
