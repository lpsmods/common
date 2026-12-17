package dev.lpsmods.common;

import dev.lpsmods.common.core.CommonDataComponents;
import dev.lpsmods.common.data.FabricGuidePageLoader;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuidePagesPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.packs.PackType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class ComponentSetup implements ModInitializer {
    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, CommonDataComponents.PAGE_ID_KEY, CommonDataComponents.PAGE_ID);
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new FabricGuidePageLoader());
        PayloadTypeRegistry.playS2C().register(GuidePagesPayload.TYPE, GuidePagesPayload.STREAM_CODEC);
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) ->
                ServerPlayNetworking.send(player, PageLoader.snapshot()));
    }
}
