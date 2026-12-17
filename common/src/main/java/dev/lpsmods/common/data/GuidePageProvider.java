package dev.lpsmods.common.data;

import com.mojang.serialization.JsonOps;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/** Register this provider with the loader's data generator and implement generate. */
public abstract class GuidePageProvider implements DataProvider {
    private final PackOutput.PathProvider paths;

    protected GuidePageProvider(PackOutput output) {
        paths = output.createPathProvider(PackOutput.Target.DATA_PACK, "page");
    }

    protected abstract void generate(BiConsumer<ResourceLocation, GuidePage> add);

    public final CompletableFuture<?> run(CachedOutput output) {
        Map<ResourceLocation, GuidePage> pages = new LinkedHashMap<>();
        generate((id, page) -> {
            if (pages.putIfAbsent(id, page) != null) throw new IllegalArgumentException("Duplicate guide page " + id);
        });
        return CompletableFuture.allOf(pages.entrySet().stream().map(entry -> DataProvider.saveStable(output,
                GuidePage.CODEC.encodeStart(JsonOps.INSTANCE, entry.getValue()).getOrThrow(),
                paths.json(entry.getKey()))).toArray(CompletableFuture[]::new));
    }

    public String getName() { return "Guide pages"; }
}
