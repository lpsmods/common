package dev.lpsmods.common.core;

import com.mojang.brigadier.CommandDispatcher;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuideStatePayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.function.BiConsumer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class GuideCommands {
    private GuideCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                BiConsumer<ServerPlayer, GuideStatePayload> send) {
        dispatcher.register(literal("guide")
                .then(literal("list").executes(ctx -> {
                    var pages = PageLoader.snapshot().pages();
                    var ids = pages.entrySet().stream().filter(e -> !e.getValue().hidden())
                            .map(e -> e.getKey().toString()).sorted().toList();
                    ctx.getSource().sendSuccess(() -> Component.literal(String.join(", ", ids)), false);
                    return ids.size();
                }))
                .then(literal("validate").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    var issues = PageLoader.issues();
                    issues.forEach(issue -> ctx.getSource().sendFailure(Component.literal(issue)));
                    ctx.getSource().sendSuccess(() -> Component.literal("Guide validation found " + issues.size() + " issues"), false);
                    return issues.isEmpty() ? 1 : 0;
                }))
                .then(literal("open").then(argument("page", ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                PageLoader.snapshot().pages().entrySet().stream().filter(e -> !e.getValue().hidden())
                                        .map(java.util.Map.Entry::getKey), builder))
                        .executes(ctx -> open(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                ResourceLocationArgument.getId(ctx, "page"), send))
                        .then(argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                                .executes(ctx -> open(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                        ResourceLocationArgument.getId(ctx, "page"), send))))));
    }

    private static int open(CommandSourceStack source, ServerPlayer target, ResourceLocation id,
                            BiConsumer<ServerPlayer, GuideStatePayload> send) {
        if (!PageLoader.snapshot().pages().containsKey(id)) {
            source.sendFailure(Component.translatable("message.lpsm_common.page_not_found", id.toString()));
            return 0;
        }
        send.accept(target, GuideStatePayload.forPlayer(target, Optional.of(id)));
        return 1;
    }
}
