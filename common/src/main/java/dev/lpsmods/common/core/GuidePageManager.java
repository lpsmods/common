package dev.lpsmods.common.core;

import dev.lpsmods.common.data.GuidePage;
import dev.lpsmods.common.data.GuideCondition;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ConcurrentHashMap;

public class GuidePageManager {
    public static volatile GuideCondition.Viewer viewer = new GuideCondition.Viewer(Set.of());

    public static void clear() {
        PAGES.clear();
        viewer = new GuideCondition.Viewer(Set.of());
    }

    /** Client view of the connected server’s guide pages. */
    public static final ConcurrentHashMap<ResourceLocation, GuidePage> PAGES = new ConcurrentHashMap<>();
}
