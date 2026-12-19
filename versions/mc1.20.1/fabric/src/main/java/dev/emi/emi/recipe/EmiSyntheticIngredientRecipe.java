package dev.emi.emi.recipe;

import dev.emi.emi.VanillaPlugin;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class EmiSyntheticIngredientRecipe implements EmiRecipe {
    private final EmiIngredient ingredient;
    public EmiSyntheticIngredientRecipe(EmiIngredient ingredient) { this.ingredient = ingredient; }
    @Override public EmiRecipeCategory getCategory() { return VanillaPlugin.INGREDIENT; }
    @Override public @Nullable ResourceLocation getId() { return null; }
    @Override public List<EmiIngredient> getInputs() { return List.of(ingredient); }
    @Override public List<EmiStack> getOutputs() { return ingredient.getEmiStacks(); }
    @Override public int getDisplayWidth() { return 0; }
    @Override public int getDisplayHeight() { return 0; }
    @Override public void addWidgets(WidgetHolder widgets) {}
}
