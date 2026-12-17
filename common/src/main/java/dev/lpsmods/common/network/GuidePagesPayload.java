package dev.lpsmods.common.network;

import com.mojang.serialization.Codec;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuidePage;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/** A complete server data-pack snapshot, including removals on reload. */
public record GuidePagesPayload(Map<ResourceLocation, GuidePage> pages) implements CustomPacketPayload {
    public static final Type<GuidePagesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("lpsm_common", "guide_pages"));
    public static final StreamCodec<ByteBuf, GuidePagesPayload> STREAM_CODEC = ByteBufCodecs
            .fromCodec(Codec.unboundedMap(ResourceLocation.CODEC, GuidePage.CODEC))
            .map(GuidePagesPayload::new, GuidePagesPayload::pages);

    public GuidePagesPayload {
        pages = Map.copyOf(pages);
    }

    @Override
    public Type<GuidePagesPayload> type() {
        return TYPE;
    }

    public void applyToClient() {
        GuidePageManager.PAGES.clear();
        GuidePageManager.PAGES.putAll(pages);
        var manager = net.minecraft.client.Minecraft.getInstance();
        if (manager != null) dev.lpsmods.common.data.GuideValidation.textures(pages,
                id -> manager.getResourceManager().getResource(id).isPresent(), com.mojang.logging.LogUtils.getLogger()::warn);
    }
}
