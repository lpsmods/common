package dev.lpsmods.common.core;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;

/** Stack components shared by both loaders. */
public final class CommonDataComponents {
    public static final ResourceLocation PAGE_ID_KEY = ResourceLocation.fromNamespaceAndPath("lpsm_common", "page_id");

    /** References a page in data/&lt;namespace&gt;/page/&lt;path&gt;.json. */
    public static final DataComponentType<ResourceLocation> PAGE_ID = DataComponentType.<ResourceLocation>builder()
            .persistent(ResourceLocation.CODEC)
            .networkSynchronized(ResourceLocation.STREAM_CODEC)
            .build();

    private CommonDataComponents() {}
}
