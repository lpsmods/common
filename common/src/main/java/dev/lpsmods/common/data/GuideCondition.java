package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Optional;
import java.util.Set;

/** A reference to a vanilla data-pack predicate. An omitted condition is unconditional. */
public record GuideCondition(Optional<ResourceKey<LootItemCondition>> predicate) {
    public static final GuideCondition ALWAYS = new GuideCondition(Optional.empty());
    public static final Codec<GuideCondition> CODEC = ResourceKey.codec(Registries.PREDICATE)
            .flatComapMap(key -> new GuideCondition(Optional.of(key)),
                    condition -> condition.predicate.map(DataResult::success)
                            .orElseGet(() -> DataResult.error(() -> "Omit unconditional guide fields")));

    public GuideCondition(ResourceLocation id) {
        this(Optional.of(ResourceKey.create(Registries.PREDICATE, id)));
    }

    public record Viewer(Set<ResourceLocation> matches) {
        public Viewer {
            matches = Set.copyOf(matches);
        }
    }

    public boolean test(Viewer viewer) {
        return predicate.isEmpty() || viewer.matches.contains(predicate.get().location());
    }

    /** Use the same context and recursion protection as {@code /execute if predicate}. */
    public static boolean matches(ServerPlayer player, ResourceKey<LootItemCondition> key) {
        var holder = player.server.reloadableRegistries().lookup().get(Registries.PREDICATE, key);
        if (holder.isEmpty()) return false;
        var condition = holder.get().value();
        var params = new LootParams.Builder(player.serverLevel())
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .create(LootContextParamSets.COMMAND);
        var context = new LootContext.Builder(params).create(Optional.empty());
        context.pushVisitedElement(LootContext.createVisitedEntry(condition));
        return condition.test(context);
    }
}
