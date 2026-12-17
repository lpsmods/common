package dev.lpsmods.common.data;

import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class GuideValidation {
    private GuideValidation() {}

    public static List<String> links(Map<ResourceLocation, GuidePage> pages) {
        List<String> issues = new ArrayList<>();
        pages.forEach((id, page) -> {
            Consumer<ResourceLocation> check = target -> {
                if (!pages.containsKey(target)) issues.add(id + " -> missing page " + target);
            };
            page.buttons().forEach(entry -> entry.left().ifPresent(check));
            Consumer<GuideEvent> event = e -> {
                if (e instanceof GuideEvent.OpenPage link) check.accept(link.pageId());
            };
            page.definitions().forEach(button -> button.action().ifPresent(event));
            page.showEvent().ifPresent(event);
            page.closeEvent().ifPresent(event);
        });
        return issues;
    }

    public static void textures(Map<ResourceLocation, GuidePage> pages, Predicate<ResourceLocation> exists,
                                Consumer<String> warn) {
        pages.forEach((id, page) -> {
            Consumer<ResourceLocation> check = texture -> {
                if (!exists.test(texture)) warn.accept(id + " -> missing texture " + texture);
            };
            Consumer<GuideIcon> checkIcon = icon -> {
                if (icon.kind() == GuideIcon.Kind.TEXTURE) check.accept(icon.id());
            };
            page.icon().ifPresent(checkIcon);
            page.definitions().forEach(b -> b.icon().ifPresent(checkIcon));
            images(page.contents(), check, checkIcon);
        });
    }

    private static void images(List<GuideContent> contents, Consumer<ResourceLocation> check, Consumer<GuideIcon> checkIcon) {
        for (var block : contents) {
            if (block instanceof GuideContent.Image image) check.accept(image.texture());
            if (block instanceof GuideContent.Infobox box) box.preview().ifPresent(checkIcon);
            if (block instanceof GuideContent.Section section) images(section.contents(), check, checkIcon);
        }
    }
}
