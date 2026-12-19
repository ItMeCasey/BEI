package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.recipe.EmiRecipe;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class RecipeTooltipComponent implements ClientTooltipComponent {
    private final EmiRecipe recipe;
    public RecipeTooltipComponent(EmiRecipe recipe) { this.recipe = recipe; }
    public EmiRecipe getRecipe() { return recipe; }
    @Override public int getHeight() { return 0; }
    @Override public int getWidth(Font font) { return 0; }
}
