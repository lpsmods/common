package dev.lpsmods.common.data;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.resources.ResourceLocation;

/** A text-component click or a link to a named guide page. Loading never executes events. */
public sealed interface GuideEvent {
    Codec<GuideEvent> CODEC = Codec.either(OpenPage.CODEC, Click.CODEC).xmap(
            event -> event.map(page -> page, click -> click),
            event -> switch (event) {
                case OpenPage page -> Either.left(page);
                case Click click -> Either.right(click);
            });

    record OpenPage(ResourceLocation pageId) implements GuideEvent {
        static final Codec<OpenPage> CODEC = Codec.STRING.validate(action -> action.equals("open_page")
                ? DataResult.success(action) : DataResult.error(() -> "Expected open_page"))
                .dispatch("action", page -> "open_page",
                action -> ResourceLocation.CODEC.fieldOf("page_id").xmap(OpenPage::new, OpenPage::pageId));
    }

    record Click(ClickEvent event) implements GuideEvent {
        // Older guide resources named the payload after the action.
        private static final Codec<ClickEvent> LEGACY = Codec.STRING.partialDispatch("action",
                event -> DataResult.success(event.getAction().getSerializedName()),
                action -> switch (action) {
                    case "open_url" -> DataResult.success(legacyField("url", ClickEvent.Action.OPEN_URL));
                    case "run_command" -> DataResult.success(legacyField("command", ClickEvent.Action.RUN_COMMAND));
                    default -> DataResult.error(() -> "Unknown legacy guide action: " + action);
                });

        static final Codec<Click> CODEC = Codec.withAlternative(ClickEvent.CODEC, LEGACY)
                .xmap(Click::new, Click::event);

        private static MapCodec<ClickEvent> legacyField(String field, ClickEvent.Action action) {
            return Codec.STRING.fieldOf(field).xmap(value -> new ClickEvent(action, value), ClickEvent::getValue);
        }
    }
}
