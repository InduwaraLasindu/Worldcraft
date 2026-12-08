package worldcraft.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class WorldCraftClient implements ClientModInitializer {
    private static String debugStatus;

    public static String debugStatus() {
        return debugStatus;
    }

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BridgeStatusPayload.TYPE,
                (payload, context) -> debugStatus = payload.status());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> debugStatus = null);
    }
}
