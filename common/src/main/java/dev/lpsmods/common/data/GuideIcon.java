package dev.lpsmods.common.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Map;

public record GuideIcon(Kind kind, ResourceLocation id) {
    public enum Kind { TEXTURE, ITEM, BLOCK, ENTITY }

    public static GuideIcon texture(ResourceLocation id) {
        return new GuideIcon(Kind.TEXTURE, id);
    }

    private static final Codec<GuideIcon> MODEL = Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC)
            .comapFlatMap(fields -> {
                if (fields.size() == 1) {
                    var field = fields.entrySet().iterator().next();
                    for (Kind kind : Kind.values()) {
                        if (kind != Kind.TEXTURE && kind.name().toLowerCase(Locale.ROOT).equals(field.getKey())) {
                            return DataResult.success(new GuideIcon(kind, field.getValue()));
                        }
                    }
                }
                return DataResult.error(() -> "Expected exactly one icon field: item, block or entity");
            }, icon -> Map.of(icon.kind.name().toLowerCase(Locale.ROOT), icon.id));

    public static final Codec<GuideIcon> CODEC = Codec.either(ResourceLocation.CODEC, MODEL)
            .xmap(value -> value.map(GuideIcon::texture, model -> model),
                    icon -> icon.kind == Kind.TEXTURE ? Either.left(icon.id) : Either.right(icon));
}
