package dev.lpsmods.common.core;

import dev.lpsmods.common.data.GuideNavigation;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;

/** Stack components shared by both loaders. */
public final class CommonDataComponents {
    public static final ResourceLocation PAGE_ID_KEY = ResourceLocation.fromNamespaceAndPath("lpsm_common", "page_id");

    /** References a page in data/&lt;namespace&gt;/page/&lt;path&gt;.json. */
    public static final DataComponentType<ResourceLocation> PAGE_ID = DataComponentType.<ResourceLocation>builder()
            .persistent(ResourceLocation.CODEC)
            .networkSynchronized(ResourceLocation.STREAM_CODEC)
            .build();

    public static final ResourceLocation NAVIGATION_KEY = ResourceLocation.fromNamespaceAndPath("lpsm_common", "navigation");
    public static final DataComponentType<GuideNavigation> NAVIGATION = DataComponentType.<GuideNavigation>builder()
            .persistent(GuideNavigation.CODEC)
            .networkSynchronized(ByteBufCodecs.fromCodec(GuideNavigation.CODEC))
            .build();

    private CommonDataComponents() {}
}
