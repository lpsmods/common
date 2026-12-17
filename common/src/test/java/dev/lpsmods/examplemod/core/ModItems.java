package dev.lpsmods.examplemod.core;

import com.mrcrayfish.framework.api.registry.RegistryContainer;
import com.mrcrayfish.framework.api.registry.RegistryEntry;
import dev.lpsmods.common.item.GuideBookItem;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

@RegistryContainer
public class ModItems {
    public static final RegistryEntry<Item> GUIDE_BOOK;

    private static RegistryEntry<Item> item(String name, Supplier<Item> supplier) {
        return RegistryEntry.item(ModUtils.id(name), supplier);
    }

    static {
        GUIDE_BOOK = item("guide_book", () -> new GuideBookItem(ModUtils.id("home")));
    }
}
