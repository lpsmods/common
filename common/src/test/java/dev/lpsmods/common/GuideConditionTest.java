package dev.lpsmods.common;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.lpsmods.common.core.CommonDataComponents;
import dev.lpsmods.common.data.GuideNavigation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuideButton;
import dev.lpsmods.common.data.GuideCondition.Viewer;
import dev.lpsmods.common.data.GuideEvent;
import dev.lpsmods.common.data.GuideIcon;
import dev.lpsmods.common.data.GuidePage;
import dev.lpsmods.common.data.GuidePageProvider;
import dev.lpsmods.common.data.GuideValidation;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuidePagesPayload;
import dev.lpsmods.common.network.GuideStatePayload;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.data.PackOutput;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class GuideConditionTest {

    public static void main(String[] args) throws java.io.IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        checkNavigation();
        checkContents();
        dev.lpsmods.common.client.GuideLayoutTest.checkWrapping();
        dev.lpsmods.common.client.GuideLayoutTest.checkButtonGrid();
        checkButtonSettings();
        checkClickEvents();
        checkDataPack(Path.of(args[0]), Path.of(args[1]));
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        for (String name : List.of("creative_or_stick", "overworld_reader")) {
            var file = Path.of(args[0], "data/lpsm_example/predicate", name + ".json");
            var predicate = JsonParser.parseString(java.nio.file.Files.readString(file));
            LootItemCondition.DIRECT_CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), predicate).getOrThrow();
        }
        checkPageLinks();
        var json = JsonParser.parseString("""
                {"title":"Test","buttons":[
                  {"label":"Always"},
                  {"label":"Creative","condition":"test:creative"},
                  {"label":"Spectator","condition":"test:spectator"}
                ]}
                """);
        var page = GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        check(page, new Viewer(Set.of()), "Always");
        check(page, new Viewer(Set.of(ResourceLocation.parse("test:creative"))), "Always", "Creative");
        check(page, new Viewer(Set.of(ResourceLocation.parse("test:spectator"))), "Always", "Spectator");

        var encoded = GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, page).getOrThrow();
        if (!page.equals(GuidePage.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow())) {
            throw new AssertionError("Button conditions changed during serialization");
        }
        json.getAsJsonObject().getAsJsonArray("buttons").get(1).getAsJsonObject()
                .addProperty("condition", "invalid predicate id");
        if (GuidePage.CODEC.parse(JsonOps.INSTANCE, json).result().isPresent()) {
            throw new AssertionError("Unknown condition accepted");
        }
    }

    private static void checkNavigation() {
        var type = CommonDataComponents.NAVIGATION;
        var codec = type.codecOrThrow();
        var empty = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow();
        if (!empty.equals(GuideNavigation.DEFAULT)) throw new AssertionError("Navigation defaults changed");
        for (var option : GuideNavigation.Option.values()) {
            var json = JsonParser.parseString("{\"" + option.getSerializedName() + "\":false}");
            var settings = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
            for (var other : GuideNavigation.Option.values()) {
                if (!empty.enabled(other) || settings.enabled(other) != (option != other)) {
                    throw new AssertionError("Unexpected navigation setting " + other);
                }
            }
            if (!json.equals(codec.encodeStart(JsonOps.INSTANCE, settings).getOrThrow())) {
                throw new AssertionError("Navigation persistence changed " + option);
            }
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                type.streamCodec().encode(buffer, settings);
                if (!settings.equals(type.streamCodec().decode(buffer)) || buffer.isReadable()) {
                    throw new AssertionError("Navigation sync changed " + option);
                }
            } finally {
                buffer.release();
            }
        }
        var legacy = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"breadcrumbs":true,"home":false}
                """)).getOrThrow();
        if (!legacy.options().equals(Map.of(GuideNavigation.Option.HOME, false))) {
            throw new AssertionError("Retired setting affected navigation");
        }
        if (codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"typo\":true}")).result().isPresent()) {
            throw new AssertionError("Unknown navigation setting accepted");
        }
    }

    private static void checkButtonSettings() {
        var json = JsonParser.parseString("""
                {"title":"Grid","button_layout":{"columns":3,"width":100,"alignment":"right"},
                 "done_text":{"text":"Close","color":"gold"}}
                """);
        var page = GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        if (!page.doneText().getString().equals("Close") || !GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, page).getOrThrow().equals(json)) {
            throw new AssertionError("Page button settings changed");
        }
        roundTrip(new GuidePagesPayload(Map.of(ResourceLocation.parse("test:grid"), page)));
        for (String invalid : List.of("{\"columns\":0}", "{\"columns\":5}", "{\"width\":-1}", "{\"alignment\":\"top\"}")) {
            if (GuidePage.ButtonLayout.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(invalid)).result().isPresent()) {
                throw new AssertionError("Invalid button layout accepted " + invalid);
            }
        }
    }

    private static void checkContents() {
        var json = JsonParser.parseString("""
                {"title":"Conditions","condition":"test:reader",
                 "contents":[{"type":"section","title":"Test","contents":[
                   {"type":"spacer"},
                   {"type":"spacer","height":16},
                   {"type":"infobox","rows":[{"label":"Health","value":"20"}]},
                   {"type":"infobox","title":"Stone","preview":{"block":"minecraft:stone"},
                    "width":160,"size":64,"alignment":"right","rows":[{"label":"Type","value":{"text":"Block","color":"green"}}]},
                   {"type":"button","label":"Link","page":"test:missing","item":"minecraft:stone",
                    "enabled":"test:unlock"}]}]}
                """);
        var page = GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var reader = ResourceLocation.parse("test:reader");
        var unlock = ResourceLocation.parse("test:unlock");
        var enabled = page.definitions().findFirst().orElseThrow().options().enabled();
        var state = new GuideStatePayload(List.of(reader), Optional.empty());
        state.applyToClient();
        if (!page.condition().test(GuidePageManager.viewer) || enabled.test(GuidePageManager.viewer)) {
            throw new AssertionError("Unmatched predicate must disable the button");
        }
        new GuideStatePayload(List.of(unlock), Optional.empty()).applyToClient();
        if (page.condition().test(GuidePageManager.viewer) || !enabled.test(GuidePageManager.viewer)) {
            throw new AssertionError("New predicate results must replace the previous set");
        }
        GuidePageManager.clear();
        var pages = Map.of(ResourceLocation.parse("test:home"), page);
        roundTrip(new GuidePagesPayload(pages));
        if (GuideValidation.links(pages).size() != 1) {
            throw new AssertionError("Expected missing link inside section");
        }
        json.getAsJsonObject().add("condition", JsonParser.parseString("{\"creative\":true}"));
        if (GuidePage.CODEC.parse(JsonOps.INSTANCE, json).result().isPresent()) {
            throw new AssertionError("Legacy flags should not silently override a predicate");
        }
        for (String invalid : List.of("{\"type\":\"bogus\"}", "{\"type\":\"row\",\"buttons\":[]}",
                "{\"type\":\"infobox\",\"width\":0}", "{\"type\":\"infobox\",\"rows\":[{\"label\":\"Missing value\"}]}",
                "{\"type\":\"spacer\",\"height\":0}", "{\"type\":\"spacer\",\"height\":1025}",
                "{\"type\":\"entity\"}", "{\"type\":\"entity\",\"entity\":\"minecraft:player\",\"size\":129}",
                "{\"type\":\"image\",\"texture\":\"test:texture\",\"width\":0,\"height\":16}")) {
            if (dev.lpsmods.common.data.GuideContent.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(invalid)).result().isPresent()) {
                throw new AssertionError("Invalid guide content accepted " + invalid);
            }
        }
    }

    private static void checkStateAndGeneration(GuidePage page) {
        var id = ResourceLocation.parse("test:generated");
        var packet = new GuideStatePayload(List.of(ResourceLocation.parse("test:author"), ResourceLocation.parse("test:overworld")), Optional.of(id));
        var buffer = Unpooled.buffer();
        try {
            GuideStatePayload.STREAM_CODEC.encode(buffer, packet);
            if (!packet.equals(GuideStatePayload.STREAM_CODEC.decode(buffer)) || buffer.isReadable()) {
                throw new AssertionError("Guide state packet did not round-trip");
            }
        } finally {
            buffer.release();
        }
        var provider = new GuidePageProvider(new PackOutput(Path.of("test-output"))) {
            @Override
            protected void generate(java.util.function.BiConsumer<ResourceLocation, GuidePage> add) {
                add.accept(id, page);
            }
        };
        var files = new java.util.concurrent.ConcurrentHashMap<Path, byte[]>();
        provider.run((path, bytes, hash) -> files.put(path, bytes)).join();
        var output = files.get(Path.of("test-output/data/test/page/generated.json"));
        if (files.size() != 1 || output == null) throw new AssertionError("Unexpected generated page path");
        var json = JsonParser.parseString(new String(output, java.nio.charset.StandardCharsets.UTF_8));
        if (!page.equals(GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow())) {
            throw new AssertionError("Data generation changed the guide");
        }
    }

    private static void checkDataPack(Path root, Path main) {
        class Loader extends PageLoader {
            void load(MultiPackResourceManager resources) {
                var profiler = InactiveProfiler.INSTANCE;
                apply(prepare(resources, profiler), resources, profiler);
            }
        }

        var loader = new Loader();
        var info = new PackLocationInfo("example", Component.literal("Example"), PackSource.DEFAULT, Optional.empty());
        var pack = new PathPackResources(info, root);
        var home = ResourceLocation.parse("lpsm_example:home");
        var common = new PathPackResources(new PackLocationInfo("common", Component.literal("Common"),
                PackSource.DEFAULT, Optional.empty()), main);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(common, pack))) {
            loader.load(resources);
        }
        if (!PageLoader.issues().isEmpty()) throw new AssertionError(PageLoader.issues());
        var snapshot = PageLoader.snapshot();
        if (!snapshot.pages().containsKey(home) || !GuidePageManager.PAGES.isEmpty()) {
            throw new AssertionError("Expected the example guide only on the server before sync");
        }
        var features = snapshot.pages().get(ResourceLocation.parse("lpsm_example:example"));
        if (features == null || features.contents().size() != 9 || features.definitions().count() != 3) {
            throw new AssertionError("Showcase blocks missing");
        }
        var missing = new java.util.ArrayList<String>();
        checkStateAndGeneration(features);
        GuideValidation.textures(snapshot.pages(), id -> !id.getPath().endsWith("oak_planks.png"), missing::add);
        if (missing.size() != 1) throw new AssertionError("Nested image validation failed");
        roundTrip(snapshot).applyToClient();
        try (var empty = new MultiPackResourceManager(PackType.SERVER_DATA, List.of())) {
            loader.load(empty);
        }
        if (!GuidePageManager.PAGES.containsKey(home)) throw new AssertionError("Server reload changed the client");
        PageLoader.snapshot().applyToClient();
        if (!GuidePageManager.PAGES.isEmpty()) throw new AssertionError("Removed guide survived reload");
    }

    private static void checkClickEvents() {
        for (var action : ClickEvent.Action.values()) {
            var json = JsonParser.parseString("""
                    {"action":"%s","value":"2"}
                    """.formatted(action.getSerializedName()));
            var result = GuideEvent.CODEC.parse(JsonOps.INSTANCE, json);
            if (!action.isAllowedFromServer()) {
                if (result.result().isPresent()) throw new AssertionError("Disallowed click accepted");
                continue;
            }
            var click = new GuideEvent.Click(new ClickEvent(action, "2"));
            if (!click.equals(result.getOrThrow()) ||
                    !json.equals(GuideEvent.CODEC.encodeStart(JsonOps.INSTANCE, click).getOrThrow())) {
                throw new AssertionError("Incorrect click event: " + action);
            }
        }
        for (var action : List.of(ClickEvent.Action.OPEN_URL, ClickEvent.Action.RUN_COMMAND)) {
            var field = action == ClickEvent.Action.OPEN_URL ? "url" : "command";
            var json = JsonParser.parseString("""
                    {"action":"%s","%s":"legacy"}
                    """.formatted(action.getSerializedName(), field));
            var click = GuideEvent.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            if (!click.equals(new GuideEvent.Click(new ClickEvent(action, "legacy")))) {
                throw new AssertionError("Incorrect legacy click: " + action);
            }
        }
        var link = new GuideEvent.OpenPage(ResourceLocation.parse("test:home"));
        var encoded = GuideEvent.CODEC.encodeStart(JsonOps.INSTANCE, link).getOrThrow();
        if (!GuideEvent.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(link)) {
            throw new AssertionError("Guide link changed during serialization");
        }
        encoded.getAsJsonObject().addProperty("action", "unknown");
        if (GuideEvent.CODEC.parse(JsonOps.INSTANCE, encoded).result().isPresent()) {
            throw new AssertionError("Unknown action accepted");
        }
    }

    private static void checkPageLinks() {
        var viewer = new Viewer(Set.of());
        var json = JsonParser.parseString("""
                {"title":"Home","icon":{"item":"minecraft:stone"},"buttons":["test:details",{"label":"Inline"},"test:missing","test:hidden"]}
                """);
        var home = GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var details = GuidePage.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"title":"Details","icon":"test:icon","buttons":["test:home"]}
                """)).getOrThrow();
        var hidden = GuidePage.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"title":"Hidden","hidden":true}
                """)).getOrThrow();
        var id = ResourceLocation.parse("test:details");
        GuidePageManager.PAGES.put(ResourceLocation.parse("test:home"), home);
        GuidePageManager.PAGES.put(ResourceLocation.parse("test:hidden"), hidden);
        check(home, viewer, "Inline");
        GuidePageManager.PAGES.put(id, details);
        check(home, viewer, "Details", "Inline");
        check(details, viewer, "Home");
        var link = home.visibleButtons(viewer).getFirst();
        var back = details.visibleButtons(viewer).getFirst();
        if (!back.icon().orElseThrow().equals(new GuideIcon(GuideIcon.Kind.ITEM, ResourceLocation.parse("minecraft:stone")))) {
            throw new AssertionError("Incorrect item icon");
        }
        if (!link.icon().orElseThrow().equals(GuideIcon.texture(ResourceLocation.parse("test:icon"))) || !link.clickEvent().orElseThrow().equals(new GuideEvent.OpenPage(id))) {
            throw new AssertionError("Incorrect page link");
        }
        var encoded = GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, home).getOrThrow();
        if (!json.equals(encoded)) throw new AssertionError("Page references changed during serialization");
        var models = JsonParser.parseString("""
                {"title":"Models","icon":{"entity":"minecraft:creeper"},
                 "buttons":[{"label":"Stone","icon":{"block":"minecraft:stone"}}]}
                """);
        var modelPage = GuidePage.CODEC.parse(JsonOps.INSTANCE, models).getOrThrow();
        if (!GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, modelPage).getOrThrow().equals(models)
                || modelPage.linkButton(id).icon().orElseThrow().kind() != GuideIcon.Kind.ENTITY
                || modelPage.visibleButtons(viewer).getFirst().icon().orElseThrow().kind() != GuideIcon.Kind.BLOCK) {
            throw new AssertionError("Model icons changed during serialization");
        }
        var modelPages = Map.of(id, modelPage);
        roundTrip(new GuidePagesPayload(modelPages));
        GuideValidation.textures(modelPages, texture -> false, warning -> { throw new AssertionError(warning); });
        if (GuideIcon.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"block":"minecraft:stone","entity":"minecraft:creeper"}
                """)).result().isPresent()) throw new AssertionError("Ambiguous icon accepted");
        var legacy = GuidePage.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"title":"Home","icon":"test:old","item":"minecraft:stone"}
                """)).getOrThrow();
        var migrated = GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, legacy).getOrThrow().getAsJsonObject();
        if (migrated.has("item") || !migrated.get("icon").equals(json.getAsJsonObject().get("icon"))) {
            throw new AssertionError("Legacy item icon was not migrated");
        }
        var received = roundTrip(new GuidePagesPayload(GuidePageManager.PAGES));
        GuidePageManager.PAGES.clear();
        received.applyToClient();
        check(home, viewer, "Details", "Inline");
        GuidePageManager.PAGES.clear();
    }

    private static GuidePagesPayload roundTrip(GuidePagesPayload packet) {
        var buffer = Unpooled.buffer();
        try {
            GuidePagesPayload.STREAM_CODEC.encode(buffer, packet);
            var received = GuidePagesPayload.STREAM_CODEC.decode(buffer);
            if (!packet.equals(received)) throw new AssertionError("Page sync changed the guide");
            return received;
        } finally {
            buffer.release();
        }
    }

    private static void check(GuidePage page, Viewer viewer, String... expected) {
        var labels = page.visibleButtons(viewer).stream().map(GuideButton::label).map(Component::getString).toList();
        if (!labels.equals(List.of(expected))) {
            throw new AssertionError("Unexpected buttons for " + viewer + ": " + labels);
        }
    }
}
