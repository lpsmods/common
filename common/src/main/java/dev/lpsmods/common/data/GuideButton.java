package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

public record GuideButton(Component label, Optional<GuideIcon> icon,
                          int topMargin, int bottomMargin, boolean topDivider, boolean bottomDivider,
                          Optional<GuideEvent> clickEvent, GuideCondition condition, Options options) {
    public record Options(Optional<ResourceLocation> item, Optional<Component> tooltip, Optional<Component> badge,
                          Optional<Integer> color, Optional<Integer> background, Optional<Component> confirm,
                          GuideCondition enabled, Optional<Component> disabledTooltip, Optional<ResourceLocation> page) {
        static final com.mojang.serialization.MapCodec<Options> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("item").forGetter(Options::item),
                ComponentSerialization.CODEC.optionalFieldOf("tooltip").forGetter(Options::tooltip),
                ComponentSerialization.CODEC.optionalFieldOf("badge").forGetter(Options::badge),
                Codec.intRange(0, 0xFFFFFF).optionalFieldOf("color").forGetter(Options::color),
                Codec.intRange(0, 0xFFFFFF).optionalFieldOf("background").forGetter(Options::background),
                ComponentSerialization.CODEC.optionalFieldOf("confirm").forGetter(Options::confirm),
                GuideCondition.CODEC.optionalFieldOf("enabled", GuideCondition.ALWAYS).forGetter(Options::enabled),
                ComponentSerialization.CODEC.optionalFieldOf("disabled_tooltip").forGetter(Options::disabledTooltip),
                ResourceLocation.CODEC.optionalFieldOf("page").forGetter(Options::page)
        ).apply(i, Options::new));

        public static Options defaults(Optional<ResourceLocation> item) {
            return new Options(item, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), GuideCondition.ALWAYS, Optional.empty(), Optional.empty());
        }
    }

    public GuideButton(Component label, Optional<ResourceLocation> icon, int topMargin, int bottomMargin,
                       boolean topDivider, boolean bottomDivider, Optional<GuideEvent> clickEvent, GuideCondition condition) {
        this(label, icon.map(GuideIcon::texture), topMargin, bottomMargin, topDivider, bottomDivider, clickEvent, condition, Options.defaults(Optional.empty()));
    }

    public Optional<GuideEvent> action() {
        return clickEvent.or(() -> options.page().map(GuideEvent.OpenPage::new));
    }

    public static final com.mojang.serialization.MapCodec<GuideButton> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ComponentSerialization.CODEC.fieldOf("label").forGetter(GuideButton::label),
            GuideIcon.CODEC.optionalFieldOf("icon").forGetter(GuideButton::icon),
            Codec.INT.optionalFieldOf("top_margin", 0).forGetter(GuideButton::topMargin),
            Codec.INT.optionalFieldOf("bottom_margin", 0).forGetter(GuideButton::bottomMargin),
            Codec.BOOL.optionalFieldOf("top_divider", false).forGetter(GuideButton::topDivider),
            Codec.BOOL.optionalFieldOf("bottom_divider", false).forGetter(GuideButton::bottomDivider),
            GuideEvent.CODEC.optionalFieldOf("click_event").forGetter(GuideButton::clickEvent),
            GuideCondition.CODEC.optionalFieldOf("condition", GuideCondition.ALWAYS).forGetter(GuideButton::condition),
            Options.CODEC.forGetter(GuideButton::options)
    ).apply(instance, GuideButton::new));
    public static final Codec<GuideButton> CODEC = MAP_CODEC.codec();
}
