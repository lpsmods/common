package dev.lpsmods.examplemod.core;

import com.mrcrayfish.framework.api.registry.RegistryContainer;
import com.mrcrayfish.framework.api.registry.RegistryEntry;
import dev.lpsmods.examplemod.Constants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@RegistryContainer
public class ModCreativeTabs {
    public static final RegistryEntry<CreativeModeTab> MAIN;

    static {
        MAIN = RegistryEntry.creativeModeTab(ModUtils.id("main"), builder ->  {
            builder.icon(() -> new ItemStack(ModItems.GUIDE_BOOK.get()));
            builder.title(Component.translatable("itemGroup."+ Constants.MOD_ID));
            builder.displayItems((params, output) -> {
                output.accept(ModItems.GUIDE_BOOK.get());
            });
        });
    }
}
