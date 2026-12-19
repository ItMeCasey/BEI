package dev.emi.emi.registry;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.stack.EmiIngredient;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class EmiRecipes {
    public static Map<EmiRecipeCategory, List<EmiIngredient>> byWorkstation = new HashMap<>();
    public static EmiRecipeManager manager;
    private EmiRecipes() {}
}
