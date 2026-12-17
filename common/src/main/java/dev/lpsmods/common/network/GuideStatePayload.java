package dev.lpsmods.common.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuidePage;
import dev.lpsmods.common.data.GuideCondition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.stream.Stream;

/** Sync only changing condition results, independent of the full resource snapshot. */
public record GuideStatePayload(List<ResourceLocation> matches, Optional<ResourceLocation> open) implements CustomPacketPayload {
    public static final Type<GuideStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("lpsm_common", "guide_state"));
    private static final Codec<GuideStatePayload> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("matches").forGetter(GuideStatePayload::matches),
            ResourceLocation.CODEC.optionalFieldOf("open").forGetter(GuideStatePayload::open)
    ).apply(i, GuideStatePayload::new));
    public static final StreamCodec<ByteBuf, GuideStatePayload> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
    private static volatile List<ResourceKey<LootItemCondition>> predicates = List.of();
    private static final Map<ServerPlayer, List<ResourceLocation>> LAST = new WeakHashMap<>();

    public static void index(Collection<GuidePage> pages) {
        predicates = pages.stream().flatMap(page -> Stream.concat(Stream.of(page.condition()),
                        page.definitions().flatMap(button -> Stream.of(button.condition(), button.options().enabled()))))
                .flatMap(condition -> condition.predicate().stream()).distinct().toList();
    }

    public static GuideStatePayload forPlayer(ServerPlayer player, Optional<ResourceLocation> open) {
        var matches = predicates.stream().filter(key -> GuideCondition.matches(player, key))
                .map(ResourceKey::location).toList();
        return new GuideStatePayload(matches, open);
    }

    public static void update(ServerPlayer player, boolean force, java.util.function.Consumer<GuideStatePayload> send) {
        if (!force && (predicates.isEmpty() || player.tickCount % 10 != 0)) return;
        var state = forPlayer(player, Optional.empty());
        if (force || !state.matches.equals(LAST.get(player))) {
            LAST.put(player, state.matches);
            send.accept(state);
        }
    }

    public Type<GuideStatePayload> type() { return TYPE; }

    public void applyToClient() {
        GuidePageManager.viewer = new GuideCondition.Viewer(Set.copyOf(matches));
        open.ifPresent(dev.lpsmods.common.client.GuideScreen::open);
    }
}
