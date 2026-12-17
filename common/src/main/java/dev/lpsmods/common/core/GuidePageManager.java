package dev.lpsmods.common.core;

import dev.lpsmods.common.data.GuidePage;
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ConcurrentHashMap;

public class GuidePageManager {
    /** Client view of the connected server’s guide pages. */
    public static final ConcurrentHashMap<ResourceLocation, GuidePage> PAGES = new ConcurrentHashMap<>();
}
