package dev.lpsmods.common;

import dev.lpsmods.common.core.CommonDataComponents;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuidePagesPayload;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod("lpsm_common")
public class CommonSetup {
    public CommonSetup(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.DATA_COMPONENT_TYPE,
                CommonDataComponents.PAGE_ID_KEY, () -> CommonDataComponents.PAGE_ID));
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(
                GuidePagesPayload.TYPE, GuidePagesPayload.STREAM_CODEC, (payload, context) -> payload.applyToClient()));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new PageLoader()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> event.getRelevantPlayers()
                .forEach(player -> PacketDistributor.sendToPlayer(player, PageLoader.snapshot())));
    }

    @EventBusSubscriber(modid = "lpsm_common", value = Dist.CLIENT)
    public static class Client {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            GuidePageManager.PAGES.clear();
        }
    }
}
