package dev.lpsmods.common.client;

import com.mojang.logging.LogUtils;
import dev.lpsmods.common.platform.Services;
import net.minecraft.world.item.ItemStack;

/** Resolve viewer APIs only on explicit user interaction. No viewer classes are required at startup. */
final class RecipeViewers {
    private RecipeViewers() {}

    static boolean open(ItemStack stack) {
        for (String mod : new String[]{"emi", "roughlyenoughitems", "jei"}) {
            if (!Services.PLATFORM.isModLoaded(mod)) continue;
            try {
                switch (mod) {
                    case "emi" -> {
                        String api = "dev.emi.emi.api.";
                        Object ingredient = Class.forName(api + "stack.EmiStack").getMethod("of", ItemStack.class).invoke(null, stack);
                        Class.forName(api + "EmiApi").getMethod("displayRecipes", Class.forName(api + "stack.EmiIngredient"))
                                .invoke(null, ingredient);
                    }
                    case "roughlyenoughitems" -> {
                        String api = "me.shedaniel.rei.api.";
                        Object entry = Class.forName(api + "common.util.EntryStacks").getMethod("of", ItemStack.class).invoke(null, stack);
                        Class<?> builder = Class.forName(api + "client.view.ViewSearchBuilder");
                        Object search = builder.getMethod("builder").invoke(null);
                        builder.getMethod("addRecipesFor", Class.forName(api + "common.entry.EntryStack")).invoke(search, entry);
                        if (Boolean.FALSE.equals(builder.getMethod("open").invoke(search))) continue;
                    }
                    case "jei" -> {
                        String api = "mezz.jei.api.";
                        Object runtime = Class.forName("mezz.jei.common.Internal").getMethod("getJeiRuntime").invoke(null);
                        Class<?> type = Class.forName(api + "runtime.IJeiRuntime");
                        Object factory = type.getMethod("getJeiHelpers").invoke(runtime);
                        Object focuses = Class.forName(api + "helpers.IJeiHelpers").getMethod("getFocusFactory").invoke(factory);
                        Class<?> role = Class.forName(api + "recipe.RecipeIngredientRole");
                        Object focus = Class.forName(api + "recipe.IFocusFactory")
                                .getMethod("createFocus", role, Class.forName(api + "ingredients.IIngredientType"), Object.class)
                                .invoke(focuses, role.getField("OUTPUT").get(null),
                                        Class.forName(api + "constants.VanillaTypes").getField("ITEM_STACK").get(null), stack);
                        Class.forName(api + "runtime.IRecipesGui").getMethod("show", Class.forName(api + "recipe.IFocus"))
                                .invoke(type.getMethod("getRecipesGui").invoke(runtime), focus);
                    }
                }
                return true;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                LogUtils.getLogger().warn("Cannot open recipes with {}", mod, e);
            }
        }
        return false;
    }
}
