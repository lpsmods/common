package dev.lpsmods.common.data;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.function.Predicate;

/** All specified flags must match the viewer's current state. */
public record GuideCondition(Map<Flag, Boolean> flags) implements Predicate<GuideCondition.Viewer> {
    public static final GuideCondition ALWAYS = new GuideCondition(Map.of());
    public static final Codec<GuideCondition> CODEC = Codec
            .unboundedMap(StringRepresentable.fromEnum(Flag::values), Codec.BOOL)
            .xmap(GuideCondition::new, GuideCondition::flags);

    public GuideCondition {
        flags = Map.copyOf(flags);
    }

    @Override
    public boolean test(Viewer viewer) {
        for (var entry : flags.entrySet()) {
            if (entry.getKey().matches.test(viewer) != entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    public record Viewer(boolean creative, boolean spectator, boolean sneaking) {
        public static Viewer of(Player player) {
            return new Viewer(player.isCreative(), player.isSpectator(), player.isShiftKeyDown());
        }
    }

    public enum Flag implements StringRepresentable {
        CREATIVE("creative", Viewer::creative),
        SPECTATOR("spectator", Viewer::spectator),
        SNEAKING("sneaking", Viewer::sneaking);

        private final String key;
        private final Predicate<Viewer> matches;

        Flag(String key, Predicate<Viewer> matches) {
            this.key = key;
            this.matches = matches;
        }

        @Override
        public String getSerializedName() {
            return key;
        }
    }
}
