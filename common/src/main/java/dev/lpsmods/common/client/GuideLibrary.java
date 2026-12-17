package dev.lpsmods.common.client;

import com.mojang.logging.LogUtils;
import dev.lpsmods.common.data.GuideContent;
import dev.lpsmods.common.data.GuidePage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/** Local reading positions and bookmarks, keyed by player and book. */
final class GuideLibrary {
    private final Properties data = new Properties();
    private final Path path;
    private final String book;

    GuideLibrary(Minecraft client, ResourceLocation home) {
        path = client.gameDirectory.toPath().resolve("config/lpsm_common/guide-" + client.getUser().getProfileId() + ".properties");
        book = home + "/";
        if (Files.isRegularFile(path)) {
            try (var input = Files.newInputStream(path)) {
                data.load(input);
            } catch (IOException | IllegalArgumentException e) {
                LogUtils.getLogger().warn("Could not read guide preferences", e);
            }
        }
    }

    ResourceLocation last(ResourceLocation home) {
        return ResourceLocation.tryParse(data.getProperty(book + "last", home.toString()));
    }

    int offset() { return Mth.getInt(data.getProperty(book + "scroll", "0"), 0); }

    void remember(ResourceLocation id, int scroll) {
        data.setProperty(book + "last", id.toString());
        data.setProperty(book + "scroll", Integer.toString(scroll));
        save();
    }

    boolean bookmarked(ResourceLocation id) { return data.containsKey(book + "favorite/" + id); }

    void toggle(ResourceLocation id) {
        String key = book + "favorite/" + id;
        if (bookmarked(id)) data.remove(key);
        else data.setProperty(key, "true");
        save();
    }

    private void save() {
        try {
            Files.createDirectories(path.getParent());
            try (var output = Files.newOutputStream(path)) {
                data.store(output, "Guide reader");
            }
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not save guide preferences", e);
        }
    }

    static String searchable(ResourceLocation id, GuidePage page) {
        var text = new StringBuilder(id.toString()).append(' ').append(page.title().getString())
                .append(' ').append(page.body().getString()).append(' ').append(String.join(" ", page.keywords()));
        page.contents().forEach(block -> append(text, block));
        page.definitions().forEach(b -> text.append(' ').append(b.label().getString()));
        return text.toString().toLowerCase(Locale.ROOT);
    }

    private static void append(StringBuilder text, GuideContent block) {
        text.append(' ');
        switch (block) {
            case GuideContent.Text t -> text.append(t.text().getString());
            case GuideContent.Item item -> text.append(item.item());
            case GuideContent.Recipe recipe -> text.append(recipe.recipe());
            case GuideContent.Section section -> {
                text.append(section.title().getString());
                section.contents().forEach(child -> append(text, child));
            }
            case GuideContent.Table table -> table.rows().forEach(row ->
                    row.forEach(cell -> text.append(' ').append(cell.getString())));
            default -> {}
        }
    }
}
