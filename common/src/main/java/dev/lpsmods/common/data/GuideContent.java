package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** An ordered block in a guide. Sections can contain other blocks. */
public sealed interface GuideContent {
    enum Kind implements StringRepresentable {
        TEXT, HEADING, DIVIDER, SPACER, IMAGE, ITEM, PREVIEW, ENTITY, RECIPE, BUTTON, ROW, SECTION, TABLE, INFOBOX;
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    enum Alignment implements StringRepresentable {
        LEFT, CENTER, RIGHT;
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
        public int offset(int space) { return switch (this) {
            case LEFT -> 0;
            case CENTER -> space / 2;
            case RIGHT -> space;
        }; }
    }

    Kind kind();
    record Text(Kind kind, Component text, int scale, Alignment alignment) implements GuideContent {}
    record Image(ResourceLocation texture, int width, int height, Alignment alignment) implements GuideContent {
        public Kind kind() { return Kind.IMAGE; }
    }
    record Item(Kind kind, ResourceLocation item, int size, Alignment alignment) implements GuideContent {}
    record Entity(ResourceLocation entity, int size, Alignment alignment) implements GuideContent {
        public Kind kind() { return Kind.ENTITY; }
    }
    record Recipe(ResourceLocation recipe) implements GuideContent {
        public Kind kind() { return Kind.RECIPE; }
    }
    record Button(GuideButton button) implements GuideContent {
        public Kind kind() { return Kind.BUTTON; }
    }
    record Row(List<GuideButton> entries) implements GuideContent {
        public Kind kind() { return Kind.ROW; }
    }
    record InfoRow(Component label, Component value) {
        static final Codec<InfoRow> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("label").forGetter(InfoRow::label),
                ComponentSerialization.CODEC.fieldOf("value").forGetter(InfoRow::value)
        ).apply(i, InfoRow::new));
    }
    record Infobox(Optional<Component> title, Optional<GuideIcon> preview, int size, int width,
                   Alignment alignment, List<InfoRow> rows) implements GuideContent {
        public Kind kind() { return Kind.INFOBOX; }
    }
    record Table(List<List<Component>> rows) implements GuideContent {
        public Kind kind() { return Kind.TABLE; }
    }
    record Section(Component title, List<GuideContent> contents, boolean collapsed) implements GuideContent {
        public Kind kind() { return Kind.SECTION; }
    }
    record Spacer(int height) implements GuideContent {
        public Kind kind() { return Kind.SPACER; }
    }
    record Divider() implements GuideContent {
        public Kind kind() { return Kind.DIVIDER; }
    }

    default Stream<GuideButton> buttons() {
        return switch (this) {
            case Button b -> Stream.of(b.button);
            case Row r -> r.entries.stream();
            case Section s -> s.contents.stream().flatMap(GuideContent::buttons);
            default -> Stream.empty();
        };
    }

    Codec<Alignment> ALIGN = StringRepresentable.fromEnum(Alignment::values);
    Codec<GuideContent> CODEC = Codec.recursive("guide_content", self ->
            StringRepresentable.fromEnum(Kind::values).dispatch("type", GuideContent::kind, kind -> switch (kind) {
                case TEXT, HEADING -> RecordCodecBuilder.<Text>mapCodec(i -> i.group(
                        ComponentSerialization.CODEC.fieldOf("text").forGetter(Text::text),
                        Codec.intRange(1, 3).optionalFieldOf("scale", kind == Kind.TEXT ? 1 : 2).forGetter(Text::scale),
                        ALIGN.optionalFieldOf("alignment", Alignment.LEFT).forGetter(Text::alignment)
                ).apply(i, (text, scale, align) -> new Text(kind, text, scale, align)));
                case IMAGE -> RecordCodecBuilder.<Image>mapCodec(i -> i.group(
                        ResourceLocation.CODEC.fieldOf("texture").forGetter(Image::texture),
                        Codec.intRange(1, 1024).fieldOf("width").forGetter(Image::width),
                        Codec.intRange(1, 1024).fieldOf("height").forGetter(Image::height),
                        ALIGN.optionalFieldOf("alignment", Alignment.CENTER).forGetter(Image::alignment)
                ).apply(i, Image::new));
                case ITEM, PREVIEW -> RecordCodecBuilder.<Item>mapCodec(i -> i.group(
                        ResourceLocation.CODEC.fieldOf("item").forGetter(Item::item),
                        Codec.intRange(8, 128).optionalFieldOf("size", kind == Kind.ITEM ? 16 : 64).forGetter(Item::size),
                        ALIGN.optionalFieldOf("alignment", Alignment.CENTER).forGetter(Item::alignment)
                ).apply(i, (item, size, align) -> new Item(kind, item, size, align)));
                case ENTITY -> RecordCodecBuilder.<Entity>mapCodec(i -> i.group(
                        ResourceLocation.CODEC.fieldOf("entity").forGetter(Entity::entity),
                        Codec.intRange(8, 128).optionalFieldOf("size", 64).forGetter(Entity::size),
                        ALIGN.optionalFieldOf("alignment", Alignment.CENTER).forGetter(Entity::alignment)
                ).apply(i, Entity::new));
                case RECIPE -> ResourceLocation.CODEC.fieldOf("recipe").xmap(Recipe::new, Recipe::recipe);
                case BUTTON -> GuideButton.MAP_CODEC.xmap(Button::new, Button::button);
                case DIVIDER -> MapCodec.unit(new Divider());
                case SPACER -> Codec.intRange(1, 1024).optionalFieldOf("height", 8).xmap(Spacer::new, Spacer::height);
                case ROW -> GuideButton.CODEC.listOf(1, 4).fieldOf("buttons").xmap(Row::new, Row::entries);
                case INFOBOX -> RecordCodecBuilder.<Infobox>mapCodec(i -> i.group(
                        ComponentSerialization.CODEC.optionalFieldOf("title").forGetter(Infobox::title),
                        GuideIcon.CODEC.optionalFieldOf("preview").forGetter(Infobox::preview),
                        Codec.intRange(8, 128).optionalFieldOf("size", 80).forGetter(Infobox::size),
                        Codec.intRange(80, 1024).optionalFieldOf("width", 160).forGetter(Infobox::width),
                        ALIGN.optionalFieldOf("alignment", Alignment.RIGHT).forGetter(Infobox::alignment),
                        InfoRow.CODEC.listOf().optionalFieldOf("rows", List.of()).forGetter(Infobox::rows)
                ).apply(i, Infobox::new));
                case TABLE -> ComponentSerialization.CODEC.listOf(1, 8).listOf().fieldOf("rows").xmap(Table::new, Table::rows);
                case SECTION -> RecordCodecBuilder.<Section>mapCodec(i -> i.group(
                        ComponentSerialization.CODEC.fieldOf("title").forGetter(Section::title),
                        self.listOf().fieldOf("contents").forGetter(Section::contents),
                        Codec.BOOL.optionalFieldOf("collapsed", true).forGetter(Section::collapsed)
                ).apply(i, Section::new));
            }));
}
