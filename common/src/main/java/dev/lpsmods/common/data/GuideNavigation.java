package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Per-stack navigation overrides. Omitted options retain the standard reader behavior. */
public record GuideNavigation(Map<Option, Boolean> options) {
    public enum Option implements StringRepresentable {
        BACK, FORWARD, HOME, SEARCH, BOOKMARK, FAVORITES, DONE,
        MOUSE_BUTTONS, REMEMBER_LAST_PAGE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final GuideNavigation DEFAULT = new GuideNavigation(Map.of());
    private static final StringRepresentable.EnumCodec<Option> OPTIONS = StringRepresentable.fromEnum(Option::values);
    public static final Codec<GuideNavigation> CODEC = Codec.unboundedMap(Codec.STRING, Codec.BOOL)
            .comapFlatMap(GuideNavigation::decode, navigation -> navigation.options.entrySet().stream()
                    .collect(java.util.stream.Collectors.toMap(e -> e.getKey().getSerializedName(), Map.Entry::getValue)));

    private static DataResult<GuideNavigation> decode(Map<String, Boolean> values) {
        var options = new EnumMap<Option, Boolean>(Option.class);
        for (var entry : values.entrySet()) {
            if (entry.getKey().equals("breadcrumbs")) continue; // Retired setting on older books.
            var option = OPTIONS.byName(entry.getKey());
            if (option == null) return DataResult.error(() -> "Unknown navigation option " + entry.getKey());
            options.put(option, entry.getValue());
        }
        return DataResult.success(new GuideNavigation(options));
    }

    public GuideNavigation {
        options = Map.copyOf(options);
    }

    public boolean enabled(Option option) {
        return options.getOrDefault(option, true);
    }
}
