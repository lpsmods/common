package dev.lpsmods.common;

import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.network.GuidePagesPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class CommonSetup implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(GuidePagesPayload.TYPE, (payload, context) -> payload.applyToClient());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> GuidePageManager.PAGES.clear());
    }
}
