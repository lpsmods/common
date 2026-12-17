package dev.lpsmods.common.data;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import dev.lpsmods.common.network.GuidePagesPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

public class PageLoader extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();

    // The integrated server and its client share a JVM but have different lifetimes.
    private static volatile GuidePagesPayload snapshot = new GuidePagesPayload(Map.of());

    public static GuidePagesPayload snapshot() {
        return snapshot;
    }

    private static volatile List<String> issues = List.of();

    public static List<String> issues() { return issues; }

    public PageLoader() {
        super(new Gson(), "page");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, GuidePage> pages = new HashMap<>();
        List<String> errors = new ArrayList<>();
        files.forEach((id, json) -> {
            // Older packs used "name" before pages had a title and body.
            if (json instanceof JsonObject object && !object.has("title") && object.has("name")) {
                object.add("title", object.get("name"));
            }
            var result = GuidePage.CODEC.parse(JsonOps.INSTANCE, json);
            result.error().ifPresent(error -> errors.add("Invalid guide page " + id + ": " + error.message()));
            result.result().ifPresent(page -> pages.put(id, page));
        });
        errors.addAll(GuideValidation.links(pages));
        errors.forEach(LOGGER::warn);
        issues = List.copyOf(errors);
        dev.lpsmods.common.network.GuideStatePayload.index(pages.values());
        snapshot = new GuidePagesPayload(pages);
        LOGGER.info("Loaded {} guide book pages", pages.size());
    }
}
