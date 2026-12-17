package dev.lpsmods.common;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.lpsmods.common.core.GuidePageManager;
import dev.lpsmods.common.data.GuideButton;
import dev.lpsmods.common.data.GuideCondition.Viewer;
import dev.lpsmods.common.data.GuideEvent;
import dev.lpsmods.common.data.GuidePage;
import dev.lpsmods.common.data.PageLoader;
import dev.lpsmods.common.network.GuidePagesPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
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

public class GuideConditionTest {

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        checkClickEvents();
        checkDataPack(Path.of(args[0]));
        checkPageLinks();
        var json = JsonParser.parseString("""
                {"title":"Test","buttons":[
                  {"label":"Always"},
                  {"label":"Creative","condition":{"creative":true,"sneaking":false}},
                  {"label":"Empty","condition":{}},
                  {"label":"Spectator","condition":{"spectator":true}}
                ]}
                """);
        var page = GuidePage.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        check(page, new Viewer(true, false, false), "Always", "Creative", "Empty");
        check(page, new Viewer(true, false, true), "Always", "Empty");
        check(page, new Viewer(false, false, false), "Always", "Empty");
        check(page, new Viewer(false, true, false), "Always", "Empty", "Spectator");

        var encoded = GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, page).getOrThrow();
        if (!page.equals(GuidePage.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow())) {
            throw new AssertionError("Button conditions changed during serialization");
        }
        var condition = json.getAsJsonObject().getAsJsonArray("buttons").get(1).getAsJsonObject()
                .getAsJsonObject("condition");
        condition.addProperty("typo", true);
        if (GuidePage.CODEC.parse(JsonOps.INSTANCE, json).result().isPresent()) {
            throw new AssertionError("Unknown condition accepted");
        }
    }

    private static void checkDataPack(Path root) {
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
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            loader.load(resources);
        }
        var snapshot = PageLoader.snapshot();
        if (!snapshot.pages().containsKey(home) || !GuidePageManager.PAGES.isEmpty()) {
            throw new AssertionError("Expected the example guide only on the server before sync");
        }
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
        var viewer = new Viewer(false, false, false);
        var json = JsonParser.parseString("""
                {"title":"Home","buttons":["test:details",{"label":"Inline"},"test:missing","test:hidden"]}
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
        if (!link.icon().equals(details.icon()) || !link.clickEvent().orElseThrow().equals(new GuideEvent.OpenPage(id))) {
            throw new AssertionError("Incorrect page link");
        }
        var encoded = GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, home).getOrThrow();
        if (!json.equals(encoded)) throw new AssertionError("Page references changed during serialization");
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
