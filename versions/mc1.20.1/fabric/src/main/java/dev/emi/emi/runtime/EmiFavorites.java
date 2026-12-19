package dev.emi.emi.runtime;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;

public final class EmiFavorites {
    private EmiFavorites() {}
    public static boolean canFavorite(EmiIngredient stack, EmiRecipe recipe) { return false; }
}
