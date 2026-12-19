package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.recipe.EmiRecipe;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class RecipeCostTooltipComponent implements ClientTooltipComponent {
    public RecipeCostTooltipComponent(EmiRecipe recipe) {}
    public boolean shouldDisplay() { return false; }
    @Override public int getHeight() { return 0; }
    @Override public int getWidth(Font font) { return 0; }
}
