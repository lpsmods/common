package dev.lpsmods.common;

import dev.lpsmods.common.core.CommonDataComponents;
import dev.lpsmods.common.data.FabricGuidePageLoader;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuidePagesPayload;
import dev.lpsmods.common.network.GuideStatePayload;
import dev.lpsmods.common.core.GuideCommands;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
        Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, CommonDataComponents.NAVIGATION_KEY, CommonDataComponents.NAVIGATION);
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new FabricGuidePageLoader());
        PayloadTypeRegistry.playS2C().register(GuidePagesPayload.TYPE, GuidePagesPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(GuideStatePayload.TYPE, GuideStatePayload.STREAM_CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) ->
                GuideCommands.register(dispatcher, ServerPlayNetworking::send));
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            ServerPlayNetworking.send(player, PageLoader.snapshot());
            GuideStatePayload.update(player, true, state -> ServerPlayNetworking.send(player, state));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(player ->
                GuideStatePayload.update(player, false, state -> ServerPlayNetworking.send(player, state))));
    }
}
