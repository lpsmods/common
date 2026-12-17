package dev.lpsmods.examplemod.core;

import net.minecraft.resources.ResourceLocation;
import dev.lpsmods.examplemod.Constants;

public class ModUtils {
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
