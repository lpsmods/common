package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

public record GuideButton(Component label, Optional<ResourceLocation> icon,
                          int topMargin, int bottomMargin, boolean topDivider, boolean bottomDivider,
                          Optional<GuideEvent> clickEvent, GuideCondition condition) {
    public static final Codec<GuideButton> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ComponentSerialization.CODEC.fieldOf("label").forGetter(GuideButton::label),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(GuideButton::icon),
            Codec.INT.optionalFieldOf("top_margin", 0).forGetter(GuideButton::topMargin),
            Codec.INT.optionalFieldOf("bottom_margin", 0).forGetter(GuideButton::bottomMargin),
            Codec.BOOL.optionalFieldOf("top_divider", false).forGetter(GuideButton::topDivider),
            Codec.BOOL.optionalFieldOf("bottom_divider", false).forGetter(GuideButton::bottomDivider),
            GuideEvent.CODEC.optionalFieldOf("click_event").forGetter(GuideButton::clickEvent),
            GuideCondition.CODEC.optionalFieldOf("condition", GuideCondition.ALWAYS).forGetter(GuideButton::condition)
    ).apply(instance, GuideButton::new));
}
