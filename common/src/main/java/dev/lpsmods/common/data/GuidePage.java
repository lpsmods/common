package dev.lpsmods.common.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lpsmods.common.core.GuidePageManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

public record GuidePage(Component title, Component body, Optional<ResourceLocation> icon,
                        List<Either<ResourceLocation, GuideButton>> buttons,
                        boolean hidden, List<String> keywords,
                        Optional<GuideEvent> showEvent, Optional<GuideEvent> closeEvent) {

    public static final Codec<GuidePage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ComponentSerialization.CODEC.fieldOf("title").forGetter(GuidePage::title),
            ComponentSerialization.CODEC.optionalFieldOf("body", Component.literal("")).forGetter(GuidePage::body),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(GuidePage::icon),
            Codec.either(ResourceLocation.CODEC, GuideButton.CODEC).listOf()
                    .optionalFieldOf("buttons", List.of()).forGetter(GuidePage::buttons),
            Codec.BOOL.optionalFieldOf("hidden", false).forGetter(GuidePage::hidden),
            Codec.STRING.listOf().optionalFieldOf("keywords", List.of()).forGetter(GuidePage::keywords),
            GuideEvent.CODEC.optionalFieldOf("show_event").forGetter(GuidePage::showEvent),
            GuideEvent.CODEC.optionalFieldOf("close_event").forGetter(GuidePage::closeEvent)
    ).apply(instance, GuidePage::new));

    /** Use this list for display and interaction. buttons() holds all definitions for serialization. */
    public List<GuideButton> visibleButtons(GuideCondition.Viewer viewer) {
        return buttons.stream()
                .flatMap(entry -> entry.map(GuidePage::pageLink, Optional::of).stream())
                .filter(button -> button.condition().test(viewer))
                .toList();
    }

    // Resolve only the destination's metadata so circular links and reloads work.
    private static Optional<GuideButton> pageLink(ResourceLocation id) {
        GuidePage target = GuidePageManager.PAGES.get(id);
        if (target == null || target.hidden()) {
            return Optional.empty();
        }
        return Optional.of(new GuideButton(target.title(), target.icon(), 0, 0, false, false,
                Optional.of(new GuideEvent.OpenPage(id)), GuideCondition.ALWAYS));
    }
}
