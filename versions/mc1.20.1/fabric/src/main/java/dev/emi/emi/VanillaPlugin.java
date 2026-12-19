package dev.emi.emi;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import net.minecraft.resources.ResourceLocation;

public final class VanillaPlugin {
    public static final EmiRecipeCategory INGREDIENT = new EmiRecipeCategory(
            new ResourceLocation("emi", "ingredient"), (d, x, y, delta) -> {});
    public static final EmiRecipeCategory RESOLUTION = new EmiRecipeCategory(
            new ResourceLocation("emi", "resolution"), (d, x, y, delta) -> {});
    public static final EmiRecipeCategory TAG = new EmiRecipeCategory(
            new ResourceLocation("emi", "tag"), (d, x, y, delta) -> {});
    private VanillaPlugin() {}
}
