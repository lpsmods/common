package dev.lpsmods.common.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lpsmods.common.core.GuidePageManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

public record GuidePage(Component title, Component body, Optional<GuideIcon> icon,
                        List<Either<ResourceLocation, GuideButton>> buttons,
                        boolean hidden, List<String> keywords,
                        Optional<GuideEvent> showEvent, Optional<GuideEvent> closeEvent,
                        List<GuideContent> contents, GuideCondition condition, ButtonLayout buttonLayout, Component doneText) {

    public record ButtonLayout(int columns, int width, GuideContent.Alignment alignment) {
        public static final ButtonLayout DEFAULT = new ButtonLayout(2, 150, GuideContent.Alignment.CENTER);
        public static final Codec<ButtonLayout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 4).optionalFieldOf("columns", DEFAULT.columns).forGetter(ButtonLayout::columns),
                Codec.intRange(52, 1024).optionalFieldOf("width", DEFAULT.width).forGetter(ButtonLayout::width),
                GuideContent.ALIGN.optionalFieldOf("alignment", DEFAULT.alignment).forGetter(ButtonLayout::alignment)
        ).apply(i, ButtonLayout::new));
    }

    public GuidePage(Component title, Component body, Optional<GuideIcon> icon,
                     List<Either<ResourceLocation, GuideButton>> buttons, boolean hidden, List<String> keywords,
                     Optional<GuideEvent> showEvent, Optional<GuideEvent> closeEvent,
                     List<GuideContent> contents, GuideCondition condition) {
        this(title, body, icon, buttons, hidden, keywords, showEvent, closeEvent, contents, condition,
                ButtonLayout.DEFAULT, CommonComponents.GUI_DONE);
    }

    public GuidePage(Component title, Component body, Optional<ResourceLocation> icon,
                     List<Either<ResourceLocation, GuideButton>> buttons, boolean hidden, List<String> keywords,
                     Optional<GuideEvent> showEvent, Optional<GuideEvent> closeEvent) {
        this(title, body, icon.map(GuideIcon::texture), buttons, hidden, keywords, showEvent, closeEvent, List.of(), GuideCondition.ALWAYS);
    }

    public java.util.stream.Stream<GuideButton> definitions() {
        return java.util.stream.Stream.concat(buttons.stream().flatMap(b -> b.right().stream()),
                contents.stream().flatMap(GuideContent::buttons));
    }

    public static final Codec<GuidePage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ComponentSerialization.CODEC.fieldOf("title").forGetter(GuidePage::title),
            ComponentSerialization.CODEC.optionalFieldOf("body", Component.literal("")).forGetter(GuidePage::body),
            GuideIcon.CODEC.optionalFieldOf("icon").forGetter(GuidePage::icon),
            Codec.either(ResourceLocation.CODEC, GuideButton.CODEC).listOf()
                    .optionalFieldOf("buttons", List.of()).forGetter(GuidePage::buttons),
            Codec.BOOL.optionalFieldOf("hidden", false).forGetter(GuidePage::hidden),
            Codec.STRING.listOf().optionalFieldOf("keywords", List.of()).forGetter(GuidePage::keywords),
            GuideEvent.CODEC.optionalFieldOf("show_event").forGetter(GuidePage::showEvent),
            GuideEvent.CODEC.optionalFieldOf("close_event").forGetter(GuidePage::closeEvent),
            GuideContent.CODEC.listOf().optionalFieldOf("contents", List.of()).forGetter(GuidePage::contents),
            // Read older pages, but always write item icons under "icon".
            ResourceLocation.CODEC.optionalFieldOf("item").forGetter(page -> Optional.empty()),
            GuideCondition.CODEC.optionalFieldOf("condition", GuideCondition.ALWAYS).forGetter(GuidePage::condition),
            ButtonLayout.CODEC.optionalFieldOf("button_layout", ButtonLayout.DEFAULT).forGetter(GuidePage::buttonLayout),
            ComponentSerialization.CODEC.optionalFieldOf("done_text", CommonComponents.GUI_DONE).forGetter(GuidePage::doneText)
    ).apply(instance, (title, body, icon, buttons, hidden, keywords, show, close, contents, legacyItem, condition, layout, done) ->
            new GuidePage(title, body, legacyItem.isPresent() ? Optional.of(new GuideIcon(GuideIcon.Kind.ITEM, legacyItem.get())) : icon,
                    buttons, hidden, keywords, show, close, contents, condition, layout, done)));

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
        return Optional.of(target.linkButton(id));
    }

    public GuideButton linkButton(ResourceLocation id) {
        return new GuideButton(title, icon, 0, 0, false, false,
                Optional.of(new GuideEvent.OpenPage(id)), condition, GuideButton.Options.defaults(Optional.empty()));
    }
}
